package app.cellarion.ai

import app.cellarion.addon.Secret
import app.cellarion.addon.TypedAddress
import app.cellarion.addon.Vintage
import app.cellarion.addon.WineType
import app.cellarion.ai.TestProvider.Companion.KEY
import app.cellarion.ai.TestProvider.Companion.LABEL
import app.cellarion.ai.TestProvider.Companion.PHOTO
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient

/** The error bodies are the ones that the providers' own pages show. */
class AiTroubleTest {
    private val provider = TestProvider()

    @AfterTest
    fun close() = provider.close()

    private suspend fun troubleAt(which: Provider, status: Int, body: String): AiTrouble {
        provider.answers(status, body)
        val ai = if (which == Provider.CLAUDE) provider.claude() else provider.chat(which)
        return (ai.read(PHOTO) as AiReply.Failed).why
    }

    @Test
    fun `a wrong key, used up money and too many questions are three different things`() = runTest {
        suspend fun check(expected: AiTrouble, which: Provider, status: Int, body: String) =
            assertEquals(expected, troubleAt(which, status, body), "$which $status $body")

        check(AiTrouble.WRONG_KEY, Provider.CLAUDE, 401, """{"error":{"type":"authentication_error"}}""")
        check(AiTrouble.NO_MONEY, Provider.CLAUDE, 402, """{"error":{"type":"billing_error"}}""")
        check(AiTrouble.TOO_MANY, Provider.CLAUDE, 429, """{"error":{"type":"rate_limit_error"}}""")
        val spent = """{"error":{"type":"rate_limit_error","details":{"error_code":"enforced_spend_limit_reached"}}}"""
        check(AiTrouble.NO_MONEY, Provider.CLAUDE, 429, spent)
        check(AiTrouble.NO_SUCH_MODEL, Provider.CLAUDE, 404, """{"error":{"type":"not_found_error"}}""")
        check(AiTrouble.PROVIDER_DOWN, Provider.CLAUDE, 529, """{"error":{"type":"overloaded_error"}}""")

        check(AiTrouble.WRONG_KEY, Provider.OPENAI, 401, """{"error":{"code":"invalid_api_key"}}""")
        check(AiTrouble.NO_MONEY, Provider.OPENAI, 429, """{"error":{"code":"credit_balance_exhausted"}}""")
        check(AiTrouble.NO_MONEY, Provider.OPENAI, 429, """{"error":{"code":"api_key_spend_limit_exceeded"}}""")
        check(AiTrouble.TOO_MANY, Provider.OPENAI, 429, """{"error":{"code":"rate_limit_exceeded"}}""")
        check(AiTrouble.CANNOT_DO_THIS, Provider.OPENAI, 400, """{"error":{"code":"unsupported_parameter"}}""")

        // What Google really answers. Its page shows another body.
        val google = """[{"error":{"code":400,"message":"Please pass a valid API key","status":"INVALID_ARGUMENT"}}]"""
        check(AiTrouble.WRONG_KEY, Provider.GOOGLE, 400, google)
        val otherMistake = """[{"error":{"code":400,"message":"Bad schema","status":"INVALID_ARGUMENT"}}]"""
        check(AiTrouble.CANNOT_DO_THIS, Provider.GOOGLE, 400, otherMistake)
        check(AiTrouble.NO_MONEY, Provider.GOOGLE, 402, """[{"error":{"code":402,"status":"RESOURCE_EXHAUSTED"}}]""")

        check(AiTrouble.WRONG_KEY, Provider.MISTRAL, 401, """{"detail":"Invalid API Key"}""")
        check(AiTrouble.NO_SUCH_MODEL, Provider.MISTRAL, 400, """{"object":"error","code":"1500"}""")

        check(AiTrouble.PROVIDER_DOWN, Provider.OPENROUTER, 502, "<html>Bad gateway</html>")
    }

    /** The key would go along. */
    @Test
    fun `it does not follow to another address`() = runTest {
        provider.answers(307, "", "Location" to provider.address + "elsewhere")
        assertEquals(failed(AiTrouble.CANNOT_DO_THIS), provider.chat(Provider.OPENAI).read(PHOTO))
        assertEquals(1, provider.questions)
    }

