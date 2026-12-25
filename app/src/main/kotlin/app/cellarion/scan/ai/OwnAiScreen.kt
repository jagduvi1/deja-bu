package app.cellarion.scan.ai

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.cellarion.ai.AiTrouble
import app.cellarion.ai.Provider
import app.cellarion.scan.R
import app.cellarion.scan.openLink
import app.cellarion.scan.ui.Fact
import app.cellarion.scan.ui.LinkButton
import app.cellarion.scan.ui.MainButton
import app.cellarion.scan.ui.News
import app.cellarion.scan.ui.Page
import app.cellarion.scan.ui.RadioLine
import app.cellarion.scan.ui.Rule
import app.cellarion.scan.ui.Sheet
import app.cellarion.scan.ui.SheetTitle
import app.cellarion.scan.ui.SmallText
import app.cellarion.scan.ui.Title
import app.cellarion.scan.ui.Working

/** For a member who has a key of their own for an AI. The app works without, and says so first. */
@Composable
fun OwnAiScreen(model: OwnAiModel, onBack: () -> Unit) {
    val title = stringResource(R.string.ai_title)
    var isChoosingProvider by rememberSaveable { mutableStateOf(false) }
    Page(title, onBack, bottom = { TryButton(model) }) {
        Title(title)
        Text(
            stringResource(R.string.ai_what),
            Modifier.padding(top = 12.dp, bottom = 20.dp),
            style = MaterialTheme.typography.bodyLarge,
        )
        Changeable(stringResource(R.string.ai_provider), choiceOf(model.provider)) { isChoosingProvider = true }
        if (model.provider == Provider.OWN) AddressField(model)
        Key(model)
        Changeable(stringResource(R.string.ai_model), modelName(model), onChange = model::openModels)
        if (model.isModelMissing) {
            News(stringResource(R.string.ai_model_missing), color = MaterialTheme.colorScheme.error)
        }
        if (model.provider.canSearch) WebSwitch(model)
        if (model.isSaved) {
            Fact(stringResource(R.string.ai_count), listOf(model.labelsThisMonth.toString()))
        }
        Rule()
        val whereItGoes =
            if (model.provider == Provider.OWN) R.string.ai_where_it_goes_own else R.string.ai_where_it_goes
        SmallText(stringResource(whereItGoes), Modifier.padding(top = 12.dp))
        LimitPage(model.provider)
        if (model.isSaved) LinkButton(stringResource(R.string.ai_remove), model::remove)
    }
    if (isChoosingProvider) ProviderSheet(model) { isChoosingProvider = false }
    model.models?.let { ModelSheet(model, it) }
}

/** The name of the member's AI, for a sentence. */
@Composable
fun nameOf(provider: Provider): String = provider.title.ifEmpty { stringResource(R.string.ai_yours) }

@Composable
private fun choiceOf(provider: Provider): String =
    provider.title.ifEmpty { stringResource(R.string.ai_own_address) }

@Composable
private fun modelName(model: OwnAiModel): String = when (model.model) {
    "" -> stringResource(R.string.ai_model_none)
    model.provider.recommended -> stringResource(R.string.ai_model_recommended)
    else -> model.model
}

@Composable
private fun Changeable(about: String, now: String, onChange: () -> Unit) {
    Rule()
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
            SmallText(about)
            Text(now, style = MaterialTheme.typography.titleMedium)
        }
        // Several buttons on this screen say the same. TalkBack says what each of them changes.
        val words = stringResource(R.string.ai_change, about)
        LinkButton(
            stringResource(R.string.change), onChange, Modifier.semantics { contentDescription = words }, isAfterText = true,
        )
    }
}

