package app.cellarion.scan.camera

import app.cellarion.addon.Label
import app.cellarion.addon.fake.FakeCellarionApi
import app.cellarion.scan.TestReader
import app.cellarion.scan.find.AskModel
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

@OptIn(ExperimentalCoroutinesApi::class)
class CameraModelTest {
    private val api = FakeCellarionApi()
    private val reader = TestReader()
    private var now = 0L

    private fun TestScope.model(): CameraModel {
        val ask = AskModel(api, MutableStateFlow(true), backgroundScope) { _, _ -> }
        return CameraModel(reader, ask, backgroundScope) { now }
    }

    private fun TestScope.see(barcode: String) {
        reader.barcodes.tryEmit(barcode)
        runCurrent()
    }

    @Test
    fun `a barcode that stays in the picture is asked about once`() = runTest {
        val camera = model()
        backgroundScope.launch { camera.watchBarcodes() }
        runCurrent()
        repeat(20) {
            see("4006381333931")
            now += 1_000
        }
        assertEquals(listOf<Any>(Label(emptyList(), "4006381333931")), api.questions)

        now += 3_000
        see("4006381333931")
        assertEquals(2, api.questions.size)
    }

    @Test
    fun `going back from a wine does not open it again while the phone still points at it`() = runTest {
        val camera = model()
        val first = backgroundScope.launch { camera.watchBarcodes() }
        runCurrent()
        see("4006381333931")
        first.cancel()

        now += 60_000
        backgroundScope.launch { camera.watchBarcodes() }
        runCurrent()
        see("4006381333931")
        assertEquals(1, api.questions.size)
    }

    @Test
    fun `an unknown barcode is asked about once, however often it comes back`() = runTest {
        val camera = model()
        backgroundScope.launch { camera.watchBarcodes() }
        runCurrent()
        camera.barcodeIsUnknown("3012345678900")
        now += 60_000
        see("3012345678900")
        assertTrue(api.questions.isEmpty())
        assertEquals(Hint.BARCODE_UNKNOWN, camera.hint)
    }

    @Test
    fun `a photo sends the lines, and a photo without text sends nothing`() = runTest {
        val camera = model()
        camera.takePhoto()
        runCurrent()
        assertEquals(Hint.NO_TEXT, camera.hint)
        assertTrue(api.questions.isEmpty())

        reader.lines = listOf("Barolo", "2019")
        camera.takePhoto()
        runCurrent()
        assertEquals(listOf<Any>(Label(listOf("Barolo", "2019"))), api.questions)
    }

    @Test
    fun `while Cellarion is asked, neither the button nor a barcode asks again`() = runTest {
        api.answersAfter = 10.seconds
        reader.lines = listOf("Barolo")
        val camera = model()
        backgroundScope.launch { camera.watchBarcodes() }
        camera.takePhoto()
        runCurrent()
        camera.takePhoto()
        see("4006381333931")
        assertEquals(1, reader.photos)
    }

    @Test
    fun `the light goes off when the member leaves the camera`() = runTest {
        val camera = model()
        val shown = backgroundScope.launch { camera.watchBarcodes() }
        runCurrent()
        camera.switchLight(on = true)
        assertTrue(reader.isLit)
        shown.cancel()
        runCurrent()
        assertFalse(reader.isLit || camera.isLightOn)
    }
}
