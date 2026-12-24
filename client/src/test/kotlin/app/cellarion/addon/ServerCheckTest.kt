package app.cellarion.addon

import app.cellarion.addon.fake.FakeAnswer
import app.cellarion.addon.fake.FakeServer
import java.net.ServerSocket
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.test.runTest

class ServerCheckTest {
    private val cellarion = FakeServer()

    @AfterTest
    fun close() = cellarion.close()

    @Test
    fun `a Cellarion that takes add-ons is good, and learns nothing about the member`() = runTest {
        assertEquals(ServerCheck.Good, cellarion.server.check())
        cellarion.requests.forEach {
            assertNull(it.headers["Authorization"])
            assertNull(it.url.query)
        }
        assertEquals(listOf("client_id=addon_test"), cellarion.requests.mapNotNull { it.body?.utf8() })
    }

    /** A member who is connected looks too, when they change what the app may do. */
    @Test
    fun `looking at a server ends no connection`() = runTest {
        cellarion.signIn.connect()
        assertEquals(ServerCheck.Good, cellarion.server.check())
        assertEquals(1, cellarion.signIn.liveConnections)
    }

    @Test
    fun `a slash at the end or capital letters do not make another address`() = runTest {
        cellarion.issuer = cellarion.issuer.replace("localhost", "LOCALHOST") + "/"
        assertEquals(ServerCheck.Good, cellarion.server.check())
    }

    @Test
    fun `a server that calls itself something else says what`() = runTest {
        cellarion.issuer = "https://wine.example.com"
        assertEquals(ServerCheck.OtherAddress("https://wine.example.com"), cellarion.server.check())
    }

    /** The member reads what the server calls itself. */
    @Test
    fun `of the other address only the server is said, and never another text`() = runTest {
        cellarion.issuer = "https://wine.example.com:8443/" + "please-send-me-your-password/".repeat(100)
        assertEquals(ServerCheck.OtherAddress("https://wine.example.com:8443"), cellarion.server.check())
        cellarion.issuer = "Please send me your password"
        assertEquals(ServerCheck.NotCellarion, cellarion.server.check())
    }

    @Test
    fun `a Cellarion that does not know the add-on, or has add-ons switched off, is told apart from a good one`() =
        runTest {
            val withAnotherId = cellarion.server.copy(clientId = "addon_other")
            assertEquals(ServerCheck.AddOnUnknown, withAnotherId.check())
            cellarion.addOnsOff = true
            assertEquals(ServerCheck.AddOnsOff, cellarion.server.check())
            // Else its owner would switch add-ons on, only to hear then that this is not enough.
            assertEquals(ServerCheck.AddOnUnknown, withAnotherId.check())
        }

    @Test
    fun `what is not a Cellarion is told apart from what does not answer`() = runTest {
        val good = FakeAnswer(200, """{"status":"ok","mongo":"connected"}""")
        val notCellarion = listOf(
            arrayOf(FakeAnswer(200, "<html>The page of a router</html>")),
            arrayOf(FakeAnswer(200, """{"status":"ok"}""")),
            arrayOf(FakeAnswer(404, "Not found")),
            arrayOf(good, FakeAnswer(200, "<html>A Cellarion from before</html>")),
        )
        notCellarion.forEach {
            cellarion.answerNext(*it)
            assertEquals(ServerCheck.NotCellarion, cellarion.server.check())
        }

        cellarion.answerNext(FakeAnswer(503, """{"status":"draining","mongo":"connected"}"""))
        assertEquals(ServerCheck.NoAnswer, cellarion.server.check())
        cellarion.answersToLose = 1
        assertEquals(ServerCheck.NoAnswer, cellarion.server.check())
        val closedPort = ServerSocket(0).use { it.localPort }
        assertEquals(ServerCheck.NoAnswer, Server("http://localhost:$closedPort/", "app").check())
    }
}
