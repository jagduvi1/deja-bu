package app.cellarion.scan.wine

import app.cellarion.addon.Owned
import app.cellarion.addon.OwnedVintage
import app.cellarion.addon.Rated
import app.cellarion.addon.RatedVintage
import app.cellarion.addon.Vintage

/** The oldest year first. Then the bottles without a year, and those whose year nobody knows. */
private val byAge = compareBy<Vintage> {
    when (it) {
        is Vintage.Year -> it.year
        Vintage.NonVintage -> Int.MAX_VALUE - 1
        Vintage.Unknown -> Int.MAX_VALUE
    }
}

/** One line on the screen: a vintage, and what there is about it. Null: nothing. */
data class YearLine(
    val vintage: Vintage,
    val owned: OwnedVintage?,
    val rated: RatedVintage?,
    val isInHand: Boolean,
)

/**
 * The member's bottles and ratings by vintage. The year in their hand comes first, also when there is nothing about it:
 * that is what they want to know in a shop.
 */
fun yearsOf(owned: Owned?, rated: Rated?, inHand: Vintage?): List<YearLine> {
    val bottles = owned?.vintages.orEmpty().associateBy { it.vintage }
    val ratings = rated?.vintages.orEmpty().associateBy { it.vintage }
    val asked = inHand.takeIf { it != Vintage.Unknown }
    val others = (bottles.keys + ratings.keys).filter { it != asked }.sortedWith(byAge)
    return (listOfNotNull(asked) + others).map { YearLine(it, bottles[it], ratings[it], isInHand = it == asked) }
}

fun Owned.withOneMore(vintage: Vintage): Owned {
    val before = vintages.find { it.vintage == vintage } ?: OwnedVintage(vintage, bottles = 0, onOrder = 0)
    return copy(bottles = bottles + 1, vintages = vintages - before + before.copy(bottles = before.bottles + 1))
}
