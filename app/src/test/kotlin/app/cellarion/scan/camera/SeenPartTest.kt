package app.cellarion.scan.camera

import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import kotlin.test.Test
import kotlin.test.assertEquals

class SeenPartTest {
    /** The camera of a phone lies on its side, so its photos do too. */
    private val photo = IntSize(4000, 3000)
    private val whole = IntRect(0, 0, 4000, 3000)

    @Test
    fun `on an upright phone the bottles to the left and right are left out`() {
        assertEquals(IntRect(0, 500, 4000, 2500), seenPart(photo, rotation = 90, screen = IntSize(500, 1000)))
        assertEquals(IntRect(0, 500, 4000, 2500), seenPart(photo, rotation = 270, screen = IntSize(500, 1000)))
    }

    @Test
    fun `on a phone on its side it is another part of the same photo`() {
        assertEquals(IntRect(500, 0, 3500, 3000), seenPart(photo, rotation = 0, screen = IntSize(700, 700)))
        assertEquals(IntRect(0, 500, 4000, 2500), seenPart(photo, rotation = 180, screen = IntSize(1000, 500)))
    }

    @Test
    fun `a picture of the same shape shows everything`() {
        assertEquals(whole, seenPart(photo, rotation = 90, screen = IntSize(750, 1000)))
    }

    @Test
    fun `while nothing is on the screen the whole photo is read`() {
        assertEquals(whole, seenPart(photo, rotation = 90, screen = null))
        assertEquals(whole, seenPart(photo, rotation = 90, screen = IntSize.Zero))
    }

    @Test
    fun `the part never reaches over the edge of the photo`() {
        for (width in 1..1200 step 7) for (rotation in listOf(0, 90)) {
            val part = seenPart(IntSize(4080, 3060), rotation, IntSize(width, 997))
            assertEquals(part, part.intersect(IntRect(0, 0, 4080, 3060)), "a screen of $width")
            assertEquals(true, part.width == 4080 || part.height == 3060, "as large as it can be")
        }
    }
}
