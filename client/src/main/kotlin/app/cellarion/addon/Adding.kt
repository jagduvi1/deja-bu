package app.cellarion.addon

/** A wine for the wishlist. No [vintage] means any year. */
data class NewWish(
    val wine: WineToAdd,
    val vintage: Vintage? = null,
    val notes: String? = null,
    val priority: Priority? = null,
    /** Where it is sold: a web address. */
    val shopUrl: String? = null,
)

enum class Priority(internal val wire: String) { LOW("low"), MEDIUM("medium"), HIGH("high") }

/** One bottle for a cellar. The [vintage] cannot be left out: see [Vintage]. */
data class NewBottle(val cellar: CellarId, val wine: WineToAdd, val vintage: Vintage, val price: Price? = null)

/** [currency] is a code of three letters, like "EUR". */
data class Price(val amount: Double, val currency: String)

/** What became of a wish or a bottle that was sent. */
sealed interface Adding {
    /**
     * It is there. A wine that was on the wishlist before gets the same answer. [wine] is null when the server says
     * that it worked and nothing more.
     */
    data class Done(val wine: AddedWine?) : Adding

    /**
     * Nothing was added: some known wines come close to the [NewWine] that was sent. Ask the member, and send again
     * with the one they pick, or with [NewWine.noneOfTheCandidates].
     */
    data class WhichWine(val candidates: List<Wine>) : Adding
}

data class AddedWine(
    val id: WineId,
    val name: String,
    val producer: String?,
    /** Cellarion did not know this wine before. */
    val isNew: Boolean,
    /** Only this member sees the wine until somebody at Cellarion has looked at it. */
    val waitsForCheck: Boolean,
    val page: String?,
)
