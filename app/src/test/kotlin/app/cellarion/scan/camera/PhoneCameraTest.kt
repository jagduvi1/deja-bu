package app.cellarion.scan.camera

import android.app.Application
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf

/** Only what can be known without a camera. What it sees and reads has to be tried on a phone. */
@RunWith(AndroidJUnit4::class)
class PhoneCameraTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()

    private fun camera(vararg features: String): PhoneCamera {
        features.forEach { shadowOf(context.packageManager).setSystemFeature(it, true) }
        return PhoneCamera(context) { _, _ -> error("There is no photo") }
    }

    @Test
    fun `a phone without a camera or a light is known at once`() {
        val nothing = camera()
        assertEquals(CameraStatus.NONE, nothing.status.value)
        assertFalse(nothing.hasLight)

        val phone = camera(PackageManager.FEATURE_CAMERA_ANY, PackageManager.FEATURE_CAMERA_FLASH)
        assertEquals(CameraStatus.WORKS, phone.status.value)
        assertTrue(phone.hasLight)
    }

    @Test
    fun `a photo while the camera is off fails, and nothing breaks`() = runTest {
        val camera = camera(PackageManager.FEATURE_CAMERA_ANY)
        camera.light(on = true)
        assertNull(camera.readLabel())
    }
}
