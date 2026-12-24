package app.cellarion.scan.camera

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.cellarion.addon.Label
import app.cellarion.scan.find.AskModel
import app.cellarion.scan.find.Asking
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** What the line under the picture says. */
enum class Hint { POINT, BARCODE_UNKNOWN, NO_TEXT, PHOTO_FAILED, NO_LIGHT, SAME_LABEL }

/** The camera screen: a barcode is found without a press, the front label takes one. */
class CameraModel(
    private val reader: LabelReader,
    private val ask: AskModel,
    private val scope: CoroutineScope,
    now: () -> Long = System::currentTimeMillis,
) {
    val status: StateFlow<CameraStatus> get() = reader.status
    var hint by mutableStateOf(Hint.POINT)
        private set
    var isReading by mutableStateOf(false)
        private set
    val isLightOn: StateFlow<Boolean> get() = reader.isLit

    /** From the press of the button, or from a barcode, until Cellarion has answered. */
    val isBusy: Boolean get() = isReading || ask.state != Asking.No

    private var reading: Job? = null

    /** The text reader cannot be stopped halfway, and until it lets go of a photo there is no room for another. */
    private val oneReading = Mutex()
    private val newBarcodes = NewBarcodes(now)
    private val unknownBarcodes = mutableSetOf<String>()

    /**
     * Lines of earlier photos of the same bottle. Two photos are rarely misread in the same places, so Cellarion finds
     * more wines with both.
     */
    private var linesBefore = emptyList<String>()

    fun start(linesBefore: List<String>) {
        this.linesBefore = linesBefore
        hint = if (linesBefore.isEmpty()) Hint.POINT else Hint.SAME_LABEL
    }

    /** Runs as long as the camera is on the screen, and begins anew when the phone is turned. */
    suspend fun watchBarcodes() {
        newBarcodes.cameraIsBack()
        reader.barcodes.collect(::barcodeSeen)
    }

    /**
     * The member goes to another screen, so a photo that is still being read must not lead away from it. Turning the
     * phone is not leaving: the photo is taken, and the member waits for the answer.
     */
    fun leave() {
        stopReading()
        reader.light(on = false)
    }

    fun stopReading() {
        reading?.cancel()
        isReading = false
    }

    fun takePhoto() {
        if (isBusy || status.value != CameraStatus.WORKS) return
        isReading = true
        reading = scope.launch {
            val lines = oneReading.withLock { reader.readLabel() }
            isReading = false
            when {
                lines == null -> hint = Hint.PHOTO_FAILED
                lines.isEmpty() -> hint = Hint.NO_TEXT
                else -> ask.ask(Label(linesToSend(lines, linesBefore)))
            }
        }
    }

    /** Each question counts for the member's day, so an unknown barcode is asked about once. */
    fun barcodeIsUnknown(digits: String?) {
        digits?.let(unknownBarcodes::add)
        hint = Hint.BARCODE_UNKNOWN
    }

    fun switchLight(on: Boolean) {
        if (on && !reader.hasLight) {
            hint = Hint.NO_LIGHT
            return
        }
        reader.light(on)
    }

    private fun barcodeSeen(digits: String) {
        val isNew = newBarcodes.isNew(digits)
        if (isNew && !isBusy && digits !in unknownBarcodes) ask.ask(Label(emptyList(), digits))
    }
}
