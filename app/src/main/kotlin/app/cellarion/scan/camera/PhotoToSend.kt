package app.cellarion.scan.camera

import android.graphics.Bitmap
import android.graphics.Matrix
import app.cellarion.addon.LabelPhoto
import java.io.ByteArrayOutputStream

/** Enough to read a label, and no more than Cellarion keeps. */
private const val LONGEST_SIDE = 1280

private const val QUALITY = 80

/**
 * Small and upright: [rotation] is the degrees to turn the photo by. The JPEG is made from the pixels alone, so it does
 * not say where, when or with which phone it was taken.
 */
fun Bitmap.toLabelPhoto(rotation: Int): LabelPhoto {
    val scale = minOf(1f, LONGEST_SIDE / maxOf(width, height).toFloat())
    val change = Matrix().apply {
        setScale(scale, scale)
        postRotate(rotation.toFloat())
    }
    val upright = Bitmap.createBitmap(this, 0, 0, width, height, change, true)
    val jpeg = ByteArrayOutputStream()
    upright.compress(Bitmap.CompressFormat.JPEG, QUALITY, jpeg)
    return LabelPhoto(jpeg.toByteArray())
}
