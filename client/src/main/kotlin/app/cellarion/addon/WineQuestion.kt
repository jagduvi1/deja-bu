package app.cellarion.addon

@JvmInline
value class WineId(val value: String)

/** The ways to ask Cellarion about one wine. */
sealed interface WineQuestion

/**
 * The ways to say which wine is meant when something is added. A label is not one: the member looks at the answer
 * first.
 */
sealed interface WineToAdd : WineQuestion

data class KnownWine(val id: WineId) : WineToAdd

/** A wine Cellarion does not know. The country is its English name. */
data class NewWine(
    val name: String,
    val country: String,
    val producer: String? = null,
    val region: String? = null,
    val appellation: String? = null,
    /** Without it Cellarion cannot say how the wine fits: [Fit.TypeNeeded]. */
    val type: WineType? = null,
    /** True after the member has seen the wines that come close and said that it is none of them. */
    val noneOfTheCandidates: Boolean = false,
) : WineToAdd

/**
 * What the phone read: the lines of text, in any order and from more than one photo if there are several, and the
 * digits of a barcode. Either is enough. The photo itself is never sent.
 */
data class Label(val lines: List<String>, val barcode: String? = null) : WineQuestion
