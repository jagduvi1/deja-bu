package app.cellarion.ai

import app.cellarion.ai.TestProvider.Companion.LABEL
import app.cellarion.ai.TestProvider.Companion.PHOTO
import app.cellarion.ai.TestProvider.Companion.WINE
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.test.runTest

class ClaudeAiTest {
    private val provider = TestProvider()

    @AfterTest
    fun close() = provider.close()

    private fun message(content: String, stop: String = "end_turn") =
        """{"type":"message","role":"assistant","content":[$content],"stop_reason":"$stop"}"""

    private fun text(words: String) = """{"type":"text","text":${quoted(words)}}"""

    @Test
    fun `it sends the photo and the question, and the key in a header`() = runTest {
        provider.answers(200, message("""{"type":"thinking","thinking":"","signature":"abc"},""" + text(LABEL)))
        assertEquals(AiReply.Ok(WINE), provider.claude().read(PHOTO))

        val request = provider.question()
        assertEquals("/v1/messages", request.url.encodedPath)
        assertEquals("sk-of-the-member", request.headers["x-api-key"])
        assertEquals("2026-10-21", request.headers["anthropic-version"])
        val question = request.json()
        assertEquals("claude-haiku-5-5", question.textAt("model"))
        assertEquals("image/jpeg", question.textAt("messages.0.content.0.source.media_type"))
        assertEquals("AQID", question.textAt("messages.0.content.0.source.data"))
        assertEquals(READ_THE_LABEL, question.textAt("messages.0.content.1.text"))
        assertEquals("json_schema", question.textAt("output_config.format.type"))
        assertEquals("low", question.textAt("output_config.effort"))
        assertNull(question.at("tools"), "reading a label must not search the web")
    }

    @Test
    fun `it searches at most twice, and shows the pages the words come from`() = runTest {
        val page = """{"type":"web_search_result_location","url":"https://esempio.example/cannubi","title":"Cannubi"}"""
        val answer = listOf(
            text("I will search for it."),
            """{"type":"server_tool_use","id":"1","name":"web_search","input":{"query":"cannubi"}}""",
            """{"type":"web_search_tool_result","tool_use_id":"1","content":[{"type":"web_search_result"}]}""",
            text("Cantina Esempio makes it "),
            """{"type":"text","text":"from Nebbiolo.","citations":[$page,$page]}""",
        )
        provider.answers(200, message(answer.joinToString()))
        assertEquals(
            AiReply.Ok(
                AboutWine(
                    "Cantina Esempio makes it from Nebbiolo.",
                    listOf(Source("Cannubi", "https://esempio.example/cannubi")),
                ),
            ),
            provider.claude().search(WINE),
        )
        val question = provider.question().json()
        assertEquals("web_search", question.textAt("tools.0.name"))
        assertEquals("2", question.textAt("tools.0.max_uses"))
        assertNull(question.at("tools.1"))
    }

    @Test
    fun `a search that failed answers with an error in its place, and the words still count`() = runTest {
        val failed = """{"type":"web_search_tool_result","tool_use_id":"1",
            "content":{"type":"web_search_tool_result_error","error_code":"unavailable"}}"""
        provider.answers(200, message(failed + "," + text("The pages say nothing about it.")))
        assertEquals(AiReply.Ok(AboutWine("The pages say nothing about it.")), provider.claude().search(WINE))
    }

    @Test
    fun `what it does not answer is said as it is`() = runTest {
        suspend fun troubleAfter(content: String, stop: String): AiReply<LabelFacts> {
            provider.answers(200, message(content, stop))
            return provider.claude().read(PHOTO)
        }
        assertEquals(failed(AiTrouble.DECLINED), troubleAfter("", "refusal"))
        assertEquals(failed(AiTrouble.NOT_UNDERSTOOD), troubleAfter(text("""{"name":"Cann"""), "max_tokens"))
        assertEquals(failed(AiTrouble.NOT_UNDERSTOOD), troubleAfter("", "schema_enforcement_failed"))
    }

    @Test
    fun `it tells what a question took, also when the answer helps nobody`() = runTest {
        fun counted(content: String, stop: String, usage: String) =
            message(content, stop).dropLast(1) + ""","usage":$usage}"""
        val usage = """{"input_tokens":2400,"output_tokens":300,"cache_read_input_tokens":0}"""
        provider.answers(200, counted(text(LABEL), "end_turn", usage))
        val read = provider.claude().read(PHOTO)
        // 2,400 at 10 cents a million and 300 at 50.
        assertEquals(AiUse(2_700, dollars = 0.00039, isFromPriceList = true), read.use?.rounded())

        provider.answers(200, counted("", "refusal", usage))
        assertEquals(2_700, provider.claude().read(PHOTO).use?.tokens)

        val searched = """{"input_tokens":20000,"output_tokens":400,"server_tool_use":{"web_search_requests":2}}"""
        provider.answers(200, counted(text("It is dry."), "end_turn", searched))
        val search = provider.claude().search(WINE)
        assertEquals(AiUse(20_400, searches = 2, dollars = 0.0222, isFromPriceList = true), search.use?.rounded())
    }

    @Test
    fun `a model the member chose has no price here, and neither has a very long question`() = runTest {
        for ((model, tokensIn) in listOf("claude-opus-5-6" to 2_400, Provider.CLAUDE.recommended to 100_001)) {
            provider.answers(200, message(text(LABEL)).dropLast(1) + ""","usage":{"input_tokens":$tokensIn,"output_tokens":1}}""")
            assertEquals(AiUse(tokensIn + 1), provider.claude(model).read(PHOTO).use)
        }
    }

    @Test
    fun `only models that can do all of it are offered`() = runTest {
        fun model(id: String, pictures: Boolean, effort: Boolean) = """{"id":"$id","capabilities":{
            "image_input":{"supported":$pictures},"structured_outputs":{"supported":true},
            "effort":{"supported":$effort,"low":{"supported":$effort}}}}"""
        val models = listOf(
            model("claude-haiku-5-5", pictures = true, effort = true),
            model("claude-old", pictures = true, effort = false),
            model("claude-blind", pictures = false, effort = true),
            """{"id":"claude-says-nothing"}""",
        )
        provider.answers(200, """{"data":[${models.joinToString()}],"has_more":false}""")
        assertEquals(AiReply.Ok(listOf("claude-haiku-5-5")), provider.claude().models())
        assertEquals("GET", provider.question().method)
    }
}
