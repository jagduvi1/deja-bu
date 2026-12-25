package app.cellarion.scan.ai

import app.cellarion.addon.Failure
import app.cellarion.addon.Label
import app.cellarion.addon.NewWine
import app.cellarion.addon.Right
import app.cellarion.addon.Vintage
import app.cellarion.addon.WineCheck
import app.cellarion.addon.WineType
import app.cellarion.addon.fake.Samples
import app.cellarion.ai.AiReply
import app.cellarion.ai.AiTrouble
import app.cellarion.scan.MainThreadRule
import app.cellarion.scan.Screen
import app.cellarion.scan.TestApp
import app.cellarion.scan.camera.Hint
import app.cellarion.scan.wine.ShownWine
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import org.junit.Rule

/** From a photo to a wine, with the member's own AI and without. */
class SecondLookTest {
    @get:Rule
    val mainThread = MainThreadRule()

    private val app = TestApp()
    private val ai = app.ai
    private val model get() = app.model

    private fun new() = assertIs<ShownWine.New>(assertIs<Screen.OneWine>(model.screen).model.wine)

    @Test
    fun `without a key no photo is kept, and nobody is asked`() {
        app.photoOf("WEINGUT NIEMAND", "SILVANER")
        assertIs<Screen.NotFound>(model.screen)
        assertTrue(ai.opened.isEmpty())
    }

    @Test
    fun `a wine that Cellarion is sure about needs no AI`() {
        ai.isOn()
        app.photoOf("Barolo Cannubi", "Cantina Esempio", "2019")
        assertIs<Screen.OneWine>(model.screen)
        assertTrue(ai.photos.isEmpty())
    }

    @Test
    fun `a barcode that is not known needs no AI either, because there is no photo`() {
        ai.isOn()
        model
        app.reader.barcodes.tryEmit("3012345678900")
        model.ask.ask(Label(emptyList(), "3012345678900"))
        assertEquals(Hint.BARCODE_UNKNOWN, model.camera.hint)
        assertTrue(ai.photos.isEmpty())
    }

    @Test
    fun `when Cellarion does not know the label, the AI reads the same photo and Cellarion is asked about that`() {
        ai.isOn()
        app.photoOf("WEINGUT NIEMAND", "SILVANFR")
        assertSame(app.reader.photo, ai.photos.single())
        assertEquals(
            NewWine("Silvaner", "Germany", "Weingut Niemand", "Franken", null, WineType.WHITE),
            app.api.questions.last(),
        )
        val shown = assertIs<Screen.OneWine>(model.screen).model
        assertEquals("Silvaner", new().name)
        assertEquals(listOf("Franken", "Germany"), new().places, "what goes to Cellarion is seen")
        assertEquals(Vintage.Year(2021), shown.year)
        assertEquals(TestAi.SILVANER.about, shown.notes?.about?.text)
        assertEquals(1, model.ai.labelsThisMonth)
    }

    @Test
    fun `when the AI makes Cellarion sure, the wine opens at once`() {
        ai.isOn()
        ai.reads = AiReply.Ok(TestAi.TEST_FACTS.copy(name = "Barolo Cannubi"))
        app.photoOf("Cantina Esempio")
        val shown = assertIs<Screen.OneWine>(model.screen).model
        assertEquals(Samples.baroloCannubi.wine.id, shown.wine.id)
        assertEquals(Vintage.Year(2019), shown.year)
        assertNull(shown.notes, "what Cellarion knows is better")

        // The AI can be wrong. What the phone found without it is one press away.
        model.notThisWine(shown.wine)
        assertEquals(listOf(Samples.barolo.wine), assertIs<Screen.WhichWine>(model.screen).wines)
    }

    @Test
    fun `an answer that comes when nobody waits any more opens nothing`() {
        ai.isOn()
        app.photoOf()
        assertEquals("Silvaner", new().name)
        model.back()
        // The right was taken away in Cellarion. The app says so, and stays there.
        app.api.member = app.api.member.copy(rights = setOf(Right.IDENTITY))
        app.photoOf()
        assertEquals(Screen.AskMissing, model.screen)
    }

    @Test
    fun `trouble with the AI is forgotten on the next screen`() {
        ai.isOn()
        ai.reads = AiReply.Failed(AiTrouble.WRONG_KEY)
        app.photoOf()
        assertEquals(AiTrouble.WRONG_KEY, model.camera.aiTrouble)
        model.openSettings()
        model.back()
        assertNull(model.camera.aiTrouble)
    }

