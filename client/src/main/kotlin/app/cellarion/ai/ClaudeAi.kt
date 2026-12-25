package app.cellarion.ai

import app.cellarion.addon.LabelPhoto
import app.cellarion.addon.Secret
import java.util.Base64
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArrayBuilder
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import okhttp3.OkHttpClient
import okhttp3.Request

/** Claude has a way of its own to be asked: https://platform.claude.com/docs/en/api/messages */
internal class ClaudeAi(
    private val key: Secret,
    private val model: String,
    client: OkHttpClient,
    address: String = Provider.CLAUDE.address,
) : LabelAi {
    private val http = AiHttp(client, address) {
        header("x-api-key", key.value)
        header("anthropic-version", "2026-10-21")
    }

    override suspend fun read(photo: LabelPhoto): AiReply<LabelFacts> = ask(
        content = {
            addJsonObject {
                put("type", "image")
                putJsonObject("source") {
                    put("type", "base64")
                    put("media_type", "image/jpeg")
                    put("data", Base64.getEncoder().encodeToString(photo.jpeg))
                }
            }
            addJsonObject {
                put("type", "text")
                put("text", READ_THE_LABEL)
            }
        },
        rest = {
            putJsonObject("output_config") {
                put("effort", "low")
                putJsonObject("format") {
                    put("type", "json_schema")
                    put("schema", LABEL_FIELDS)
                }
            }
        },
    ) { answer -> answer.content.lastOrNull { it.type == "text" }?.text?.let(::labelFrom).orNotUnderstood() }

    override suspend fun search(wine: LabelFacts): AiReply<AboutWine> = ask(
        content = {
            addJsonObject {
                put("type", "text")
                put("text", lookUp(wine))
            }
        },
        rest = {
            putJsonArray("tools") {
                addJsonObject {
                    // The first version: every model takes it.
                    put("type", "web_search_20250305")
                    put("name", "web_search")
                    put("max_uses", MOST_SEARCHES)
                }
            }
        },
    ) { it.toAboutWine().orNotUnderstood() }

    override suspend fun models(): AiReply<List<String>> = http.get("v1/models?limit=100") {
        bodyAs<ClaudeModels>()?.data?.filter { it.canRead() }?.map { it.id }.orNotUnderstood()
    }

    private suspend fun <T : Any> ask(
        content: JsonArrayBuilder.() -> Unit,
        rest: JsonObjectBuilder.() -> Unit,
        read: (ClaudeAnswer) -> AiReply<T>,
    ): AiReply<T> {
        val question = buildJsonObject {
            put("model", model)
            put("max_tokens", MOST_TOKENS)
            putJsonArray("messages") {
                addJsonObject {
                    put("role", "user")
                    putJsonArray("content", content)
                }
            }
            rest()
        }
        return http.post("v1/messages", question) {
            val message = bodyAs<ClaudeAnswer>()
            val reply = when (message?.stopReason) {
                null -> failed(AiTrouble.NOT_UNDERSTOOD)
                "refusal" -> failed(AiTrouble.DECLINED)
                else -> read(message)
            }
            reply.took(message?.useOf(model))
        }
    }
}

@Serializable
private class ClaudeAnswer(
    val content: List<ClaudePart> = emptyList(),
    @SerialName("stop_reason") val stopReason: String? = null,
    private val usage: JsonElement? = null,
) {
    fun useOf(model: String): AiUse? {
        val searches = (usage as? JsonObject)?.get("server_tool_use").count("web_search_requests") ?: 0
        return Provider.CLAUDE.useOf(
            model, usage.count("input_tokens") ?: return null, usage.count("output_tokens") ?: return null, searches,
        )
    }

    /** The words before the last search only say that it is going to search. */
    fun toAboutWine(): AboutWine? {
        val answer = content.drop(content.indexOfLast { it.type == "web_search_tool_result" } + 1)
            .filter { it.type == "text" }
        val text = answer.joinToString("") { it.text.orEmpty() }.long() ?: return null
        return AboutWine(text, sourcesOf(answer.flatMap { it.citations.orEmpty() }.map { it.title to it.url }))
    }
}

/** A part of an answer. A part of a kind that this version does not know has only its [type]. */
@Serializable
private class ClaudePart(val type: String, val text: String? = null, val citations: List<ClaudeSource>? = null)

@Serializable
private class ClaudeSource(val title: String? = null, val url: String? = null)

@Serializable
private class ClaudeModels(val data: List<ClaudeModel>)

@Serializable
private class ClaudeModel(val id: String, val capabilities: ClaudeCan? = null) {
    /** What [ClaudeAi.read] needs. */
    fun canRead() = capabilities != null &&
        listOf(capabilities.pictures, capabilities.fields, capabilities.effort).all { it?.supported == true }
}

@Serializable
private class ClaudeCan(
    @SerialName("image_input") val pictures: ClaudeYes? = null,
    @SerialName("structured_outputs") val fields: ClaudeYes? = null,
    val effort: ClaudeYes? = null,
)

@Serializable
private class ClaudeYes(val supported: Boolean = false)
