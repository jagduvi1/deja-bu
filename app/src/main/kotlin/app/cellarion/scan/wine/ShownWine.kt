package app.cellarion.scan.wine

import app.cellarion.addon.AtHome
import app.cellarion.addon.Fit
import app.cellarion.addon.KnownWine
import app.cellarion.addon.NewWine
import app.cellarion.addon.WineCheck
import app.cellarion.addon.WineId
import app.cellarion.addon.WineToAdd
import app.cellarion.addon.WineType
import app.cellarion.scan.ui.places

/** The wine on the wine screen. */
sealed interface ShownWine {
    val id: WineId?
    val name: String
    val producer: String?
    val type: WineType?

    /** The address of its picture. */
    val picture: String?

    /** Where it is from, the smallest place first. */
    val places: List<String>
    val fit: Fit?

    /** Wines at home that are like it, the nearest first. */
    val similar: List<AtHome>
    val toAdd: WineToAdd

    data class Known(val check: WineCheck.Sure) : ShownWine {
        override val id get() = check.wine.id
        override val name get() = check.wine.name
        override val producer get() = check.wine.producer
        override val type get() = check.wine.type
        override val picture get() = check.wine.picture
        override val places get() = check.wine.places
        override val fit get() = check.fit
        override val similar get() = check.similar.orEmpty()
        override val toAdd get() = KnownWine(check.wine.id)
    }

    /** Cellarion does not know it. The member described it, so there is nothing about bottles and ratings. */
    data class New(
        val wine: NewWine,
        override val fit: Fit?,
        override val similar: List<AtHome> = emptyList(),
    ) : ShownWine {
        override val id get() = null
        override val name get() = wine.name
        override val producer get() = wine.producer
        override val type get() = wine.type
        override val picture get() = null
        override val places get() = listOfNotNull(wine.appellation, wine.region, wine.country).distinct()
        override val toAdd get() = wine
    }
}
