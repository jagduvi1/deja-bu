package app.cellarion.scan.ai

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.cellarion.addon.LabelPhoto
import app.cellarion.addon.Store
import app.cellarion.ai.AboutWine
import app.cellarion.ai.AiReply
import app.cellarion.ai.AiSettings
import app.cellarion.ai.AiTrouble
import app.cellarion.ai.LabelAi
import app.cellarion.ai.LabelFacts
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable

/**
 * How many labels the member's AI has read in one month: they pay for each of them. And who that member is, by the
 * number that Cellarion gives them in this app.
 */
@Serializable
data class AiCount(val month: String, val labels: Int, val member: String? = null)

/** What the phone has to give for [Ai]. */
class AiParts(
    /** Holds the member's key, so it is encrypted. */
    val settings: Store<AiSettings>,
    val count: Store<AiCount>,
    val open: (AiSettings) -> LabelAi,
    /** A made-up label, to find out whether a key and a model work. */
    val testLabel: () -> LabelPhoto,
    /** Like "2026-12". */
    val month: () -> String,
)

/** The member's own AI, when they have given the app a key. Without one nothing here is ever asked. */
class Ai(private val parts: AiParts) {
    var settings: AiSettings? by mutableStateOf(null)
        private set
    private var count: AiCount? by mutableStateOf(null)
    private var member: String? = null
    private val oneAtATime = Mutex()

    val isOn: Boolean get() = settings != null
    val labelsThisMonth: Int get() = count?.takeIf { it.month == parts.month() }?.labels ?: 0

    suspend fun load() {
        settings = parts.settings.read()
        count = parts.count.read()
    }

    suspend fun use(new: AiSettings) = oneAtATime.withLock {
        parts.settings.write(new)
        settings = new
        write(labelsThisMonth)
    }

    /**
     * Cellarion says who is connected. A key stays on the phone when the connection ends by itself, for the member who
     * gave it. When somebody else connects the app, it goes.
     */
    suspend fun isUsedBy(id: String) {
        val owner = count?.member
        if (owner != null && owner != id) forget()
        member = id
        if (isOn && owner == null) oneAtATime.withLock { write(labelsThisMonth) }
    }

    /** The key goes too. Whatever is being written now is written first, and then deleted. */
    suspend fun forget() = oneAtATime.withLock {
        settings = null
        count = null
        parts.settings.clear()
        parts.count.clear()
    }

    /** With settings that are not saved yet. */
    fun openWith(settings: AiSettings): LabelAi = parts.open(settings)

    suspend fun readTestLabel(settings: AiSettings): AiReply<LabelFacts> =
        counted(openWith(settings).read(parts.testLabel()))

    suspend fun read(photo: LabelPhoto): AiReply<LabelFacts> {
        val settings = settings ?: return AiReply.Failed(AiTrouble.WRONG_KEY)
        return counted(openWith(settings).read(photo))
    }

    /** Null when the member did not allow it, or their provider has no way to do it. */
    suspend fun search(wine: LabelFacts): AiReply<AboutWine>? {
        val settings = settings?.takeIf { it.searchesWeb && it.provider.canSearch } ?: return null
        return openWith(settings).search(wine)
    }

    private suspend fun <T> counted(reply: AiReply<T>): AiReply<T> {
        if (reply is AiReply.Ok) write(labelsThisMonth + 1)
        return reply
    }

    private suspend fun write(labels: Int) {
        val now = AiCount(parts.month(), labels, member ?: count?.member)
        count = now
        parts.count.write(now)
    }
}
