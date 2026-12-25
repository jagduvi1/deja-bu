package app.cellarion.scan.wine

import app.cellarion.addon.Owned
import app.cellarion.addon.OwnedVintage
import app.cellarion.addon.Vintage
import app.cellarion.addon.Vintage.Year
import app.cellarion.addon.fake.Samples
import kotlin.test.Test
import kotlin.test.assertEquals

class BottlesTest {
    private val owned = Owned(
        bottles = 4,
        onOrder = 1,
        vintages = listOf(
            OwnedVintage(Vintage.Unknown, bottles = 1, onOrder = 0),
            OwnedVintage(Vintage.NonVintage, bottles = 1, onOrder = 0),
            OwnedVintage(Year(2019), bottles = 0, onOrder = 1),
            OwnedVintage(Year(2016), bottles = 2, onOrder = 0),
        ),
    )

    @Test
    fun `the oldest year is on top, and what has no year is last`() {
        val order = listOf(Year(2016), Year(2019), Vintage.NonVintage, Vintage.Unknown)
        assertEquals(order, yearsOf(owned, rated = null, inHand = null).map { it.vintage })
    }

    @Test
    fun `the year in the hand comes first, also when there is none of it`() {
        val first = yearsOf(owned, rated = null, inHand = Year(2017)).first()
        assertEquals(YearLine(Year(2017), owned = null, rated = null, isInHand = true), first)
        assertEquals(listOf(2017, 2016, 2019), years(Year(2017)))
        assertEquals(listOf(2019, 2016), years(Year(2019)))
    }

    @Test
    fun `a year the member does not know is no line of its own`() {
        val withoutUnknown = owned.copy(vintages = owned.vintages.drop(1))
        assertEquals(3, yearsOf(withoutUnknown, rated = null, inHand = Vintage.Unknown).size)
    }

    @Test
    fun `a rating stands in the line of its own year, also when no bottle of that year is left`() {
        val rated = Samples.baroloCannubi.rated
        val lines = yearsOf(owned, rated, inHand = Year(2019))
        assertEquals(listOf(null, 4.5, null, null), lines.map { it.rated?.average })
        val onlyRated = yearsOf(owned = null, rated, inHand = Year(2019)).last()
        assertEquals(Year(2016), onlyRated.vintage)
        assertEquals(null, onlyRated.owned)
    }

    @Test
    fun `one more bottle counts in its year, also when the year is new`() {
        assertEquals(3, owned.withOneMore(Year(2016)).bottlesOf(Year(2016)))
        assertEquals(1, owned.withOneMore(Year(2021)).bottlesOf(Year(2021)))
        assertEquals(5, owned.withOneMore(Year(2021)).bottles)
        assertEquals(1, owned.withOneMore(Year(2021)).onOrder)
    }

    private fun years(inHand: Vintage) = yearsOf(owned, rated = null, inHand).mapNotNull { (it.vintage as? Year)?.year }

    private fun Owned.bottlesOf(vintage: Vintage) = vintages.single { it.vintage == vintage }.bottles
}
