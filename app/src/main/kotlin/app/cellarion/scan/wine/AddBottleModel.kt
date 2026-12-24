package app.cellarion.scan.wine

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.cellarion.addon.Adding
import app.cellarion.addon.Cellar
import app.cellarion.addon.CellarId
import app.cellarion.addon.CellarionApi
import app.cellarion.addon.Failure
import app.cellarion.addon.KnownWine
import app.cellarion.addon.NewBottle
import app.cellarion.addon.Price
import app.cellarion.addon.Reply
import app.cellarion.addon.Vintage
import app.cellarion.scan.Account
import app.cellarion.scan.Unfinished
import app.cellarion.scan.mayHaveWorked
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** The sheet that adds one bottle to a cellar. */
class AddBottleModel(
    private val wine: KnownWine,
    private val api: CellarionApi,
    private val account: Account,
    private val unfinished: Unfinished,
    private val scope: CoroutineScope,
    private val onAdded: (Vintage) -> Unit,
) {
    /** Null until Cellarion has answered. */
    var cellars: Reply<List<Cellar>>? by mutableStateOf(null)
        private set
    var chosen: Cellar? by mutableStateOf(null)
        private set
    var price by mutableStateOf("")
        private set
    var state: AddState by mutableStateOf(AddState.NotYet)
        private set

    /** How many bottles this sheet has added. */
    var added by mutableIntStateOf(0)
        private set

    /** What is wrong in the form is only said after the member pressed Add. */
    private var isChecked by mutableStateOf(false)
    val isCellarMissing: Boolean get() = isChecked && chosen == null
    val isPriceWrong: Boolean get() = isChecked && price.isNotBlank() && amountIn(price) == null

    /** The price is in the member's own currency. Without one there is nothing to ask for. */
    val currency: String? get() = account.remembered?.currency

    /** After a lost answer only the very same bottle can be sent again without adding it twice. */
    val isLocked: Boolean
        get() = state.let { it == AddState.Sending || (it is AddState.Failed && it.why.mayHaveWorked) }

    fun load() {
        cellars = null
        scope.launch {
            val reply = api.cellars()
            cellars = if (reply is Reply.Ok) Reply.Ok(reply.value.ownFirst()) else reply
            if (reply is Reply.Ok) chosen = reply.value.usual()
        }
    }

    fun choose(cellar: Cellar) {
        chosen = cellar
    }

    fun changePrice(to: String) {
        price = to
    }

    /** The bottle goes in as [year]. A year nobody read is sent as "unknown", which is not the same as "no year". */
    fun add(year: Vintage?) {
        isChecked = true
        val cellar = chosen
        if (cellar == null || isPriceWrong || state == AddState.Sending) return
        val vintage = year ?: Vintage.Unknown
        val amount = amountIn(price)
        val bottle = NewBottle(cellar.id, wine, vintage, currency?.let { code -> amount?.let { Price(it, code) } })
        state = AddState.Sending
        scope.launch {
            val reply = api.addBottle(bottle, unfinished.keyFor(bottle))
            unfinished.answered(bottle, reply)
            when (reply) {
                is Reply.Ok -> done(reply.value, vintage, cellar.id)
                is Reply.Failed -> failed(reply.why)
            }
        }
    }

    private suspend fun done(adding: Adding, vintage: Vintage, cellar: CellarId) {
        state = AddState.Done((adding as? Adding.Done)?.wine)
        added++
        onAdded(vintage)
        account.rememberCellar(cellar)
    }

    private fun failed(why: Failure) {
        state = AddState.Failed(why)
        if (why == Failure.CellarGone) load()
    }

    /** A bottle seldom goes into somebody else's cellar. Otherwise they stay as the server puts them. */
    private fun List<Cellar>.ownFirst() = sortedBy { it.isShared }

    /** The cellar of last time, or the only one. Else the member chooses: a guess could put it in a wrong place. */
    private fun List<Cellar>.usual() = find { it.id == account.remembered?.lastCellar } ?: singleOrNull()
}

/** "12.50", "12,50" or "12". Null for anything else, and for less than nothing. */
fun amountIn(text: String): Double? =
    text.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0 }