    @Test
    fun `when the AI fails, the member sees what the phone found, and why`() {
        ai.isOn()
        ai.reads = AiReply.Failed(AiTrouble.NO_MONEY)
        app.photoOf("Cantina Esempio", "2016")
        val shown = assertIs<Screen.OneWine>(model.screen)
        assertEquals(Samples.baroloCannubi.wine.id, shown.model.wine.id)
        assertEquals(listOf(Samples.barolo.wine), shown.doubt?.others)
        assertEquals(AiTrouble.NO_MONEY, shown.doubt?.aiTrouble)
        assertEquals(0, model.ai.labelsThisMonth)

        model.back()
        app.photoOf("WEINGUT NIEMAND")
        assertEquals(AiTrouble.NO_MONEY, assertIs<Screen.NotFound>(model.screen).aiTrouble)
    }

    @Test
    fun `the wines that the phone found stay, and none of them leads to what the AI read`() {
        ai.isOn()
        app.photoOf("Cantina Esempio", "2016")
        val doubt = assertNotNull(assertIs<Screen.OneWine>(model.screen).doubt)
        assertEquals(listOf(Samples.barolo.wine), doubt.others)
        model.noneOfThese(doubt.asked)
        assertEquals("Silvaner", new().name)
        assertEquals(TestAi.SILVANER.about, assertIs<Screen.OneWine>(model.screen).model.notes?.about?.text)
    }

    @Test
    fun `a photo without any text goes to the AI as well`() {
        ai.isOn()
        app.photoOf()
        assertEquals("Silvaner", new().name)

        model.back()
        ai.reads = AiReply.Failed(AiTrouble.WRONG_KEY)
        app.photoOf()
        assertEquals(Screen.Camera, model.screen)
        assertEquals(Hint.NO_TEXT to AiTrouble.WRONG_KEY, model.camera.hint to model.camera.aiTrouble)
    }

    @Test
    fun `a label of which the AI read only a part helps to describe the wine`() {
        ai.isOn()
        ai.reads = AiReply.Ok(TestAi.SILVANER.copy(name = null))
        app.photoOf("WEINGUT NIEMAND")
        assertIs<Screen.NotFound>(model.screen)
        model.describe()
        val form = assertIs<Screen.Describe>(model.screen).form
        assertEquals("Weingut Niemand" to "", form.producer to form.name)
        assertEquals("Germany", form.country?.english)
    }

    @Test
    fun `what the AI read wrong can be corrected`() {
        ai.isOn()
        app.photoOf("WEINGUT NIEMAND")
        model.describeMore()
        val form = assertIs<Screen.Describe>(model.screen).form
        form.name = "Silvaner Alte Reben"
        val wine = checkNotNull(form.toWine())
        assertNull(wine.region, "nobody has seen it for this wine")
        model.ask.ask(wine)
        assertEquals("Silvaner Alte Reben", new().name)
        assertNull(assertIs<Screen.OneWine>(model.screen).model.notes, "they are about the other wine")
        model.describeMore()
        assertSame(form, assertIs<Screen.Describe>(model.screen).form)
    }

    @Test
    fun `the member need not wait, and nothing comes after them`() {
        ai.isOn()
        ai.answersAfter = 10.seconds
        app.photoOf("Cantina Esempio", "2016")
        assertTrue(model.look.isLooking && model.camera.isBusy)
        model.look.skip()
        val shown = assertIs<Screen.OneWine>(model.screen)
        mainThread.waits(20.seconds)
        assertSame(shown, model.screen)

        model.back()
        app.photoOf("Cantina Esempio", "2016")
        model.back()
        assertFalse(model.camera.isBusy)
        mainThread.waits(20.seconds)
        assertEquals(Screen.Camera, model.screen)
    }

    @Test
    fun `when Cellarion does not answer the second time, the first answer counts`() {
        ai.isOn()
        ai.answersAfter = 2.seconds
        app.photoOf("WEINGUT NIEMAND")
        app.api.failure = Failure.NoAnswer
        mainThread.waits(3.seconds)
        assertIs<Screen.NotFound>(model.screen)
    }

    @Test
    fun `without text, and without an answer from Cellarion, the member sees what the AI read`() {
        ai.isOn()
        ai.answersAfter = 2.seconds
        app.photoOf()
        app.api.failure = Failure.NoNetwork
        mainThread.waits(3.seconds)
        val form = assertIs<Screen.Describe>(model.screen).form
        assertEquals("Silvaner" to "Weingut Niemand", form.name to form.producer)
    }

