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
    val open: suspend (AiSettings) -> LabelAi,
    /** A made-up label, to find out whether a key and a model work. */
    val testLabel: () -> LabelPhoto,
    /** Like "2026-12". */
    val month: () -> String,
)

/**
 * The member's own AI, when they have given the app a key. Without one nothing here is ever asked.
 *
 * They pay for what the key is used for. It stays on the phone when their connection ends by itself, and the next one
 * who connects can be somebody else. So it is used, shown and changed only while the app knows that it is theirs.
 */
class Ai(private val parts: AiParts) {
    private var kept: AiSettings? by mutableStateOf(null)
    private var count: AiCount? by mutableStateOf(null)

    /** Who is connected. Null when nobody is, or as long as Cellarion has not said who. */
    private var member: String? = null
    private var isTheirs by mutableStateOf(false)
    private val oneAtATime = Mutex()

    /** Of the member who is connected. */
    val settings: AiSettings? get() = kept?.takeIf { isTheirs }
    val isOn: Boolean get() = settings != null

    /** There is a key on this phone, whoever gave it. */
    val hasKey: Boolean get() = kept != null
    val labelsThisMonth: Int get() = count?.takeIf { it.month == parts.month() }?.labels ?: 0

    suspend fun load() {
        kept = parts.settings.read()
        count = parts.count.read()
    }

    /**
     * The connection of last time is there, and [id] is who had it, if Cellarion has ever said so. A key that belongs
     * to nobody by name was given while this connection was there.
     */
    fun goesOnWith(id: String?) {
        val owner = count?.member
        member = id
        isTheirs = owner == null || owner == id
    }

    /** Somebody has connected, and [isUsedBy] will say who. */
    suspend fun startsAnew() {
        member = null
        isTheirs = false
        forgetNobodys()
    }

    /** Cellarion says who is connected. When the key is somebody else's, it goes. */
    suspend fun isUsedBy(id: String) {
        val owner = count?.member
        if (owner != null && owner != id) forget()
        member = id
        isTheirs = true
        if (hasKey && owner == null) oneAtATime.withLock { write(labelsThisMonth, id) }
    }

    /** The connection has ended by itself. The key waits for its member. */
    suspend fun waits() {
        member = null
        isTheirs = false
        forgetNobodys()
    }

    private suspend fun forgetNobodys() {
        val isThere = hasKey || count != null
        if (isThere && count?.member == null) forget()
    }

    /** Whoever is connected has given this key. */
    suspend fun use(new: AiSettings) = oneAtATime.withLock {
        val owner = count?.member
        parts.settings.write(new)
        write(if (owner == null || owner == member) labelsThisMonth else 0, member)
        kept = new
        isTheirs = true
    }

    /** The key goes too. Whatever is being written now is written first, and then deleted. */
    suspend fun forget() = oneAtATime.withLock {
        kept = null
        count = null
        parts.settings.clear()
        parts.count.clear()
    }

    /** With settings that are not saved yet. */
    suspend fun openWith(settings: AiSettings): LabelAi = parts.open(settings)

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
        if (reply is AiReply.Ok) write(labelsThisMonth + 1, count?.member ?: member)
        return reply
    }

    private suspend fun write(labels: Int, owner: String?) {
        val now = AiCount(parts.month(), labels, owner)
        count = now
        parts.count.write(now)
    }
}
