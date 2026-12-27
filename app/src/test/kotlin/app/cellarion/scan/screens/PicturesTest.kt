package app.cellarion.scan.screens

import android.Manifest
import android.app.Application
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.WindowInsets
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.core.graphics.Insets
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsCompat.Type.navigationBars
import androidx.core.view.WindowInsetsCompat.Type.statusBars
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import app.cellarion.addon.fake.Samples
import app.cellarion.scan.DejaBu
import app.cellarion.scan.PretendCamera
import app.cellarion.scan.PretendCellarion
import app.cellarion.scan.Screen
import app.cellarion.scan.TestApp
import app.cellarion.scan.TryOutCamera
import app.cellarion.scan.TryOutPicture
import app.cellarion.scan.find.WineCountry
import app.cellarion.scan.ui.DejaBuTheme
import app.cellarion.scan.waitFor
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import kotlin.test.Test
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.ParameterizedRobolectricTestRunner.Parameters
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

/** How a member's phone can be set. */
enum class Look(val qualifiers: String, val fontScale: Float = 1f) {
    LIGHT("w393dp-h852dp-xhdpi"),
    DARK("w393dp-h852dp-night-xhdpi"),

    /** The largest letters Android offers. */
    LARGE("w393dp-h852dp-xhdpi", fontScale = 2f),

    /** Made-up words, a third longer than the English ones: about as long as German. */
    LONG("en-rXA-w360dp-h740dp-xhdpi"),
    FRENCH("fr-rFR-w360dp-h740dp-xhdpi"),
    GERMAN("de-rDE-w360dp-h740dp-xhdpi"),
    WIDE("w852dp-h393dp-land-xhdpi"),
}

/**
 * Draws every [Scene] in every [Look] to app/build/pictures, for people to look at. Two things need no eyes and are
 * checked here: no words are cut, and no two buttons are too close for a finger.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
class PicturesTest(private val scene: Scene, private val look: Look) {
    @get:Rule
    val rule = createEmptyComposeRule()

    @OptIn(ExperimentalRoborazziApi::class)
    @Test
    fun picture() {
        RuntimeEnvironment.setQualifiers(look.qualifiers)
        RuntimeEnvironment.setFontScale(look.fontScale)
        val phone = shadowOf(ApplicationProvider.getApplicationContext<Application>())
        if (scene.mayUseCamera) phone.grantPermissions(Manifest.permission.CAMERA)
        val camera = TryOutCamera(PretendCamera(), real = PretendCamera(), isServerReal = { false }, realPicture = {})
        val app = TestApp(
            scene.rights,
            isOwnServer = scene.isOwnServer,
            cameraPicture = { TryOutPicture(camera, PretendCellarion(), it) },
        )
        scene.ai(app.ai)
        ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
            scenario.onActivity {
                it.setContent { DeviceConfigurationOverride(systemBars) { DejaBuTheme { DejaBu(app.model) } } }
            }
            rule.waitForIdle()
            scene.lead(app)
            scene.press?.let {
                rule.onAllNodesWithText(wordsOf(it)).onFirst().performClick()
            }
            val language = RuntimeEnvironment.getApplication().resources.configuration.locales[0]
            // The name of a country is another one in each language.
            val goal = scene.scrollTo?.let { WineCountry.named(it)?.nameIn(language) ?: it }
                ?: scene.scrollToWords?.let(::wordsOf)
            goal?.let { rule.onNodeWithText(it).performScrollTo() }
            // The pictures of the bottles are unpacked on another thread, and the rule does not wait for that.
            waitFor("the pictures") {
                rule.waitForIdle()
                app.hasItsPictures()
            }
            rule.waitForIdle()
            captureScreenRoboImage("build/pictures/${scene.name}-${look.name}.png".lowercase())
            rule.assertNoWordsAreCut()
            rule.assertFingersFit()
        }
    }

    private fun TestApp.hasItsPictures(): Boolean {
        val addresses = when (val screen = model.screen) {
            is Screen.WhichWine -> screen.wines.map { it.picture }
            is Screen.OneWine -> listOf(screen.model.wine.picture)
            else -> emptyList()
        }
        val thatCome = addresses.filterNotNull().filter { Samples.pictureAt(it) != null }
        return thatCome.all { model.pictures.inMemory(it) != null }
    }

    /** The app draws under the clock and the line at the bottom of the phone, so they take their room here too. */
    private val systemBars = DeviceConfigurationOverride.WindowInsets(
        WindowInsetsCompat.Builder()
            .setInsets(statusBars(), Insets.of(0, 24 * PIXELS_PER_DP, 0, 0))
            .setInsets(navigationBars(), Insets.of(0, 0, 0, 24 * PIXELS_PER_DP))
            .build(),
    )

    companion object {
        /** Of all looks: xhdpi. */
        private const val PIXELS_PER_DP = 2

        @JvmStatic
        @Parameters(name = "{0} {1}")
        fun all() = Scene.entries.flatMap { scene -> Look.entries.map { look -> arrayOf(scene, look) } }
    }

    private fun wordsOf(id: Int) = RuntimeEnvironment.getApplication().getString(id)
}