    @Test
    fun `the web is searched only for a wine that Cellarion does not know, and once`() {
        ai.isOn(searchesWeb = true)
        app.photoOf("Barolo Cannubi", "Cantina Esempio", "2019")
        assertTrue(ai.searches.isEmpty())
        model.back()

        app.photoOf("WEINGUT NIEMAND")
        val notes = checkNotNull(assertIs<Screen.OneWine>(model.screen).model.notes)
        assertEquals(TestAi.ON_THE_WEB, notes.about)
        model.describeMore()
        model.ask.ask(checkNotNull(assertIs<Screen.Describe>(model.screen).form.toWine()))
        assertEquals(TestAi.ON_THE_WEB, assertIs<Screen.OneWine>(model.screen).model.notes?.about)
        assertEquals(1, ai.searches.size)
    }

    @Test
    fun `without the switch the web is never searched, and a failed search leaves what there was`() {
        ai.isOn(searchesWeb = false)
        app.photoOf("WEINGUT NIEMAND")
        assertTrue(ai.searches.isEmpty())

        val other = TestApp()
        other.ai.isOn(searchesWeb = true).finds = AiReply.Failed(AiTrouble.TOO_MANY)
        other.photoOf("WEINGUT NIEMAND")
        val notes = checkNotNull(assertIs<Screen.OneWine>(other.model.screen).model.notes)
        assertEquals(TestAi.SILVANER.about to AiTrouble.TOO_MANY, notes.about?.text to notes.trouble)
    }

    @Test
    fun `the page says what the AI took for this bottle, and nothing when it was not asked`() {
        app.photoOf("Barolo Cannubi", "Cantina Esempio", "2019")
        assertNull(model.aiUse)

        val other = TestApp()
        other.ai.isOn(searchesWeb = true)
        other.photoOf("WEINGUT NIEMAND")
        assertEquals(21_154, other.model.aiUse?.tokens, "reading and searching")
        assertEquals(2, other.model.aiUse?.searches)

        // Correcting what it read asks nobody again.
        other.model.describeMore()
        other.model.ask.ask(checkNotNull(assertIs<Screen.Describe>(other.model.screen).form.toWine()))
        assertEquals(21_154, other.model.aiUse?.tokens)
    }

    @Test
    fun `a wine that Cellarion knew after the AI had read the label cost something too, and so did a try that failed`() {
        ai.isOn().reads = AiReply.Ok(TestAi.TEST_FACTS.copy(name = "Barolo Cannubi"), TestAi.READING)
        app.photoOf("Cantina Esempio")
        assertIs<ShownWine.Known>(assertIs<Screen.OneWine>(model.screen).model.wine)
        assertEquals(TestAi.READING, model.aiUse)

        val other = TestApp()
        other.ai.isOn().reads = AiReply.Failed(AiTrouble.DECLINED, TestAi.READING)
        other.photoOf("WEINGUT NIEMAND")
        assertIs<Screen.NotFound>(other.model.screen)
        assertEquals(TestAi.READING, other.model.aiUse)

        // One more photo of the same bottle, and then the next bottle.
        other.model.photoOfTheSame()
        other.photoOf("WEINGUT NIEMAND")
        assertEquals(TestAi.READING.tokens * 2, other.model.aiUse?.tokens)
        other.model.back()
        other.photoOf("WEINGUT NIEMAND")
        assertEquals(TestAi.READING, other.model.aiUse)
    }

    @Test
    fun `labels are counted by month`() {
        ai.isOn()
        ai.count.value = AiCount("2026-12", 11)
        app.photoOf("WEINGUT NIEMAND")
        assertEquals(12, model.ai.labelsThisMonth)
        assertEquals(AiCount("2026-12", 12, Samples.member.id), ai.count.value)
        ai.month = "2027-01"
        assertEquals(0, model.ai.labelsThisMonth)
    }

    @Test
    fun `the key is deleted with everything else when the member removes the connection`() {
        ai.isOn()
        ai.count.value = AiCount("2026-12", 3)
        model.removeConnection(keepServer = false)
        assertNull(ai.settings.value)
        assertNull(ai.count.value)
        assertFalse(model.ai.isOn)
    }

    @Test
    fun `Cellarion is never told what the AI said`() {
        ai.isOn()
        app.photoOf("WEINGUT NIEMAND")
        assertTrue(app.api.tips.isEmpty() && app.api.wishes.isEmpty() && app.api.bottles.isEmpty())
        val asked = app.api.questions.joinToString()
        assertFalse(TestAi.SILVANER.about!! in asked || TestAi.KEY.value in asked)
        assertTrue(app.api.questions.none { it is WineCheck })
    }
}
