package app.cellarion.scan.camera

import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.roundToInt

/**
 * The part of a photo that the member sees. The screen shows its middle, as much as fits, and the rest is text that
 * they did not point at: in a shop, the labels of the bottles beside theirs.
 *
 * [rotation]: the degrees to turn the photo by until it stands upright. [screen]: the size of the picture on the
 * screen. While that is not known, the whole photo counts.
 */
fun seenPart(photo: IntSize, rotation: Int, screen: IntSize?): IntRect {
    if (screen == null || screen.width == 0 || screen.height == 0) return IntRect(IntOffset.Zero, photo)
    val shape = if (rotation % 180 == 0) screen else IntSize(screen.height, screen.width)
    val scale = minOf(photo.width / shape.width.toFloat(), photo.height / shape.height.toFloat())
    val seen = IntSize((shape.width * scale).roundToInt(), (shape.height * scale).roundToInt())
    return IntRect(Alignment.Center.align(seen, photo, LayoutDirection.Ltr), seen)
}
