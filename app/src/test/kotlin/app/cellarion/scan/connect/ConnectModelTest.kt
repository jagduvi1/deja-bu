package app.cellarion.scan.connect

import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import app.cellarion.addon.Failure
import app.cellarion.addon.Right
import app.cellarion.addon.ServerCheck
import app.cellarion.scan.CELLARION_APP
import app.cellarion.scan.MainThreadRule
import app.cellarion.scan.Screen
import app.cellarion.scan.TestApp
import app.cellarion.scan.TestApp.Companion.OWN_SERVER
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import org.junit.Rule

class ConnectModelTest {
    @get:Rule
    val mainThread = MainThreadRule()

    private val app = TestApp(rights = null)
    private val connect get() = app.model.connect

    @Test
    fun `the app asks for everything it can use`() {
        val page = pressConnect()
        for (right in Right.entries) assertTrue(right.wire in page, "The page is not asked for $right")
    }

    @Test
    fun `a member who presses Cancel is told that nothing happened`() {
        connect.backWith(app.cellarion.cancel(pressConnect()))
        assertMessage(ConnectMessage.DECLINED)
    }

    @Test
    fun `a member who closes the page is told what may have been in the way`() {
        pressConnect()
        connect.backWithoutAnswer()
        assertMessage(ConnectMessage.NO_ANSWER)
    }

    @Test
    fun `coming to the front without having been away says nothing`() {
        connect.backWithoutAnswer()
        assertEquals(ConnectState.Ready(), connect.state)
    }

    @Test
    fun `a phone that cannot open the page says so`() {
        connect.start()
        connect.pageIsOpen(false)
        assertMessage(ConnectMessage.NO_BROWSER)
    }

    @Test
    fun `an address that another app sends connects nothing`() {
        pressConnect()
        connect.backWith("https://scan.cellarion.app/connected?code=stolen&state=guessed")
        assertEquals(ConnectState.Ready(), connect.state)
        assertEquals(Screen.Connect, app.model.screen)
    }

    @Test
    fun `an app that was closed while the browser was open says that no answer came`() {
        pressConnect()
        val again = TestApp(rights = null, cellarion = app.cellarion)
        assertEquals(ConnectState.Ready(ConnectMessage.NO_ANSWER), again.model.connect.state)
    }

    @Test
    fun `a message is gone when the member moves on`() {
        connect.say(ConnectMessage.NO_NETWORK)
        connect.leave()
        assertEquals(ConnectState.Ready(), connect.state)
    }

    @Test
    fun `an Auth Tab that does not believe the way back is followed by an ordinary tab, for the same try`() {
        val page = pressConnect()
        connect.authTabFailed()
        assertEquals(ConnectState.OpenPage(page, mayUseAuthTab = false), connect.state)
        connect.pageIsOpen(true)
        connect.backWith(app.cellarion.allow(page, Right.entries.toSet()))
        assertEquals(Screen.Camera, app.model.screen)
    }

    @Test
    fun `an Auth Tab that fails after Android closed the app leads to another try`() {
        connect.authTabFailed()
        assertMessage(ConnectMessage.NO_ANSWER)
    }

    /** The first page would still be open, and its answer would count for nothing. */
    @Test
    fun `an impatient member who presses twice gets one page`() {
        connect.start()
        val first = connect.state
        connect.start()
        assertEquals(first, connect.state)

        connect.pageIsOpen(true)
        connect.start()
        assertNotEquals(first, connect.state, "the member is back, and wants a new one")
    }

    @Test
    fun `a member who leaves before the browser is there is not sent to it`() {
        app.model.askForServer()
        connect.start()
        assertIs<ConnectState.OpenPage>(connect.state)
        app.model.back()
        assertEquals(ConnectState.Ready(), connect.state)
    }

    @Test
    fun `keys that cannot be fetched are not blamed on a network that is there`() {
        fun failsWith(own: Boolean, hasNetwork: Boolean): ConnectState {
            val app = TestApp(rights = null, isOwnServer = own)
            app.model.connect.start()
            val page = assertIs<ConnectState.OpenPage>(app.model.connect.state).page
            app.cellarion.keysFailWith = Failure.NoNetwork
            app.cellarion.hasNetwork.value = hasNetwork
            app.model.connect.backWith(app.cellarion.allow(page, Right.entries.toSet()))
            return app.model.connect.state
        }
        assertEquals(ConnectState.Ready(ConnectMessage.NO_NETWORK), failsWith(own = false, hasNetwork = false))
        assertEquals(ConnectState.Ready(ConnectMessage.NOT_NOW), failsWith(own = false, hasNetwork = true))
        assertEquals(ConnectState.Ready(ConnectMessage.SERVER_NO_ANSWER), failsWith(own = true, hasNetwork = true))
    }

