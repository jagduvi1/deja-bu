package app.cellarion.scan.ai

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.cellarion.addon.CellarionApi
import app.cellarion.addon.Label
import app.cellarion.addon.LabelPhoto
import app.cellarion.addon.NewWine
import app.cellarion.addon.Reply
import app.cellarion.addon.WineCheck
import app.cellarion.ai.AiReply
import app.cellarion.ai.AiTrouble
import app.cellarion.ai.LabelFacts
import app.cellarion.scan.find.WineCountry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** What the phone read, and what Cellarion said about it. */
data class FirstLook(val question: Label, val check: WineCheck)

/** What came out of it. Without [question] and [check] the first look is all there is. */
data class LookedTwice(
    val first: FirstLook?,
    val facts: LabelFacts? = null,
    val question: NewWine? = null,
    val check: WineCheck? = null,
    val trouble: AiTrouble? = null,
)

/**
 * The phone and Cellarion always try first, and that costs nothing. Only when they are not sure, the member's own AI
 * reads the same photo, and Cellarion is asked once more with what it read.
 */
class SecondLook(
    private val ai: Ai,
    private val api: CellarionApi,
    private val scope: CoroutineScope,
    private val onDone: (LookedTwice) -> Unit,
) {
    val isOn: Boolean get() = ai.isOn
    var isLooking by mutableStateOf(false)
        private set

    private var photo: LabelPhoto? = null
    private var first: FirstLook? = null
    private var work: Job? = null

    /** The photo that the phone reads now. It is forgotten as soon as it is not needed. */
    fun keep(photo: LabelPhoto?) {
        this.photo = photo
    }

    /** False when there is nothing to look at: no AI, or no new photo. */
    fun start(first: FirstLook?): Boolean {
        val photo = photo?.takeIf { isOn } ?: return false
        this.photo = null
        this.first = first
        isLooking = true
        work = scope.launch { done(look(photo, first)) }
        return true
    }

    /** The member does not want to wait: what the phone found has to do. */
    fun skip() {
        if (!isLooking) return
        work?.cancel()
        done(LookedTwice(first))
    }

    /** The member went somewhere else. */
    fun cancel() {
        work?.cancel()
        isLooking = false
        photo = null
        first = null
    }

    private fun done(result: LookedTwice) {
        isLooking = false
        first = null
        onDone(result)
    }

    private suspend fun look(photo: LabelPhoto, first: FirstLook?): LookedTwice {
        val facts = when (val reply = ai.read(photo)) {
            is AiReply.Failed -> return LookedTwice(first, trouble = reply.why)
            is AiReply.Ok -> reply.value
        }
        // Without a name and a country Cellarion cannot look. What there is helps the member to describe the wine.
        val wine = facts.toNewWine() ?: return LookedTwice(first, facts, trouble = AiTrouble.NOT_UNDERSTOOD)
        return when (val reply = api.checkWine(wine)) {
            is Reply.Failed -> LookedTwice(first, facts)
            is Reply.Ok -> LookedTwice(first, facts, wine, reply.value)
        }
    }
}

/** Null when the label did not show the name or the country. */
internal fun LabelFacts.toNewWine(): NewWine? {
    val name = name ?: return null
    val country = knownCountry()?.english ?: return null
    return NewWine(name, country, producer, region, appellation, type)
}

internal fun LabelFacts.knownCountry(): WineCountry? = WineCountry.named(country)
