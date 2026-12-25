package app.cellarion.ai

import app.cellarion.ai.TestProvider.Companion.LABEL
import app.cellarion.ai.TestProvider.Companion.PHOTO
import app.cellarion.ai.TestProvider.Companion.WINE
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject

class ChatAiTest {
    private val provider = TestProvider()

    @AfterTest
    fun close() = provider.close()

    private fun chat(message: String, finish: String = "stop") =
        """{"choices":[{"index":0,"message":$message,"finish_reason":"$finish"}]}"""

    private fun counted(usage: String) = chat(said(LABEL)).dropLast(1) + ""","usage":$usage}"""

    private suspend fun useOf(which: Provider, usage: String, model: String = which.recommended): AiUse? {
        provider.answers(200, counted(usage))
        val reply = provider.chat(which, model).read(PHOTO)
        assertEquals(WINE, (reply as AiReply.Ok).value, "a strange count must not spoil the answer")
        return reply.use?.rounded()
    }

    @Test
    fun `it tells what a question took, with the price of the recommended model`() = runTest {
        val usage = """{"prompt_tokens":2000,"completion_tokens":300,"total_tokens":2300}"""
        assertEquals(AiUse(2_300, dollars = 0.00035, isFromPriceList = true), useOf(Provider.OPENAI, usage))
        assertEquals(AiUse(2_300, dollars = 0.00048, isFromPriceList = true), useOf(Provider.MISTRAL, usage))
        assertEquals(AiUse(2_300), useOf(Provider.OPENAI, usage, model = "gpt-6-astra"))
        assertEquals(AiUse(2_300), useOf(Provider.OWN, usage, model = "gemma4"))
    }

    @Test
    fun `what a model thought is paid for, also where only the sum counts it`() = runTest {
        val usage = """{"prompt_tokens":2000,"completion_tokens":300,"total_tokens":2500}"""
        assertEquals(AiUse(2_500, dollars = 0.00185, isFromPriceList = true), useOf(Provider.GOOGLE, usage))
    }

    @Test
    fun `OpenRouter says itself what it cost, for every model`() = runTest {
        val usage = """{"prompt_tokens":2000,"completion_tokens":300,"total_tokens":2300,"cost":0.00042}"""
        assertEquals(AiUse(2_300, dollars = 0.00042), useOf(Provider.OPENROUTER, usage))
        assertEquals(AiUse(2_300, dollars = 0.00042), useOf(Provider.OPENROUTER, usage, model = "maker/model"))
        assertEquals(AiUse(2_300), useOf(Provider.OWN, usage, model = "gemma4"), "only OpenRouter counts in dollars")
    }

    @Test
    fun `an answer that counts nothing, or in some other way, is an answer all the same`() = runTest {
        for (usage in listOf("null", "{}", "7", "[]", """{"prompt_tokens":"many","completion_tokens":null}""")) {
            assertNull(useOf(Provider.OWN, usage, model = "gemma4"), usage)
        }
    }

    private fun said(words: String) = """{"role":"assistant","content":${quoted(words)}}"""

    private suspend fun questionOf(which: Provider, model: String = which.recommended): JsonObject {
        provider.answers(200, chat(said(LABEL)))
        assertEquals(AiReply.Ok(WINE), provider.chat(which, model).read(PHOTO))
        return provider.question().json()
    }

    @Test
    fun `it sends the photo and the question, and the key in a header`() = runTest {
        provider.answers(200, chat(said(LABEL)))
        assertEquals(AiReply.Ok(WINE), provider.chat(Provider.OPENAI).read(PHOTO))

        val request = provider.question()
        assertEquals("/v1/chat/completions", request.url.encodedPath)
        assertEquals("Bearer sk-of-the-member", request.headers["Authorization"])
        val question = request.json()
        assertEquals("gpt-6-luna", question.textAt("model"))
        assertEquals(READ_THE_LABEL, question.textAt("messages.0.content.0.text"))
        assertEquals("data:image/jpeg;base64,AQID", question.textAt("messages.0.content.1.image_url.url"))
        assertEquals("true", question.textAt("response_format.json_schema.strict"))
        assertNull(question.at("tools"), "reading a label must not search the web")
    }

    @Test
    fun `each provider is asked in its own words`() = runTest {
        val openAi = questionOf(Provider.OPENAI)
        assertEquals("4000", openAi.textAt("max_completion_tokens"))
        assertNull(openAi.at("max_tokens"))
        assertEquals("none", openAi.textAt("reasoning_effort"))

        val google = questionOf(Provider.GOOGLE)
        assertEquals("4000", google.textAt("max_tokens"))
        assertNull(google.at("reasoning_effort"), "Google's models cannot stop thinking")

        assertEquals("none", questionOf(Provider.MISTRAL).textAt("reasoning_effort"))

        val openRouter = questionOf(Provider.OPENROUTER)
        assertEquals("none", openRouter.textAt("reasoning.effort"))
        assertEquals("deny", openRouter.textAt("provider.data_collection"))
    }

