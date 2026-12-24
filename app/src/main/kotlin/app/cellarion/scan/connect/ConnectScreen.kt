package app.cellarion.scan.connect

import androidx.annotation.DrawableRes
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
fun ConnectScreen(connect: ConnectModel) {
    val context = LocalContext.current
    Page(title = appName(), bottom = { ConnectButton(connect, stringResource(R.string.connect)) }) {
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
        SmallText(stringResource(R.string.not_by_cellarion, appName()))
        LinkButton(stringResource(R.string.privacy), onClick = { context.openLink(PRIVACY_ADDRESS) })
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
fun AskMissingScreen(connect: ConnectModel, isRemoving: Boolean, onRemove: () -> Unit) {
    val title = stringResource(R.string.ask_missing_title)
    Page(
        title,
        bottom = {
            if (isRemoving) {
                Working(stringResource(R.string.settings_removing))
            } else {
                ConnectButton(connect, stringResource(R.string.connect_again))
                LinkButton(stringResource(R.string.settings_remove), onRemove)
            }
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
private fun ConnectButton(connect: ConnectModel, text: String) {
    if (connect.state == ConnectState.Finishing) {
        Working(stringResource(R.string.connecting))
    } else {
        messageOf(connect)?.let { News(words(it)) }
        MainButton(text, connect::start)
    }
}

/** For a member who is connected and wants to change what the app may do. That is the same way once more. */
@Composable
fun ChangeRightsButton(connect: ConnectModel) {
    if (connect.state == ConnectState.Finishing) {
        Working(stringResource(R.string.connecting), Modifier.padding(vertical = 12.dp))
        return
    }
    when (val message = messageOf(connect)) {
        null -> Unit
        ConnectMessage.NO_NETWORK, ConnectMessage.NO_BROWSER, ConnectMessage.NOT_NOW -> News(words(message))
        // The old connection is still there: "Not connected" would be wrong.
        else -> News(stringResource(R.string.connect_nothing_changed))
    }
    LinkButton(stringResource(R.string.connect_change_rights), connect::start)
}

private fun messageOf(connect: ConnectModel) = (connect.state as? ConnectState.Ready)?.message

@Composable
private fun words(message: ConnectMessage): String = when (message) {
    ConnectMessage.NO_ANSWER -> stringResource(R.string.connect_no_answer)
    ConnectMessage.DECLINED -> stringResource(R.string.connect_declined)
    ConnectMessage.TOO_LATE -> stringResource(R.string.connect_too_late)
    ConnectMessage.NO_NETWORK -> stringResource(R.string.connect_no_network)
    ConnectMessage.NO_BROWSER -> stringResource(R.string.connect_no_browser)
    ConnectMessage.NOT_NOW -> stringResource(R.string.connect_not_now, appName())
    ConnectMessage.ENDED -> stringResource(R.string.connection_ended)
    ConnectMessage.REMOVED -> stringResource(R.string.connection_removed)
    ConnectMessage.REMOVED_ONLY_HERE -> stringResource(R.string.connection_removed_here, appName())
}
