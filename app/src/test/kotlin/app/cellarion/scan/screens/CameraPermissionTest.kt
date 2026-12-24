package app.cellarion.scan.screens

import android.Manifest
import android.app.Application
import android.content.pm.PackageManager
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.cellarion.scan.R
import app.cellarion.scan.TestApp
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf

@RunWith(AndroidJUnit4::class)
class CameraPermissionTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()
    private val phone = Phone(rule)
    private val name get() = phone.text(R.string.app_name)

    @Test
    fun `allowing the camera turns it on`() {
        phone.show(TestApp(), mayUseCamera = false)
        phone.presses(R.string.camera_allow)
        answer(isAllowed = true)
        phone.sees(R.string.camera_point)
    }

    @Test
    fun `one no can be asked about again, and after the second only the phone's settings help`() {
        phone.show(TestApp(), mayUseCamera = false)
        mayAskAgain(true)
        phone.presses(R.string.camera_allow)
        answer(isAllowed = false)
        phone.sees(R.string.camera_why, name)

        mayAskAgain(false)
        phone.presses(R.string.camera_allow)
        answer(isAllowed = false)
        phone.sees(R.string.camera_off, name)
        phone.presses(R.string.camera_phone_settings)
        val opened = shadowOf(ApplicationProvider.getApplicationContext<Application>()).nextStartedActivity
        assertEquals("android.settings.APPLICATION_DETAILS_SETTINGS", opened.action)
    }

    private fun mayAskAgain(may: Boolean) = shadowOf(rule.activity.packageManager)
        .setShouldShowRequestPermissionRationale(Manifest.permission.CAMERA, may)

    /** Nobody can press the buttons of Android's own question here, so its answer is handed over directly. */
    @Suppress("DEPRECATION")
    private fun answer(isAllowed: Boolean) {
        rule.waitForIdle()
        val asked = shadowOf(rule.activity).lastRequestedPermission
        val result = if (isAllowed) PackageManager.PERMISSION_GRANTED else PackageManager.PERMISSION_DENIED
        rule.runOnUiThread {
            rule.activity.onRequestPermissionsResult(
                asked.requestCode, asked.requestedPermissions, intArrayOf(result),
            )
        }
    }
}
