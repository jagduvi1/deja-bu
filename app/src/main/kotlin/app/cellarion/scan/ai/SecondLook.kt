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
import app.cellarion.ai.AiUse
import app.cellarion.ai.LabelFacts
import app.cellarion.scan.find.WineCountry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

/** What the phone read, and what Cellarion said about it. */
data class FirstLook(val question: Label, val check: WineCheck)

/** What came of the AI's look at the same photo, and what it took. */
sealed interface Seen {
    val use: AiUse?

    /** The AI read a wine, and Cellarion has answered about it. */
    data class Answered(
        val facts: LabelFacts,
        val question: NewWine,
        val check: WineCheck,
        override val use: AiUse?,
    ) : Seen

    /** The AI read something. The name or the country is missing ([question] is null), or Cellarion did not answer. */
    data class OnlyRead(val facts: LabelFacts, val question: NewWine?, override val use: AiUse?) : Seen

    /** [why] is null when the member did not want to wait. */
    data class Nothing(val why: AiTrouble?, override val use: AiUse? = null) : Seen
}

/**
 * The phone and Cellarion always try first, and that costs nothing. Only when the phone finds no text, or Cellarion is
 * not sure, the member's own AI reads the same photo, and Cellarion is asked once more with what it read.
 */
class SecondLook(
    private val ai: Ai,
    private val api: CellarionApi,
    private val scope: CoroutineScope,
    /** The first look is null when the phone found no text. */
    private val onDone: (FirstLook?, Seen) -> Unit,
) {
    val isOn: Boolean get() = ai.isOn
    var isLooking by mutableStateOf(false)
        private set

    private var photo: LabelPhoto? = null
    private var first: FirstLook? = null
    private var work: Job? = null

    /** The photo that the phone reads now. It waits here for [start], and is forgotten with the next step. */
    fun keep(photo: LabelPhoto?) {
        this.photo = photo
    }

    /** False when there is nothing to look at: no AI, or no new photo. */
    fun start(first: FirstLook?): Boolean {
        val photo = photo?.takeIf { isOn } ?: return false
        this.photo = null
        this.first = first
        isLooking = true
        work = scope.launch {
            val seen = look(photo)
            // Renewing a key is not stopped halfway, so this can come here although nobody waits any more.
            ensureActive()
            done(seen)
        }
        return true
    }

    /** The member does not want to wait: what the phone found has to do. */
    fun skip() {
        if (!isLooking) return
        work?.cancel()
        done(Seen.Nothing(why = null))
    }

    /** The member went somewhere else. */
    fun cancel() {
        work?.cancel()
        isLooking = false
        photo = null
        first = null
    }

    private fun done(seen: Seen) {
        val before = first
        isLooking = false
        first = null
        onDone(before, seen)
    }

    private suspend fun look(photo: LabelPhoto): Seen {
        val read = ai.read(photo)
        val facts = when (read) {
            is AiReply.Failed -> return Seen.Nothing(read.why, read.use)
            is AiReply.Ok -> read.value
        }
        val wine = facts.toNewWine() ?: return Seen.OnlyRead(facts, question = null, read.use)
        return when (val reply = api.checkWine(wine)) {
            is Reply.Failed -> Seen.OnlyRead(facts, wine, read.use)
            is Reply.Ok -> Seen.Answered(facts, wine, reply.value, read.use)
        }
    }
}

/** Null when the label did not show the name or the country: without them Cellarion cannot look. */
internal fun LabelFacts.toNewWine(): NewWine? {
    val name = name ?: return null
    val country = knownCountry()?.english ?: return null
    return NewWine(name, country, producer, region, appellation, type)
}

/** False when the member has corrected it to another wine. */
internal fun LabelFacts.isAbout(wine: NewWine) = wine.name == name && wine.producer == producer

internal fun LabelFacts.knownCountry(): WineCountry? = WineCountry.named(country)
