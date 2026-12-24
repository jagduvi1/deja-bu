package app.cellarion.scan.find

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import app.cellarion.addon.Label
import app.cellarion.scan.R
import app.cellarion.scan.Screen
import app.cellarion.scan.ui.MainButton
import app.cellarion.scan.ui.Page
import app.cellarion.scan.ui.Title

/** The way without a camera. Typed words go to Cellarion like the text on a label. */
@Composable
fun TypeNameScreen(typed: Screen.TypeName, ask: AskModel, onBack: () -> Unit) {
    val title = stringResource(R.string.type_title)
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    fun lookUp() {
        val words = typed.field.text.trim().toString()
        if (words.isEmpty()) return
        keyboard?.hide()
        ask.ask(Label(listOf(words)))
    }
    LaunchedEffect(Unit) { focus.requestFocus() }

    Page(title, onBack) {
        Title(title)
        Spacer(Modifier.height(24.dp))
        OutlinedTextField(
            typed.field,
            Modifier.fillMaxWidth().focusRequester(focus),
            label = { Text(stringResource(R.string.type_field)) },
            lineLimits = TextFieldLineLimits.SingleLine,
            keyboardOptions = KeyboardOptions(KeyboardCapitalization.Words, imeAction = ImeAction.Search),
            onKeyboardAction = { lookUp() },
        )
        Spacer(Modifier.height(16.dp))
        if (ask.state == Asking.No) {
            MainButton(stringResource(R.string.type_look_up), ::lookUp, enabled = typed.field.text.isNotBlank())
        }
        AskingStatus(ask)
    }
}
