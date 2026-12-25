package app.cellarion.scan.camera

import app.cellarion.addon.Label
import app.cellarion.addon.LabelPhoto
import app.cellarion.addon.fake.FakeCellarionApi
import app.cellarion.scan.InHand
import app.cellarion.scan.TestReader
import app.cellarion.scan.ai.Ai
import app.cellarion.scan.ai.SecondLook
import app.cellarion.scan.ai.TestAi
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
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

@OptIn(ExperimentalCoroutinesApi::class)
class CameraModelTest {
    private val api = FakeCellarionApi()
    private val reader = TestReader()
    private val hasNetwork = MutableStateFlow(true)
    private var now = 0L

    private fun TestScope.model(): CameraModel {
        val ask = AskModel(api, { hasNetwork }, backgroundScope) { _, _ -> }
        val look = SecondLook(Ai(TestAi().parts), api, backgroundScope) { _, _ -> }
        return CameraModel(reader, ask, look, backgroundScope) { now }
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
    fun `the barcode of the bottle in hand is not asked about again, and on the next bottle it is`() = runTest {
        val camera = model()
        backgroundScope.launch { camera.watchBarcodes() }
        runCurrent()
        camera.start(InHand(barcode = "4006381333931"))
        assertEquals(Hint.SAME_LABEL, camera.hint)
        repeat(2) {
            see("4006381333931")
            now += 60_000
        }
        assertTrue(api.questions.isEmpty())

        camera.start(InHand())
        assertEquals(Hint.POINT, camera.hint)
        see("4006381333931")
        assertEquals(1, api.questions.size)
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
    fun `the lines of an earlier photo go along, and no more is sent than Cellarion reads`() = runTest {
        reader.lines = List(30) { "new line $it" }
        val camera = model()
        camera.start(InHand(lines = List(30) { "line before $it" }))
        camera.takePhoto()
        runCurrent()
        val sent = List(20) { listOf("new line $it", "line before $it") }.flatten()
        assertEquals(listOf<Any>(Label(sent)), api.questions)
    }

    @Test
    fun `a photo that failed is not the same as a photo without text`() = runTest {
        reader.lines = null
        val camera = model()
        camera.takePhoto()
        runCurrent()
        assertEquals(Hint.PHOTO_FAILED, camera.hint)
        assertFalse(camera.isReading)
    }

    @Test
    fun `a photo to send is handed on, and nobody is asked about it`() = runTest {
        reader.lines = listOf("Barolo")
        val camera = model()
        val taken = mutableListOf<LabelPhoto>()
        camera.startToSend()
        assertEquals(Hint.TO_SEND, camera.hint)
        camera.takePhotoToSend(taken::add)
        runCurrent()
        assertEquals(listOfNotNull(reader.photo), taken)
        assertTrue(api.questions.isEmpty())

        reader.photo = null
        camera.takePhotoToSend(taken::add)
        runCurrent()
        assertEquals(Hint.PHOTO_FAILED, camera.hint)
        assertEquals(1, taken.size)
    }

    @Test
    fun `no photo is taken while the camera is busy, or when there is none`() = runTest {
        val camera = model()
        for (status in listOf(CameraStatus.BUSY, CameraStatus.NONE)) {
            reader.status.value = status
            camera.takePhoto()
        }
        assertEquals(0, reader.photos)
    }

    @Test
    fun `a member who leaves while a photo is read is not taken to a wine`() = runTest {
        reader.lines = listOf("Barolo")
        reader.readsAfter = 2.seconds
        val camera = model()
        camera.takePhoto()
        runCurrent()
        camera.leave()
        advanceTimeBy(5.seconds)
        assertTrue(api.questions.isEmpty())
        assertFalse(camera.isReading)
    }

    /** Two photos at once could be too much for the memory of the phone. */
    @Test
    fun `however often a reading was stopped, the next photo waits until the text reader is free`() = runTest {
        reader.lines = listOf("Barolo")
        reader.readsAfter = 2.seconds
        reader.canBeStopped = false
        val camera = model()
        repeat(3) {
            camera.takePhoto()
            runCurrent()
            camera.stopReading()
            assertFalse(camera.isReading)
        }

        camera.takePhoto()
        advanceTimeBy(1.seconds)
        assertTrue(camera.isReading)
        assertEquals(1, reader.photos)
        advanceTimeBy(5.seconds)
        assertEquals(2, reader.photos)
        assertEquals(1, api.questions.size)
        assertFalse(camera.isReading)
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

    /** The screen is made anew, and what was seen before is still wanted. */
    @Test
    fun `turning the phone stops neither the reading nor the light`() = runTest {
        reader.lines = listOf("Barolo")
        reader.readsAfter = 2.seconds
        val camera = model()
        val before = backgroundScope.launch { camera.watchBarcodes() }
        camera.switchLight(on = true)
        camera.takePhoto()
        runCurrent()
        before.cancel()
        backgroundScope.launch { camera.watchBarcodes() }
        advanceTimeBy(5.seconds)
        assertEquals(listOf<Any>(Label(listOf("Barolo"))), api.questions)
        assertTrue(camera.isLightOn.value)
    }

    @Test
    fun `the light goes off when the member leaves the camera`() = runTest {
        val camera = model()
        camera.switchLight(on = true)
        assertTrue(camera.isLightOn.value)
        camera.leave()
        assertFalse(camera.isLightOn.value)
    }

    @Test
    fun `a light that went off by itself is off for the button too`() = runTest {
        val camera = model()
        camera.switchLight(on = true)
        reader.isLit.value = false
        assertFalse(camera.isLightOn.value)
    }

    @Test
    fun `a phone without a light says so, and the button stays off`() = runTest {
        reader.hasLight = false
        val camera = model()
        camera.switchLight(on = true)
        assertEquals(Hint.NO_LIGHT, camera.hint)
        assertFalse(camera.isLightOn.value)
    }
}