    @Test
    fun `a model that the member chose gets no word that it may not know`() = runTest {
        for (which in listOf(Provider.OPENAI, Provider.MISTRAL, Provider.OPENROUTER)) {
            val question = questionOf(which, model = "another")
            assertNull(question.at("reasoning_effort"), which.title)
            assertNull(question.at("reasoning"), which.title)
        }
    }

    @Test
    fun `a program at home needs no key`() = runTest {
        provider.answers(200, chat(said("```json\n$LABEL\n```")))
        assertEquals(AiReply.Ok(WINE), provider.chat(Provider.OWN, "gemma4", key = null).read(PHOTO))
        assertNull(provider.question().headers["Authorization"])
    }

    @Test
    fun `an answer in parts is read too`() = runTest {
        val parts = """[{"type":"thinking","thinking":[{"type":"text","text":"Hm."}]},{"type":"text","text":${quoted(LABEL)}}]"""
        provider.answers(200, chat("""{"role":"assistant","content":$parts}"""))
        assertEquals(AiReply.Ok(WINE), provider.chat(Provider.MISTRAL).read(PHOTO))
    }

    @Test
    fun `OpenRouter searches at most twice, and shows the pages the words come from`() = runTest {
        val page = """{"type":"url_citation","url_citation":{"url":"https://esempio.example/","title":"Esempio"}}"""
        provider.answers(200, chat("""{"content":"It is made from Nebbiolo.","annotations":[$page,{"type":"other"}]}"""))
        assertEquals(
            AiReply.Ok(AboutWine("It is made from Nebbiolo.", listOf(Source("Esempio", "https://esempio.example/")))),
            provider.chat(Provider.OPENROUTER).search(WINE),
        )
        val question = provider.question().json()
        assertEquals("openrouter:web_search", question.textAt("tools.0.type"))
        assertEquals("exa", question.textAt("tools.0.parameters.engine"))
        assertEquals("2", question.textAt("tools.0.parameters.max_uses"))
    }

    @Test
    fun `what it does not answer is said as it is`() = runTest {
        suspend fun troubleAfter(body: String): AiReply<LabelFacts> {
            provider.answers(200, body)
            return provider.chat(Provider.OPENROUTER).read(PHOTO)
        }
        assertEquals(failed(AiTrouble.DECLINED), troubleAfter(chat("""{"content":null,"refusal":"No."}""")))
        assertEquals(failed(AiTrouble.DECLINED), troubleAfter(chat("""{"content":""}""", "content_filter")))
        assertEquals(failed(AiTrouble.NOT_UNDERSTOOD), troubleAfter(chat(said("It is a nice red wine."))))
        assertEquals(failed(AiTrouble.NOT_UNDERSTOOD), troubleAfter("""{"choices":[]}"""))
        // OpenRouter: 200, and then the error.
        assertEquals(failed(AiTrouble.NO_MONEY), troubleAfter("""{"error":{"code":402,"message":"No credit"}}"""))
        val inside = """{"choices":[{"message":{"content":""},"error":{"code":429,"message":"Slow down"}}]}"""
        assertEquals(failed(AiTrouble.TOO_MANY), troubleAfter(inside))
    }

    @Test
    fun `only models that can read pictures are offered, as far as the provider says`() = runTest {
        suspend fun offered(which: Provider, body: String): AiReply<List<String>> {
            provider.answers(200, body)
            return provider.chat(which).models()
        }
        assertEquals(
            AiReply.Ok(listOf("gpt-6-astra", "gpt-6-luna")),
            offered(Provider.OPENAI, """{"data":[{"id":"gpt-6-luna"},{"id":"gpt-6-astra"},{"id":"gpt-image-2"},
                {"id":"text-embedding-3-small"},{"id":"gpt-realtime"}]}"""),
        )
        assertEquals(
            AiReply.Ok(listOf("gemini-3.5-flash-lite")),
            offered(Provider.GOOGLE, """{"data":[{"id":"models/gemini-3.5-flash-lite"},{"id":"models/gemini-tts"}]}"""),
        )
        assertEquals(
            AiReply.Ok(listOf("mistral-small-latest")),
            offered(Provider.MISTRAL, """[{"id":"mistral-small-latest","capabilities":{"vision":true}},
                {"id":"codestral-latest","capabilities":{"vision":false}}]"""),
        )
        fun routed(id: String, takes: String, can: String) =
            """{"id":"$id","architecture":{"input_modalities":["$takes"]},"supported_parameters":["$can"]}"""
        val models = listOf(
            routed("sees", "image", "structured_outputs"), routed("sees:batch", "image", "structured_outputs"),
            routed("blind", "text", "structured_outputs"), routed("loose", "image", "tools"),
        )
        assertEquals(AiReply.Ok(listOf("sees")), offered(Provider.OPENROUTER, """{"data":$models}"""))
        assertEquals(failed(AiTrouble.NOT_UNDERSTOOD), offered(Provider.OWN, "<html>A router</html>"))
    }
}
