package app.cellarion.scan.screens

import android.Manifest
import android.app.Application
import android.content.Intent
import android.view.KeyEvent
import android.view.KeyEvent.ACTION_DOWN
import android.view.KeyEvent.ACTION_UP
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle.State
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry.getInstrumentation
import app.cellarion.addon.NewWine
import app.cellarion.addon.Right
import app.cellarion.addon.fake.Samples
import app.cellarion.scan.AppModel
import app.cellarion.scan.DejaBuApp
import app.cellarion.scan.MainActivity
import app.cellarion.scan.PretendBrowserActivity
import app.cellarion.scan.PretendLabel
import app.cellarion.scan.PretendWorld
import app.cellarion.scan.R
import app.cellarion.scan.RETURN_ADDRESS
import app.cellarion.scan.Screen
import app.cellarion.scan.connect.ConnectMessage
import app.cellarion.scan.connect.ConnectState
import app.cellarion.scan.waitFor
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** The debug app as it is installed: the real activity, the pretend browser, and the way between them. */
@RunWith(AndroidJUnit4::class)
@Config(application = DejaBuApp::class)
class MainActivityTest {
    @get:Rule
    val rule = createEmptyComposeRule()
    private val application = ApplicationProvider.getApplicationContext<Application>()
    private val phone = Phone(rule)

    @BeforeTest
    fun allowCamera() = shadowOf(application).grantPermissions(Manifest.permission.CAMERA)

    @AfterTest
    fun disconnect() {
        PretendWorld.cellarion.keys.value = null
        PretendWorld.camera.label = PretendLabel.SURE
    }

    @Test
    fun `Connect opens the browser, and its answer connects the app`() = withApp { scenario, model ->
        val page = pressConnect()
        val answer = PretendWorld.cellarion.allow(page, Right.entries.toSet())
        scenario.onActivity { getInstrumentation().callActivityOnNewIntent(it, viewIntent(answer)) }
        phone.waits(seconds = 2)
        assertEquals(Screen.Camera, model.screen)
    }

    @Test
    fun `coming back without an answer is said`() = withApp { scenario, model ->
        pressConnect()
        scenario.moveToState(State.STARTED)
        scenario.moveToState(State.RESUMED)
        assertEquals(ConnectState.Ready(ConnectMessage.NO_ANSWER), model.connect.state)
    }

    @Test
    fun `a second copy on top of the browser hands the answer to the first`() {
        val copy = Robolectric.buildActivity(MainActivity::class.java, viewIntent("$RETURN_ADDRESS?code=x&state=y"))
        shadowOf(copy.get()).setIsTaskRoot(false)
        copy.create()
        assertTrue(copy.get().isFinishing)
        val handedOver = shadowOf(application).nextStartedActivity
        assertEquals("$RETURN_ADDRESS?code=x&state=y", handedOver.dataString)

        // When there is no first copy, Android makes one with that intent. It must not hand over once more.
        val only = Robolectric.buildActivity(MainActivity::class.java, handedOver)
        shadowOf(only.get()).setIsTaskRoot(false)
        only.create()
        assertFalse(only.get().isFinishing)
    }

    @Test
    fun `a volume key takes a photo, and only on the camera screen`() {
        PretendWorld.cellarion.isConnected()
        withApp { scenario, model ->
            assertEquals(Screen.Camera, model.screen)
            assertTrue(scenario.takesVolumeKey(ACTION_DOWN))
            assertTrue(model.camera.isReading)
            phone.waits(seconds = 2)
            assertIs<Screen.OneWine>(model.screen)
            assertTrue(scenario.takesVolumeKey(ACTION_UP), "Android would make a sound")

            assertFalse(scenario.takesVolumeKey(ACTION_DOWN))
            assertFalse(scenario.takesVolumeKey(ACTION_UP))
            assertFalse(model.camera.isReading)
        }
    }

    @Test
    fun `without a picture of the camera the volume keys belong to Android`() {
        shadowOf(application).denyPermissions(Manifest.permission.CAMERA)
        PretendWorld.cellarion.isConnected()
        withApp { scenario, model ->
            assertEquals(Screen.Camera, model.screen)
            assertFalse(scenario.takesVolumeKey(ACTION_DOWN))
            assertFalse(model.camera.isReading)
        }
    }

