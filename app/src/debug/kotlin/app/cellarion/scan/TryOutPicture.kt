package app.cellarion.scan

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.cellarion.scan.ui.RadioLine

/**
 * A drawn bottle with the label that was chosen, or what the real camera sees, and the button to choose. [cellarion] is
 * null while the app is connected to a real server.
 */
@Composable
fun TryOutPicture(camera: TryOutCamera, cellarion: PretendCellarion?, modifier: Modifier) {
    var isMenuOpen by remember { mutableStateOf(false) }
    Box(modifier) {
        if (camera.isReal) camera.realPicture(Modifier.fillMaxSize()) else DrawnBottle(camera.pretend)
        // Between the app's own buttons, which stand in the corners.
        FilledTonalButton(
            { isMenuOpen = true },
            Modifier.align(Alignment.TopCenter).windowInsetsPadding(WindowInsets.safeDrawing).padding(12.dp),
        ) { Text(stringResource(R.string.debug_menu)) }
    }
    if (isMenuOpen) Menu(camera, cellarion) { isMenuOpen = false }
}

@Composable
private fun DrawnBottle(camera: PretendCamera) {
    val isLit by camera.isLit.collectAsStateWithLifecycle()
    val glass = if (isLit) Color(0xFF6B6F52) else Color(0xFF3A3D2C)
    val ground = Brush.verticalGradient(listOf(glass, Color(0xFF14150F)))
    Box(Modifier.fillMaxSize().background(ground), contentAlignment = Alignment.Center) { Label(camera.label) }
}

@Composable
private fun Label(label: PretendLabel) {
    Column(
        Modifier
            .padding(32.dp)
            .widthIn(min = 200.dp)
            .background(Color(0xFFF4EEDF))
            .padding(horizontal = 24.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        (label.lines + listOfNotNull(label.barcode?.let { "||| $it |||" })).forEach { line ->
            Text(line, color = Color(0xFF2A2118), fontFamily = FontFamily.Serif, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun Menu(camera: TryOutCamera, cellarion: PretendCellarion?, onClose: () -> Unit) {
    AlertDialog(
        onDismissRequest = onClose,
        confirmButton = { TextButton(onClose) { Text(stringResource(R.string.debug_done)) } },
        title = { Text(stringResource(R.string.debug_menu)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                GroupTitle(stringResource(R.string.debug_label))
                RadioLine(stringResource(R.string.debug_label_real), camera.isReal) { camera.isReal = true }
                PretendLabel.entries.forEach { label ->
                    RadioLine(stringResource(label.text), !camera.isReal && label == camera.pretend.label) {
                        camera.isReal = false
                        camera.pretend.label = label
                    }
                }
                if (cellarion != null) {
                    GroupTitle(stringResource(R.string.debug_cellarion))
                    Behaviour.entries.forEach { behaviour ->
                        RadioLine(stringResource(behaviour.text), behaviour == cellarion.behaviour) {
                            cellarion.behave(behaviour)
                        }
                    }
                }
            }
        },
    )
}

@Composable
private fun GroupTitle(text: String) {
    Text(
        text,
        Modifier.padding(top = 16.dp, bottom = 4.dp),
        color = MaterialTheme.colorScheme.primary,
        style = MaterialTheme.typography.labelLarge,
    )
}
