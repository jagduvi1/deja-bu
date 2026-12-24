package app.cellarion.scan.connect

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.cellarion.scan.AppModel
import app.cellarion.scan.R
import app.cellarion.scan.ui.LinkButton
import app.cellarion.scan.ui.Page
import app.cellarion.scan.ui.Title

/** For a member who runs Cellarion themselves: where it is. */
@Composable
fun OwnServerScreen(app: AppModel, form: OwnServerForm) {
    val title = stringResource(R.string.own_title)
    val keyboard = LocalSoftwareKeyboardController.current
    fun connect() {
        val server = form.toServer() ?: return
        keyboard?.hide()
        app.connect.start(server)
    }
    Page(
        title,
        onBack = app::back,
        bottom = { ConnectButton(app.connect, stringResource(R.string.own_connect), ::connect) },
    ) {
        Title(title)
        Spacer(Modifier.height(16.dp))
        Text(stringResource(R.string.own_what), style = MaterialTheme.typography.bodyLarge)
        Spacer(Modifier.height(24.dp))
        AddressField(form, onEnter = ::connect)
        if (app.servers.isOwn) {
            Spacer(Modifier.height(8.dp))
            LinkButton(stringResource(R.string.own_use_usual, app.servers.usualName), app::useUsualServer)
        }
    }
}

/** An address is not a language: the keyboard corrects nothing and begins no word with a capital letter. */
@Composable
private fun AddressField(form: OwnServerForm, onEnter: () -> Unit) {
    val help = when {
        form.isAddressWrong -> R.string.own_address_wrong
        form.needsHttps -> R.string.own_address_https
        form.isNotEncrypted -> R.string.own_address_plain
        else -> R.string.own_address_help
    }
    OutlinedTextField(
        form.address,
        Modifier.fillMaxWidth(),
        label = { Text(stringResource(R.string.own_address)) },
        supportingText = { Text(stringResource(help)) },
        isError = form.isAddressWrong || form.needsHttps,
        lineLimits = TextFieldLineLimits.SingleLine,
        keyboardOptions = KeyboardOptions(
            KeyboardCapitalization.None, autoCorrectEnabled = false, KeyboardType.Uri, ImeAction.Go,
        ),
        onKeyboardAction = { onEnter() },
    )
}
