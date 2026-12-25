package app.cellarion.scan.ai

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.cellarion.addon.Secret
import app.cellarion.addon.TypedAddress
import app.cellarion.addon.Vintage
import app.cellarion.ai.AiReply
import app.cellarion.ai.AiSettings
import app.cellarion.ai.AiTrouble
import app.cellarion.ai.LabelFacts
import app.cellarion.ai.Provider
import app.cellarion.ai.looksLikeAKey
import app.cellarion.ai.ownAiAddress
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

sealed interface AiTest {
    data object No : AiTest
    data object Running : AiTest
    data object Works : AiTest

    /** It answered, and the answer was wrong. Such a model would also read real labels wrong. */
    data object ReadItWrong : AiTest
    data class Failed(val why: AiTrouble) : AiTest
}

/** The models to choose from. */
sealed interface Models {
    data object Loading : Models
    data class There(val names: List<String>) : Models
    data class Failed(val why: AiTrouble) : Models
}

/** Which AI reads for the member, with which key. Nothing is kept before the key has worked once. */
class OwnAiModel(private val ai: Ai, private val scope: CoroutineScope) {
    private val saved: AiSettings? get() = ai.settings
    val isSaved: Boolean get() = saved != null
    val labelsThisMonth: Int get() = ai.labelsThisMonth

    var provider: Provider by mutableStateOf(saved?.provider ?: Provider.CLAUDE)
        private set
    var model: String by mutableStateOf(saved?.model ?: provider.recommended)
        private set
    var searchesWeb: Boolean by mutableStateOf(saved?.searchesWeb == true)
        private set
    val address = TextFieldState(saved?.ownAddress.orEmpty())

    /** What the member types. The key that is kept already is never put back into a field. */
    val key = TextFieldState()
    private var wantsAnotherKey by mutableStateOf(false)
    val isTypingKey: Boolean get() = wantsAnotherKey || keptKey == null

    /** The end of the key that is kept, so that the member can tell two keys apart. */
    val keyEnd: String get() = keptKey?.value?.takeIf { it.length >= 12 }?.takeLast(4).orEmpty()

    var test: AiTest by mutableStateOf(AiTest.No)
        private set

    /** Not null while the member chooses a model. */
    var models: Models? by mutableStateOf(null)
        private set

    /** What is missing is only said after the member pressed a button. */
    private var isChecked by mutableStateOf(false)
    val isKeyMissing: Boolean get() = isChecked && provider != Provider.OWN && currentKey == null
    val isKeyWrong: Boolean get() = isChecked && currentKey?.looksLikeAKey() == false
    val isModelMissing: Boolean get() = isChecked && models == null && model.isBlank()
    val isAddressWrong: Boolean get() = isChecked && provider == Provider.OWN && typedAddress == TypedAddress.NotAnAddress
    val needsHttps: Boolean get() = isChecked && provider == Provider.OWN && typedAddress == TypedAddress.NeedsHttps

    /** Plain http, at home. The member hears that others there could read along. */
    val isNotEncrypted: Boolean get() = (typedAddress as? TypedAddress.Good)?.isEncrypted == false

    private val typedAddress: TypedAddress get() = ownAiAddress(address.text.toString())

    /** Only for the same provider, and for an own address only for the same one: nobody else may get it. */
    private val keptKey: Secret?
        get() = saved?.takeIf {
            it.provider == provider &&
                (provider != Provider.OWN || it.ownAddress == (typedAddress as? TypedAddress.Good)?.address)
        }?.key
    private val currentKey: Secret?
        get() = key.text.trim().toString().ifEmpty { null }?.let(::Secret) ?: keptKey

    private var testing: Job? = null
    private var loading: Job? = null

    /** A key belongs to one provider, and so does the name of a model. */
    fun choose(other: Provider) {
        if (other == provider) return
        stopTest()
        provider = other
        model = saved?.takeIf { it.provider == other }?.model ?: other.recommended
        searchesWeb = saved?.takeIf { it.provider == other }?.searchesWeb == true
        key.clearText()
        wantsAnotherKey = false
        isChecked = false
    }

    fun typeKey() {
        wantsAnotherKey = true
    }

    /** The member goes to another screen. A test that ends later must not save a key that they left, or deleted. */
    fun leave() {
        stopTest()
        closeModels()
    }

    /** It is no part of the test, so for an AI that works already it counts at once. */
    fun searchWeb(on: Boolean) {
        searchesWeb = on
        val saved = saved?.takeIf { it.provider == provider } ?: return
        scope.launch { ai.use(saved.copy(searchesWeb = on)) }
    }

    fun openModels() {
        val settings = settings(needsModel = false) ?: return
        models = Models.Loading
        loading = scope.launch {
            models = when (val reply = ai.openWith(settings).models()) {
                is AiReply.Ok -> Models.There(reply.value)
                is AiReply.Failed -> Models.Failed(reply.why)
            }
        }
    }

    fun closeModels() {
        loading?.cancel()
        models = null
    }

    fun chooseModel(name: String) {
        closeModels()
        stopTest()
        model = name.trim()
    }

    /** Reads the test label. When that works, the AI is in use from now on. */
    fun tryIt() {
        val settings = settings() ?: return
        test = AiTest.Running
        testing = scope.launch {
            test = when (val reply = ai.readTestLabel(settings)) {
                is AiReply.Failed -> AiTest.Failed(reply.why)
                is AiReply.Ok -> if (reply.value.isTestLabel()) AiTest.Works else AiTest.ReadItWrong
            }
            if (test == AiTest.Works) {
                // The switch may have been turned while the test ran.
                ai.use(settings.copy(searchesWeb = searchesWeb && provider.canSearch))
                key.clearText()
                wantsAnotherKey = false
            }
        }
    }

    fun remove() {
        stopTest()
        scope.launch {
            ai.forget()
            key.clearText()
            wantsAnotherKey = false
            isChecked = false
        }
    }

    private fun stopTest() {
        testing?.cancel()
        test = AiTest.No
    }

    /** Null when something is missing. */
    private fun settings(needsModel: Boolean = true): AiSettings? {
        isChecked = true
        val isOwn = provider == Provider.OWN
        val own = if (isOwn) (typedAddress as? TypedAddress.Good ?: return null).address else null
        val key = currentKey
        if (key == null && !isOwn) return null
        if (key?.looksLikeAKey() == false) return null
        if (needsModel && model.isBlank()) return null
        return AiSettings(provider, key, model, own, searchesWeb && provider.canSearch)
    }
}

/** What is printed on res/raw/test_label.jpg. */
private fun LabelFacts.isTestLabel() =
    vintage == Vintage.Year(2019) && "esempio" in "$producer $name".lowercase()
