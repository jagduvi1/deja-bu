package app.cellarion.ai

import app.cellarion.addon.Answer
import app.cellarion.addon.LabelPhoto
import app.cellarion.addon.json
import java.util.Base64
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import okhttp3.OkHttpClient

/**
 * All the others: OpenAI's "chat completions", which they all understand. They differ in a few words, and those stand
 * in [ownWords].
 */
internal class ChatAi(private val settings: AiSettings, client: OkHttpClient) : LabelAi {
    private val provider = settings.provider
    private val http = AiHttp(client, settings.address) {
        settings.key?.let { header("Authorization", "Bearer ${it.value}") }
    }

    override suspend fun read(photo: LabelPhoto): AiReply<LabelFacts> {
        val jpeg = Base64.getEncoder().encodeToString(photo.jpeg)
        val content = buildJsonArray {
            addJsonObject {
                put("type", "text")
                put("text", READ_THE_LABEL)
            }
            addJsonObject {
                put("type", "image_url")
                putJsonObject("image_url") { put("url", "data:image/jpeg;base64,$jpeg") }
            }
        }
        return ask(content, {
            putJsonObject("response_format") {
                put("type", "json_schema")
                putJsonObject("json_schema") {
                    put("name", "wine_label")
                    put("strict", true)
                    put("schema", LABEL_FIELDS)
                }
            }
        }) { it.words()?.let(::labelFrom) }
    }

    override suspend fun search(wine: LabelFacts): AiReply<AboutWine> {
        check(provider == Provider.OPENROUTER) { "$provider has no way to search the web here" }
        return ask(JsonPrimitive(lookUp(wine)), {
            putJsonArray("tools") {
                addJsonObject {
                    put("type", "openrouter:web_search")
                    putJsonObject("parameters") {
                        // Named, because the search engines of some models do not know the two limits.
                        put("engine", "exa")
                        put("max_uses", MOST_SEARCHES)
                        put("max_results", 2)
                    }
                }
            }
        }) { answer ->
            val pages = answer.annotations.orEmpty().mapNotNull { it.page }.map { it.title to it.url }
            answer.words()?.long()?.let { AboutWine(it, sourcesOf(pages)) }
        }
    }

    override suspend fun models(): AiReply<List<String>> = http.get("models") {
        modelsIn(this)?.filter { it.mayRead() }?.map { it.id.removePrefix("models/") }?.sorted().orNotUnderstood()
    }

    private suspend fun <T : Any> ask(
        content: JsonElement,
        rest: JsonObjectBuilder.() -> Unit,
        read: (ChatMessage) -> T?,
    ): AiReply<T> {
        val question = buildJsonObject {
            put("model", settings.model)
            putJsonArray("messages") {
                addJsonObject {
                    put("role", "user")
                    put("content", content)
                }
            }
            ownWords()
            rest()
        }
        return http.post("chat/completions", question) {
            val answer = bodyAs<ChatAnswer>()
            val choice = answer?.choices?.firstOrNull()
            val message = choice?.message
            val reply = when {
                choice?.finishReason == "content_filter" || message?.refusal != null -> failed(AiTrouble.DECLINED)
                // OpenRouter answers 200 first, and can say afterwards that it went wrong.
                message == null || choice.error != null -> failed(troubleInside() ?: AiTrouble.NOT_UNDERSTOOD)
                else -> read(message).orNotUnderstood()
            }
            reply.took(answer?.useOf(settings))
        }
    }

    /**
     * A label needs no long thinking, and the member pays for it. How to say so differs, and a model that does not know
     * the word refuses the question: so it is only said to the recommended one.
     */
    private fun JsonObjectBuilder.ownWords() {
        put(if (provider == Provider.OPENAI) "max_completion_tokens" else "max_tokens", MOST_TOKENS)
        if (provider == Provider.OPENROUTER) {
            // Only companies that do not keep the photo to learn from it.
            putJsonObject("provider") {
                put("data_collection", "deny")
                put("require_parameters", true)
            }
        }
        if (settings.model != provider.recommended) return
        when (provider) {
            Provider.OPENAI, Provider.MISTRAL -> put("reasoning_effort", "none")
            Provider.OPENROUTER -> putJsonObject("reasoning") { put("effort", "none") }
            // Google's thinks little by itself.
            Provider.GOOGLE, Provider.CLAUDE, Provider.OWN -> Unit
        }
    }
}

/** Mistral may answer with the bare list. */
private fun modelsIn(answer: Answer): List<ChatModel>? = try {
    val body = json.parseToJsonElement(answer.body)
    val list = (body as? JsonObject)?.get("data") ?: body
    json.decodeFromJsonElement<List<ChatModel>>(list)
} catch (_: SerializationException) {
    null
} catch (_: IllegalArgumentException) {
    null
}

@Serializable
private class ChatAnswer(val choices: List<ChatChoice> = emptyList(), private val usage: JsonElement? = null) {
    fun useOf(settings: AiSettings): AiUse? {
        val tokensIn = usage.count("prompt_tokens") ?: return null
        val answered = usage.count("completion_tokens") ?: return null
        // Some count what the model thought only in the sum, and it costs as much as the answer.
        val tokensOut = maxOf(answered, (usage.count("total_tokens") ?: 0) - tokensIn)
        val said = ((usage as? JsonObject)?.get("cost") as? JsonPrimitive)?.doubleOrNull
            .takeIf { settings.provider == Provider.OPENROUTER }
        return settings.provider.useOf(settings.model, tokensIn, tokensOut, said = said)
    }
}

@Serializable
private class ChatChoice(
    val message: ChatMessage? = null,
    @SerialName("finish_reason") val finishReason: String? = null,
    val error: JsonElement? = null,
)

@Serializable
private class ChatMessage(
    val content: JsonElement? = null,
    val refusal: String? = null,
    val annotations: List<ChatNote>? = null,
) {
    /** A text, or a list of parts when the model has thought first. */
    fun words(): String? = when (content) {
        is JsonPrimitive -> content.contentOrNull
        is JsonArray -> content.mapNotNull { part ->
            ((part as? JsonObject)?.get("text") as? JsonPrimitive)?.contentOrNull
        }.joinToString("")
        else -> null
    }
}

@Serializable
private class ChatNote(@SerialName("url_citation") val page: ChatPage? = null)

@Serializable
private class ChatPage(val title: String? = null, val url: String? = null)

@Serializable
private class ChatModel(
    val id: String,
    /** Mistral. */
    val capabilities: ChatSees? = null,
    /** OpenRouter. */
    val architecture: ChatKind? = null,
    @SerialName("supported_parameters") val parameters: List<String>? = null,
) {
    /** Some providers say what a model can do. For the others a few names tell what it is not for. */
    fun mayRead(): Boolean = when {
        architecture != null ->
            "image" in architecture.takes && "structured_outputs" in parameters.orEmpty() && !id.endsWith(":batch")
        capabilities?.vision != null -> capabilities.vision
        else -> OTHER_KINDS.none { it in id }
    }
}

@Serializable
private class ChatSees(val vision: Boolean? = null)

@Serializable
private class ChatKind(@SerialName("input_modalities") val takes: List<String> = emptyList())

private val OTHER_KINDS = listOf(
    "embed", "tts", "whisper", "transcribe", "realtime", "audio", "live", "image", "moderation", "gpt-3.5", "gpt-oss",
    "o3-mini", "dall-e", "babbage", "davinci", "sora", "nano-banana", "lyria", "omni", "veo", "aqa",
)
