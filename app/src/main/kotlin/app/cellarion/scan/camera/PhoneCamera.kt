package app.cellarion.scan.camera

import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.util.Size
import androidx.camera.core.Camera
import androidx.camera.core.CameraInfo
import androidx.camera.core.CameraSelector
import androidx.camera.core.CameraState
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.core.SurfaceRequest
import androidx.camera.core.TorchState
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.core.resolutionselector.ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER
import androidx.camera.core.takePicture
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.lifecycle.awaitInstance
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.Observer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asExecutor
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import zxingcpp.BarcodeReader

/** The camera of the phone. A photo stays in memory, and only until it is read. */
class PhoneCamera(private val context: Context, private val text: TextReader) : LabelReader {
    override val status: StateFlow<CameraStatus> get() = mutableStatus
    override val hasLight = context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_FLASH)
    override val isLit: StateFlow<Boolean> get() = mutableIsLit
    override val barcodes: Flow<String> get() = seenBarcodes

    /** What the camera sees now, for [PhoneCameraPicture] to draw. Null while it is off. */
    val picture: StateFlow<SurfaceRequest?> get() = mutablePicture

    private val mutableStatus = MutableStateFlow(
        if (context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY)) CameraStatus.WORKS
        else CameraStatus.NONE,
    )
    private val mutableIsLit = MutableStateFlow(false)
    private val mutablePicture = MutableStateFlow<SurfaceRequest?>(null)
    private val seenBarcodes =
        MutableSharedFlow<String>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    /** Not null while the camera is on. */
    private var camera: Camera? = null
    private val oneAtATime = Mutex()

    private val forTheScreen = Preview.Builder().build().apply { setSurfaceProvider { mutablePicture.value = it } }

    /** Large enough for the small letters on a label. More pixels take longer and read no better. */
    private val forText = ImageCapture.Builder().setResolutionSelector(about(Size(2048, 1536))).build()

    /** Only the newest picture is looked at, so a slow phone does not fall behind. */
    private val forBarcodes = ImageAnalysis.Builder().setResolutionSelector(about(Size(1280, 960))).build()

    /** The three kinds that are printed on bottles. A label often has them on their side. */
    private val barcodeReader by lazy {
        BarcodeReader(
            BarcodeReader.Options(
                formats = setOf(
                    BarcodeReader.Format.EAN_13, BarcodeReader.Format.EAN_8, BarcodeReader.Format.UPC_A,
                ),
                tryRotate = true,
                textMode = BarcodeReader.TextMode.PLAIN,
            ),
        )
    }

    /**
     * The camera is on for as long as this runs. When the phone is turned, the new screen can begin before the old one
     * has let go: it waits.
     */
    suspend fun run(screen: LifecycleOwner) = oneAtATime.withLock {
        try {
            val provider = ProcessCameraProvider.awaitInstance(context)
            val which = listOf(CameraSelector.DEFAULT_BACK_CAMERA, CameraSelector.DEFAULT_FRONT_CAMERA)
                .first(provider::hasCamera)
            try {
                val on = provider.bindToLifecycle(screen, which, forTheScreen, forText, forBarcodes)
                camera = on
                // The phone was turned: the light goes on as it was.
                if (isLit.value) light(on = true)
                forBarcodes.setAnalyzer(Dispatchers.Default.asExecutor()) { frame ->
                    frame.use(barcodeReader::read).firstNotNullOfOrNull { it.text }?.let(seenBarcodes::tryEmit)
                }
                follow(on.cameraInfo, screen)
            } finally {
                camera = null
                mutablePicture.value = null
                forBarcodes.clearAnalyzer()
                provider.unbind(forTheScreen, forText, forBarcodes)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // CameraX has many ways to say that there is no camera it can use, and none of them can be repaired here.
            mutableStatus.value = CameraStatus.NONE
        }
    }

    /** Another app can take the camera away at any time, and the light goes off when this one is not in front. */
    internal suspend fun follow(on: CameraInfo, screen: LifecycleOwner): Nothing {
        val (camera, light) = on.cameraState to on.torchState
        val watchCamera = Observer<CameraState> {
            mutableStatus.value = if (it.error == null) CameraStatus.WORKS else CameraStatus.BUSY
        }
        val watchLight = Observer<Int> { mutableIsLit.value = it == TorchState.ON }
        camera.observe(screen, watchCamera)
        light.observe(screen, watchLight)
        try {
            awaitCancellation()
        } finally {
            camera.removeObserver(watchCamera)
            light.removeObserver(watchLight)
        }
    }

    override suspend fun readLabel(): List<String>? {
        if (camera == null) return null
        return withContext(Dispatchers.Default) {
            val (photo, rotation) = takePhoto() ?: return@withContext null
            try {
                text.read(photo, rotation)?.let(::linesToSend)
            } finally {
                photo.recycle()
            }
        }
    }

    /** The photo, and the degrees to turn it by. No file is made. */
    private suspend fun takePhoto(): Pair<Bitmap, Int>? = try {
        forText.takePicture().use { it.toBitmap() to it.imageInfo.rotationDegrees }
    } catch (_: ImageCaptureException) {
        null
    }

    override fun light(on: Boolean) {
        mutableIsLit.value = on && camera != null
        camera?.cameraControl?.enableTorch(on)
    }

    private fun about(size: Size) = ResolutionSelector.Builder()
        .setResolutionStrategy(ResolutionStrategy(size, FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER))
        .build()
}
