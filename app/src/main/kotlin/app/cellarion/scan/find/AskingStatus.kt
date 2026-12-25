package app.cellarion.scan.find

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.cellarion.addon.Failure
import app.cellarion.addon.Limit
import app.cellarion.scan.R
import app.cellarion.scan.ui.LinkButton
import app.cellarion.scan.ui.MainButton
import app.cellarion.scan.ui.News
import app.cellarion.scan.ui.Working
import app.cellarion.scan.ui.words

/** While Cellarion is asked, and when that did not work. Shows nothing when no question is open. */
@Composable
fun AskingStatus(ask: AskModel, modifier: Modifier = Modifier) {
    val state = ask.state
    if (state == Asking.No) return
    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        when (state) {
            Asking.No -> Unit
            is Asking.Now -> Working(stringResource(if (state.isSlow) R.string.asking_slow else R.string.asking))
            Asking.WaitsForNetwork -> News(stringResource(R.string.asking_waits))
            is Asking.Failed -> {
                News(words(state.why))
                if (state.why.canPass) MainButton(stringResource(R.string.try_again), ask::askAgain)
            }
        }
        LinkButton(stringResource(if (state is Asking.Failed) R.string.sheet_close else R.string.cancel), ask::cancel)
    }
}

/** False when asking the same again now can only fail the same way. */
private val Failure.canPass: Boolean
    get() = when (this) {
        Failure.WineGone, Failure.NotLetIn -> false
        is Failure.LimitReached -> limit != Limit.CALLS_TODAY && limit != Limit.TOLD_WAITING
        else -> true
    }
