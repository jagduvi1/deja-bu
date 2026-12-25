package app.cellarion.scan.wine

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.cellarion.addon.Wine
import app.cellarion.scan.AppModel
import app.cellarion.scan.Doubt
import app.cellarion.scan.Pictures
import app.cellarion.scan.R
import app.cellarion.scan.ai.AiTroubleLine
import app.cellarion.scan.find.Asking
import app.cellarion.scan.find.AskingStatus
import app.cellarion.scan.ui.BottlePicture
import app.cellarion.scan.ui.SmallText

/**
 * Cellarion is not sure, as with most labels. The page shows the likeliest wine, and the others lie here side by side,
 * each one tap away. They take one line, however many there are: what the member wants to know stands below.
 */
@Composable
fun OrIsIt(app: AppModel, doubt: Doubt) {
    Column(Modifier.padding(top = 20.dp)) {
        doubt.aiTrouble?.let { AiTroubleLine(it, app.ai, Modifier.padding(bottom = 8.dp)) }
        SmallText(stringResource(if (doubt.others.isEmpty()) R.string.doubt_only else R.string.doubt_or))
        if (app.ask.state != Asking.No) return AskingStatus(app.ask, Modifier.padding(vertical = 12.dp))
        Row(
            Modifier.padding(top = 8.dp).horizontalScroll(rememberScrollState()).height(IntrinsicSize.Min),
            Arrangement.spacedBy(8.dp),
        ) {
            doubt.others.forEach { wine -> Card({ app.itIs(wine) }) { Another(wine, app.pictures) } }
            val none = if (doubt.others.isEmpty()) R.string.wine_not_this else R.string.which_none
            Card({ app.noneOfThese(doubt.asked) }) { Text(stringResource(none), style = MaterialTheme.typography.titleMedium) }
        }
    }
}

@Composable
private fun RowScope.Another(wine: Wine, pictures: Pictures) {
    BottlePicture(wine.picture, pictures, height = 56.dp, Modifier.padding(end = 12.dp))
    Column {
        Text(wine.name, style = MaterialTheme.typography.titleMedium)
        wine.producer?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
    }
}

@Composable
private fun Card(onClick: () -> Unit, content: @Composable RowScope.() -> Unit) = Surface(
    onClick,
    Modifier.fillMaxHeight(),
    shape = MaterialTheme.shapes.medium,
    border = BorderStroke(2.dp, MaterialTheme.colorScheme.outline),
) {
    Row(
        Modifier.widthIn(max = 240.dp).heightIn(min = 72.dp).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}
