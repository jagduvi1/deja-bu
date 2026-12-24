package app.cellarion.scan.camera

import android.app.Application
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.junit.Rule
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PhoneCameraPictureTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun `the camera is told how large its picture is on the screen`() {
        val camera = PhoneCamera(ApplicationProvider.getApplicationContext<Application>(), MlKitText())
        assertNull(camera.pictureSize)
        rule.setContent { PhoneCameraPicture(camera, Modifier.size(200.dp, 300.dp)) }
        rule.waitForIdle()
        // Two pixels for each dp: see robolectric.properties.
        assertEquals(IntSize(400, 600), camera.pictureSize)
    }
}
