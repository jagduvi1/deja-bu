package app.cellarion.scan.camera

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.cellarion.scan.AppModel
import app.cellarion.scan.R
import app.cellarion.scan.find.Asking
import app.cellarion.scan.find.AskingStatus
import app.cellarion.scan.ui.News
import app.cellarion.scan.ui.Working

/** [isToSend]: see [CameraScreen]. */
@Composable
fun CameraPanel(app: AppModel, isToSend: Boolean) {
    val (camera, ask) = app.camera to app.ask
    val isAsking = ask.state != Asking.No
    val isLightOn by camera.isLightOn.collectAsStateWithLifecycle()
    val feel = LocalHapticFeedback.current
    // The hand is told that something was found: a barcode needs no press.
    LaunchedEffect(isAsking) { if (isAsking) feel.performHapticFeedback(HapticFeedbackType.Confirm) }

    when {
        camera.isReading -> Working(
            stringResource(if (isToSend) R.string.camera_taking else R.string.camera_reading), Modifier.fillMaxWidth(),
        )
        isAsking -> AskingStatus(ask, Modifier.fillMaxWidth())
        else -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
            News(words(camera.hint), Modifier.fillMaxWidth())
            Row(
                Modifier.fillMaxWidth().padding(top = 20.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LightButton(isLightOn, camera::switchLight)
                PhotoButton(app::takePhoto)
                // The photo button stays in the middle.
                if (isToSend) Spacer(Modifier.width(SideWidth)) else TypeButton(app::typeName)
            }
        }
    }
}

@Composable
private fun words(hint: Hint): String = stringResource(
    when (hint) {
        Hint.POINT -> R.string.camera_point
        Hint.BARCODE_UNKNOWN -> R.string.camera_barcode_unknown
        Hint.NO_TEXT -> R.string.camera_no_text
        Hint.PHOTO_FAILED -> R.string.camera_photo_failed
        Hint.NO_LIGHT -> R.string.camera_no_light
        Hint.SAME_LABEL -> R.string.camera_same_label
        Hint.TO_SEND -> R.string.camera_to_send
    },
)

/** The largest thing on the screen, in the middle, for a thumb of either hand. */
@Composable
private fun PhotoButton(onClick: () -> Unit) {
    Surface(
        onClick,
        Modifier.size(84.dp),
        shape = CircleShape,
        border = BorderStroke(3.dp, MaterialTheme.colorScheme.primary),
    ) {
        Surface(Modifier.padding(8.dp), shape = CircleShape, color = MaterialTheme.colorScheme.primary) {
            Icon(
                painterResource(R.drawable.camera),
                contentDescription = stringResource(R.string.camera_take_photo),
                Modifier.padding(18.dp),
            )
        }
    }
}

private val SideWidth = 64.dp

@Composable
private fun LightButton(isOn: Boolean, onSwitch: (Boolean) -> Unit) {
    SideButton(
        R.drawable.light,
        stringResource(R.string.camera_light),
        Modifier.toggleable(isOn, role = Role.Switch, onValueChange = onSwitch),
        isOn,
    )
}

@Composable
private fun TypeButton(onClick: () -> Unit) {
    SideButton(
        R.drawable.keyboard,
        stringResource(R.string.camera_type),
        Modifier.clickable(role = Role.Button, onClick = onClick),
    )
}

@Composable
private fun SideButton(@DrawableRes icon: Int, text: String, modifier: Modifier, isOn: Boolean = false) {
    Column(
        Modifier
            .clip(MaterialTheme.shapes.medium)
            .then(modifier)
            .sizeIn(minWidth = SideWidth, minHeight = 64.dp)
            .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            painterResource(icon),
            contentDescription = null,
            tint = if (isOn) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(text, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.labelLarge)
    }
}
