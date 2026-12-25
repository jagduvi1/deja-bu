package app.cellarion.addon.fake

import app.cellarion.addon.Right
import app.cellarion.addon.Server
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLSocketFactory
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import mockwebserver3.SocketEffect
import okhttp3.HttpUrl.Companion.toHttpUrl
import okio.Buffer
import okio.ByteString
import okio.ByteString.Companion.encodeUtf8
import okio.ByteString.Companion.toByteString

/** What a server sends back. [bytes] are for a picture, which is no text. */
class FakeAnswer(
    val status: Int,
    val body: String,
    val headers: Map<String, String> = emptyMap(),
    val bytes: ByteString = body.encodeUtf8(),
)

/**
 * A Cellarion server on this computer that speaks real HTTP: sign-in, the rotation of the keys, rights, repeated adds,
 * and answers that get lost. The answers stand in src/testFixtures/resources/answers.
 *
 * With [certificate] it speaks https, as the server that the certificate belongs to.
 */
class FakeServer(certificate: SSLSocketFactory? = null, host: String = "localhost") : AutoCloseable {
    /** The server's clock. Tests move it. */
    @Volatile
    var now = 1_800_000_000_000L
    val signIn = FakeSignIn(CLIENT_ID) { now }

    /** The file in answers/ that a path answers with. */
    val answers = mutableMapOf(
        "/api/wines/check" to "check-sure",
        "/api/wishlist" to "wish-added",
        "/api/bottles" to "bottle-added",
        "/api/wines/tell" to "wine-told",
    )

    /** While true, the server behaves as if it had no add-ons. */
    @Volatile
    var addOnsOff = false

    /** How many of the next answers get lost, after the server has done its work. */
    @Volatile
    var answersToLose = 0

    @Volatile
    var answersAfterMs = 0L

    /** Every request, in order. */
    val requests: List<RecordedRequest> get() = synchronized(seen) { seen.toList() }

    /** How many bottles and wishes were really added, and wines told. */
    var added = 0
        private set

    private val seen = mutableListOf<RecordedRequest>()
    private val next = ArrayDeque<FakeAnswer>()
    private val answeredAdds = mutableMapOf<String, FakeAnswer>()
    private val web = MockWebServer().apply {
        dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest) = respond(request)
        }
        certificate?.let(::useHttps)
        start()
    }

    val server = Server("${if (certificate == null) "http" else "https"}://$host:${web.port}/", CLIENT_ID)

    /** The address the server believes it has. Its sign-in page opens there. */
    var issuer = server.address.trimEnd('/')

    /** The next requests get these answers, whatever they ask, and nothing is done. */
    @Synchronized
    fun answerNext(vararg answer: FakeAnswer) {
        next += answer
    }

    fun requestsTo(path: String) = requests.filter { it.url.encodedPath == path }

    override fun close() = web.close()

    private fun respond(request: RecordedRequest): MockResponse {
        synchronized(seen) { seen += request }
        val (answer, isLost) = synchronized(this) { answerTo(request) to (answersToLose > 0 && answersToLose-- > 0) }
        return MockResponse.Builder()
            .code(answer.status)
            .body(Buffer().write(answer.bytes))
            .apply { answer.headers.forEach { (name, value) -> setHeader(name, value) } }
            .headersDelay(answersAfterMs, TimeUnit.MILLISECONDS)
            .apply { if (isLost) onResponseStart(SocketEffect.CloseSocket()) }
            .build()
    }

    private fun answerTo(request: RecordedRequest): FakeAnswer {
        next.removeFirstOrNull()?.let { return it }
        return when (val path = request.url.encodedPath) {
            "/api/health" -> FakeAnswer(200, """{"status":"ok","mongo":"connected","version":"1.0.0"}""")
            "/.well-known/oauth-authorization-server" -> FakeAnswer(200, """{"issuer":"$issuer"}""")
            "/api/site/features" ->
                FakeAnswer(200, if (addOnsOff) """{"features":[]}""" else """{"features":[{"key":"addOns"}]}""")
            "/api/mcp/oauth/token" -> if (addOnsOff) invalidClient else signIn.token(request.form())
            "/api/mcp/oauth/revoke" -> signIn.revoke(request.form())
            "/api/add-ons/me" -> withRight(request, Right.IDENTITY) { file("me") }
            "/api/add-ons/cellars" -> withRight(request, Right.BOTTLES_ADD) { file("cellars") }
            "/api/wines/check" -> withRight(request, Right.WINE_MATCH) { file(answers.getValue(path)) }
            "/api/wishlist" -> withRight(request, Right.WISHLIST_ADD) { add(request, answers.getValue(path)) }
            "/api/bottles" -> withRight(request, Right.BOTTLES_ADD) { add(request, answers.getValue(path)) }
            "/api/wines/tell" -> withRight(request, Right.WINE_TELL) { add(request, answers.getValue(path)) }
            "/api/wines/${Samples.baroloCannubi.wine.id.value}/public" -> file("about-wine")
            else -> Samples.pictureAt(path)?.let { FakeAnswer(200, "", bytes = it.toByteString()) }
                ?: FakeAnswer(404, "Cannot ${request.method} $path")
        }
    }

    private fun withRight(request: RecordedRequest, right: Right, work: () -> FakeAnswer): FakeAnswer {
        // These calls are for add-ons alone, so without add-ons they are not there. The other two exist for everybody.
        val path = request.url.encodedPath
        if (addOnsOff && (path.startsWith("/api/add-ons/") || path.startsWith("/api/wines/"))) {
            return error(404, "Route not found")
        }
        val rights = signIn.rightsOf(request.headers["Authorization"]?.removePrefix("Bearer "))
        return when {
            rights == null -> error(401, "Invalid token")
            addOnsOff -> error(403, "API token scope insufficient for this request")
            right !in rights -> FakeAnswer(
                403,
                """{"error":"The member has not allowed this","code":"addon_right_missing","right":"${right.wire}"}""",
            )
            else -> work()
        }
    }

    /** The same Idempotency-Key gets the first answer again. An answer that added nothing is not kept. */
    private fun add(request: RecordedRequest, name: String): FakeAnswer {
        val key = request.headers["Idempotency-Key"] ?: return error(400, "The tests always send an Idempotency-Key")
        answeredAdds[key]?.let { return it }
        if (name in NOTHING_ADDED) return file(name)
        added++
        return file(name, status = 201).also { answeredAdds[key] = it }
    }

    /** The pages in the files are pages of this server. */
    private fun file(name: String, status: Int = 200) = FakeAnswer(
        status,
        checkNotNull(javaClass.getResource("/answers/$name.json")) { "There is no answers/$name.json" }.readText()
            .replace("https://cellarion.example/", server.address),
    )

    private fun error(status: Int, english: String) = FakeAnswer(status, """{"error":"$english"}""")

    private val invalidClient = FakeAnswer(401, """{"error":"invalid_client","error_description":"unknown"}""")

    /** A form is written like the query of an address. */
    private fun RecordedRequest.form(): Map<String, String?> {
        val fields = "http://form/?${body?.utf8()}".toHttpUrl()
        return fields.queryParameterNames.associateWith(fields::queryParameter)
    }

    companion object {
        const val CLIENT_ID = "addon_test"
        private val NOTHING_ADDED = setOf("which-wine", "wine-known")
    }
}
