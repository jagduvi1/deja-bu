package app.cellarion.scan.find

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import app.cellarion.addon.KnownWine
import app.cellarion.addon.Wine
import app.cellarion.scan.Pictures
import app.cellarion.scan.R
import app.cellarion.scan.ui.BottlePicture
import app.cellarion.scan.ui.MainButton
import app.cellarion.scan.ui.Page
import app.cellarion.scan.ui.SecondButton
import app.cellarion.scan.ui.SmallText
import app.cellarion.scan.ui.Title
import app.cellarion.scan.ui.places
import app.cellarion.scan.ui.typeAndPlace

/**
 * Cellarion is not sure, as with most labels. The first wine is mostly the right one: so it is large, and one tap is
 * enough.
 */
@Composable
fun WhichWineScreen(
    wines: List<Wine>,
    pictures: Pictures,
    ask: AskModel,
    onNone: () -> Unit,
    onBack: () -> Unit,
) {
    val title = stringResource(R.string.which_title)
    val isAsking = ask.state != Asking.No
    fun choose(wine: Wine) {
        if (!isAsking) ask.ask(KnownWine(wine.id))
    }
    Page(
        title,
        onBack,
        // Always in reach: Cellarion shows something for nearly every label, also for a wine it does not know.
        bottom = {
            if (isAsking) AskingStatus(ask) else SecondButton(stringResource(R.string.which_none), onNone)
        },
    ) {
        Title(title)
        Spacer(Modifier.height(20.dp))
        wines.firstOrNull()?.let { Likeliest(it, pictures, enabled = !isAsking) { choose(it) } }
        if (wines.size > 1) {
            SmallText(stringResource(R.string.which_or), Modifier.padding(top = 24.dp, bottom = 8.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                wines.drop(1).forEach { Another(it, pictures) { choose(it) } }
            }
        }
    }
}

@Composable
private fun Likeliest(wine: Wine, pictures: Pictures, enabled: Boolean, onChoose: () -> Unit) {
    Surface(
        onChoose,
        Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.primaryContainer,
    ) {
        Column(Modifier.padding(20.dp)) {
            Row {
                WineInWords(wine, MaterialTheme.typography.headlineSmall, Modifier.weight(1f))
                BottlePicture(wine.picture, pictures, height = 96.dp, Modifier.padding(start = 16.dp))
            }
            Spacer(Modifier.height(20.dp))
            MainButton(stringResource(R.string.which_this), onChoose, enabled = enabled)
        }
    }
}

@Composable
private fun Another(wine: Wine, pictures: Pictures, onChoose: () -> Unit) {
    Surface(
        onChoose,
        Modifier.fillMaxWidth().heightIn(min = 64.dp),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            WineInWords(wine, MaterialTheme.typography.titleLarge, Modifier.weight(1f))
            BottlePicture(wine.picture, pictures, height = 72.dp, Modifier.padding(start = 16.dp, end = 8.dp))
            Icon(painterResource(R.drawable.forward), contentDescription = null, Modifier.size(24.dp))
        }
    }
}

/** Name, producer and place: what stands on the bottle in the member's hand. */
@Composable
private fun WineInWords(wine: Wine, nameStyle: TextStyle, modifier: Modifier) {
    Column(modifier) {
        Text(wine.name, style = nameStyle)
        wine.producer?.let { Text(it, style = MaterialTheme.typography.bodyLarge) }
        typeAndPlace(wine.type, wine.places)?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
    }
}
