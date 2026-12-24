package app.cellarion.scan.wine

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.cellarion.addon.Vintage
import app.cellarion.scan.R
import app.cellarion.scan.ui.LinkButton
import app.cellarion.scan.ui.MainButton
import app.cellarion.scan.ui.RadioLine
import app.cellarion.scan.ui.Sheet
import app.cellarion.scan.ui.SheetTitle
import java.time.LocalDate

/** The year in the member's hand, and a way to correct it. A phone does not always read it. */
@Composable
fun YearLine(year: Vintage?, onChange: () -> Unit, isEnabled: Boolean = true) {
    FlowRow(verticalArrangement = Arrangement.Center) {
        Text(
            stringResource(R.string.year, words(year)),
            Modifier.align(Alignment.CenterVertically).padding(end = 4.dp),
            style = MaterialTheme.typography.titleMedium,
        )
        val button = if (year == null) R.string.year_add else R.string.change
        LinkButton(stringResource(button), onChange, isEnabled = isEnabled, isAfterText = true)
    }
}

@Composable
private fun words(year: Vintage?): String = when (year) {
    is Vintage.Year -> year.year.toString()
    Vintage.NonVintage -> stringResource(R.string.year_none)
    Vintage.Unknown, null -> stringResource(R.string.year_unknown)
}

@Composable
fun YearSheet(before: Vintage?, onChosen: (Vintage) -> Unit, onClose: () -> Unit) {
    val form = remember { YearForm(before, LocalDate.now().year) }
    Sheet(onClose) {
        SheetTitle(stringResource(R.string.year_title))
        OutlinedTextField(
            form.digits,
            form::type,
            Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.year_field)) },
            supportingText = if (form.isWrong) ({ Text(stringResource(R.string.year_wrong)) }) else null,
            isError = form.isWrong,
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        )
        Column(Modifier.selectableGroup()) {
            RadioLine(stringResource(R.string.year_choice_none), form.other == Vintage.NonVintage) {
                form.choose(Vintage.NonVintage)
            }
            RadioLine(stringResource(R.string.year_choice_unknown), form.other == Vintage.Unknown) {
                form.choose(Vintage.Unknown)
            }
        }
        MainButton(stringResource(R.string.ok), { form.result()?.let(onChosen) })
    }
}
