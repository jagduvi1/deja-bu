package app.cellarion.scan.camera

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.cellarion.scan.AppModel
import app.cellarion.scan.R
import app.cellarion.scan.openPhoneSettings
import app.cellarion.scan.ui.Blue
import app.cellarion.scan.ui.Ground
import app.cellarion.scan.ui.Ink
import app.cellarion.scan.ui.MainButton
import app.cellarion.scan.ui.News
import app.cellarion.scan.ui.OnBlue
import app.cellarion.scan.ui.PhoneBarOn
import app.cellarion.scan.ui.SecondButton
import app.cellarion.scan.ui.appName

/**
 * The picture of the camera, and under it a panel with one line of help and everything there is to press. This is home,
 * and it also opens on top of other screens, for one more photo of the same bottle.
 *
 * [isToSend]: for the one photo that is not read. The member adds it to a wine that they tell Cellarion about.
 */
@Composable
fun CameraScreen(app: AppModel, isToSend: Boolean = false) {
    val access = rememberCameraAccess()
    val isAllowed = access.permission == CameraPermission.ALLOWED
    val status by app.camera.status.collectAsStateWithLifecycle()
    val isOn = isAllowed && status == CameraStatus.WORKS
    val name = appName()
    if (isAllowed && !isToSend) LaunchedEffect(app.camera) { app.camera.watchBarcodes() }
    PhoneBarOn(Ground.BLUE)

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(Blue)
            // The clock of the phone could not be read on the picture.
            .windowInsetsPadding(WindowInsets.statusBars)
            .semantics { paneTitle = name },
    ) {
        val isWide = maxWidth > maxHeight
        val panelWidth = maxWidth * 0.45f
        val highestPanel = maxHeight * 0.75f
        val panel: @Composable () -> Unit = {
            if (isOn) CameraPanel(app, isToSend)
            else NoCameraPanel(status, access, app.ai.isOn, onType = if (isToSend) null else app::typeName)
        }
        val picture: @Composable (Modifier) -> Unit = { modifier ->
            Surface(modifier, color = MaterialTheme.colorScheme.surfaceVariant) {
                if (!isOn) NoPicture()
                // It stays while the camera is busy: that is how it comes back.
                if (isAllowed) app.cameraPicture(Modifier.fillMaxSize())
            }
        }
        if (isWide) {
            Row {
                picture(Modifier.weight(1f).fillMaxHeight())
                Panel(Modifier.width(panelWidth).fillMaxHeight(), isWide, panel)
            }
        } else {
            Column {
                picture(Modifier.weight(1f).fillMaxWidth())
                Panel(Modifier.fillMaxWidth().heightIn(LowestPanel, highestPanel), isWide, panel)
            }
        }
        // Not canGoBack: that is true at home as well, while the member waits, and an arrow would lead nowhere there.
        if (app.hasScreenBelow) {
            CornerButton(R.drawable.back, stringResource(R.string.back), app::back, Modifier.align(Alignment.TopStart))
        }
        CornerButton(
            R.drawable.settings, stringResource(R.string.settings), app::openSettings, Modifier.align(Alignment.TopEnd),
        )
    }
}

/** As high as the buttons need. A panel that shrinks and grows with its words would make the picture jump. */
private val LowestPanel = 200.dp

/** A solid ground: text over a moving picture is hard to read. */
@Composable
private fun Panel(modifier: Modifier, isWide: Boolean, content: @Composable () -> Unit) {
    val edges = if (isWide) WindowInsetsSides.Vertical + WindowInsetsSides.End
    else WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom
    OnBlue {
        Surface(modifier) { PanelContent(edges, content) }
    }
}

@Composable
private fun PanelContent(edges: WindowInsetsSides, content: @Composable () -> Unit) {
    Box(
        Modifier
            .windowInsetsPadding(WindowInsets.safeDrawing.only(edges))
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) { content() }
}

/** On a ground of its own: the picture behind it can have any colour. */
@Composable
private fun CornerButton(@DrawableRes icon: Int, text: String, onClick: () -> Unit, modifier: Modifier) {
    FilledTonalIconButton(
        onClick,
        modifier.windowInsetsPadding(WindowInsets.safeDrawing).padding(16.dp).size(48.dp),
        shape = MaterialTheme.shapes.medium,
        colors = IconButtonDefaults.filledTonalIconButtonColors(containerColor = Color.White, contentColor = Ink),
    ) {
        Icon(painterResource(icon), contentDescription = text)
    }
}

@Composable
private fun NoPicture() {
    Box(contentAlignment = Alignment.Center) {
        Icon(
            painterResource(R.drawable.camera),
            contentDescription = null,
            Modifier.size(72.dp),
            tint = MaterialTheme.colorScheme.outline,
        )
    }
}

/** Instead of the camera's panel, while there is no picture. To find a wine, typing the name always works. */
@Composable
private fun NoCameraPanel(status: CameraStatus, access: CameraAccess, hasAi: Boolean, onType: (() -> Unit)?) {
    val context = LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        when {
            status == CameraStatus.NONE -> News(stringResource(R.string.camera_none))
            access.permission == CameraPermission.NOT_YET -> {
                News(stringResource(if (hasAi) R.string.camera_why_ai else R.string.camera_why, appName()))
                MainButton(stringResource(R.string.camera_allow), access.ask)
            }
            access.permission == CameraPermission.TURNED_OFF -> {
                News(stringResource(R.string.camera_off, appName()))
                MainButton(stringResource(R.string.camera_phone_settings), context::openPhoneSettings)
            }
            else -> News(stringResource(R.string.camera_busy))
        }
        if (onType != null) SecondButton(stringResource(R.string.not_found_type), onType)
    }
}
