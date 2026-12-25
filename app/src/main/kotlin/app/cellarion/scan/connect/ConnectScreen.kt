package app.cellarion.scan.connect

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import app.cellarion.scan.PRIVACY_ADDRESS
import app.cellarion.scan.R
import app.cellarion.scan.openLink
import app.cellarion.scan.ui.Ground
import app.cellarion.scan.ui.Head
import app.cellarion.scan.ui.LinkButton
import app.cellarion.scan.ui.MainButton
import app.cellarion.scan.ui.News
import app.cellarion.scan.ui.Page
import app.cellarion.scan.ui.Rule
import app.cellarion.scan.ui.SmallText
import app.cellarion.scan.ui.Title
import app.cellarion.scan.ui.Working
import app.cellarion.scan.ui.appName

/** The first screen: what the app is for, and the way to Cellarion's page. */
@Composable
fun ConnectScreen(app: AppModel) {
    val context = LocalContext.current
    val button = stringResource(if (app.servers.isOwn) R.string.own_connect else R.string.connect)
    Page(title = appName(), head = Head(Ground.BLUE, 300.dp) { Name() }, bottom = { ConnectButton(app.connect, button) }) {
        Text(stringResource(R.string.connect_question_home), Modifier.padding(bottom = 12.dp), style = question())
        Rule()
        Text(stringResource(R.string.connect_question_rating), Modifier.padding(vertical = 12.dp), style = question())
        Rule()
        Text(stringResource(R.string.connect_question_taste), Modifier.padding(vertical = 12.dp), style = question())
        Spacer(Modifier.height(8.dp))
        Text(stringResource(R.string.connect_account), style = MaterialTheme.typography.bodyLarge)
        Spacer(Modifier.height(16.dp))
        SmallText(stringResource(R.string.from_the_maker))
        LinkButton(stringResource(R.string.privacy), onClick = { context.openLink(PRIVACY_ADDRESS) })
        if (app.ai.hasKey) {
            SmallText(stringResource(R.string.ai_still_here), Modifier.padding(top = 12.dp))
            LinkButton(stringResource(R.string.ai_remove), app::removeKeptKey)
        }
        OwnServerLine(app)
    }
}

@Composable
private fun question() = MaterialTheme.typography.titleMedium

@Composable
private fun Name() {
    Image(painterResource(R.drawable.two_bottles_on_blue), contentDescription = null, Modifier.size(59.dp, 96.dp))
    Text(
        appName(),
        Modifier.padding(top = 36.dp).semantics { heading() },
        style = MaterialTheme.typography.displayMedium,
    )
    Text(stringResource(R.string.connect_title), Modifier.padding(top = 4.dp), style = MaterialTheme.typography.titleLarge)
}

/** Quiet, because hardly anybody needs it. */
@Composable
private fun OwnServerLine(app: AppModel) {
    if (!app.servers.isOwn) return LinkButton(stringResource(R.string.own_open), app::askForServer)
    LineToChange(stringResource(R.string.own_line, app.servers.current.server.name), app::askForServer)
}

@Composable
private fun LineToChange(text: String, onChange: () -> Unit) {
    FlowRow(verticalArrangement = Arrangement.Center) {
        SmallText(text, Modifier.align(Alignment.CenterVertically).padding(end = 4.dp))
        LinkButton(stringResource(R.string.change), onChange, isAfterText = true)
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
    ConnectMessage.SERVER_NO_ANSWER -> stringResource(R.string.own_no_answer)
    ConnectMessage.SERVER_NOT_TRUSTED -> stringResource(R.string.own_not_trusted)
    ConnectMessage.SERVER_NOT_CELLARION -> stringResource(R.string.own_not_cellarion)
    ConnectMessage.SERVER_OTHER_ADDRESS -> stringResource(R.string.own_other_address, otherAddress.orEmpty())
    ConnectMessage.SERVER_TOO_OLD -> stringResource(R.string.own_too_old)
    ConnectMessage.SERVER_ADD_ONS_OFF -> stringResource(R.string.own_add_ons_off)
    ConnectMessage.ENDED -> stringResource(R.string.connection_ended)
    ConnectMessage.REMOVED -> stringResource(R.string.connection_removed)
    ConnectMessage.REMOVED_ONLY_HERE -> stringResource(R.string.connection_removed_here, appName())
}
