package app.cellarion.scan.camera

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.cellarion.addon.Label
import app.cellarion.addon.LabelPhoto
import app.cellarion.ai.AiTrouble
import app.cellarion.scan.InHand
import app.cellarion.scan.ai.SecondLook
import app.cellarion.scan.find.AskModel
import app.cellarion.scan.find.Asking
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** What the line under the picture says. */
enum class Hint { POINT, BARCODE_UNKNOWN, NO_TEXT, PHOTO_FAILED, NO_LIGHT, SAME_LABEL, TO_SEND }

/** The camera screen: a barcode is found without a press, the front label takes one. */
class CameraModel(
    private val reader: LabelReader,
    private val ask: AskModel,
    private val look: SecondLook,
    private val scope: CoroutineScope,
    now: () -> Long = System::currentTimeMillis,
) {
    val status: StateFlow<CameraStatus> get() = reader.status
    var hint by mutableStateOf(Hint.POINT)
        private set
    var isReading by mutableStateOf(false)
        private set
    var aiTrouble: AiTrouble? by mutableStateOf(null)
        private set
    val isLightOn: StateFlow<Boolean> get() = reader.isLit

    /** From the press of the button, or from a barcode, until Cellarion has answered. */
    val isBusy: Boolean get() = isReading || ask.state != Asking.No || look.isLooking

    private var reading: Job? = null

    /** The text reader cannot be stopped halfway, and until it lets go of a photo there is no room for another. */
    private val oneReading = Mutex()
    private val newBarcodes = NewBarcodes(now)
    private val unknownBarcodes = mutableSetOf<String>()

    /**
     * What is known about the bottle that the next photo is of. Its lines go along: two photos are rarely misread in
     * the same places, so Cellarion finds more wines with both.
     */
    private var bottle = InHand()

    fun start(bottle: InHand) {
        this.bottle = bottle
        hint = if (bottle == InHand()) Hint.POINT else Hint.SAME_LABEL
        aiTrouble = null
    }

    /** For [takePhotoToSend]. */
    fun startToSend() {
        hint = Hint.TO_SEND
        aiTrouble = null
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

    fun takePhoto() = take({ reader.readLabel(withPhoto = look.isOn) }) { read ->
        aiTrouble = null
        look.keep(read.photo)
        when {
            read.lines.isNotEmpty() -> ask.ask(Label(linesToSend(read.lines, bottle.lines)))
            !look.start(first = null) -> nothingRead(why = null)
        }
    }

    /** [why]: the member's AI could not help either. */
    fun nothingRead(why: AiTrouble?) {
        hint = Hint.NO_TEXT
        aiTrouble = why
    }

    /** One that is not read. */
    fun takePhotoToSend(onTaken: (LabelPhoto) -> Unit) = take({ reader.photoToSend() }, onTaken)

    /** [photo] answers null when it failed. */
    private fun <T : Any> take(photo: suspend () -> T?, onTaken: (T) -> Unit) {
        if (isBusy || status.value != CameraStatus.WORKS) return
        isReading = true
        reading = scope.launch {
            val taken = oneReading.withLock { photo() }
            isReading = false
            if (taken == null) hint = Hint.PHOTO_FAILED else onTaken(taken)
        }
    }

    /** Each question counts for the member's day, so an unknown barcode is asked about once. */
    fun barcodeIsUnknown(digits: String?) {
        digits?.let(unknownBarcodes::add)
        hint = Hint.BARCODE_UNKNOWN
        aiTrouble = null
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
        // The one of the bottle in hand led to a wine, and the member has said that it is not theirs.
        val isAnswered = digits in unknownBarcodes || digits == bottle.barcode
        if (isNew && !isBusy && !isAnswered) ask.ask(Label(emptyList(), digits))
    }
}
