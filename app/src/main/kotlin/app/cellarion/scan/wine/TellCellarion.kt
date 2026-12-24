package app.cellarion.scan.wine

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.cellarion.addon.Failure
import app.cellarion.addon.LabelPhoto
import app.cellarion.addon.Right
import app.cellarion.scan.AppModel
import app.cellarion.scan.R
import app.cellarion.scan.camera.CameraStatus
import app.cellarion.scan.connect.ChangeRightsButton
import app.cellarion.scan.find.Asking
import app.cellarion.scan.find.AskingStatus
import app.cellarion.scan.mayHaveWorked
import app.cellarion.scan.ui.CheckLine
import app.cellarion.scan.ui.LinkButton
import app.cellarion.scan.ui.News
import app.cellarion.scan.ui.SmallText
import app.cellarion.scan.ui.Working
import app.cellarion.scan.ui.words
import app.cellarion.scan.unpacked

/**
 * For a member who only looked at a wine that Cellarion does not know. It is quieter than the buttons that keep the
 * wine, because those bring it to be checked as well.
 *
 * Whether the right to do this is missing is only said after a press. A server that is older than the right cannot give
 * it, and nothing but its answer tells it from one where the member can still allow it.
 */
@Composable
fun TellCellarion(app: AppModel, model: TellModel) {
    // The page begins at its top when the member comes back from the camera, and with large letters this is below it.
    val place = remember { BringIntoViewRequester() }
    LaunchedEffect(model.photo) { if (model.photo != null) place.bringIntoView() }
    Column(Modifier.padding(top = 16.dp).bringIntoViewRequester(place)) { ButtonAndNews(app, model) }
}

@Composable
private fun ButtonAndNews(app: AppModel, model: TellModel) {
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
        !mayTell && why == Failure.AddOnsOff && app.servers.isOwn -> News(stringResource(R.string.tell_too_old))
        else -> {
            // The member has allowed it since.
            if (why != null && why !is Failure.RightMissing) News(tellWords(why))
            LinkButton(stringResource(R.string.tell), model::tell)
            if (mayTell) PhotoToAdd(app, model)
        }
    }
}

@Composable
private fun tellWords(why: Failure): String =
    if (why.mayHaveWorked) stringResource(R.string.tell_no_answer) else words(why)

/** A choice of its own each time, and off at first. What is shown is what is sent. */
@Composable
private fun PhotoToAdd(app: AppModel, model: TellModel) {
    val camera by app.camera.status.collectAsStateWithLifecycle()
    val photo = model.photo
    when {
        photo != null -> Row(verticalAlignment = Alignment.CenterVertically) {
            SmallPhoto(photo)
            Column(Modifier.padding(start = 28.dp)) {
                LinkButton(stringResource(R.string.tell_photo_again), { app.photoToSend(model) })
                LinkButton(stringResource(R.string.tell_photo_none), { model.photo = null })
            }
        }
        camera == CameraStatus.NONE -> return
        else -> CheckLine(stringResource(R.string.tell_photo), isOn = false) { app.photoToSend(model) }
    }
    SmallText(stringResource(R.string.tell_photo_why), Modifier.padding(top = 8.dp))
}

@Composable
private fun SmallPhoto(photo: LabelPhoto) {
    val picture = remember(photo) { unpacked(photo.jpeg) } ?: return
    val words = stringResource(R.string.tell_photo_yours)
    Image(picture, words, Modifier.sizeIn(maxWidth = 140.dp, maxHeight = 140.dp).clip(MaterialTheme.shapes.small))
}
