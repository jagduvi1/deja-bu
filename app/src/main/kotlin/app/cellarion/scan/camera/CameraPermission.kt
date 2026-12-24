package app.cellarion.scan.camera

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect

enum class CameraPermission {
    ALLOWED,
    NOT_YET,

    /** Android does not ask any more. The member can only turn it on in the phone's settings. */
    TURNED_OFF,
}

/** Whether the camera may be used, and a way to ask. */
class CameraAccess(val permission: CameraPermission, val ask: () -> Unit)

@Composable
fun rememberCameraAccess(): CameraAccess {
    val context = LocalContext.current
    val activity = LocalActivity.current
    var permission by remember {
        mutableStateOf(if (context.mayUseCamera()) CameraPermission.ALLOWED else CameraPermission.NOT_YET)
    }
    val question = rememberLauncherForActivityResult(RequestPermission()) { isAllowed ->
        permission = when {
            isAllowed -> CameraPermission.ALLOWED
            activity.canAskAgain() -> CameraPermission.NOT_YET
            else -> CameraPermission.TURNED_OFF
        }
    }
    // The member may come back from the phone's settings.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        if (context.mayUseCamera()) permission = CameraPermission.ALLOWED
    }
    return CameraAccess(permission) { question.launch(Manifest.permission.CAMERA) }
}

private fun Context.mayUseCamera() =
    ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

/** Android says so only after the first no. After the second no it does not ask again. */
private fun Activity?.canAskAgain() =
    this != null && ActivityCompat.shouldShowRequestPermissionRationale(this, Manifest.permission.CAMERA)
