package app.cellarion.scan.settings

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.cellarion.addon.Right
import app.cellarion.scan.AppModel
import app.cellarion.scan.PRIVACY_ADDRESS
import app.cellarion.scan.R
import app.cellarion.scan.connect.ChangeRightsButton
import app.cellarion.scan.connect.RemoveConnection
import app.cellarion.scan.openLink
import app.cellarion.scan.ui.LinkButton
import app.cellarion.scan.ui.Page
import app.cellarion.scan.ui.SmallText
import app.cellarion.scan.ui.Title
import app.cellarion.scan.ui.appName

/** What a member can allow or not. The right to know their name is not here: every app has it. */
private val CHOICES = listOf(Right.WINE_MATCH, Right.WISHLIST_ADD, Right.BOTTLES_ADD, Right.WINE_TELL)

/** Who is connected, what the app may do, and the way out. */
@Composable
fun SettingsScreen(app: AppModel) {
    val title = stringResource(R.string.settings)
    val context = LocalContext.current
    val server = app.servers.current.server.name
    Page(title, onBack = app::back) {
        Title(title)
        Spacer(Modifier.height(20.dp))
        Text(
            app.account.remembered?.let { stringResource(R.string.settings_connected, it.username) }
                ?: stringResource(R.string.settings_connected_someone),
            style = MaterialTheme.typography.titleMedium,
        )
        SmallText(stringResource(R.string.settings_server, server), Modifier.padding(top = 4.dp))
        val (allowed, missing) = CHOICES.partition { it in app.account.rights }
        Rights(stringResource(R.string.settings_may, appName()), allowed, R.drawable.check)
        // A server that is older than this right cannot give it, so it is not called missing: see TellCellarion.
        Rights(stringResource(R.string.settings_may_not, appName()), missing - Right.WINE_TELL, R.drawable.cross)
        Spacer(Modifier.height(12.dp))
        if (!app.isRemoving) ChangeRightsButton(app.connect)
        RemoveConnection(app)
        HorizontalDivider(Modifier.padding(vertical = 20.dp))
        SmallText(stringResource(R.string.settings_photos, server))
        LinkButton(stringResource(R.string.privacy), { context.openLink(PRIVACY_ADDRESS) })
        SmallText(stringResource(R.string.from_the_maker))
        SmallText(stringResource(R.string.settings_version, versionName()), Modifier.padding(top = 4.dp))
    }
}

@Composable
private fun Rights(title: String, rights: List<Right>, icon: Int) {
    if (rights.isEmpty()) return
    Text(title, Modifier.padding(top = 16.dp, bottom = 4.dp), style = MaterialTheme.typography.bodyLarge)
    rights.forEach { right ->
        Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(painterResource(icon), contentDescription = null, Modifier.size(20.dp))
            Spacer(Modifier.width(12.dp))
            Text(words(right), style = MaterialTheme.typography.bodyLarge)
        }
    }
}

@Composable
private fun words(right: Right): String = stringResource(
    when (right) {
        Right.WISHLIST_ADD -> R.string.right_wish
        Right.BOTTLES_ADD -> R.string.right_bottle
        Right.WINE_TELL -> R.string.right_tell
        else -> R.string.right_ask
    },
)

@Composable
private fun versionName(): String {
    val context = LocalContext.current
    return context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
}
