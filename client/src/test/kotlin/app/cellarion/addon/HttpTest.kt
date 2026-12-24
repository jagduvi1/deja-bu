package app.cellarion.addon

import java.util.concurrent.TimeUnit
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import okhttp3.Request
import okio.Buffer
import okio.GzipSink
import okio.buffer

/** A member's own server can be broken, or a stranger can answer in its place. The phone has to survive both. */
class HttpTest {
    private val web = MockWebServer().apply { start() }
    private val http = Http(OkHttpClient(), patience = 1.seconds)

    @AfterTest
    fun close() = web.close()

    private suspend fun answered(answer: MockResponse): Reply<Answer> {
        web.enqueue(answer)
        return http.send(Request.Builder().url(web.url("/")).build())
    }

    @Test
    fun `a small answer that unpacks to a huge one is not read to its end`() = runTest {
        fun packed(megabytes: Int): MockResponse {
            val zeros = ByteArray(1_000_000)
            val body = Buffer()
            GzipSink(body).buffer().use { sink -> repeat(megabytes) { sink.write(zeros) } }
            return MockResponse.Builder().body(body).setHeader("Content-Encoding", "gzip").build()
        }
        assertEquals(1_000_000, assertIs<Reply.Ok<Answer>>(answered(packed(megabytes = 1))).value.body.length)
        assertEquals(failed(Failure.NoAnswer), answered(packed(megabytes = 2)))
    }

    /** OkHttp's own limits begin anew with every byte. Everybody who needs a key waits behind such an answer. */
    @Test
    fun `an answer that never ends is given up`() = runTest {
        val dripping = MockResponse.Builder().body("x".repeat(1_000)).throttleBody(1, 100, TimeUnit.MILLISECONDS)
        assertEquals(failed(Failure.NoAnswer), answered(dripping.build()))
    }
}
