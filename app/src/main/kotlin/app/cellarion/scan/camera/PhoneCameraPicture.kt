package app.cellarion.scan.camera

import androidx.camera.compose.CameraXViewfinder
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle

/** What the camera sees. It is on while this is on the screen. A tap makes that place sharp. */
@Composable
fun PhoneCameraPicture(camera: PhoneCamera, modifier: Modifier) {
    val screen = LocalLifecycleOwner.current
    LaunchedEffect(camera, screen) { camera.run(screen) }
    LaunchedEffect(camera) { camera.loadTextReader() }
    val picture by camera.picture.collectAsStateWithLifecycle()
    Box(modifier.onSizeChanged { camera.pictureSize = it }) {
        // It fills the box with the middle of what the camera sees: see seenPart.
        picture?.let { CameraXViewfinder(it, Modifier.fillMaxSize(), isTapToFocusEnabled = true) }
    }
}
