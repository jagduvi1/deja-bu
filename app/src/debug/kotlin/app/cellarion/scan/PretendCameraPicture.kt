package app.cellarion.scan

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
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
import app.cellarion.scan.ui.RadioLine

/** A drawn bottle with the label that was chosen, and the button to choose another. */
@Composable
fun PretendCameraPicture(camera: PretendCamera, cellarion: PretendCellarion, modifier: Modifier) {
    var isMenuOpen by remember { mutableStateOf(false) }
    val glass = if (camera.isLit) Color(0xFF6B6F52) else Color(0xFF3A3D2C)
    Box(modifier.background(Brush.verticalGradient(listOf(glass, Color(0xFF14150F))))) {
        Label(camera.label, Modifier.align(Alignment.Center))
        FilledTonalButton(
            { isMenuOpen = true },
            Modifier.align(Alignment.TopStart).windowInsetsPadding(WindowInsets.safeDrawing).padding(12.dp),
        ) { Text(stringResource(R.string.debug_menu)) }
    }
    if (isMenuOpen) Menu(camera, cellarion) { isMenuOpen = false }
}

@Composable
private fun Label(label: PretendLabel, modifier: Modifier) {
    Column(
        modifier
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
private fun Menu(camera: PretendCamera, cellarion: PretendCellarion, onClose: () -> Unit) {
    AlertDialog(
        onDismissRequest = onClose,
        confirmButton = { TextButton(onClose) { Text(stringResource(R.string.debug_done)) } },
        title = { Text(stringResource(R.string.debug_menu_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                GroupTitle(stringResource(R.string.debug_label))
                PretendLabel.entries.forEach { label ->
                    RadioLine(stringResource(label.text), label == camera.label) { camera.label = label }
                }
                GroupTitle(stringResource(R.string.debug_cellarion))
                Behaviour.entries.forEach { behaviour ->
                    RadioLine(stringResource(behaviour.text), behaviour == cellarion.behaviour) {
                        cellarion.behave(behaviour)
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
