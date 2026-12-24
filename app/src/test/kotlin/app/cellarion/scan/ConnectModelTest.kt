package app.cellarion.scan

import app.cellarion.addon.Right
import app.cellarion.scan.connect.ConnectMessage
import app.cellarion.scan.connect.ConnectState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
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
        connect.forgetMessage()
        assertEquals(ConnectState.Ready(), connect.state)
    }

    private fun pressConnect(): String {
        connect.start()
        return assertIs<ConnectState.OpenPage>(connect.state).page.also { connect.pageIsOpen(true) }
    }

    private fun assertMessage(message: ConnectMessage) = assertEquals(ConnectState.Ready(message), connect.state)
}
