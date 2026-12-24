package app.cellarion.scan.connect

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.cellarion.scan.AppModel
import app.cellarion.scan.CELLARION_APP
import app.cellarion.scan.PRIVACY_ADDRESS
import app.cellarion.scan.R
import app.cellarion.scan.openLink
import app.cellarion.scan.ui.LinkButton
import app.cellarion.scan.ui.MainButton
import app.cellarion.scan.ui.News
import app.cellarion.scan.ui.Page
import app.cellarion.scan.ui.SmallText
import app.cellarion.scan.ui.Title
import app.cellarion.scan.ui.Working
import app.cellarion.scan.ui.appName

/** The first screen: what the app is for, and the way to Cellarion's page. */
@Composable
fun ConnectScreen(app: AppModel) {
    val context = LocalContext.current
    val button = stringResource(if (app.servers.isOwn) R.string.own_connect else R.string.connect)
    Page(title = appName(), bottom = { ConnectButton(app.connect, button) }) {
        Spacer(Modifier.height(24.dp))
        Icon(
            painterResource(R.drawable.two_bottles),
            contentDescription = null,
            Modifier.size(width = 45.dp, height = 64.dp),
            tint = MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.height(16.dp))
        Text(
            appName(),
            Modifier.semantics { heading() },
            color = MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.displaySmall,
        )
        Spacer(Modifier.height(8.dp))
        Text(stringResource(R.string.connect_title), style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(24.dp))
        Question(R.drawable.home, stringResource(R.string.connect_question_home))
        Question(R.drawable.star, stringResource(R.string.connect_question_rating))
        Question(R.drawable.glass, stringResource(R.string.connect_question_taste))
        Spacer(Modifier.height(24.dp))
        Text(stringResource(R.string.connect_account), style = MaterialTheme.typography.bodyLarge)
        Spacer(Modifier.height(16.dp))
        SmallText(stringResource(R.string.from_the_maker))
        LinkButton(stringResource(R.string.privacy), onClick = { context.openLink(PRIVACY_ADDRESS) })
        OwnServerLine(app)
    }
}

/** Quiet, because hardly anybody needs it. */
@Composable
private fun OwnServerLine(app: AppModel) {
    if (!app.servers.isOwn) return LinkButton(stringResource(R.string.own_open), app::askForServer)
    FlowRow(verticalArrangement = Arrangement.Center) {
        SmallText(
            stringResource(R.string.own_line, app.servers.current.server.name),
            Modifier.align(Alignment.CenterVertically).padding(end = 4.dp),
        )
        LinkButton(stringResource(R.string.change), app::askForServer, isAfterText = true)
    }
}

@Composable
private fun Question(@DrawableRes icon: Int, text: String) {
    Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(
            painterResource(icon),
            contentDescription = null,
            Modifier.size(24.dp),
            tint = MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.width(12.dp))
        Text(text, style = MaterialTheme.typography.bodyLarge)
    }
}

/** Connected, but the member did not allow the one thing this app cannot do without. */
@Composable
fun AskMissingScreen(app: AppModel) {
    val title = stringResource(R.string.ask_missing_title)
    Page(
        title,
        bottom = {
            if (!app.isRemoving) ConnectButton(app.connect, stringResource(R.string.connect_again))
            RemoveConnection(app)
        },
    ) {
        Spacer(Modifier.height(32.dp))
        Title(title)
        Spacer(Modifier.height(16.dp))
        Text(stringResource(R.string.ask_missing, appName()), style = MaterialTheme.typography.bodyLarge)
    }
}

/** The button that connects, and above it what became of the last try. */
@Composable
fun ConnectButton(connect: ConnectModel, text: String, onPress: () -> Unit = { connect.start() }) {
    val waitsFor = waitsFor(connect.state)
    if (waitsFor != null) return Working(waitsFor)
    (connect.state as? ConnectState.Ready)?.let { ready -> ready.message?.let { News(words(it, ready.otherAddress)) } }
    MainButton(text, onPress)
}

/** For a member who is connected and wants to change what the app may do. That is the same way once more. */
@Composable
fun ChangeRightsButton(connect: ConnectModel) {
    waitsFor(connect.state)?.let { return Working(it, Modifier.padding(vertical = 12.dp)) }
    val ready = connect.state as? ConnectState.Ready
    when (val message = ready?.message) {
        null -> Unit
        // The old connection is still there: "Not connected" would be wrong.
        ConnectMessage.NO_ANSWER, ConnectMessage.DECLINED, ConnectMessage.TOO_LATE ->
            News(stringResource(R.string.connect_nothing_changed))
        else -> News(words(message, ready.otherAddress))
    }
    LinkButton(stringResource(R.string.connect_change_rights), { connect.start() })
}

/** Null when there is something to press. */
@Composable
private fun waitsFor(state: ConnectState): String? = when (state) {
    ConnectState.Opening, is ConnectState.OpenPage -> stringResource(R.string.connect_opening)
    ConnectState.Looking -> stringResource(R.string.own_looking)
    ConnectState.Finishing -> stringResource(R.string.connecting)
    is ConnectState.Ready, ConnectState.InBrowser -> null
}

@Composable
private fun words(message: ConnectMessage, otherAddress: String?): String = when (message) {
    ConnectMessage.NO_ANSWER -> stringResource(R.string.connect_no_answer)
    ConnectMessage.DECLINED -> stringResource(R.string.connect_declined)
    ConnectMessage.TOO_LATE -> stringResource(R.string.connect_too_late)
    ConnectMessage.NO_NETWORK -> stringResource(R.string.connect_no_network)
    ConnectMessage.NO_BROWSER -> stringResource(R.string.connect_no_browser)
    ConnectMessage.NOT_NOW -> stringResource(R.string.connect_not_now, appName())
    ConnectMessage.NOT_REGISTERED -> stringResource(R.string.connect_not_registered, appName(), CELLARION_APP.name)
    ConnectMessage.SERVER_NO_ANSWER -> stringResource(R.string.own_no_answer)
    ConnectMessage.SERVER_NOT_TRUSTED -> stringResource(R.string.own_not_trusted)
    ConnectMessage.SERVER_NOT_CELLARION -> stringResource(R.string.own_not_cellarion)
    ConnectMessage.SERVER_OTHER_ADDRESS -> stringResource(R.string.own_other_address, otherAddress.orEmpty())
    ConnectMessage.SERVER_ADD_ONS_OFF -> stringResource(R.string.own_add_ons_off)
    ConnectMessage.SERVER_TOO_OLD -> stringResource(R.string.own_too_old)
    ConnectMessage.ENDED -> stringResource(R.string.connection_ended)
    ConnectMessage.REMOVED -> stringResource(R.string.connection_removed)
    ConnectMessage.REMOVED_ONLY_HERE -> stringResource(R.string.connection_removed_here, appName())
}
