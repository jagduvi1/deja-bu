package app.cellarion.scan.wine

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.cellarion.addon.Failure
import app.cellarion.addon.Right
import app.cellarion.scan.AppModel
import app.cellarion.scan.R
import app.cellarion.scan.connect.ChangeRightsButton
import app.cellarion.scan.find.Asking
import app.cellarion.scan.find.AskingStatus
import app.cellarion.scan.mayHaveWorked
import app.cellarion.scan.ui.LinkButton
import app.cellarion.scan.ui.News
import app.cellarion.scan.ui.Working
import app.cellarion.scan.ui.words

/**
 * For a member who only looked at a wine that Cellarion does not know. It is quieter than the buttons that keep the
 * wine, because those bring it to be checked as well.
 *
 * Whether the right to do this is missing is only said after a press. A server that is older than the right cannot give
 * it, and nothing but its answer tells it from one where the member can still allow it.
 */
@Composable
fun TellCellarion(app: AppModel, model: TellModel) = Column(Modifier.padding(top = 16.dp)) {
    val mayTell = Right.WINE_TELL in app.account.rights
    val why = (model.state as? AddState.Failed)?.why
    when {
        // It knows the wine after all, and says what the member has of it.
        app.ask.state != Asking.No -> AskingStatus(app.ask)
        model.state == AddState.Sending -> Working(stringResource(R.string.tell_sending))
        model.state is AddState.Done -> News(stringResource(R.string.tell_done))
        !mayTell && why is Failure.RightMissing -> {
            News(words(why))
            ChangeRightsButton(app.connect)
        }
        !mayTell && why == Failure.AddOnsOff -> News(stringResource(R.string.tell_too_old))
        else -> {
            // The member has allowed it since.
            if (why != null && why !is Failure.RightMissing) News(tellWords(why))
            LinkButton(stringResource(R.string.tell), model::tell)
        }
    }
}
