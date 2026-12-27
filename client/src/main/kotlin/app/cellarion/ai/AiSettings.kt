package app.cellarion.ai

import app.cellarion.addon.LabelPhoto
import app.cellarion.addon.Secret
import app.cellarion.addon.TypedAddress
import app.cellarion.addon.mayHoldKeys
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient

/**
 * Who can read a label for the member. All but [CLAUDE] understand the way that OpenAI began, so one more is one more
 * line here.
 */
enum class Provider(
    /** Its own name, the same in every language. Empty for [OWN]. */
    val title: String,
    val address: String,
    /** The page where the member makes a key, and the one where they say how much it may cost at most. */
    val keyPage: String,
    val limitPage: String,
    /** Small, cheap and good enough for a label. Empty when nobody but the member can say. */
    val recommended: String,
    val canSearch: Boolean = false,
    /** Of [recommended]. Null when the provider says in each answer what it cost, or nobody pays. */
    internal val price: Price? = null,
) {
    CLAUDE(
        "Claude", "https://api.anthropic.com/",
        "https://platform.claude.com/settings/keys", "https://platform.claude.com/settings/limits",
        recommended = "claude-haiku-5-5", canSearch = true, price = Price(0.10, 0.50, search = 0.01),
    ),
    OPENAI(
        "OpenAI", "https://api.openai.com/v1/",
        "https://platform.openai.com/api-keys", "https://platform.openai.com/settings/organization/limits",
        recommended = "gpt-6-luna", price = Price(0.10, 0.50),
    ),
    GOOGLE(
        "Google Gemini", "https://generativelanguage.googleapis.com/v1beta/openai/",
        "https://aistudio.google.com/apikey", "https://aistudio.google.com/spend",
        recommended = "gemini-3.5-flash-lite", price = Price(0.30, 2.50),
    ),
    MISTRAL(
        "Mistral", "https://api.mistral.ai/v1/",
        "https://console.mistral.ai/api-keys", "https://admin.mistral.ai/organization/spending-limits",
        recommended = "mistral-small-latest", price = Price(0.15, 0.60),
    ),
    OPENROUTER(
        "OpenRouter", "https://openrouter.ai/api/v1/",
        "https://openrouter.ai/keys", "https://openrouter.ai/keys",
        recommended = "~openai/gpt-luna-latest", canSearch = true,
    ),

    /** A program on the member's own computer, like Ollama or LM Studio. */
    OWN("", "", "", "", recommended = ""),
}

/** What the member chose. It holds their [key], so an app keeps it encrypted, and never in a backup. */
@Serializable
data class AiSettings(
    val provider: Provider,
    /** Null only for [Provider.OWN]: a program at home mostly wants none. */
    val key: Secret?,
    val model: String,
    /** For [Provider.OWN]: see [ownAiAddress]. */
    val ownAddress: String? = null,
    /** Searching the web costs extra, so it is a choice of its own. */
    val searchesWeb: Boolean = false,
) {
    init {
        require(address.toHttpUrl().mayHoldKeys()) { "The address of an AI must start with https://" }
    }

    /** The host the photos go to, for the member to see. */
    val host: String get() = address.toHttpUrl().host

    internal val address: String get() = ownAddress ?: provider.address
}

/** [client] must not log requests: they hold the key. */
fun AiSettings.toLabelAi(client: OkHttpClient): LabelAi =
    InBackground(if (provider == Provider.CLAUDE) ClaudeAi(checkNotNull(key), model, client) else ChatAi(this, client))

/** A photo of half a megabyte and a list of three hundred models are too much for the thread that draws the screen. */
private class InBackground(private val ai: LabelAi) : LabelAi {
    override suspend fun read(photo: LabelPhoto) = withContext(Dispatchers.Default) { ai.read(photo) }
    override suspend fun search(wine: LabelFacts) = withContext(Dispatchers.Default) { ai.search(wine) }
    override suspend fun models() = withContext(Dispatchers.Default) { ai.models() }
}

/**
 * False for a text that is no key of any provider, like one copied with the dots of a key that is only shown in part.
 * It could not even be sent.
 */
fun Secret.looksLikeAKey(): Boolean = value.isNotEmpty() && value.all { it in '!'..'~' }

/**
 * The address of a program at home, the way a person types it. The same rule as for a member's own Cellarion: https.
 * "/v1" is where Ollama and LM Studio answer, so nobody has to type it.
 */
fun ownAiAddress(typed: String): TypedAddress {
    val good = TypedAddress.of(typed) as? TypedAddress.Good ?: return TypedAddress.of(typed)
    val text = typed.trim()
    val path = (if ("://" in text) text else "https://$text").toHttpUrl().encodedPath
        .trim('/').removeSuffix("chat/completions").trim('/')
    return good.copy(address = good.address + path.ifEmpty { "v1" } + "/")
}
