package app.cellarion.addon

import app.cellarion.addon.fake.FakeAnswer
import app.cellarion.addon.fake.FakeServer
import java.net.ServerSocket
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

class HttpTokenEndpointTest {
    private val cellarion = FakeServer()
    private val endpoint = HttpTokenEndpoint(cellarion.server) { 1_000L }
    private val good =
        """{"access_token":"a","token_type":"bearer","expires_in":3600,"refresh_token":"r","scope":"%s"}"""

    @AfterTest
    fun close() = cellarion.close()

    private suspend fun refreshAnswered(status: Int, body: String, vararg headers: Pair<String, String>): Reply<Keys> {
        cellarion.answerNext(FakeAnswer(status, body, mapOf(*headers)))
        return endpoint.refresh(Secret("old"))
    }

    @Test
    fun `new keys, with rights this version knows and an end counted from when it asked`() = runTest {
        val reply = refreshAnswered(200, good.format("identity wine_match a_right_from_the_future"))

        val expected = Keys(Secret("a"), Secret("r"), 1_000 + 3_600_000, setOf(Right.IDENTITY, Right.WINE_MATCH))
        assertEquals(Reply.Ok(expected), reply)
    }

    @Test
    fun `the forms are what the server reads, without a secret of the app`() = runTest {
        endpoint.refresh(Secret("old"))
        endpoint.exchange(Secret("the code"), Secret("v"), "https://scan.example/connected")
        endpoint.revoke(Secret("old"))

        val sent = cellarion.requests.map { "${it.method} ${it.url.encodedPath} ${it.body?.utf8()}" }
        val expected = listOf(
            "POST /api/mcp/oauth/token client_id=addon_test&grant_type=refresh_token&refresh_token=old",
            "POST /api/mcp/oauth/token client_id=addon_test&grant_type=authorization_code&code=the+code" +
                "&code_verifier=v&redirect_uri=https%3A%2F%2Fscan.example%2Fconnected",
            "POST /api/mcp/oauth/revoke client_id=addon_test&token=old",
        )
        assertEquals(expected, sent)
        cellarion.requests.forEach {
            assertEquals("application/x-www-form-urlencoded", it.headers["Content-Type"])
            assertNull(it.headers["Authorization"])
        }
    }

    @Test
    fun `only invalid_grant ends a connection`() = runTest {
        val ended = failed<Keys>(Failure.ConnectionEnded)
        assertEquals(ended, refreshAnswered(400, """{"error":"invalid_grant"}"""))

        assertEquals(
            failed(Failure.Refused("invalid_request", "why")),
            refreshAnswered(400, """{"error":"invalid_request","error_description":"why"}"""),
        )
        assertEquals(failed(Failure.ServerTrouble(400)), refreshAnswered(400, "<html>invalid_grant</html>"))
        assertEquals(failed(Failure.ServerTrouble(500)), refreshAnswered(500, """{"error":"invalid_grant"}"""))
    }

    @Test
    fun `every other answer has its own failure`() = runTest {
        assertEquals(failed(Failure.AddOnsOff), refreshAnswered(401, """{"error":"invalid_client"}"""))
        assertEquals(
            failed(Failure.LimitReached(Limit.THIS_NETWORK, seconds = 30)),
            refreshAnswered(429, "{}", "Retry-After" to "30"),
        )
        assertEquals(failed(Failure.LimitReached(Limit.THIS_NETWORK, seconds = null)), refreshAnswered(429, ""))
        assertEquals(failed(Failure.ServerTrouble(500)), refreshAnswered(500, """{"error":"server_error"}"""))
        assertEquals(failed(Failure.ServerTrouble(200)), refreshAnswered(200, """{"access_token":"a"}"""))
        assertEquals(failed(Failure.ServerTrouble(200)), refreshAnswered(200, "<html>Shop network</html>"))
    }

    /** By itself OkHttp would send the key again after this answer, and use up the repeat the server forgives. */
    @Test
    fun `a renewal is sent once and no more`() = runTest {
        cellarion.answerNext(FakeAnswer(503, "", mapOf("Retry-After" to "0")))

        assertEquals(failed(Failure.ServerTrouble(503)), endpoint.refresh(Secret("old")))
        assertEquals(1, cellarion.requests.size)
    }

    @Test
    fun `a key is not carried on to another address`() = runTest {
        FakeServer().use { other ->
            val elsewhere = other.server.address + "api/mcp/oauth/token"

            assertEquals(failed(Failure.ServerTrouble(307)), refreshAnswered(307, "", "Location" to elsewhere))
            assertEquals(0, other.requests.size)
        }
    }

    @Test
    fun `a lost answer is not the same as a request that never left`() = runTest {
        cellarion.answersToLose = 1
        assertEquals(failed(Failure.NoAnswer), endpoint.refresh(Secret("old")))

        val closedPort = ServerSocket(0).use { it.localPort }
        val nobody = HttpTokenEndpoint(Server("http://localhost:$closedPort", "app"))
        assertEquals(failed(Failure.NoNetwork), nobody.refresh(Secret("old")))
        assertFalse(nobody.revoke(Secret("old")))
    }

    @Test
    fun `ending a connection`() = runTest {
        val keys = cellarion.signIn.connect()
        assertTrue(endpoint.revoke(keys.refresh))
        assertEquals(0, cellarion.signIn.liveConnections)

        cellarion.answerNext(FakeAnswer(500, ""))
        assertFalse(endpoint.revoke(keys.refresh))
    }

    @Test
    fun `a code works once, and only with its own verifier and return address`() = runTest {
        val attempt = ConnectAttempt.new(now = 0)
        val back = "https://scan.example/connected"
        fun newCode() = cellarion.signIn.allow(attempt.page(cellarion.server, back, emptySet()))
            .substringAfter("code=").substringBefore("&").let(::Secret)

        val code = newCode()
        assertIs<Reply.Ok<Keys>>(endpoint.exchange(code, attempt.verifier, back))
        val ended = failed<Keys>(Failure.ConnectionEnded)
        assertEquals(ended, endpoint.exchange(code, attempt.verifier, back))
        assertEquals(ended, endpoint.exchange(newCode(), Secret("another verifier"), back))
        assertEquals(ended, endpoint.exchange(newCode(), attempt.verifier, "https://scan.example/other"))
    }
}
