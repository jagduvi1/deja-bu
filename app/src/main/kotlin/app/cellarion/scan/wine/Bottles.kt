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
data class Line<T>(val vintage: Vintage, val about: T?, val isInHand: Boolean)

/**
 * The member's bottles by vintage. The year in their hand comes first, also when there is none of it: that is what they
 * want to know in a shop.
 */
fun Owned.lines(inHand: Vintage?): List<Line<OwnedVintage>> = linesOf(vintages.associateBy { it.vintage }, inHand)

fun Rated.lines(inHand: Vintage?): List<Line<RatedVintage>> = linesOf(vintages.associateBy { it.vintage }, inHand)

private fun <T> linesOf(byVintage: Map<Vintage, T>, inHand: Vintage?): List<Line<T>> {
    val asked = inHand.takeIf { it != Vintage.Unknown }
    val others = byVintage.keys.filter { it != asked }.sortedWith(byAge)
    return (listOfNotNull(asked) + others).map { Line(it, byVintage[it], isInHand = it == asked) }
}

fun Owned.withOneMore(vintage: Vintage): Owned {
    val before = vintages.find { it.vintage == vintage } ?: OwnedVintage(vintage, bottles = 0, onOrder = 0)
    return copy(bottles = bottles + 1, vintages = vintages - before + before.copy(bottles = before.bottles + 1))
}
