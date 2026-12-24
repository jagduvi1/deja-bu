package app.cellarion.scan.camera

import android.app.Application
import android.content.pm.PackageManager
import android.graphics.Bitmap
import androidx.camera.core.CameraInfo
import androidx.camera.core.CameraState
import androidx.camera.core.CameraState.StateError
import androidx.camera.core.TorchState
import androidx.lifecycle.Lifecycle.State
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.MutableLiveData
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.lang.reflect.Proxy
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf

/** Only what can be known without a camera. What it sees and reads has to be tried on a phone. */
@RunWith(AndroidJUnit4::class)
class PhoneCameraTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()

    private fun camera(vararg features: String): PhoneCamera {
        features.forEach { shadowOf(context.packageManager).setSystemFeature(it, true) }
        return PhoneCamera(context, NoText)
    }

    private object NoText : TextReader {
        override suspend fun load() = error("There is no picture yet")
        override suspend fun read(photo: Bitmap, rotation: Int) = error("There is no photo")
    }

    @Test
    fun `the text reader waits until the camera shows something`() = runTest {
        val loading = launch(start = CoroutineStart.UNDISPATCHED) { camera().loadTextReader() }
        assertTrue(loading.isActive)
        loading.cancel()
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
        assertFalse(camera.isLit.value)
        assertNull(camera.readLabel())
    }

    /** What CameraX says about the camera and its light. Both change without this app. */
    private val cameraState = MutableLiveData(CameraState.create(CameraState.Type.OPEN))
    private val torch = MutableLiveData(TorchState.ON)
    private val info = Proxy.newProxyInstance(javaClass.classLoader, arrayOf(CameraInfo::class.java)) { _, asked, _ ->
        if (asked.name == "getTorchState") torch else cameraState
    } as CameraInfo

    private val screen = object : LifecycleOwner {
        override val lifecycle = LifecycleRegistry(this).apply { currentState = State.RESUMED }
    }

    @Test
    fun `a call takes the light and the camera away, and the app knows it when it is back`() = runTest {
        val camera = camera(PackageManager.FEATURE_CAMERA_ANY)
        backgroundScope.launch(start = CoroutineStart.UNDISPATCHED) { camera.follow(info, screen) }
        assertTrue(camera.isLit.value)

        screen.lifecycle.currentState = State.CREATED
        torch.value = TorchState.OFF
        val taken = StateError.create(CameraState.ERROR_CAMERA_IN_USE)
        cameraState.value = CameraState.create(CameraState.Type.CLOSED, taken)
        screen.lifecycle.currentState = State.RESUMED
        assertFalse(camera.isLit.value)
        assertEquals(CameraStatus.BUSY, camera.status.value)

        cameraState.value = CameraState.create(CameraState.Type.OPEN)
        assertEquals(CameraStatus.WORKS, camera.status.value)
    }
}
