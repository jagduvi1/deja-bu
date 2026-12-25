package app.cellarion.ai

import app.cellarion.addon.Answer
import app.cellarion.addon.Failure
import app.cellarion.addon.Http
import app.cellarion.addon.Reply
import app.cellarion.addon.json
import kotlin.time.Duration.Companion.seconds
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * Asks one provider, and never another address: it follows no redirects, and the key stands in a header and not in an
 * address. [withKey] adds that header.
 */
internal class AiHttp(
    client: OkHttpClient,
    address: String,
    private val withKey: Request.Builder.() -> Unit,
) {
    // Nothing comes before the whole answer does, and a model can take its time.
    private val http = Http(client.newBuilder().readTimeout(PATIENCE).build(), PATIENCE)
    private val base = address.toHttpUrl()

    suspend fun <T> get(path: String, read: Answer.() -> AiReply<T>): AiReply<T> = send(request(path), read)

    suspend fun <T> post(path: String, body: JsonObject, read: Answer.() -> AiReply<T>): AiReply<T> =
        send(request(path).post(body.toString().toRequestBody(JSON_TYPE)), read)

    private fun request(path: String) = Request.Builder().url(checkNotNull(base.resolve(path)))

    private suspend fun <T> send(request: Request.Builder, read: Answer.() -> AiReply<T>): AiReply<T> {
        try {
            request.apply(withKey)
        } catch (_: IllegalArgumentException) {
            // A letter that no header can hold. What OkHttp says about it has the whole key in it, so it goes no further.
            return failed(AiTrouble.WRONG_KEY)
        }
        return when (val reply = http.send(request.build()) { Answer(it, LONGEST_ANSWER) }) {
            is Reply.Ok -> if (reply.value.status in 200..299) reply.value.read() else failed(reply.value.trouble())
            is Reply.Failed -> failed(
                when (reply.why) {
                    Failure.NoNetwork -> AiTrouble.NO_NETWORK
                    Failure.NotTrusted -> AiTrouble.NOT_TRUSTED
                    else -> AiTrouble.NO_ANSWER
                },
            )
        }
    }

    private companion object {
        /** A member stands in a shop. Searching the web takes the longest, mostly less than half of this. */
        val PATIENCE = 45.seconds
        val JSON_TYPE = "application/json".toMediaType()

        /** OpenRouter's list of models is nearly a megabyte. */
        const val LONGEST_ANSWER = 5_000_000L
    }
}

internal fun failed(why: AiTrouble) = AiReply.Failed(why)

/** Null means that the answer was not what was asked for. */
internal fun <T : Any> T?.orNotUnderstood(): AiReply<T> =
    if (this == null) failed(AiTrouble.NOT_UNDERSTOOD) else AiReply.Ok(this)

/** The providers use the same numbers for nearly the same things. Where they do not, a word in the body tells. */
private fun Answer.trouble(status: Int = this.status): AiTrouble {
    val words = errorWords()
    return when {
        // Google says 400 to a key that it does not know, and only its sentence tells that from another mistake.
        status == 401 || (status == 400 && "api key" in body.lowercase()) -> AiTrouble.WRONG_KEY
        status == 402 || words.any { it in USED_UP || it.endsWith("spend_limit_exceeded") } -> AiTrouble.NO_MONEY
        status == 403 -> AiTrouble.WRONG_KEY
        // Mistral says 400 to a model that it does not have, and has a number for it.
        status == 404 || (status == 400 && "1500" in words) -> AiTrouble.NO_SUCH_MODEL
        status == 429 -> AiTrouble.TOO_MANY
        status == 408 || status >= 500 -> AiTrouble.PROVIDER_DOWN
        else -> AiTrouble.CANNOT_DO_THIS
    }
}

/** For an answer that says 200 and has an error inside, with a number of its own. */
internal fun Answer.troubleInside(): AiTrouble? =
    errorWords().firstNotNullOfOrNull { word -> word.toIntOrNull()?.takeIf { it in 400..599 } }?.let(::trouble)

private val USED_UP = setOf(
    "insufficient_quota", "credit_balance_exhausted", "billing_hard_limit_reached", "enforced_spend_limit_reached",
)

/** The short words in an error, like its type and its code, wherever they stand. Sentences are for people. */
private fun Answer.errorWords(): Set<String> {
    val words = mutableSetOf<String>()
    fun look(at: JsonElement) {
        when (at) {
            is JsonObject -> at.values.forEach(::look)
            is JsonArray -> at.forEach(::look)
            is JsonPrimitive -> at.contentOrNull?.takeIf { ' ' !in it }?.let(words::add)
        }
    }
    try {
        look(json.parseToJsonElement(body))
    } catch (_: SerializationException) {
        // Not every error is JSON.
    }
    return words
}
