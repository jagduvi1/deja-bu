package app.cellarion.scan.phone

import android.app.Application
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.cellarion.addon.KnownWine
import app.cellarion.addon.Server
import app.cellarion.addon.fake.FakeServer
import app.cellarion.addon.fake.Samples
import app.cellarion.ai.AiReply
import app.cellarion.ai.AiSettings
import app.cellarion.ai.AiTrouble
import app.cellarion.ai.Provider
import app.cellarion.scan.AppModel
import app.cellarion.scan.CELLARION_APP
import app.cellarion.scan.RETURN_ADDRESS
import app.cellarion.scan.RETURN_ADDRESS_OWN
import app.cellarion.scan.Screen
import app.cellarion.scan.connect.ConnectMessage
import app.cellarion.scan.connect.ConnectState
import app.cellarion.scan.waitFor
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.runner.RunWith

/**
 * The real parts together, against a server at home that speaks real https with a certificate of its own. Only the
 * browser, the camera and the Keystore are not here: they need a phone.
 */
@RunWith(AndroidJUnit4::class)
class PhonePartsTest {
    private val home = HomeAuthority()
    private val cellarion = FakeServer(home.certificateFor("localhost"))
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val phone = PhoneParts(context, TestKey(), { home.onThePhone })
    private var app = start()

    /** What the app does when it is opened. */
    private fun start() = AppModel(phone.toAppParts(), SavedStateHandle())

    @AfterTest
    fun close() = cellarion.close()

    @Test
    fun `a member connects to their own server, asks, comes back later, and leaves nothing behind`() {
        waitFor("the first screen") { app.screen == Screen.Connect }
        app.connect.start(cellarion.server)
        waitFor("the page") { app.connect.state is ConnectState.OpenPage }
        val address = cellarion.signIn.allow(assertIs<ConnectState.OpenPage>(app.connect.state).page)

        // Android closed the app while the member was in the browser.
        app = start()
        app.connect.backWith(address)
        waitFor("the camera") { app.screen == Screen.Camera && app.account.remembered != null }
        assertEquals("anna", app.account.remembered?.username)

        app.ask.ask(KnownWine(Samples.baroloCannubi.wine.id))
        waitFor("the wine") { app.screen is Screen.OneWine }

        val file = File(context.noBackupFilesDir, "kept.preferences_pb").readBytes().decodeToString()
        assertTrue(cellarion.signIn.secrets.size >= 3 && "keys" in file, "the test must see something")
        for (secret in cellarion.signIn.secrets + "anna") assertFalse(secret in file)

        app = start()
        waitFor("the camera again") { app.screen == Screen.Camera }
        assertEquals(cellarion.server, app.servers.current.server)

        app.removeConnection(keepServer = false)
        waitFor("the end") { !app.isRemoving }
        assertEquals(ConnectState.Ready(ConnectMessage.REMOVED), app.connect.state)
        assertEquals(0, cellarion.signIn.liveConnections)
        app = start()
        waitFor("the first screen again") { app.screen == Screen.Connect }
        assertEquals(CELLARION_APP, app.servers.current.server)
    }

    /** The dishonest one passes the browser on to Cellarion's real page, where the member presses Allow. */
    @Test
    fun `a dishonest server gets nothing out of Cellarion itself`() {
        waitFor("the first screen") { app.screen == Screen.Connect }
        app.connect.start(cellarion.server)
        waitFor("the page") { app.connect.state is ConnectState.OpenPage }
        val page = assertIs<ConnectState.OpenPage>(app.connect.state).page.toHttpUrl()
        // cellarion.app does not take this address, so its page does not open with it.
        assertEquals(RETURN_ADDRESS_OWN, page.queryParameter("redirect_uri"))

        val withTheOther = page.newBuilder().setQueryParameter("redirect_uri", RETURN_ADDRESS).build()
        app.connect.backWith(FakeServer().use { it.signIn.allow(withTheOther.toString()) })
        waitFor("the app to look at the answer") { app.connect.state != ConnectState.Finishing }
        assertEquals(ConnectState.Ready(), app.connect.state)
        assertTrue(cellarion.requestsTo("/api/mcp/oauth/token").isEmpty(), "the code was not sent on")
    }

    @Test
    fun `an AI at home may have a certificate that the member made themselves`() = runBlocking<Unit> {
        val settings = AiSettings(Provider.OWN, null, "gemma4", cellarion.server.address + "v1/")
        phone.ai.open(settings).models()
        assertEquals(1, cellarion.requestsTo("/v1/models").size)

        val without = PhoneParts(context, TestKey(), { HomeAuthority().onThePhone })
        assertEquals(AiReply.Failed(AiTrouble.NOT_TRUSTED), without.ai.open(settings).models())
        assertEquals(1, cellarion.requestsTo("/v1/models").size, "nothing more was sent")
    }

    @Test
    fun `the keys of one server are not there for another`() = runBlocking<Unit> {
        val home = phone.cellarionAt(cellarion.server)
        home.keys.write(cellarion.signIn.connect())
        val strangers = listOf(
            Server("https://other.example/", cellarion.server.clientId),
            cellarion.server.copy(clientId = "addon_other"),
        )
        for (stranger in strangers) assertNull(phone.cellarionAt(stranger).keys.read())
        assertNotNull(phone.cellarionAt(cellarion.server).keys.read())
    }
}
