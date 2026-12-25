package app.cellarion.ai

import app.cellarion.addon.LabelPhoto
import app.cellarion.addon.Secret
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import okhttp3.OkHttpClient

/** Stands in for any provider: it gives the answers a test puts in, and keeps what it was asked. */
class TestProvider : AutoCloseable {
    private val web = MockWebServer().apply { start() }
    val address = web.url("/v1/").toString()

    fun answers(status: Int, body: String, vararg headers: Pair<String, String>) {
        val answer = MockResponse.Builder().code(status).body(body)
        headers.forEach { (name, value) -> answer.addHeader(name, value) }
        web.enqueue(answer.build())
    }

    fun question(): RecordedRequest = web.takeRequest()

    val questions: Int get() = web.requestCount

    fun claude(model: String = Provider.CLAUDE.recommended): LabelAi =
        ClaudeAi(KEY, model, OkHttpClient(), web.url("/").toString())

    fun chat(provider: Provider, model: String = provider.recommended, key: Secret? = KEY): LabelAi =
        AiSettings(provider, key, model, ownAddress = address).toLabelAi(OkHttpClient())

    override fun close() = web.close()

    companion object {
        val KEY = Secret("sk-of-the-member")
        val PHOTO = LabelPhoto(byteArrayOf(1, 2, 3))
        const val LABEL = """{"name":"Cannubi","producer":"Cantina Esempio","country":"Italy","region":"Piedmont",
            "appellation":"Barolo","vintage":"2019","type":"red","grapes":["Nebbiolo"],"about":"Dry, with cherries."}"""
        val WINE = labelFrom(LABEL)!!
    }
}

fun RecordedRequest.json(): JsonObject = Json.parseToJsonElement(body!!.utf8()).jsonObject

/** "messages.0.content" of a question. Null when it is not there. */
fun JsonElement.at(path: String): JsonElement? = path.split('.').fold(this as JsonElement?) { here, step ->
    val index = step.toIntOrNull()
    when {
        here == null -> null
        index != null -> here.jsonArray.getOrNull(index)
        else -> here.jsonObject[step]
    }
}

fun JsonElement.textAt(path: String): String? = (at(path) as? JsonPrimitive)?.content

/** Sums of money are never quite even in a computer. */
fun AiUse.rounded(): AiUse = copy(dollars = dollars?.let { Math.round(it * 1e9) / 1e9 })

/** The same text inside of another JSON, like the providers send it. */
fun quoted(text: String): String = JsonPrimitive(text).toString()