@Composable
private fun Key(model: OwnAiModel) {
    val context = LocalContext.current
    val isOwn = model.provider == Provider.OWN
    val about = stringResource(if (isOwn) R.string.ai_key_optional else R.string.ai_key)
    if (!model.isTypingKey) return Changeable(about, "•••• ${model.keyEnd}", onChange = model::typeKey)
    if (!isOwn) Rule()
    OutlinedSecureTextField(
        model.key,
        Modifier.fillMaxWidth().padding(top = 12.dp),
        label = { Text(about) },
        supportingText = when {
            model.isKeyMissing -> ({ Text(stringResource(R.string.ai_key_missing)) })
            model.isKeyWrong -> ({ Text(stringResource(R.string.ai_key_wrong)) })
            else -> null
        },
        isError = model.isKeyMissing || model.isKeyWrong,
    )
    if (isOwn) return Spacer(Modifier.height(12.dp))
    LinkButton(
        stringResource(R.string.ai_key_page, model.provider.title),
        { context.openLink(model.provider.keyPage) },
        icon = R.drawable.open,
    )
}

@Composable
private fun AddressField(model: OwnAiModel) {
    val help = when {
        model.isAddressWrong -> R.string.ai_address_wrong
        model.needsHttps -> R.string.own_address_https
        model.isNotEncrypted -> R.string.ai_address_plain
        else -> R.string.ai_address_help
    }
    Rule()
    PlainField(
        model.address, stringResource(R.string.own_address), stringResource(help),
        isError = model.isAddressWrong || model.needsHttps, KeyboardType.Uri,
    )
}

/** For what is not a language: the keyboard corrects nothing and begins no word with a capital letter. */
@Composable
private fun PlainField(
    state: TextFieldState,
    label: String,
    help: String?,
    isError: Boolean = false,
    keyboard: KeyboardType = KeyboardType.Text,
) = OutlinedTextField(
    state,
    Modifier.fillMaxWidth().padding(top = 12.dp),
    label = { Text(label) },
    supportingText = help?.let { { Text(it) } },
    isError = isError,
    lineLimits = TextFieldLineLimits.SingleLine,
    keyboardOptions = KeyboardOptions(KeyboardCapitalization.None, autoCorrectEnabled = false, keyboard),
)

@Composable
private fun WebSwitch(model: OwnAiModel) {
    Rule()
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(model.searchesWeb, role = Role.Switch, onValueChange = model::searchWeb)
            .heightIn(min = 56.dp)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 16.dp)) {
            Text(stringResource(R.string.ai_web), style = MaterialTheme.typography.bodyLarge)
            SmallText(stringResource(R.string.ai_web_cost))
        }
        Switch(model.searchesWeb, onCheckedChange = null)
    }
}

@Composable
private fun LimitPage(provider: Provider) {
    val context = LocalContext.current
    if (provider == Provider.GOOGLE) SmallText(stringResource(R.string.ai_google), Modifier.padding(top = 8.dp))
    if (provider.limitPage.isEmpty()) return
    LinkButton(
        stringResource(R.string.ai_limit_page), { context.openLink(provider.limitPage) }, icon = R.drawable.open,
    )
}

/** One press finds out whether the address, the key and the model are right, and whether it can read a label. */
@Composable
private fun TryButton(model: OwnAiModel) {
    val name = nameOf(model.provider)
    when (val test = model.test) {
        AiTest.Running -> return Working(stringResource(R.string.ai_testing), Modifier.padding(vertical = 12.dp))
        AiTest.No -> Unit
        AiTest.Works -> News(stringResource(R.string.ai_works))
        AiTest.ReadItWrong -> News(stringResource(R.string.ai_read_it_wrong))
        is AiTest.Failed -> News(words(test.why, name))
    }
    val button = if (model.isSaved) R.string.ai_test else R.string.ai_test_and_use
    MainButton(stringResource(button), model::tryIt)
}

@Composable
private fun ProviderSheet(model: OwnAiModel, onClose: () -> Unit) = Sheet(onClose) {
    SheetTitle(stringResource(R.string.ai_provider_title))
    Column(Modifier.selectableGroup()) {
        Provider.entries.forEach { provider ->
            val note = if (provider == Provider.OWN) stringResource(R.string.ai_own_address_note) else null
            RadioLine(choiceOf(provider), provider == model.provider, note = note) {
                model.choose(provider)
                onClose()
            }
        }
    }
}

