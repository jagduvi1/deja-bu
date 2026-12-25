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
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.SurfaceRequest
import androidx.camera.core.TorchState
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.core.resolutionselector.ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER
import androidx.camera.core.resolutionselector.ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER
import androidx.camera.core.takePicture
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.lifecycle.awaitInstance
import androidx.compose.ui.graphics.toAndroidRect
import androidx.compose.ui.unit.IntSize
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.Observer
import app.cellarion.addon.LabelPhoto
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

/** The camera of the phone. A photo stays in memory, and only until it is read or made small to be sent. */
class PhoneCamera(private val context: Context, reader: TextReader) : LabelReader {
    private val text = TwoSizes(reader)

    override val status: StateFlow<CameraStatus> get() = mutableStatus
    override val hasLight = context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_FLASH)
    override val isLit: StateFlow<Boolean> get() = mutableIsLit
    override val barcodes: Flow<String> get() = seenBarcodes

    /** What the camera sees now, for [PhoneCameraPicture] to draw. Null while it is off. */
    val picture: StateFlow<SurfaceRequest?> get() = mutablePicture

    /** The size of that picture on the screen, once it is drawn. Only what is seen there is read. */
    @Volatile
    var pictureSize: IntSize? = null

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
    private var isTextReaderLoaded = false
    private val oneAtATime = Mutex()

    // CameraX gives all three the same shape, 4:3, and so the same view: the middle of one is the middle of the others.

    private val forTheScreen = Preview.Builder().build().apply { setSurfaceProvider { mutablePicture.value = it } }

    /**
     * Large enough for the small letters on a label. Some phones also offer several times as many pixels, and would
     * need several times the memory for them: so rather a smaller photo than a larger one.
     */
    private val forText = ImageCapture.Builder()
        .setResolutionSelector(about(Size(4096, 3072), otherwise = FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER)).build()

    /** Only the newest picture is looked at, so a slow phone does not fall behind. */
    private val forBarcodes = ImageAnalysis.Builder()
        .setResolutionSelector(about(Size(1280, 960), otherwise = FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER)).build()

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
                    frame.use(::barcodeIn)?.let(seenBarcodes::tryEmit)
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

    /** [read] looks only inside of the crop rectangle. A test has another one: the real one runs only on a phone. */
    internal fun barcodeIn(
        frame: ImageProxy,
        read: (ImageProxy) -> List<BarcodeReader.Result> = barcodeReader::read,
    ): String? {
        val part = seenPart(IntSize(frame.width, frame.height), frame.imageInfo.rotationDegrees, pictureSize)
        frame.setCropRect(part.toAndroidRect())
        return read(frame).firstNotNullOfOrNull { it.text }
    }

    /** So that the first label does not take longer than the others. */
    suspend fun loadTextReader() {
        if (isTextReaderLoaded) return
        withContext(Dispatchers.Default) { text.load() }
        isTextReaderLoaded = true
    }

    override suspend fun readLabel(withPhoto: Boolean): ReadLabel? =
        takePhoto { photo, screen -> read(photo, screen, withPhoto) }

    override suspend fun photoToSend(): LabelPhoto? = takePhoto(::toSend)

    private suspend fun <T> takePhoto(use: suspend (ImageProxy, IntSize?) -> T?): T? {
        if (camera == null) return null
        // Before the photo is there the phone can be turned, and the picture gets another size.
        val screen = pictureSize
        return withContext(Dispatchers.Default) {
            try {
                use(forText.takePicture(), screen)
            } catch (_: ImageCaptureException) {
                null
            }
        }
    }

    /** When the text reader fails, a photo that somebody else can read is still worth something. */
    internal suspend fun read(photo: ImageProxy, screen: IntSize?, withPhoto: Boolean = false): ReadLabel? =
        withSeenPart(photo, screen) { seen, rotation ->
            val lines = text.read(seen, rotation)?.let(::bestFirst)
            val small = if (withPhoto) seen.toLabelPhoto(rotation) else null
            if (lines == null && small == null) null else ReadLabel(lines.orEmpty(), small)
        }

    internal suspend fun toSend(photo: ImageProxy, screen: IntSize?): LabelPhoto =
        withSeenPart(photo, screen) { seen, rotation -> seen.toLabelPhoto(rotation) }

    /** Only what was seen of the photo on a [screen] of this size is used. No file is made. */
    private suspend fun <T> withSeenPart(photo: ImageProxy, screen: IntSize?, use: suspend (Bitmap, Int) -> T): T {
        val rotation = photo.imageInfo.rotationDegrees
        val seen = photo.use { it.toBitmap() }.cutTo(screen, rotation)
        try {
            return use(seen, rotation)
        } finally {
            seen.recycle()
        }
    }

    private fun Bitmap.cutTo(screen: IntSize?, rotation: Int): Bitmap {
        val part = seenPart(IntSize(width, height), rotation, screen)
        val seen = Bitmap.createBitmap(this, part.left, part.top, part.width, part.height)
        // The whole photo takes up to fifty megabytes, and Android would keep it for a while.
        if (seen !== this) recycle()
        return seen
    }

    override fun light(on: Boolean) {
        mutableIsLit.value = on && camera != null
        camera?.cameraControl?.enableTorch(on)
    }

    private fun about(size: Size, otherwise: Int) = ResolutionSelector.Builder()
        .setResolutionStrategy(ResolutionStrategy(size, otherwise))
        .build()
}