    @Test
    fun `nobody there is no network, and nothing is thrown`() = runTest {
        val nobody = AiSettings(Provider.OWN, null, "gemma4", ownAddress = "http://localhost:1/v1/")
        assertEquals(failed(AiTrouble.NO_NETWORK), nobody.toLabelAi(OkHttpClient()).read(PHOTO))
    }

    /** What OkHttp throws for it has the whole key in its message, and would end in the log of the phone. */
    @Test
    fun `a key with a letter that cannot be sent is a wrong key, and nothing is thrown`() = runTest {
        for (which in listOf(Provider.CLAUDE, Provider.OPENAI)) {
            val ai = AiSettings(which, Secret("sk-\u2026abcd"), "x").toLabelAi(OkHttpClient())
            assertEquals(failed(AiTrouble.WRONG_KEY), ai.read(PHOTO))
            assertEquals(failed(AiTrouble.WRONG_KEY), ai.models())
        }
        assertFalse(Secret("sk-\u2026abcd").looksLikeAKey())
        assertTrue(KEY.looksLikeAKey())
    }

    @Test
    fun `the key does not show, and comes back from the store`() {
        val settings = AiSettings(Provider.CLAUDE, KEY, "claude-haiku-5-5", searchesWeb = true)
        assertFalse(KEY.value in settings.toString())
        assertEquals(settings, Json.decodeFromString(Json.encodeToString(settings)))
    }

    @Test
    fun `the photos go where the member can see it`() {
        assertEquals("api.anthropic.com", AiSettings(Provider.CLAUDE, KEY, "x").host)
        assertEquals("192.168.1.10", AiSettings(Provider.OWN, null, "x", "https://192.168.1.10:11434/v1/").host)
    }

    @Test
    fun `an address at home is taken the way people type it`() {
        fun good(address: String) = TypedAddress.Good(address)
        assertEquals(good("https://192.168.1.10:11434/v1/"), ownAiAddress(" 192.168.1.10:11434 "))
        assertEquals(good("https://192.168.1.10:1234/v1/"), ownAiAddress("https://192.168.1.10:1234/v1"))
        assertEquals(good("https://ai.example.com/api/v1/"), ownAiAddress("ai.example.com/api/v1/chat/completions"))
        assertEquals(TypedAddress.NeedsHttps, ownAiAddress("http://ai.example.com"))
        assertEquals(TypedAddress.NeedsHttps, ownAiAddress("http://192.168.1.10:11434"))
        assertEquals(TypedAddress.NotAnAddress, ownAiAddress("my computer"))
    }

    @Test
    fun `a photo is never sent to an address without https, also not one that was kept before`() {
        val kept = """{"provider":"OWN","key":null,"model":"gemma4","ownAddress":"http://192.168.1.10:11434/v1/"}"""
        assertFailsWith<IllegalArgumentException> { Json.decodeFromString<AiSettings>(kept) }
    }

    @Test
    fun `what is not on the label is not there, whatever word the model has for it`() {
        val nothing = labelFrom("""{"name":"","producer":" ","country":"null","vintage":"2019?","type":"unknown"}""")!!
        assertEquals(LabelFacts(null, null, null, null, null, null, null, emptyList(), null), nothing)
        val champagne = labelFrom("""{"name":"Brut","vintage":"NV","type":"Sparkling","grapes":["",""]}""")!!
        assertEquals(Vintage.NonVintage to WineType.SPARKLING, champagne.vintage to champagne.type)
        assertNull(labelFrom("I cannot read this."))
        assertNull(labelFrom("} {"))
        assertNull(labelFrom(LABEL.dropLast(20)))
    }

    @Test
    fun `only real pages become links, and each once`() {
        val sources = sourcesOf(
            listOf(
                "A" to "https://a.example/1", "Again" to "https://a.example/1", null to "https://b.example/2",
                "Script" to "javascript:alert(1)", "None" to null,
            ),
        )
        assertEquals(listOf(Source("A", "https://a.example/1"), Source("b.example", "https://b.example/2")), sources)
    }
}
