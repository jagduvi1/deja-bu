package app.cellarion.addon

import java.io.IOException
import java.security.cert.CertificateException
import javax.net.ssl.SSLPeerUnverifiedException
import kotlin.coroutines.resumeWithException
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody

/**
 * The longest a call may take, from the connection to the last byte. OkHttp's other limits begin anew with every byte,
 * so a server could keep the member waiting without an end. Less than the time in which [KeyKeeper] can repair a lost
 * answer.
 */
private val PATIENCE = 40.seconds

/** Far more than any answer of Cellarion. */
private const val LONGEST_ANSWER = 1_000_000L

/** Sends a request, and tells "it never left" from "it left, and nothing came back". */
internal class Http(client: OkHttpClient, patience: Duration = PATIENCE) {
    private val client = client.newBuilder()
        .callTimeout(patience)
        // A key goes to the address the app was given and to no other.
        .followRedirects(false)
        .followSslRedirects(false)
        // OkHttp runs this when it has a connection and is about to send.
        .addNetworkInterceptor { chain ->
            chain.request().tag(Sent::class.java)?.yes = true
            chain.proceed(chain.request())
        }
        .build()

    suspend fun send(request: Request): Reply<Answer> = send(request) { Answer(it) }

    /** [read] runs on OkHttp's thread: Android does not allow it on the main thread. */
    suspend fun <T> send(request: Request, read: (Response) -> T): Reply<T> {
        val sent = Sent()
        return try {
            Reply.Ok(answerTo(request.newBuilder().tag(Sent::class.java, sent).build(), read))
        } catch (e: IOException) {
            val why = when {
                sent.yes -> Failure.NoAnswer
                e.isAboutTrust() -> Failure.NotTrusted
                else -> Failure.NoNetwork
            }
            Reply.Failed(why)
        }
    }

    /**
     * The certificate is for another address, or nobody this phone trusts has signed it. A name can lead to several
     * addresses, and OkHttp tries them all: the exception for the others is "suppressed".
     */
    private fun Throwable.isAboutTrust(): Boolean =
        this is SSLPeerUnverifiedException || this is CertificateException ||
            cause?.isAboutTrust() == true || suppressed.any { it.isAboutTrust() }

    private suspend fun <T> answerTo(request: Request, read: (Response) -> T): T =
        suspendCancellableCoroutine { waiting ->
            val call = client.newCall(request)
            waiting.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) = waiting.resumeWithException(e)

                override fun onResponse(call: Call, response: Response) =
                    waiting.resumeWith(runCatching { response.use(read) })
            })
        }

    private class Sent {
        @Volatile
        var yes = false
    }
}

/** Not a data class: the [body] can hold keys, and must not show in toString(). */
internal class Answer(val status: Int, val body: String, val retryAfterSeconds: Long?) {
    constructor(response: Response, longest: Long = LONGEST_ANSWER) :
        this(
            response.code,
            response.body.atMost(longest).string(),
            response.header("Retry-After")?.toLongOrNull(),
        )

    /** Null when the body is not a [T]. The reason is dropped, because it quotes the body. */
    inline fun <reified T> bodyAs(): T? = try {
        json.decodeFromString<T>(body)
    } catch (_: SerializationException) {
        null
    }
}

/** Fails when there is more. A small answer can unpack to one that fills the memory of the phone. */
internal fun ResponseBody.atMost(bytes: Long): ResponseBody {
    if (source().request(bytes + 1)) throw IOException("The answer is too long")
    return this
}

/** A server may add fields at any time, and leave out what it does not know. */
internal val json = Json {
    ignoreUnknownKeys = true
    explicitNulls = false
    coerceInputValues = true
}
