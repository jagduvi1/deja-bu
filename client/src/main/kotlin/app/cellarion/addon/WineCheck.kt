package app.cellarion.addon

/**
 * What Cellarion says about a wine. For a label [NotSure] is the usual answer, and more common than [Sure]: show the
 * first candidate large, and ask again with the [KnownWine] the member picks.
 */
sealed interface WineCheck {
    /** Only after a [Label]. */
    val read: LabelRead?

    /** [owned], [rated], [wished] and [fit] are null when the server did not say. That is not the same as "none". */
    data class Sure(
        val wine: Wine,
        /** The address of the wine's page. Null when it has none yet. */
        val page: String?,
        val owned: Owned?,
        val rated: Rated?,
        val wished: Wished?,
        val fit: Fit?,
        /** After a [Label]: other wines it could be, for "Not this wine?". */
        val others: List<Wine>,
        override val read: LabelRead?,
        /** The nearest first. Empty when nothing at home is like it, null when the server did not say. */
        val similar: List<AtHome>? = null,
    ) : WineCheck

    /** One of these, the likeliest first, or none of them. */
    data class NotSure(val candidates: List<Wine>, override val read: LabelRead?) : WineCheck

    /** Cellarion does not know the wine. It can still say how a [NewWine] fits, and never how a [Label] does. */
    data class NotKnown(
        val fit: Fit?,
        override val read: LabelRead?,
        val similar: List<AtHome>? = null,
    ) : WineCheck
}

/** A wine in the member's cellars that is much like the asked one. That does not say that it is as good. */
data class AtHome(val wine: Wine, val owned: Owned, val rated: Rated?)

data class Wine(
    val id: WineId,
    val name: String,
    val producer: String?,
    val appellation: String?,
    val type: WineType?,
    val country: String?,
    val region: String?,
    /** The address of a picture of the bottle: see [CellarionApi.picture]. Null when there is none. */
    val picture: String? = null,
)

/** See [CellarionApi.about]. The words are in the language the server has them in, mostly English. */
data class AboutWine(
    val grapes: List<String>,
    val classification: String?,
    val description: String?,
    /** The same in a few words: "full-bodied, high tannin". */
    val style: String?,
    /** An AI wrote the [description]. Say so beside it. */
    val isByAi: Boolean,
    /** In °C, the coolest and the warmest. */
    val serveAt: IntRange?,
)

/** Bottles in the member's own cellars, and in those that somebody shares with them and lets them change. */
data class Owned(
    val bottles: Int,
    /** Bought and not here yet. Not counted in [bottles]. */
    val onOrder: Int,
    /** A vintage this version cannot read is left out here and still counted above. */
    val vintages: List<OwnedVintage>,
)

data class OwnedVintage(val vintage: Vintage, val bottles: Int, val onOrder: Int)

/**
 * The ratings in the same cellars, by vintage. They are never put together: the rating of one year says nothing about
 * another. In a shared cellar a rating can be somebody else's, so an app does not say "your rating".
 */
data class Rated(val outOf: Int, val vintages: List<RatedVintage>)

data class RatedVintage(val vintage: Vintage, val average: Double, val count: Int)

/**
 * Whether the wine is on the member's own wishlist, and the years they wish for, the oldest first. No year beside
 * [onWishlist] means any year, or that Cellarion cannot tell which. One wish can name a year and another none, so a
 * year that is not in [vintages] is not the wrong one.
 */
data class Wished(val onWishlist: Boolean, val vintages: List<Vintage.Year>)

/** How close a wine is to the wines the member has had. This does not say how they would rate it. */
sealed interface Fit {
    /**
     * Closer to the member's wines than [percentile] of 100 other wines, in steps of 5. It is rounded: 0 is nearly none
     * of them, and 100 nearly all.
     */
    data class CloserThan(val percentile: Int) : Fit

    /** The member has had too few wines to compare with. */
    data object TooFewWines : Fit

    /** Only for a [NewWine]: say what type it is, and ask again. */
    data object TypeNeeded : Fit

    /** This wine cannot be compared, or not now. */
    data object NotAvailable : Fit
}

/** What Cellarion took from the label. [vintage] is null when it found no year, or more than one. */
data class LabelRead(val byBarcode: Boolean, val vintage: Vintage?)
