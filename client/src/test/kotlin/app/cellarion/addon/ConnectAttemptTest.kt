package app.cellarion.addon

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import okhttp3.HttpUrl.Companion.toHttpUrl

class ConnectAttemptTest {
    private val server = Server("https://cellarion.example", "addon_1")

    /** The example in RFC 7636, appendix B. */
    @Test
    fun `the challenge is the hash the standard asks for`() {
        val attempt = ConnectAttempt(Secret("dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk"), Secret("s"), startedAt = 0)
        assertEquals("E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM", attempt.challenge())
    }

    @Test
    fun `every attempt has its own long secrets`() {
        val one = ConnectAttempt.new(now = 0)
        val two = ConnectAttempt.new(now = 0)
        assertEquals(43, one.verifier.value.length)
        assertEquals(22, one.state.value.length)
        assertNotEquals(one.verifier, two.verifier)
        assertNotEquals(one.state, two.state)
    }

    @Test
    fun `the page is asked for what the server needs, and never told the verifier`() {
        val attempt = ConnectAttempt.new(now = 0)
        val page = attempt.page(server, "https://scan.example/connected", setOf(Right.WINE_MATCH, Right.WISHLIST_ADD))
        val url = page.toHttpUrl()

        assertEquals("/api/mcp/oauth/authorize", url.encodedPath)
        val sent = url.queryParameterNames.associateWith { url.queryParameter(it) }
        val expected = mapOf(
            "response_type" to "code",
            "client_id" to "addon_1",
            "redirect_uri" to "https://scan.example/connected",
            "scope" to "identity wishlist_add wine_match",
            "state" to attempt.state.value,
            "code_challenge" to attempt.challenge(),
            "code_challenge_method" to "S256",
        )
        assertEquals(expected, sent)
        assertFalse(attempt.verifier.value in page)
    }

    @Test
    fun `an attempt lives for ten minutes`() {
        val attempt = ConnectAttempt.new(now = 1000)
        assertFalse(attempt.isTooOld(now = 1000 + 10 * MINUTE))
        assertTrue(attempt.isTooOld(now = 1001 + 10 * MINUTE))
        assertTrue(attempt.isTooOld(now = 0), "the clock of the phone was set back")
    }
}
