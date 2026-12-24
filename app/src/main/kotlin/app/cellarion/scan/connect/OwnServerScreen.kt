package app.cellarion.scan.connect

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.cellarion.scan.AppModel
import app.cellarion.scan.R
import app.cellarion.scan.ui.LinkButton
import app.cellarion.scan.ui.Page
import app.cellarion.scan.ui.Title

/** For a member who runs Cellarion themselves: where it is, and the id this app has there. */
@Composable
fun OwnServerScreen(app: AppModel, form: OwnServerForm) {
    val title = stringResource(R.string.own_title)
    Page(
        title,
        onBack = app::back,
        bottom = {
            ConnectButton(app.connect, stringResource(R.string.own_connect)) {
                form.toServer()?.let(app.connect::start)
            }
        },
    ) {
        Title(title)
        Spacer(Modifier.height(16.dp))
        Text(stringResource(R.string.own_what), style = MaterialTheme.typography.bodyLarge)
        Spacer(Modifier.height(24.dp))
        PlainField(
            form.address,
            stringResource(R.string.own_address),
            help = stringResource(
                when {
                    form.isAddressWrong -> R.string.own_address_wrong
                    form.needsHttps -> R.string.own_address_https
                    form.isNotEncrypted -> R.string.own_address_plain
                    else -> R.string.own_address_help
                },
            ),
            isWrong = form.isAddressWrong || form.needsHttps,
        )
        Spacer(Modifier.height(16.dp))
        PlainField(
            form.clientId,
            stringResource(R.string.own_id),
            help = stringResource(if (form.isIdMissing) R.string.own_id_missing else R.string.own_id_help),
            isWrong = form.isIdMissing,
        )
        if (app.servers.isOwn) {
            Spacer(Modifier.height(8.dp))
            LinkButton(stringResource(R.string.own_use_usual, app.servers.usualName), app::useUsualServer)
        }
    }
}

/** For text that is not a language: the keyboard corrects nothing and begins no word with a capital letter. */
@Composable
private fun PlainField(field: TextFieldState, label: String, help: String, isWrong: Boolean) {
    OutlinedTextField(
        field,
        Modifier.fillMaxWidth(),
        label = { Text(label) },
        supportingText = { Text(help) },
        isError = isWrong,
        lineLimits = TextFieldLineLimits.SingleLine,
        keyboardOptions = KeyboardOptions(
            KeyboardCapitalization.None, autoCorrectEnabled = false, keyboardType = KeyboardType.Uri,
        ),
    )
}
