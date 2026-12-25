package app.cellarion.scan.wine

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.cellarion.addon.Owned
import app.cellarion.addon.Wished
import app.cellarion.scan.R
import app.cellarion.scan.ui.BigWord
import app.cellarion.scan.ui.Ground
import app.cellarion.scan.ui.Head

/** What somebody in a shop wants to know, before anything else on the screen. Null: Cellarion did not say. */
internal fun answer(model: WineModel, isOwnServer: Boolean, isSure: Boolean): Head? {
    val wine = model.wine
    if (wine is ShownWine.New) return Head(Ground.PALE, circle = null) { NotKnownYet(isOwnServer) }
    val owned = model.owned ?: return null
    val wished = (wine as? ShownWine.Known)?.check?.wished?.takeIf { it.onWishlist }
    return Head(if (owned.bottles > 0) Ground.BLUE else Ground.PALE) {
        // So that nobody reads the answer for another wine than the one in their hand.
        if (!isSure) {
            val probably = stringResource(R.string.probably, wine.name)
            Text(probably, Modifier.padding(bottom = 12.dp), style = MaterialTheme.typography.titleMedium)
        }
        AtHome(owned, wished)
    }
}

/** Bottles on order are not at home yet, so they are no yes. */
@Composable
private fun AtHome(owned: Owned, wished: Wished?) = Column(Modifier.semantics(mergeDescendants = true) { heading() }) {
    val isLow = LocalWindowInfo.current.containerDpSize.height < 480.dp
    Text(stringResource(R.string.home_title), style = MaterialTheme.typography.titleLarge)
    BigWord(
        stringResource(
            when {
                owned.bottles > 0 -> R.string.home_yes
                owned.onOrder > 0 -> R.string.home_not_yet
                else -> R.string.home_no
            },
        ),
        size = if (isLow) 56.dp else 96.dp,
        Modifier.padding(top = 4.dp),
    )
    amount(owned.bottles, owned.onOrder)?.let { MoreWords(it) }
    wished?.let { MoreWords(wishedWords(it)) }
}

@Composable
private fun NotKnownYet(isOwnServer: Boolean) {
    MoreWords(stringResource(if (isOwnServer) R.string.wine_new_own else R.string.wine_new))
}

/** Beside it there is room for the double circle, which no words may lie on. */
@Composable
private fun MoreWords(text: String) {
    Text(text, Modifier.padding(top = 8.dp, end = 96.dp), style = MaterialTheme.typography.headlineSmall)
}

@Composable
private fun wishedWords(wished: Wished): String =
    if (wished.vintages.isEmpty()) stringResource(R.string.wished)
    else stringResource(R.string.wished_years, wished.vintages.joinToString { it.year.toString() })

/** "3 bottles, 1 on order". Null when there is neither. */
@Composable
internal fun amount(bottles: Int, onOrder: Int): String? {
    val atHome = bottles.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.home_bottles, it, it) }
    val coming = onOrder.takeIf { it > 0 }?.let { stringResource(R.string.home_on_order, it) }
    return if (atHome != null && coming != null) stringResource(R.string.home_both, atHome, coming) else atHome ?: coming
}
