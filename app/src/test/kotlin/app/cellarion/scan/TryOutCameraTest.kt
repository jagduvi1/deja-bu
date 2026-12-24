package app.cellarion.scan

import app.cellarion.scan.camera.CameraStatus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TryOutCameraTest {
    private var isServerReal = false
    private val real = TestReader().apply { status.value = CameraStatus.BUSY }
    private val camera = TryOutCamera(PretendCamera(), real, { isServerReal }, realPicture = {})

    @Test
    fun `a real server gets the real camera by itself, and a made-up one the drawn label`() {
        assertFalse(camera.isReal)
        isServerReal = true
        assertTrue(camera.isReal)
        assertEquals(CameraStatus.BUSY, camera.status.value)
    }

    @Test
    fun `what was chosen in the menu stays`() {
        camera.isReal = true
        assertTrue(camera.isReal)
        isServerReal = true
        camera.isReal = false
        assertFalse(camera.isReal)
    }
}
