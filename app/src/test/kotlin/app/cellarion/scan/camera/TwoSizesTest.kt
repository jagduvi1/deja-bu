package app.cellarion.scan.camera

import android.graphics.Bitmap
import androidx.compose.ui.unit.IntSize
import androidx.core.graphics.createBitmap
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TwoSizesTest {
    private val photo = createBitmap(400, 301)

    /** Reads on a photo what a test says about its size. */
    private class SizeReader(val found: suspend (IntSize) -> List<PrintedLine>?) : TextReader {
        val photos = mutableListOf<Bitmap>()
        val rotations = mutableListOf<Int>()
        var isLoaded = false

        override suspend fun load() {
            isLoaded = true
        }

        override suspend fun read(photo: Bitmap, rotation: Int): List<PrintedLine>? {
            photos += photo
            rotations += rotation
            return found(IntSize(photo.width, photo.height))
        }
    }

    private val whole = IntSize(400, 301)
    private val half = IntSize(200, 150)

    @Test
    fun `the lines of both sizes come together, with letters of one measure`() = runTest {
        val reader = SizeReader { size ->
            when (size) {
                whole -> listOf(PrintedLine("Barolo", 40), PrintedLine("14 % vol", 8))
                half -> listOf(PrintedLine("CANTINA", 30), PrintedLine("Barolo", 20))
                else -> error("$size")
            }
        }
        val lines = checkNotNull(TwoSizes(reader).read(photo, rotation = 90))
        assertEquals(listOf("CANTINA", "Barolo", "14 % vol"), linesToSend(bestFirst(lines), emptyList()))
        assertEquals(listOf(90, 90), reader.rotations)
    }

    @Test
    fun `one size is enough, and only when both fail the photo failed`() = runTest {
        val line = PrintedLine("Barolo", 40)
        val onlyWhole = SizeReader { if (it == whole) listOf(line) else null }
        assertEquals(listOf(line), TwoSizes(onlyWhole).read(photo, 0))
        val onlyHalf = SizeReader { if (it == half) listOf(line) else null }
        assertEquals(listOf(line.copy(height = 80)), TwoSizes(onlyHalf).read(photo, 0))
        assertNull(TwoSizes(SizeReader { null }).read(photo, 0))
        assertEquals(emptyList(), TwoSizes(SizeReader { emptyList() }).read(photo, 0))
    }

    @Test
    fun `the small photo is thrown away, and the large one is left to its owner`() = runTest {
        val reader = SizeReader { emptyList() }
        TwoSizes(reader).read(photo, 0)
        assertEquals(listOf(false, true), reader.photos.map { it.isRecycled })
        assertFalse(photo.isRecycled)
    }

    @Test
    fun `a member who went back does not wait for the second reading`() = runTest {
        val reader = SizeReader {
            currentCoroutineContext().cancel()
            emptyList()
        }
        launch { TwoSizes(reader).read(photo, 0) }.join()
        assertEquals(1, reader.photos.size)
    }

    @Test
    fun `loading is handed on`() = runTest {
        val reader = SizeReader { null }
        TwoSizes(reader).load()
        assertTrue(reader.isLoaded)
    }
}
