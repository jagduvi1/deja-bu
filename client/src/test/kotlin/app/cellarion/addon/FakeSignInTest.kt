package app.cellarion.addon

import app.cellarion.addon.fake.FakeAnswer
import app.cellarion.addon.fake.FakeSignIn
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** The other tests are worth as much as this: the fake must treat keys as Cellarion does (docs/mcp-oauth.md there). */
class FakeSignInTest {
    private var now = 0L
    private val signIn = FakeSignIn("app") { now }
    private val first = signIn.connect()

    private fun refresh(key: String, clientId: String = "app"): FakeAnswer =
        signIn.token(mapOf("client_id" to clientId, "grant_type" to "refresh_token", "refresh_token" to key))

    private val FakeAnswer.accessKey get() = body.substringAfter("\"access_token\":\"").substringBefore('"')
    private val FakeAnswer.refreshKey get() = body.substringAfter("\"refresh_token\":\"").substringBefore('"')

    @Test
    fun `a refresh makes two new keys and kills the old two`() {
        val second = refresh(first.refresh.value)

        assertNull(signIn.rightsOf(first.access.value))
        assertNotNull(signIn.rightsOf(second.accessKey))
        assertEquals(200, refresh(second.refreshKey).status)
    }

    @Test
    fun `an access key lives for an hour`() {
        now = 3_599_999
        assertNotNull(signIn.rightsOf(first.access.value))
        now = 3_600_000
        assertNull(signIn.rightsOf(first.access.value))
    }

    @Test
    fun `the replaced key is taken until a new one has been used, also days later and twice`() {
        refresh(first.refresh.value)
        now = 86_400_000
        refresh(first.refresh.value)
        now *= 2
        val repaired = refresh(first.refresh.value)

        assertEquals(200, repaired.status)
        assertNotNull(signIn.rightsOf(repaired.accessKey))
        assertEquals(400, refresh(first.refresh.value).status)
        assertEquals(0, signIn.liveConnections)
    }

    @Test
    fun `a replaced key that is used a minute after the new ones ends the connection`() {
        val second = refresh(first.refresh.value)
        assertNotNull(signIn.rightsOf(second.accessKey))
        now = 60_000
        assertEquals(200, refresh(first.refresh.value).status)
        now = 60_001

        assertEquals(400, refresh(first.refresh.value).status)
        assertEquals(0, signIn.liveConnections)
        assertEquals(400, refresh(second.refreshKey).status)
    }

    @Test
    fun `an app the server does not know gets no key`() {
        assertEquals(401, refresh(first.refresh.value, clientId = "other").status)
    }
}
