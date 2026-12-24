package app.cellarion.scan

import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import app.cellarion.addon.CellarionApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The pictures of bottles. The last few stay in memory, and none is stored. */
class Pictures(private val api: CellarionApi) {
    private val kept = object : LinkedHashMap<String, ImageBitmap>(KEPT, 0.75f, true) {
        override fun removeEldestEntry(eldest: Map.Entry<String, ImageBitmap>) = size > KEPT
    }

    fun inMemory(address: String): ImageBitmap? = kept[address]

    /** Null when it does not come. Then none is shown, and nothing is said: the member can go on without it. */
    suspend fun load(address: String): ImageBitmap? {
        inMemory(address)?.let { return it }
        val packed = api.picture(address) ?: return null
        return withContext(Dispatchers.Default) { unpacked(packed) }?.also { kept[address] = it }
    }

    private companion object {
        const val KEPT = 12
    }
}

/** As many pixels as the largest picture in this app has on a phone with a fine screen. */
private const val LONGEST_SIDE = 480

/**
 * Cellarion's pictures are small. But a member's own server can send anything, and a small file can hold a picture that
 * fills the memory of the phone. So a large one is unpacked smaller.
 */
internal fun unpacked(packed: ByteArray): ImageBitmap? {
    val how = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(packed, 0, packed.size, how)
    how.inJustDecodeBounds = false
    // Android rounds this down to 1, 2, 4 and so on, so the picture is a little larger than asked for.
    how.inSampleSize = maxOf(how.outWidth, how.outHeight) / LONGEST_SIDE
    return BitmapFactory.decodeByteArray(packed, 0, packed.size, how)?.asImageBitmap()
}
