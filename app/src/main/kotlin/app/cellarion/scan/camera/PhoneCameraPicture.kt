package app.cellarion.scan.camera

import androidx.camera.compose.CameraXViewfinder
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle

/** What the camera sees. It is on while this is on the screen. A tap makes that place sharp. */
@Composable
fun PhoneCameraPicture(camera: PhoneCamera, modifier: Modifier) {
    val screen = LocalLifecycleOwner.current
    LaunchedEffect(camera, screen) { camera.run(screen) }
    val picture by camera.picture.collectAsStateWithLifecycle()
    picture?.let { CameraXViewfinder(it, modifier, isTapToFocusEnabled = true) }
}
