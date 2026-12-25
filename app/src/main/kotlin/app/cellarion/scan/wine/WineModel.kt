package app.cellarion.scan.wine

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.cellarion.addon.AboutWine
import app.cellarion.addon.AddedWine
import app.cellarion.addon.Adding
import app.cellarion.addon.CellarionApi
import app.cellarion.addon.Failure
import app.cellarion.addon.KnownWine
import app.cellarion.addon.NewWish
import app.cellarion.addon.Owned
import app.cellarion.addon.Reply
import app.cellarion.addon.Vintage
import app.cellarion.addon.Wine
import app.cellarion.addon.WineToAdd
import app.cellarion.scan.Account
import app.cellarion.scan.Unfinished
import app.cellarion.scan.ai.AiNotes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** What a button that adds something is doing. */
sealed interface AddState {
    data object NotYet : AddState
    data object Sending : AddState
    data class Done(val wine: AddedWine?) : AddState
    data class Failed(val why: Failure) : AddState
}

/** One wine: what the member knows about it already, the year in their hand, and the two ways to keep it. */
class WineModel(
    val wine: ShownWine,
    yearRead: Vintage?,
    private val api: CellarionApi,
    private val account: Account,
    private val unfinished: Unfinished,
    private val scope: CoroutineScope,
    /** Only for a new wine, and only when the member's own AI read the label. */
    val notes: AiNotes? = null,
    /** Cellarion knows a new one after all, and nothing was told. */
    onKnown: (Wine) -> Unit,
    /** Cellarion knows wines that come close to a new one, and nothing was added. */
    private val onWhichWine: (List<Wine>, WineToAdd) -> Unit,
) {
    /** Null when nobody has read it. */
    var year: Vintage? by mutableStateOf(yearRead)
        private set
    var owned: Owned? by mutableStateOf((wine as? ShownWine.Known)?.check?.owned)
        private set
    var wish: AddState by mutableStateOf(wishBefore(yearRead))
        private set

    /** What the wine is like. It comes a moment after the rest, and not for every wine. */
    var about: AboutWine? by mutableStateOf(null)
        private set

    /** Null for a wine that Cellarion knows, and after a wish: that brings a new one to be checked as well. */
    var telling: TellModel? by mutableStateOf(
        (wine as? ShownWine.New)?.let { TellModel(it.wine, api, unfinished, scope, onKnown, onWhichWine) },
    )
        private set

    /** True while the member is asked for the year. */
    var isAskingYear by mutableStateOf(false)
        private set

    /** Not null while the sheet for adding a bottle is open. */
    var sheet: AddBottleModel? by mutableStateOf(null)
        private set

    init {
        unfinished.year = yearRead
        wine.id?.let { id -> scope.launch { about = api.about(id) } }
    }

    fun askYear() {
        isAskingYear = true
    }

    fun closeYear() {
        isAskingYear = false
    }

    /** Another year is another wish. */
    fun changeYear(to: Vintage) {
        isAskingYear = false
        year = to
        unfinished.year = to
        wish = wishBefore(to)
    }

    /**
     * What was on the wishlist before needs no second wish, and a year that nobody has read adds nothing to it. When
     * only other years are known to be on it, the button stays: the member may want the one in their hand too, also
     * when it is a bottle without a year.
     */
    private fun wishBefore(year: Vintage?): AddState {
        val wished = (wine as? ShownWine.Known)?.check?.wished
        val isThere = wished != null && wished.onWishlist &&
            (wished.vintages.isEmpty() || year == null || year == Vintage.Unknown || year in wished.vintages)
        return if (isThere) AddState.Done(wine = null) else AddState.NotYet
    }

    fun addToWishlist() {
        if (wish == AddState.Sending || wish is AddState.Done) return
        val new = NewWish(wine.toAdd, year.takeIf { it != Vintage.Unknown })
        wish = AddState.Sending
        scope.launch {
            val reply = api.addToWishlist(new, unfinished.keyFor(new))
            unfinished.answered(new, reply)
            wish = when (reply) {
                is Reply.Failed -> AddState.Failed(reply.why)
                is Reply.Ok -> when (val adding = reply.value) {
                    is Adding.Done -> AddState.Done(adding.wine).also { telling = null }
                    is Adding.WhichWine -> AddState.NotYet.also { onWhichWine(adding.candidates, new.wine) }
                }
            }
        }
    }

    fun openSheet() {
        val known = wine.toAdd as? KnownWine ?: return
        sheet = AddBottleModel(known, api, account, unfinished, scope, onAdded = ::bottleAdded).also { it.load() }
    }

    fun closeSheet() {
        sheet = null
    }

    /** The screen counts it too, without asking Cellarion again. */
    private fun bottleAdded(vintage: Vintage) {
        owned = owned?.withOneMore(vintage)
    }
}
