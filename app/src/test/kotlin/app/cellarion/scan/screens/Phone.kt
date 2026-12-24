package app.cellarion.scan.screens

import android.Manifest
import android.app.Application
import androidx.annotation.StringRes
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import app.cellarion.scan.DejaBu
import app.cellarion.scan.TestApp
import app.cellarion.scan.ui.DejaBuTheme
import java.util.concurrent.TimeUnit
import kotlin.test.assertTrue
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowLooper

/** What a member does with the app and sees on it, in the words of the screens. */
class Phone(private val rule: ComposeTestRule) {
    private val context = ApplicationProvider.getApplicationContext<Application>()

    fun show(app: TestApp, mayUseCamera: Boolean = true) {
        if (mayUseCamera) shadowOf(context).grantPermissions(Manifest.permission.CAMERA)
        (rule as ComposeContentTestRule).setContent { DejaBuTheme { DejaBu(app.model) } }
    }

    fun text(@StringRes id: Int, vararg values: Any): String = context.getString(id, *values)

    fun count(id: Int, count: Int, vararg values: Any): String =
        context.resources.getQuantityString(id, count, *values)

    fun sees(text: String) {
        rule.waitForIdle()
        val found = rule.onAllNodesWithText(text).fetchSemanticsNodes()
        assertTrue(found.isNotEmpty(), "\"$text\" is not on the screen")
    }

    fun sees(@StringRes id: Int, vararg values: Any) = sees(text(id, *values))

    fun doesNotSee(@StringRes id: Int, vararg values: Any) {
        rule.waitForIdle()
        rule.onNodeWithText(text(id, *values)).assertDoesNotExist()
    }

    fun seesPicture(@StringRes id: Int) {
        rule.waitForIdle()
        rule.onNodeWithContentDescription(text(id)).assertIsDisplayed()
    }

    fun doesNotSeePicture(@StringRes id: Int) {
        rule.waitForIdle()
        rule.onNodeWithContentDescription(text(id)).assertDoesNotExist()
    }

    fun presses(text: String) {
        rule.onNodeWithText(text).assertIsEnabled().performClick()
    }

    fun presses(@StringRes id: Int) = presses(text(id))

    fun pressesPicture(@StringRes id: Int) {
        rule.onNodeWithContentDescription(text(id)).assertIsDisplayed().performClick()
    }

    fun types(field: String, words: String) {
        rule.onNodeWithText(field).performTextInput(words)
    }

    /** Time goes by for everything that waits, and not only for what is drawn. */
    fun waits(seconds: Long) {
        rule.waitForIdle()
        ShadowLooper.idleMainLooper(seconds, TimeUnit.SECONDS)
        rule.waitForIdle()
    }
}
