package app.cellarion.scan.wine

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.cellarion.addon.Right
import app.cellarion.scan.AppModel
import app.cellarion.scan.R
import app.cellarion.scan.connect.ChangeRightsButton
import app.cellarion.scan.mayHaveWorked
import app.cellarion.scan.ui.MainButton
import app.cellarion.scan.ui.News
import app.cellarion.scan.ui.SecondButton
import app.cellarion.scan.ui.SmallText
import app.cellarion.scan.ui.appName
import app.cellarion.scan.ui.words

/** The two ways to keep a wine. What the member did not allow is said in words, and can be changed here. */
@Composable
fun AddBar(app: AppModel, model: WineModel) {
    val mayWish = Right.WISHLIST_ADD in app.account.rights
    // Only a wine Cellarion knows goes into a cellar from here. A new one goes on the wishlist, where it is checked.
    val isKnown = model.wine is ShownWine.Known
    val mayAddBottles = Right.BOTTLES_ADD in app.account.rights

    WishNews(model.wish)
    val notAllowed = when {
        !mayWish && !mayAddBottles -> R.string.add_not_allowed
        !mayWish -> R.string.wish_not_allowed
        !mayAddBottles && isKnown -> R.string.bottle_not_allowed
        else -> null
    }
    if (notAllowed != null) {
        SmallText(stringResource(notAllowed, appName()))
        ChangeRightsButton(app.connect)
    }
    Buttons(
        first = if (mayWish) ({ modifier -> WishButton(model, modifier) }) else null,
        second = if (isKnown && mayAddBottles) {
            { modifier -> MainButton(stringResource(R.string.bottle_add), model::openSheet, modifier) }
        } else {
            null
        },
    )
}

/** Beside each other, or under each other when the member's letters are large or the phone is narrow. */
@Composable
private fun Buttons(first: (@Composable (Modifier) -> Unit)?, second: (@Composable (Modifier) -> Unit)?) {
    val width = LocalWindowInfo.current.containerDpSize.width
    val fitsInARow = width / LocalDensity.current.fontScale >= 340.dp
    if (fitsInARow && first != null && second != null) {
        // Of the same height, also when the words of one need two lines.
        Row(Modifier.height(IntrinsicSize.Max), Arrangement.spacedBy(12.dp)) {
            first(Modifier.weight(1f).fillMaxHeight())
            second(Modifier.weight(1f).fillMaxHeight())
        }
    } else {
        second?.invoke(Modifier)
        first?.invoke(Modifier)
    }
}

@Composable
private fun WishButton(model: WineModel, modifier: Modifier) {
    when (model.wish) {
        AddState.NotYet -> SecondButton(stringResource(R.string.wish_add), model::addToWishlist, modifier)
        AddState.Sending -> SecondButton(stringResource(R.string.adding), {}, modifier, enabled = false)
        is AddState.Failed -> SecondButton(stringResource(R.string.try_again), model::addToWishlist, modifier)
        is AddState.Done -> Row(
            modifier.fillMaxWidth().heightIn(min = 56.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painterResource(R.drawable.check),
                contentDescription = null,
                Modifier.size(20.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
            News(stringResource(R.string.wish_done), style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun WishNews(wish: AddState) {
    when (wish) {
        is AddState.Failed -> News(addWords(wish))
        is AddState.Done -> if (wish.wine?.waitsForCheck == true) SmallText(stringResource(R.string.wish_done_new))
        else -> Unit
    }
}

/** After a lost answer the member must know that pressing again is safe. */
@Composable
fun addWords(failed: AddState.Failed): String =
    if (failed.why.mayHaveWorked) stringResource(R.string.add_no_answer) else words(failed.why)
