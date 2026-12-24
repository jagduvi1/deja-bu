package app.cellarion.scan.ui

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.graphics.createBitmap
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.cellarion.addon.CellarionApi
import app.cellarion.addon.fake.FakeCellarionApi
import app.cellarion.addon.fake.Samples
import app.cellarion.scan.Pictures
import app.cellarion.scan.unpacked
import app.cellarion.scan.waitFor
import java.io.ByteArrayOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BottlePictureTest {
    @get:Rule
    val rule = createComposeRule()

    /** What the server has at an address, when it answers. */
    private var answer = CompletableDeferred(Samples.pictureAt(Samples.PHOTO))
    private val asked = mutableListOf<String>()
    private val pictures = Pictures(
        object : CellarionApi by FakeCellarionApi() {
            override suspend fun picture(address: String): ByteArray? {
                asked += address
                return answer.await()
            }
        },
    )

    @Composable
    private fun WineWithPicture(address: String?) = Row(Modifier.width(300.dp)) {
        Text("Barolo", Modifier.weight(1f))
        BottlePicture(address, pictures, height = 90.dp, Modifier)
    }

    private fun placeOfTheName() = rule.onNodeWithText("Barolo").fetchSemanticsNode().boundsInRoot

    @Test
    fun `the name does not move when the picture arrives late`() {
        answer = CompletableDeferred()
        rule.setContent { WineWithPicture(Samples.PHOTO) }
        val before = placeOfTheName()
        answer.complete(Samples.pictureAt(Samples.PHOTO))
        waitFor("the picture") {
            rule.waitForIdle()
            pictures.inMemory(Samples.PHOTO) != null
        }
        rule.waitForIdle()
        assertEquals(before, placeOfTheName())
    }

    @Test
    fun `a wine without a picture keeps no place for one`() {
        rule.setContent { WineWithPicture(address = null) }
        // Two pixels for each dp: see robolectric.properties.
        assertEquals(600f, placeOfTheName().width)
        assertTrue(asked.isEmpty())
    }

    @Test
    fun `a picture is loaded once, and only the last few stay in memory`() = runTest {
        assertNotNull(pictures.load("first"))
        assertNotNull(pictures.load("first"))
        assertEquals(listOf("first"), asked)
        repeat(12) { pictures.load("another $it") }
        assertNull(pictures.inMemory("first"))
        assertNotNull(pictures.inMemory("another 11"))
    }

    @Test
    fun `what is no picture is not shown`() = runTest {
        for (nothing in listOf(null, ByteArray(0), "<html>".encodeToByteArray())) {
            answer = CompletableDeferred(nothing)
            assertNull(pictures.load("broken"))
        }
    }

    @Test
    fun `a large picture is unpacked smaller, and one from Cellarion as it is`() {
        val packed = ByteArrayOutputStream()
        createBitmap(1000, 2000).compress(Bitmap.CompressFormat.PNG, 100, packed)
        assertEquals(IntSize(250, 500), sizeOf(packed.toByteArray()))
        assertEquals(IntSize(400, 533), sizeOf(Samples.pictureAt(Samples.PHOTO)))
    }

    private fun sizeOf(packed: ByteArray?) = packed?.let(::unpacked)?.let { IntSize(it.width, it.height) }
}
