package app.cellarion.scan.connect

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.cellarion.scan.AppModel
import app.cellarion.scan.R
import app.cellarion.scan.ui.CheckLine
import app.cellarion.scan.ui.LinkButton
import app.cellarion.scan.ui.Working
import app.cellarion.scan.ui.appName

/** The way out. It asks first: what the app knows on this phone is deleted. */
@Composable
fun RemoveConnection(app: AppModel) {
    var isAsking by rememberSaveable { mutableStateOf(false) }
    if (app.isRemoving) {
        Working(stringResource(R.string.settings_removing), Modifier.padding(vertical = 16.dp))
        return
    }
    LinkButton(stringResource(R.string.settings_remove), { isAsking = true })
    if (isAsking) {
        RemoveDialog(
            isOwnServer = app.servers.isOwn,
            onRemove = { keepServer ->
                isAsking = false
                app.removeConnection(keepServer)
            },
            onKeep = { isAsking = false },
        )
    }
}

@Composable
private fun RemoveDialog(isOwnServer: Boolean, onRemove: (keepServer: Boolean) -> Unit, onKeep: () -> Unit) {
    var keepServer by rememberSaveable { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onKeep,
        confirmButton = {
            TextButton({ onRemove(keepServer) }) { Text(stringResource(R.string.settings_remove_yes)) }
        },
        dismissButton = { TextButton(onKeep) { Text(stringResource(R.string.settings_remove_no)) } },
        title = { Text(stringResource(R.string.settings_remove_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.settings_remove_what, appName()))
                if (isOwnServer) CheckLine(stringResource(R.string.own_keep), keepServer) { keepServer = it }
            }
        },
    )
}
