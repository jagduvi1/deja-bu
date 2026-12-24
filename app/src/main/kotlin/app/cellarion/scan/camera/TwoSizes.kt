package app.cellarion.scan.camera

import android.graphics.Bitmap
import androidx.core.graphics.scale
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/**
 * Reads each photo twice, as it is and at half its size. Each size finds lines that the other one misses, and two
 * readings are seldom wrong in the same place: so Cellarion gets both.
 */
class TwoSizes(private val reader: TextReader) : TextReader by reader {
    /** Null only when neither of the two worked. The heights are those of the letters on the whole photo. */
    override suspend fun read(photo: Bitmap, rotation: Int): List<PrintedLine>? {
        val whole = reader.read(photo, rotation)
        // Nobody waits for the second one any more when the member went back.
        currentCoroutineContext().ensureActive()
        val half = readHalf(photo, rotation)
        return if (whole == null && half == null) null else whole.orEmpty() + half.orEmpty()
    }

    private suspend fun readHalf(photo: Bitmap, rotation: Int): List<PrintedLine>? {
        val small = photo.scale(photo.width / 2, photo.height / 2)
        try {
            return reader.read(small, rotation)?.map { it.copy(height = it.height * 2) }
        } finally {
            small.recycle()
        }
    }
}