    @Test
    fun `a volume key takes the photo for Cellarion too, and it is shown beside the wine`() {
        PretendWorld.cellarion.isConnected()
        withApp { scenario, model ->
            model.ask.ask(NewWine("Silvaner", "Germany"))
            phone.waits(seconds = 2)
            phone.presses(R.string.tell_photo)
            rule.waitForIdle()
            assertTrue(scenario.takesVolumeKey(ACTION_DOWN))
            phone.waits(seconds = 2)
            phone.seesPicture(R.string.tell_photo_yours)
        }
    }

    private fun ActivityScenario<MainActivity>.takesVolumeKey(action: Int): Boolean {
        val key = KeyEvent(action, KeyEvent.KEYCODE_VOLUME_DOWN)
        var isTaken = false
        onActivity {
            isTaken = if (action == ACTION_DOWN) it.onKeyDown(key.keyCode, key) else it.onKeyUp(key.keyCode, key)
        }
        return isTaken
    }

    @Test
    fun `a photo is read to the end when the phone is turned meanwhile`() {
        PretendWorld.cellarion.isConnected()
        withApp { scenario, model ->
            scenario.takesVolumeKey(ACTION_DOWN)
            scenario.recreate()
            phone.waits(seconds = 2)
            assertIs<Screen.OneWine>(model.screen)
        }
    }

    @Test
    fun `Back stops the reading, and the next one closes the app`() {
        PretendWorld.cellarion.isConnected()
        withApp { scenario, model ->
            scenario.takesVolumeKey(ACTION_DOWN)
            rule.waitForIdle()
            scenario.pressesBack()
            assertFalse(model.camera.isReading)
            scenario.onActivity { assertFalse(it.isFinishing) }

            rule.waitForIdle()
            scenario.pressesBack()
            scenario.onActivity { assertTrue(it.isFinishing) }
        }
    }

    @Test
    fun `Back from the camera for a second photo does not close the app`() {
        PretendWorld.cellarion.isConnected()
        PretendWorld.camera.label = PretendLabel.NOT_KNOWN
        withApp { scenario, model ->
            scenario.takesVolumeKey(ACTION_DOWN)
            phone.waits(seconds = 2)
            phone.presses(R.string.not_found_photo)
            rule.waitForIdle()
            assertEquals(Screen.Camera, model.screen)
            scenario.pressesBack()
            assertIs<Screen.NotFound>(model.screen)
            scenario.onActivity { assertFalse(it.isFinishing) }
        }
    }

    private fun ActivityScenario<MainActivity>.pressesBack() =
        onActivity { it.onBackPressedDispatcher.onBackPressed() }

    /** Every app can start this one, and put into the intent what it likes. */
    @Test
    fun `what stands in the intent decides nothing`() {
        PretendWorld.cellarion.isConnected()
        val start = Intent(application, MainActivity::class.java)
        val wine = Samples.baroloCannubi.wine.id.value
        withApp(start.putExtra("wine", wine).putExtra("year", "1999")) { _, model ->
            phone.waits(seconds = 2)
            assertEquals(Screen.Camera, model.screen)
        }
        withApp(start.putExtra("wine", 5)) { _, model -> assertEquals(Screen.Camera, model.screen) }
    }

    private fun pressConnect(): String {
        phone.presses(R.string.connect)
        rule.waitForIdle()
        val browser = shadowOf(application).nextStartedActivity
        assertEquals(PretendBrowserActivity::class.java.name, browser.component?.className)
        return assertIs<String>(browser.getStringExtra("page"))
    }

    private fun viewIntent(address: String) =
        Intent(application, MainActivity::class.java).setData(address.toUri())

    private fun withApp(
        start: Intent = Intent(application, MainActivity::class.java),
        test: (ActivityScenario<MainActivity>, AppModel) -> Unit,
    ) {
        ActivityScenario.launch<MainActivity>(start).use { scenario ->
            lateinit var model: AppModel
            scenario.onActivity { model = ViewModelProvider(it, AppModel.Factory)[AppModel::class.java] }
            waitFor("the first screen") { model.screen != Screen.Opening }
            rule.waitForIdle()
            test(scenario, model)
        }
    }
}
