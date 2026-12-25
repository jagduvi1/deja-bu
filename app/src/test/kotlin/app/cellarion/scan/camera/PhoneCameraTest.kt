package app.cellarion.scan.camera

import android.app.Application
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Rect
import androidx.camera.core.CameraInfo
import androidx.camera.core.CameraState
import androidx.camera.core.CameraState.StateError
import androidx.camera.core.ImageInfo
import androidx.camera.core.ImageProxy
import androidx.camera.core.TorchState
import androidx.compose.ui.unit.IntSize
import androidx.core.graphics.createBitmap
import androidx.core.graphics.get
import androidx.core.graphics.set
import androidx.lifecycle.Lifecycle.State
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.MutableLiveData
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.cellarion.addon.LabelPhoto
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

/** For a part of CameraX of which a test needs only a little. The rest of it fails. */
private inline fun <reified T : Any> unused(): T =
    Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, asked, _ -> error(asked.name) } as T

/** Only what can be known without a camera. What it sees has to be tried on a phone. */
@RunWith(AndroidJUnit4::class)
class PhoneCameraTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()

    private fun camera(vararg features: String): PhoneCamera {
        features.forEach { shadowOf(context.packageManager).setSystemFeature(it, true) }
        return PhoneCamera(context, text)
    }

    /** Says how large each photo is, and which way it lies. */
    private val text = object : TextReader {
        var timesLoaded = 0
        val photos = mutableListOf<Bitmap>()
        val corners = mutableListOf<Int>()

        override suspend fun load() {
            timesLoaded++
        }

        override suspend fun read(photo: Bitmap, rotation: Int): List<PrintedLine> {
            photos += photo
            corners += photo[0, 0]
            return listOf(PrintedLine("${photo.width} x ${photo.height}, turned by $rotation", height = 10))
        }
    }

    /** What CameraX hands over: a photo, or a picture to look for barcodes in. */
    private class Frame(private val pixels: Bitmap) : ImageProxy by unused() {
        var part: Rect? = null
        var isClosed = false

        override val width = pixels.width
        override val height = pixels.height
        override fun toBitmap() = pixels
        override fun setCropRect(rect: Rect?) {
            part = rect
        }

        override fun getImageInfo() = object : ImageInfo by unused() {
            override fun getRotationDegrees() = 90
        }

        override fun close() {
            isClosed = true
        }
    }

    /**
     * An upright phone, half as wide as it is high. Its camera lies on its side, so of these pixels the first and the
     * last fifty rows are not seen.
     */
    private val shown = IntSize(500, 1000)
    private val pixels = createBitmap(400, 300)

    @Test
    fun `only what is seen of a photo is read, at two sizes, and nothing of it is kept`() = runTest {
        pixels[0, 50] = Color.RED
        val photo = Frame(pixels)
        val lines = camera().read(photo, shown)?.lines
        assertEquals(listOf("200 x 100, turned by 90", "400 x 200, turned by 90"), lines)
        assertEquals(Color.RED, text.corners.first())
        assertTrue(photo.isClosed)
        assertTrue((text.photos + pixels).all { it.isRecycled })
    }

    @Test
    fun `only what is seen of a photo is sent, upright, and nothing of it is kept`() = runTest {
        val photo = Frame(pixels)
        val (width, height) = sizeOf(camera().toSend(photo, shown))
        assertEquals(200 to 400, width to height)
        assertTrue(photo.isClosed && pixels.isRecycled)
        assertTrue(text.photos.isEmpty(), "nobody reads it")
    }

    /** EXIF, the part of a JPEG that can say where and when, follows these two bytes. */
    @Test
    fun `a photo to send is small, and nothing but a picture`() {
        val photo = createBitmap(4096, 3072).toLabelPhoto(rotation = 90)
        assertEquals(960 to 1280, sizeOf(photo))
        val markers = photo.jpeg.toList().windowed(2)
        assertFalse(listOf(0xFF.toByte(), 0xE1.toByte()) in markers)
    }

    private fun sizeOf(photo: LabelPhoto): Pair<Int, Int> =
        BitmapFactory.decodeByteArray(photo.jpeg, 0, photo.jpeg.size).run { width to height }

    @Test
    fun `only what is seen is searched for a barcode`() {
        val camera = camera()
        camera.pictureSize = shown
        val picture = Frame(pixels)
        var searched: Rect? = null
        camera.barcodeIn(picture) {
            searched = picture.part
            emptyList()
        }
        assertEquals(Rect(0, 50, 400, 250), searched)
    }

    @Test
    fun `the text reader is loaded once, however often the camera comes back`() = runTest {
        val camera = camera()
        repeat(3) { camera.loadTextReader() }
        assertEquals(1, text.timesLoaded)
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
        assertNull(camera.readLabel(withPhoto = false))
        assertNull(camera.photoToSend())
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
