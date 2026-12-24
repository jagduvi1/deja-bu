package app.cellarion.scan.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.Dp
import app.cellarion.scan.Pictures

/**
 * The bottle, to the right of its name, so that the member recognises it. Its place is kept free from the start: the
 * words must not move under a finger when it arrives. A wine without a picture has no such place.
 */
@Composable
fun BottlePicture(address: String?, pictures: Pictures, height: Dp, modifier: Modifier) {
    if (address == null) return
    val picture by produceState(pictures.inMemory(address), address) { value = pictures.load(address) }
    Box(modifier.size(height * 2 / 3, height), contentAlignment = Alignment.Center) {
        // No words for TalkBack: the name of the wine stands beside it.
        picture?.let { Image(it, contentDescription = null, Modifier.clip(MaterialTheme.shapes.small)) }
    }
}
