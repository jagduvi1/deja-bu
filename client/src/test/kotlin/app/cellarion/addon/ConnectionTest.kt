package app.cellarion.addon

import app.cellarion.addon.TestPhone.Companion.RETURN_ADDRESS
import app.cellarion.addon.fake.FakeAnswer
import app.cellarion.addon.fake.FakeServer
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import okhttp3.HttpUrl.Companion.toHttpUrl

@OptIn(ExperimentalCoroutinesApi::class)
class ConnectionTest {
    private val cellarion = FakeServer()
    private val phone = TestPhone(cellarion, keys = null)
    private val connection = phone.connection
    private val allRights = Right.entries.toSet()

    @AfterTest
    fun close() = cellarion.close()

    @Test
    fun `the member allows the app, and it can ask`() = runTest {
        val address = cellarion.signIn.allow(connection.start(allRights))

        assertEquals(Connected.Yes(allRights), connection.finish(address))
        assertIs<Reply.Ok<Member>>(phone.api.me())
        assertNull(phone.attemptStore.value, "the verifier is deleted after use")
    }

    @Test
    fun `the member ticks fewer rights than the app asked for`() = runTest {
        val address = cellarion.signIn.allow(connection.start(allRights), rights = setOf(Right.WINE_MATCH))

        assertEquals(Connected.Yes(setOf(Right.IDENTITY, Right.WINE_MATCH)), connection.finish(address))
    }

    /** Its page leaves such a right out without a word, so nothing but the keys shows it. */
    @Test
    fun `a server that does not know one of the rights gives the others`() = runTest {
        val olderRights = allRights - Right.WINE_TELL
        val address = cellarion.signIn.allow(connection.start(allRights), rights = olderRights)

        assertEquals(Connected.Yes(olderRights), connection.finish(address))
        assertIs<Reply.Ok<Member>>(phone.api.me())
    }

    @Test
    fun `the app was closed while the member was in the browser`() = runTest {
        val address = cellarion.signIn.allow(connection.start(allRights))
        val openedAgain = TestPhone(cellarion, keys = null)
        openedAgain.attemptStore.value = phone.attemptStore.value

        assertTrue(openedAgain.connection.isWaiting())
        assertIs<Connected.Yes>(openedAgain.connection.finish(address))
        assertFalse(openedAgain.connection.isWaiting())
    }

    @Test
    fun `the member presses Cancel`() = runTest {
        assertEquals(Connected.Declined, connection.finish(cellarion.signIn.cancel(connection.start(allRights))))
        assertNull(phone.attemptStore.value)
        assertNull(phone.keyStore.value)
    }

    @Test
    fun `an address that arrives twice is used once`() = runTest {
        cellarion.answersAfterMs = 100
        val address = cellarion.signIn.allow(connection.start(allRights))
        val both = List(2) { async { connection.finish(address) } }.awaitAll()

        assertEquals(setOf(Connected.Yes(allRights), Connected.NotOurs), both.toSet())
        assertEquals(1, cellarion.requests.size)
    }

    @Test
    fun `an address from somebody else changes nothing`() = runTest {
        val address = cellarion.signIn.allow(connection.start(allRights))
        val state = checkNotNull(phone.attemptStore.value).state.value
        val foreign = listOf(
            "$RETURN_ADDRESS?code=x&state=y",
            "$RETURN_ADDRESS?code=x",
            "https://other.example/connected?code=x&state=$state",
            "https://scan.example/other?code=x&state=$state",
            "not an address",
        )

        foreign.forEach { assertEquals(Connected.NotOurs, connection.finish(it), it) }
        assertEquals(0, cellarion.requests.size, "nothing was sent")
        assertIs<Connected.Yes>(connection.finish(address), "the real answer still works")
    }

    /** Somebody who runs a server could send the member on to another one, and get the code of that one. */
    @Test
    fun `an answer that another server gave is not exchanged, and one that names none is`() = runTest {
        suspend fun answer(iss: String?): Connected {
            val address = cellarion.signIn.allow(connection.start(allRights)).toHttpUrl()
            return connection.finish(address.newBuilder().removeAllQueryParameters("iss")
                .apply { if (iss != null) addQueryParameter("iss", iss) }.build().toString())
        }
        for (other in listOf("https://other.example", "https://scan.example", "no address")) {
            assertIs<Connected.Failed>(answer(other), other)
            assertNull(phone.attemptStore.value)
        }
        assertEquals(0, cellarion.requests.size, "nothing was sent")
        assertEquals(Connected.Yes(allRights), answer(null))
    }

    @Test
    fun `an answer nobody asked for is ignored`() = runTest {
        assertEquals(Connected.NotOurs, connection.finish("$RETURN_ADDRESS?code=x&state=y"))
        assertFalse(connection.isWaiting())
    }

    @Test
    fun `after ten minutes the verifier is deleted and the code is not used`() = runTest {
        val address = cellarion.signIn.allow(connection.start(allRights))
        cellarion.now += 11 * MINUTE

        assertEquals(Connected.TooLate, connection.finish(address))
        assertNull(phone.attemptStore.value)
        assertEquals(0, cellarion.requests.size)
    }

