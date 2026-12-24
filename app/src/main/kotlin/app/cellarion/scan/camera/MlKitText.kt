package app.cellarion.scan.camera

import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine
import kotlin.math.min

/** Finds the text on a photo. An interface, so that another reader can take the place of Google's. */
fun interface TextReader {
    /** [rotation]: the degrees to turn the photo by until it stands upright. Null when it could not be read. */
    suspend fun read(photo: Bitmap, rotation: Int): List<PrintedLine>?
}

/**
 * Google's ML Kit, with the model for Latin letters inside the app: in a shop there may be no network to get it with.
 * The photo and the text stay on the phone. Google does get technical figures, such as how long reading took: Settings
 * says so. It is not open source: see its terms.
 */
class MlKitText : TextReader {
    private val reader by lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }

    /** This cannot be stopped halfway: the photo is thrown away as soon as it comes back. */
    override suspend fun read(photo: Bitmap, rotation: Int): List<PrintedLine>? =
        suspendCoroutine { waiting ->
            reader.process(InputImage.fromBitmap(photo, rotation))
                .addOnSuccessListener { text -> waiting.resume(text.lines()) }
                .addOnFailureListener { waiting.resume(null) }
        }

    /** Text can run up the side of a label, so the shorter side of its box is the height of the letters. */
    private fun Text.lines() = textBlocks.flatMap { it.lines }.map { line ->
        PrintedLine(line.text, line.boundingBox?.let { min(it.width(), it.height()) } ?: 0)
    }
}
