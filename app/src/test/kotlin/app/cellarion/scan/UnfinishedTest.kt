package app.cellarion.scan

import androidx.lifecycle.SavedStateHandle
import app.cellarion.addon.Failure
import app.cellarion.addon.KnownWine
import app.cellarion.addon.LabelPhoto
import app.cellarion.addon.NewTip
import app.cellarion.addon.NewWine
import app.cellarion.addon.NewWish
import app.cellarion.addon.Reply
import app.cellarion.addon.Vintage
import app.cellarion.addon.WineId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

class UnfinishedTest {
    private val saved = SavedStateHandle()
    private val unfinished = Unfinished(saved)
    private val wish = NewWish(KnownWine(WineId("a")), Vintage.Year(2019))

    @Test
    fun `the same thing keeps its name until there is an answer, also after Android closed the app`() {
        val key = unfinished.keyFor(wish)
        unfinished.answered(wish, Reply.Failed(Failure.NoAnswer))
        unfinished.answered(wish, Reply.Failed(Failure.ServerTrouble(502)))
        assertEquals(key, unfinished.keyFor(wish))
        assertEquals(key, Unfinished(saved).keyFor(wish))
    }

    @Test
    fun `after an answer the next one is another`() {
        val key = unfinished.keyFor(wish)
        unfinished.answered(wish, Reply.Ok(Unit))
        assertNotEquals(key, unfinished.keyFor(wish))
    }

    /** Cellarion refuses a name that comes with something else than before. */
    @Test
    fun `another photo of the same wine has another name`() {
        val tip = NewTip(NewWine("Silvaner", "Germany"))
        val (one, other) = List(2) { tip.copy(photo = LabelPhoto(byteArrayOf(1))) }
        assertEquals(3, listOf(tip, one, other).map(unfinished::keyFor).toSet().size)
        assertEquals(unfinished.keyFor(one), unfinished.keyFor(one))
    }

    @Test
    fun `another year has another name`() {
        assertNotEquals(unfinished.keyFor(wish), unfinished.keyFor(wish.copy(vintage = Vintage.Year(2016))))
    }
}
