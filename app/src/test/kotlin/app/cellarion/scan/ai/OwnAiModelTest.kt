package app.cellarion.scan.ai

import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import app.cellarion.addon.Secret
import app.cellarion.ai.AiReply
import app.cellarion.ai.AiSettings
import app.cellarion.ai.AiTrouble
import app.cellarion.ai.Provider
import app.cellarion.scan.MainThreadRule
import app.cellarion.scan.Screen
import app.cellarion.scan.TestApp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import org.junit.Rule

class OwnAiModelTest {
    @get:Rule
    val mainThread = MainThreadRule()

    private val app = TestApp()
    private val ai = app.ai

    private fun open(): OwnAiModel {
        app.model.openOwnAi()
        return assertIs<Screen.OwnAi>(app.model.screen).model
    }

    private fun OwnAiModel.type(newKey: String) = key.setTextAndPlaceCursorAtEnd(newKey)

    @Test
    fun `a key is kept only after it has worked, and then counts at once`() {
        val form = open()
        form.tryIt()
        assertTrue(form.isKeyMissing)
        assertTrue(ai.photos.isEmpty())

        form.type(" sk-ant-new-key-1234 \n")
        ai.reads = AiReply.Failed(AiTrouble.WRONG_KEY)
        form.tryIt()
        assertEquals(AiTest.Failed(AiTrouble.WRONG_KEY), form.test)
        assertNull(ai.settings.value)
        assertFalse(app.model.ai.isOn)

        ai.reads = AiReply.Ok(TestAi.SILVANER)
        form.tryIt()
        assertEquals(AiTest.Works, form.test)
        val expected = AiSettings(Provider.CLAUDE, Secret("sk-ant-new-key-1234"), "claude-haiku-5-5")
        assertEquals(expected, ai.settings.value)
        assertTrue(app.model.ai.isOn)
        assertEquals("1234", form.keyEnd)
        assertFalse(form.isTypingKey)
        assertEquals("", form.key.text.toString(), "the key does not stay in a field")
    }

    @Test
    fun `a model that reads the test label wrong is not used`() {
        val form = open()
        form.type("sk-ant-new-key-1234")
        ai.readsTestLabelWrong = true
        form.tryIt()
        assertEquals(AiTest.ReadItWrong, form.test)
        assertNull(ai.settings.value)
    }

    @Test
    fun `the key of one provider is never sent to another`() {
        ai.isOn()
        val form = open()
        form.choose(Provider.OPENAI)
        assertTrue(form.isTypingKey)
        assertEquals("gpt-6-luna", form.model)
        form.tryIt()
        form.openModels()
        assertTrue(form.isKeyMissing)
        assertTrue(ai.opened.isEmpty())

        form.type("sk-openai-key-5678")
        form.tryIt()
        assertEquals(AiSettings(Provider.OPENAI, Secret("sk-openai-key-5678"), "gpt-6-luna"), ai.settings.value)
    }

    @Test
    fun `another model is chosen from the list, and the kept key goes along`() {
        ai.isOn()
        val form = open()
        form.openModels()
        assertEquals(Models.There(listOf("claude-haiku-5-5", "claude-opus-5-6")), form.models)
        form.chooseModel("claude-opus-5-6")
        assertNull(form.models)
        assertEquals("claude-haiku-5-5", ai.settings.value?.model, "not before it has worked")
        form.tryIt()
        assertEquals(AiSettings(Provider.CLAUDE, TestAi.KEY, "claude-opus-5-6"), ai.settings.value)
    }

    @Test
    fun `searching the web is a choice of its own, and only where it works`() {
        ai.isOn()
        val form = open()
        assertFalse(form.searchesWeb)
        form.searchWeb(true)
        assertEquals(true, ai.settings.value?.searchesWeb)
        form.choose(Provider.OPENAI)
        assertFalse(form.searchesWeb)
        assertEquals(true, ai.settings.value?.searchesWeb, "nothing is changed before the new key works")
    }

    @Test
    fun `a program at home needs an address and a model, and no key`() {
        val form = open()
        form.choose(Provider.OWN)
        form.tryIt()
        assertTrue(form.isAddressWrong && form.isModelMissing)
        assertFalse(form.isKeyMissing)

        for (address in listOf("http://ai.example.com", "http://192.168.1.10:11434")) {
            form.address.setTextAndPlaceCursorAtEnd(address)
            assertTrue(form.needsHttps, address)
        }
        form.address.setTextAndPlaceCursorAtEnd("192.168.1.10:11434")
        form.chooseModel("gemma4")
        form.tryIt()
        val expected = AiSettings(Provider.OWN, null, "gemma4", "https://192.168.1.10:11434/v1/")
        assertEquals(expected, ai.settings.value)
    }

    @Test
    fun `a text that is no whole key is never sent`() {
        val form = open()
        for (text in listOf("sk-ant-\u2026abcd", "sk-ant-\u200babcd", "sk ant abcd")) {
            form.type(text)
            form.tryIt()
            form.openModels()
            assertTrue(form.isKeyWrong, text)
        }
        assertTrue(ai.opened.isEmpty())
    }

    @Test
    fun `the key for one own address is never sent to another`() {
        ai.isOn(provider = Provider.OWN)
        val form = open()
        assertFalse(form.isTypingKey)
        form.address.setTextAndPlaceCursorAtEnd("192.168.1.50:1234")
        assertTrue(form.isTypingKey)
        form.chooseModel("gemma4")
        form.tryIt()
        assertNull(ai.opened.last().key)
    }

    @Test
    fun `a test that ends after the member has left saves nothing`() {
        val form = open()
        form.type("sk-ant-new-key-1234")
        ai.answersAfter = 10.seconds
        form.tryIt()
        app.model.back()
        app.model.removeConnection(keepServer = false)
        mainThread.waits(20.seconds)
        assertNull(ai.settings.value)
        assertNull(ai.count.value)
        assertFalse(app.model.ai.isOn)
    }

    @Test
    fun `turning the web off while a test runs counts`() {
        ai.isOn(searchesWeb = true)
        val form = open()
        ai.answersAfter = 10.seconds
        form.tryIt()
        form.searchWeb(false)
        mainThread.waits(20.seconds)
        assertEquals(AiTest.Works, form.test)
        assertEquals(false, ai.settings.value?.searchesWeb)
    }

    @Test
    fun `removing the key deletes it`() {
        ai.isOn()
        val form = open()
        form.remove()
        assertNull(ai.settings.value)
        assertTrue(form.isTypingKey)
        assertFalse(form.isSaved)
        assertEquals("", form.keyEnd)
    }
}
