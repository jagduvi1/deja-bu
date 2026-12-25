package app.cellarion.scan.wine

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.cellarion.addon.Cellar
import app.cellarion.addon.Reply
import app.cellarion.addon.Vintage
import app.cellarion.scan.R
import app.cellarion.scan.openLink
import app.cellarion.scan.ui.LinkButton
import app.cellarion.scan.ui.MainButton
import app.cellarion.scan.ui.News
import app.cellarion.scan.ui.RadioLine
import app.cellarion.scan.ui.SecondButton
import app.cellarion.scan.ui.Sheet
import app.cellarion.scan.ui.SheetTitle
import app.cellarion.scan.ui.SmallText
import app.cellarion.scan.ui.Working
import app.cellarion.scan.ui.words

/** One bottle into one cellar. Only the cellar has to be chosen, and mostly it is chosen already. */
@Composable
fun AddBottleSheet(
    model: AddBottleModel,
    wineName: String,
    year: Vintage?,
    cellarionAddress: String,
    onChangeYear: () -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val cellars = model.cellars
    Sheet(onClose) {
        when {
            model.added > 0 && model.chosen != null -> Added(model, year, onClose)
            cellars == null -> Working(stringResource(R.string.sheet_cellars_loading))
            cellars is Reply.Failed -> {
                News(words(cellars.why))
                MainButton(stringResource(R.string.try_again), model::load)
            }
            cellars is Reply.Ok && cellars.value.isEmpty() -> {
                News(stringResource(R.string.sheet_no_cellar))
                MainButton(stringResource(R.string.open_cellarion), { context.openLink(cellarionAddress) })
            }
            cellars is Reply.Ok -> Form(model, cellars.value, wineName, year, onChangeYear)
        }
    }
}

@Composable
private fun Form(
    model: AddBottleModel,
    cellars: List<Cellar>,
    wineName: String,
    year: Vintage?,
    onChangeYear: () -> Unit,
) {
    SheetTitle(stringResource(R.string.sheet_title))
    Column {
        Text(wineName, style = MaterialTheme.typography.bodyLarge)
        YearLine(year, onChangeYear, isEnabled = !model.isLocked)
    }
    if (cellars.size == 1) {
        Column {
            Text(stringResource(R.string.sheet_one_cellar, cellars[0].name), style = MaterialTheme.typography.bodyLarge)
            noteOn(cellars[0])?.let { SmallText(it) }
        }
    } else {
        CellarChoice(model, cellars)
    }
    model.currency?.let { PriceField(model, it) }
    (model.state as? AddState.Failed)?.let { News(addWords(it)) }
    MainButton(buttonWords(model, R.string.sheet_add), { model.add(year) }, enabled = model.state != AddState.Sending)
}

@Composable
private fun CellarChoice(model: AddBottleModel, cellars: List<Cellar>) {
    Column(Modifier.selectableGroup()) {
        SmallText(stringResource(R.string.sheet_cellar), Modifier.padding(bottom = 8.dp))
        cellars.forEach { cellar ->
            RadioLine(cellar.name, cellar == model.chosen, isEnabled = !model.isLocked, noteOn(cellar)) {
                model.choose(cellar)
            }
        }
        if (model.isCellarMissing) {
            News(stringResource(R.string.sheet_choose_cellar), color = MaterialTheme.colorScheme.error)
        }
    }
}

/** Two cellars can have the same name when one of them is somebody else's. */
@Composable
private fun noteOn(cellar: Cellar): String? = if (cellar.isShared) stringResource(R.string.sheet_shared) else null

@Composable
private fun PriceField(model: AddBottleModel, currency: String) {
    OutlinedTextField(
        model.price,
        model::changePrice,
        Modifier.fillMaxWidth(),
        enabled = !model.isLocked,
        label = { Text(stringResource(R.string.sheet_price, currency)) },
        supportingText = {
            Text(stringResource(if (model.isPriceWrong) R.string.sheet_price_wrong else R.string.sheet_price_help))
        },
        isError = model.isPriceWrong,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
    )
}

/** People buy more than one bottle of a wine they like, so the next one is one press away. */
@Composable
private fun Added(model: AddBottleModel, year: Vintage?, onClose: () -> Unit) {
    val cellar = model.chosen?.name.orEmpty()
    News(
        if (model.added == 1) stringResource(R.string.sheet_done, cellar)
        else pluralStringResource(R.plurals.sheet_done_more, model.added, model.added, cellar),
        style = MaterialTheme.typography.titleLarge,
    )
    SmallText(stringResource(R.string.sheet_undo))
    (model.state as? AddState.Failed)?.let { News(addWords(it)) }
    SecondButton(
        buttonWords(model, R.string.sheet_one_more), { model.add(year) }, enabled = model.state != AddState.Sending,
    )
    LinkButton(stringResource(R.string.sheet_close), onClose)
}

@Composable
private fun buttonWords(model: AddBottleModel, @StringRes usual: Int): String = stringResource(
    when {
        model.state == AddState.Sending -> R.string.adding
        model.isLocked -> R.string.try_again
        else -> usual
    },
)