    @Test
    fun `after an attempt is cancelled its answer changes nothing`() = runTest {
        val address = cellarion.signIn.allow(connection.start(allRights))
        connection.cancel()

        assertEquals(Connected.NotOurs, connection.finish(address))
        assertFalse(connection.isWaiting())
    }

    @Test
    fun `an old attempt is deleted when the app opens`() = runTest {
        connection.start(allRights)
        cellarion.now += 11 * MINUTE

        assertFalse(connection.isWaiting())
        assertNull(phone.attemptStore.value)
    }

    @Test
    fun `a code the server no longer takes`() = runTest {
        val address = cellarion.signIn.allow(connection.start(allRights))
        cellarion.answerNext(FakeAnswer(400, """{"error":"invalid_grant"}"""))

        assertEquals(Connected.TooLate, connection.finish(address))
        assertNull(phone.keyStore.value)
    }

    @Test
    fun `the page answers with an error`() = runTest {
        connection.start(allRights)
        val state = checkNotNull(phone.attemptStore.value).state.value
        val address = "$RETURN_ADDRESS?error=invalid_request&error_description=No&state=$state"

        assertEquals(Connected.Failed(Failure.Refused("invalid_request", "No")), connection.finish(address))
    }

    @Test
    fun `failures that can pass are told as they are`() = runTest {
        suspend fun finishAfter(change: () -> Unit): Connected {
            val address = cellarion.signIn.allow(connection.start(allRights))
            change()
            return connection.finish(address)
        }

        assertEquals(Connected.Failed(Failure.AddOnsOff), finishAfter { cellarion.addOnsOff = true })
        cellarion.addOnsOff = false
        assertEquals(Connected.Failed(Failure.NoAnswer), finishAfter { cellarion.answersToLose = 1 })
        assertEquals(Connected.Failed(Failure.NoNetwork), finishAfter { phone.isOffline = true })
        assertNull(phone.keyStore.value)
    }

    @Test
    fun `the keys are saved when the screen is closed while they are on their way`() = runTest {
        val address = cellarion.signIn.allow(connection.start(allRights))
        cellarion.answersAfterMs = 200
        val screen = launch { connection.finish(address) }
        waitUntil { cellarion.signIn.liveConnections == 1 }
        screen.cancelAndJoin()

        assertIs<Reply.Ok<Member>>(phone.api.me())
    }

    @Test
    fun `connecting again leaves one connection behind, not two`() = runTest {
        connection.finish(cellarion.signIn.allow(connection.start(allRights)))
        connection.finish(cellarion.signIn.allow(connection.start(allRights)))

        assertEquals(1, cellarion.signIn.liveConnections)
        assertIs<Reply.Ok<Member>>(phone.api.me())
    }

    @Test
    fun `the old keys stay when connecting again fails`() = runTest {
        connection.finish(cellarion.signIn.allow(connection.start(allRights)))
        connection.finish(cellarion.signIn.cancel(connection.start(allRights)))

        assertIs<Reply.Ok<Member>>(phone.api.me())
    }

    @Test
    fun `removing the connection clears the phone and tells the server`() = runTest {
        connection.finish(cellarion.signIn.allow(connection.start(allRights)))

        assertTrue(connection.remove())
        assertNull(phone.keyStore.value)
        assertEquals(0, cellarion.signIn.liveConnections)
        assertEquals(failed(Failure.ConnectionEnded), phone.api.me())
        assertTrue(connection.remove(), "nothing is left to remove")
    }

    /** The member wanted to change the rights, and removed the connection while that page was still open. */
    @Test
    fun `after removing, a sign-in page that is still open connects nothing`() = runTest {
        connection.finish(cellarion.signIn.allow(connection.start(allRights)))
        val page = connection.start(allRights)
        connection.remove()

        assertNull(phone.attemptStore.value)
        assertEquals(Connected.NotOurs, connection.finish(cellarion.signIn.allow(page)))
        assertNull(phone.keyStore.value)
    }

    @Test
    fun `removing without a network clears the phone all the same, and says that the server does not know`() = runTest {
        connection.finish(cellarion.signIn.allow(connection.start(allRights)))
        phone.isOffline = true

        assertFalse(connection.remove())
        assertNull(phone.keyStore.value)
    }

    @Test
    fun `the server is told when the screen is closed while the connection is removed`() = runTest {
        connection.finish(cellarion.signIn.allow(connection.start(allRights)))
        cellarion.now += 60 * MINUTE
        cellarion.answersAfterMs = 200
        val renewal = async { phone.keeper.accessKey() }
        waitUntil { cellarion.signIn.renewals == 1 }
        val screen = launch { connection.remove() }
        runCurrent()
        screen.cancelAndJoin()

        assertNotNull(renewal.await())
        assertEquals(0, cellarion.signIn.liveConnections)
    }

    @Test
    fun `removing during a renewal leaves no key behind`() = runTest {
        connection.finish(cellarion.signIn.allow(connection.start(allRights)))
        cellarion.now += 60 * MINUTE
        cellarion.answersAfterMs = 200
        val call = async { phone.keeper.accessKey() }
        waitUntil { cellarion.signIn.renewals == 1 }

        assertTrue(connection.remove())
        assertNotNull(call.await())
        assertNull(phone.keyStore.value)
        assertEquals(0, cellarion.signIn.liveConnections)
    }
}
