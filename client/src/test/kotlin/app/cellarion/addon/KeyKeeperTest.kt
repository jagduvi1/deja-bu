package app.cellarion.addon

import app.cellarion.addon.fake.FakeAnswer
import app.cellarion.addon.fake.FakeServer
import app.cellarion.addon.fake.MemoryStore
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest

class KeyKeeperTest {
    private val cellarion = FakeServer()
    private val firstKeys = cellarion.signIn.connect()
    private val phone = TestPhone(cellarion, firstKeys)
    private val keeper = phone.keeper

    @AfterTest
    fun close() = cellarion.close()

    private fun expire() {
        cellarion.now = firstKeys.expiresAt
    }

    private suspend fun assertConnectionWorks() = assertIs<Reply.Ok<Member>>(phone.api.me())

    @Test
    fun `a key is used until five minutes before its end`() = runTest {
        cellarion.now = firstKeys.expiresAt - 5 * MINUTE - 1
        assertEquals(Reply.Ok(firstKeys.access), keeper.accessKey())
        assertEquals(0, cellarion.signIn.renewals)

        cellarion.now += 1
        assertNotEquals(Reply.Ok(firstKeys.access), keeper.accessKey())
        assertEquals(1, cellarion.signIn.renewals)
        assertConnectionWorks()
    }

    @Test
    fun `20 calls at once renew once and get the same key`() = runTest {
        expire()
        cellarion.answersAfterMs = 100
        val keys = List(20) { async(Dispatchers.Default) { keeper.accessKey() } }.awaitAll()

        assertEquals(1, cellarion.signIn.renewals)
        assertEquals(setOf<Reply<Secret>>(Reply.Ok(checkNotNull(phone.keyStore.value).access)), keys.toSet())
        assertConnectionWorks()
    }

    @Test
    fun `20 requests that are refused at once renew once and all get their answer`() = runTest {
        expire()
        // The phone believes that its key is still good.
        phone.keyStore.value = firstKeys.copy(expiresAt = cellarion.now + 60 * MINUTE)
        cellarion.answersAfterMs = 50
        val replies = List(20) { async(Dispatchers.Default) { phone.api.me() } }.awaitAll()

        assertEquals(20, replies.count { it is Reply.Ok })
        assertEquals(1, cellarion.signIn.renewals)
    }

    @Test
    fun `a key that was refused is not renewed again when a newer one is here`() = runTest {
        expire()
        val newer = keeper.accessKey()

        assertEquals(newer, keeper.accessKey(refused = firstKeys.access))
        assertEquals(1, cellarion.signIn.renewals)
    }

    @Test
    fun `one lost answer is repaired`() = runTest {
        expire()
        cellarion.answersToLose = 1

        assertIs<Reply.Ok<Secret>>(keeper.accessKey())
        assertEquals(2, cellarion.signIn.renewals)
        assertEquals(listOf(50_000L), phone.waits, "it waited for the network first")
        assertConnectionWorks()
    }

    /** The server forgives one repeat and not two. The member has to connect again, and nothing old stays behind. */
    @Test
    fun `two lost answers end the connection`() = runTest {
        expire()
        cellarion.answersToLose = 2

        assertEquals(failed(Failure.NoAnswer), keeper.accessKey())
        assertNotNull(phone.keyStore.value)
        assertEquals(failed(Failure.ConnectionEnded), keeper.accessKey())
        assertNull(phone.keyStore.value)
    }

    @Test
    fun `without a network the one repeat is not wasted`() = runTest {
        expire()
        cellarion.answersToLose = 1
        phone.networkComesBack = false

        assertEquals(failed(Failure.NoAnswer), keeper.accessKey())
        assertEquals(1, cellarion.requestsTo("/api/mcp/oauth/token").size)

        phone.networkComesBack = true
        assertIs<Reply.Ok<Secret>>(keeper.accessKey(), "the member tries again within the minute")
        assertConnectionWorks()
    }

    @Test
    fun `the repeat is only sent while the server still takes it`() = runTest {
        var now = 0L
        var requests = 0
        val slowSilence = object : TokenEndpoint {
            override suspend fun refresh(refreshKey: Secret): Reply<Keys> {
                requests++
                now += 50_000
                return Reply.Failed(Failure.NoAnswer)
            }
            override suspend fun exchange(code: Secret, verifier: Secret, returnAddress: String) = error("not used")
            override suspend fun revoke(refreshKey: Secret) = error("not used")
        }
        val store = MemoryStore(firstKeys.copy(expiresAt = 0))

        assertEquals(failed(Failure.NoAnswer), KeyKeeper(store, slowSilence, now = { now }).accessKey())
        assertEquals(1, requests)
    }

    @Test
    fun `a request that never left the phone costs nothing`() = runTest {
        expire()
        phone.isOffline = true
        assertEquals(failed(Failure.NoNetwork), keeper.accessKey())

        phone.isOffline = false
        cellarion.now += 10 * MINUTE
        assertConnectionWorks()
    }

    @Test
    fun `the keys are deleted when the member has removed the app`() = runTest {
        cellarion.signIn.endAll()
        expire()

        assertEquals(failed(Failure.ConnectionEnded), keeper.accessKey())
        assertNull(phone.keyStore.value)
        assertEquals(failed(Failure.ConnectionEnded), keeper.accessKey())
        assertEquals(1, cellarion.requests.size, "without keys nothing is asked")
    }

    @Test
    fun `the keys stay through everything that can pass`() = runTest {
        expire()
        cellarion.addOnsOff = true
        assertEquals(failed(Failure.AddOnsOff), keeper.accessKey())
        cellarion.addOnsOff = false

        cellarion.answerNext(FakeAnswer(429, "{}", mapOf("Retry-After" to "60")))
        assertEquals(failed(Failure.LimitReached(Limit.THIS_NETWORK, seconds = 60)), keeper.accessKey())

        cellarion.answerNext(FakeAnswer(502, "Bad gateway"), FakeAnswer(502, "Bad gateway"))
        assertEquals(failed(Failure.ServerTrouble(502)), keeper.accessKey())

        assertEquals(firstKeys, phone.keyStore.value)
        assertConnectionWorks()
    }

    /** A gateway can answer for a server whose own answer was lost. */
    @Test
    fun `server trouble is asked about once more`() = runTest {
        expire()
        cellarion.answerNext(FakeAnswer(504, "Gateway timeout"))

        assertIs<Reply.Ok<Secret>>(keeper.accessKey())
        assertEquals(2, cellarion.requestsTo("/api/mcp/oauth/token").size)
    }

    @Test
    fun `the new keys are saved when the screen is closed during a renewal`() = runTest {
        expire()
        cellarion.answersAfterMs = 200
        val screen = launch { keeper.accessKey() }
        waitUntil { cellarion.signIn.renewals == 1 }
        screen.cancelAndJoin()

        assertNotEquals(firstKeys, phone.keyStore.value)
        cellarion.now += 2 * MINUTE
        assertConnectionWorks()
        assertEquals(1, cellarion.signIn.renewals)
    }

    @Test
    fun `new keys carry what the member allows now`() = runTest {
        phone.keyStore.value = cellarion.signIn.connect(setOf(Right.WINE_MATCH))
        expire()
        keeper.accessKey()

        assertEquals(setOf(Right.IDENTITY, Right.WINE_MATCH), phone.keyStore.value?.rights)
    }
}
