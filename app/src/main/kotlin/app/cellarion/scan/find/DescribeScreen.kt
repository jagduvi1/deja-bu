package app.cellarion.scan.find

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import app.cellarion.addon.WineType
import app.cellarion.scan.AppModel
import app.cellarion.scan.R
import app.cellarion.scan.ai.CostOfTheAi
import app.cellarion.scan.ui.MainButton
import app.cellarion.scan.ui.Page
import app.cellarion.scan.ui.SmallText
import app.cellarion.scan.ui.Title
import app.cellarion.scan.ui.words

/** For a wine that Cellarion does not know: it can still say how close such a wine is to the member's taste. */
@Composable
fun DescribeScreen(app: AppModel, form: DescribeForm) {
    val title = stringResource(R.string.describe_title)
    val button = stringResource(if (app.servers.isOwn) R.string.describe_ask_own else R.string.describe_ask)
    Page(title, app::back) {
        Title(title)
        Spacer(Modifier.height(16.dp))
        if (form.lines.isNotEmpty()) LinesOfTheLabel(form)
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            WordsField(form.producer, { form.producer = it }, stringResource(R.string.describe_producer))
            WordsField(
                form.name, { form.name = it }, stringResource(R.string.describe_name),
                problem = if (form.isNameMissing) stringResource(R.string.describe_name_missing) else null,
            )
            CountryField(form)
        }
        SmallText(stringResource(R.string.describe_type), Modifier.padding(top = 16.dp))
        TypeChoice(form.type) { form.type = it }
        Spacer(Modifier.height(16.dp))
        if (app.ask.state == Asking.No) MainButton(button, { form.toWine()?.let(app.ask::ask) })
        AskingStatus(app.ask)
        CostOfTheAi(app.aiUse, Modifier.padding(top = 24.dp))
    }
}

@Composable
private fun LinesOfTheLabel(form: DescribeForm) {
    val what = if (form.isProducerNext) R.string.describe_lines_producer else R.string.describe_lines_name
    SmallText(stringResource(what))
    FlowRow(Modifier.padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        form.lines.forEach { line -> SuggestionChip({ form.tap(line) }, label = { Text(line) }, border = chipEdge()) }
    }
}

@Composable
private fun WordsField(text: String, onChange: (String) -> Unit, label: String, problem: String? = null) {
    OutlinedTextField(
        text,
        onChange,
        Modifier.fillMaxWidth(),
        label = { Text(label) },
        supportingText = problem?.let { { Text(it) } },
        isError = problem != null,
        singleLine = true,
        keyboardOptions = KeyboardOptions(KeyboardCapitalization.Words, imeAction = ImeAction.Next),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CountryField(form: DescribeForm) {
    val language = LocalConfiguration.current.locales[0]
    val countries = remember(language) { WineCountry.sortedIn(language) }
    var isOpen by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(isOpen, onExpandedChange = { isOpen = it }) {
        OutlinedTextField(
            form.country?.nameIn(language).orEmpty(),
            onValueChange = {},
            Modifier.fillMaxWidth().menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
            readOnly = true,
            label = { Text(stringResource(R.string.describe_country)) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(isOpen) },
            supportingText = if (form.isCountryMissing) {
                { Text(stringResource(R.string.describe_country_missing)) }
            } else {
                null
            },
            isError = form.isCountryMissing,
            singleLine = true,
        )
        ExposedDropdownMenu(isOpen, onDismissRequest = { isOpen = false }) {
            countries.forEachIndexed { index, country ->
                if (index == WineCountry.COMMON.size) HorizontalDivider()
                DropdownMenuItem(
                    text = { Text(country.nameIn(language)) },
                    onClick = {
                        form.country = country
                        isOpen = false
                    },
                )
            }
        }
    }
}

@Composable
private fun TypeChoice(chosen: WineType?, onChoose: (WineType) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        WineType.entries.forEach { type ->
            val isChosen = type == chosen
            FilterChip(
                isChosen,
                { onChoose(type) },
                label = { Text(words(type)) },
                leadingIcon = if (isChosen) ({ ChosenMark() }) else null,
                border = if (isChosen) null else chipEdge(),
            )
        }
    }
}

/** The usual line around a chip is too faint for many people. */
@Composable
private fun chipEdge() = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)

/** Not everybody sees that one chip has another colour. */
@Composable
private fun ChosenMark() = Icon(painterResource(R.drawable.check), contentDescription = null, Modifier.size(18.dp))
