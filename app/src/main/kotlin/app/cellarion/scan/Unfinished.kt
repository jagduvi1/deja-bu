package app.cellarion.scan

import androidx.lifecycle.SavedStateHandle
import app.cellarion.addon.Failure
import app.cellarion.addon.Reply
import app.cellarion.addon.RequestKey
import app.cellarion.addon.Vintage
import app.cellarion.addon.WineId

/**
 * What must still be there after Android closed the app in the background: the wine on the screen, and the names of
 * adds that have no answer yet. Android keeps it only until the member closes the app.
 */
class Unfinished(private val saved: SavedStateHandle) {
    var wine: WineId?
        get() = saved.get<String>(WINE)?.let(::WineId)
        set(value) = saved.set(WINE, value?.value)

    var year: Vintage?
        get() = Vintage.of(saved[YEAR])
        set(value) = saved.set(YEAR, value?.wire)

    /**
     * The name for adding exactly this, [adding] being the whole wish or bottle. It stays the same until there is an
     * answer, so pressing the button again cannot add it twice.
     */
    fun keyFor(adding: Any): RequestKey {
        val name = KEY_FOR + adding
        val key = saved.get<String>(name)?.let(::RequestKey) ?: RequestKey.new()
        saved[name] = key.value
        return key
    }

    /** With an answer, the next press adds another one. */
    fun answered(adding: Any, reply: Reply<*>) {
        if (reply is Reply.Ok || (reply is Reply.Failed && !reply.why.mayHaveWorked)) {
            saved.remove<String>(KEY_FOR + adding)
        }
    }

    private companion object {
        const val WINE = "wine"
        const val YEAR = "year"
        const val KEY_FOR = "key for "
    }
}

/** True when Cellarion may have done what was asked, although no answer says so. */
val Failure.mayHaveWorked: Boolean get() = this == Failure.NoAnswer || this is Failure.ServerTrouble