/** What is typed narrows the list. It can also be the name of a model that is not in it. */
@Composable
private fun ModelSheet(model: OwnAiModel, models: Models) = Sheet(model::closeModels) {
    val typed = remember { TextFieldState() }
    val words = typed.text.trim().toString()
    val names = (models as? Models.There)?.names.orEmpty().filter { it.contains(words, ignoreCase = true) }
    val recommended = model.provider.recommended.takeIf { it.isNotEmpty() && it.contains(words, ignoreCase = true) }
    SheetTitle(stringResource(R.string.ai_model_title))
    PlainField(typed, stringResource(R.string.ai_model_field), help = null)
    when (models) {
        Models.Loading -> Working(stringResource(R.string.ai_models_loading))
        is Models.Failed -> News(wordsForTheList(models.why, nameOf(model.provider)))
        is Models.There -> Unit
    }
    Column(Modifier.selectableGroup()) {
        val note = stringResource(R.string.ai_model_recommended)
        recommended?.let { RadioLine(it, it == model.model, note = note) { model.chooseModel(it) } }
        (names - setOfNotNull(recommended)).take(MOST_NAMES).forEach { name ->
            RadioLine(name, name == model.model) { model.chooseModel(name) }
        }
    }
    if (words.isNotEmpty() && words !in names) {
        MainButton(stringResource(R.string.ai_model_use, words), { model.chooseModel(words) })
    }
}

/** Some providers have hundreds. Whoever wants another one types a part of its name. */
private const val MOST_NAMES = 25

/** On a screen that would have looked otherwise with the AI's help. */
@Composable
fun AiTroubleLine(why: AiTrouble, ai: Ai, modifier: Modifier = Modifier) {
    val provider = ai.settings?.provider ?: return
    SmallText(words(why, nameOf(provider)), modifier)
}

@Composable
private fun wordsForTheList(why: AiTrouble, name: String): String = when (why) {
    AiTrouble.NO_SUCH_MODEL, AiTrouble.CANNOT_DO_THIS, AiTrouble.DECLINED, AiTrouble.NOT_UNDERSTOOD ->
        stringResource(R.string.ai_no_list, name)
    else -> words(why, name)
}

@Composable
fun wordsForASearch(why: AiTrouble, name: String): String = when (why) {
    AiTrouble.NO_SUCH_MODEL, AiTrouble.CANNOT_DO_THIS, AiTrouble.DECLINED, AiTrouble.NOT_UNDERSTOOD ->
        stringResource(R.string.ai_no_search, name)
    else -> words(why, name)
}

/** Why the AI did not read a label. [name] is the provider's. */
@Composable
fun words(why: AiTrouble, name: String): String = when (why) {
    AiTrouble.NO_NETWORK -> stringResource(R.string.ai_no_network, name)
    AiTrouble.NOT_TRUSTED -> stringResource(R.string.ai_not_trusted, name)
    AiTrouble.NO_ANSWER -> stringResource(R.string.ai_no_answer, name)
    AiTrouble.WRONG_KEY -> stringResource(R.string.ai_wrong_key, name)
    AiTrouble.NO_MONEY -> stringResource(R.string.ai_no_money, name)
    AiTrouble.TOO_MANY -> stringResource(R.string.ai_too_many, name)
    AiTrouble.NO_SUCH_MODEL -> stringResource(R.string.ai_no_such_model, name)
    AiTrouble.CANNOT_DO_THIS -> stringResource(R.string.ai_cannot_do_this)
    AiTrouble.DECLINED -> stringResource(R.string.ai_declined, name)
    AiTrouble.NOT_UNDERSTOOD -> stringResource(R.string.ai_not_understood, name)
    AiTrouble.PROVIDER_DOWN -> stringResource(R.string.ai_provider_down, name)
}