    // ---- The member's own server

    @Test
    fun `an own server is looked at before the browser opens, and then remembered`() {
        val answer = CompletableDeferred<ServerCheck>()
        app.found = { answer.await() }
        connect.start(OWN_SERVER)
        assertEquals(ConnectState.Looking, connect.state)
        assertNull(app.ownServer.value)

        answer.complete(ServerCheck.Good)
        val page = assertIs<ConnectState.OpenPage>(connect.state).page
        assertTrue(page.startsWith("https://wine.example.com/"))
        assertEquals(OWN_SERVER, app.ownServer.value)
    }

    /** It stands in the code of Cellarion, and in every app that is installed. */
    @Test
    fun `the app has the same id at cellarion_app and on every other server`() {
        val pages = listOf(CELLARION_APP, OWN_SERVER).map { server ->
            connect.start(server)
            assertIs<ConnectState.OpenPage>(connect.state).page.also { connect.pageIsOpen(true) }
        }
        for (page in pages) assertTrue("client_id=addon_deja_bu&" in page, page)
    }

    /** As their own server it would get the return address that cellarion.app does not take. */
    @Test
    fun `a member who types cellarion_app gets the usual server`() {
        app.found = { error("The usual server is not looked at") }
        app.model.askForServer()
        val form = assertIs<Screen.OwnServer>(app.model.screen).form
        form.address.setTextAndPlaceCursorAtEnd("cellarion.app")
        connect.start(assertNotNull(form.toServer()))
        assertIs<ConnectState.OpenPage>(connect.state)
        assertFalse(app.model.servers.isOwn)
        assertNull(app.ownServer.value)
    }

    @Test
    fun `every reason not to open the browser is told apart, and the server is not remembered`() {
        val reasons = mapOf(
            ServerCheck.NoAnswer to ConnectState.Ready(ConnectMessage.SERVER_NO_ANSWER),
            ServerCheck.NotTrusted to ConnectState.Ready(ConnectMessage.SERVER_NOT_TRUSTED),
            ServerCheck.NotCellarion to ConnectState.Ready(ConnectMessage.SERVER_NOT_CELLARION),
            ServerCheck.OtherAddress("https://cellar.example") to
                ConnectState.Ready(ConnectMessage.SERVER_OTHER_ADDRESS, "https://cellar.example"),
            ServerCheck.AddOnUnknown to ConnectState.Ready(ConnectMessage.SERVER_TOO_OLD),
            ServerCheck.AddOnsOff to ConnectState.Ready(ConnectMessage.SERVER_ADD_ONS_OFF),
        )
        for ((found, state) in reasons) {
            app.found = { found }
            connect.start(OWN_SERVER)
            assertEquals(state, connect.state)
            assertNull(app.ownServer.value)
        }
    }

    @Test
    fun `a member who leaves while the app looks is not sent to the browser`() {
        val answer = CompletableDeferred<ServerCheck>()
        app.found = { answer.await() }
        app.model.askForServer()
        connect.start(OWN_SERVER)
        app.model.back()
        answer.complete(ServerCheck.Good)
        assertEquals(ConnectState.Ready(), connect.state)
        assertNull(app.ownServer.value)
    }

    @Test
    fun `an answer for the own server finds it, also when Android closed the app meanwhile`() {
        val first = TestApp(rights = null, isOwnServer = true)
        first.model.connect.start()
        val page = assertIs<ConnectState.OpenPage>(first.model.connect.state).page

        val again = TestApp(rights = null, isOwnServer = true, cellarion = first.cellarion)
        again.model.connect.backWith(first.cellarion.allow(page, Right.entries.toSet()))
        assertEquals(Screen.Camera, again.model.screen)
        assertEquals(OWN_SERVER, again.model.servers.current.server)
    }

    private fun pressConnect(): String {
        connect.start()
        return assertIs<ConnectState.OpenPage>(connect.state).page.also { connect.pageIsOpen(true) }
    }

    private fun assertMessage(message: ConnectMessage) = assertEquals(ConnectState.Ready(message), connect.state)
}
