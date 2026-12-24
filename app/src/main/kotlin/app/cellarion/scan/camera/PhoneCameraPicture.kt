package app.cellarion.scan.camera

import androidx.camera.compose.CameraXViewfinder
import androidx.camera.core.Preview
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle

/** What the camera sees. It is on while this is on the screen. A tap makes that place sharp. */
@Composable
fun PhoneCameraPicture(camera: PhoneCamera, modifier: Modifier) {
    val screen = LocalLifecycleOwner.current
    LaunchedEffect(camera, screen) { camera.run(screen) }
    val picture by camera.picture.collectAsStateWithLifecycle()
    var isStreaming by remember { mutableStateOf(false) }
    // Not earlier: the camera is still starting then, and the member waits for the picture first.
    LaunchedEffect(camera, isStreaming) { if (isStreaming) camera.loadTextReader() }
    Box(modifier.onSizeChanged { camera.pictureSize = it }) {
        picture?.let {
            // It fills the box with the middle of what the camera sees: see seenPart.
            CameraXViewfinder(
                it,
                Modifier.fillMaxSize(),
                onStreamStateChanged = { state -> isStreaming = state == Preview.STREAM_STATE_STREAMING },
                isTapToFocusEnabled = true,
            )
        }
    }
}
