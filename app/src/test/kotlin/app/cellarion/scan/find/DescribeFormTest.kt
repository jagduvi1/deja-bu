package app.cellarion.scan.find

import app.cellarion.addon.NewWine
import app.cellarion.addon.WineType
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DescribeFormTest {
    private val form = DescribeForm(listOf("WEINGUT NIEMAND", "SILVANER"))

    @Test
    fun `two taps on the lines of the label fill in the producer and the name`() {
        form.tap("WEINGUT NIEMAND")
        form.tap("SILVANER")
        assertEquals("Weingut Niemand", form.producer)
        assertEquals("Silvaner", form.name)
    }

    @Test
    fun `a third tap corrects the producer`() {
        form.lines.forEach(form::tap)
        form.tap("NIEMAND")
        assertEquals("Niemand", form.producer)
        assertEquals("Silvaner", form.name)
    }

    @Test
    fun `a label that shouts becomes a name`() {
        assertEquals("Château D'Exemple", asName("CHÂTEAU D'EXEMPLE"))
        assertEquals("Saint-Exemple", asName("SAINT-EXEMPLE"))
        assertEquals("Clos de la Vigne", asName("Clos de la Vigne"))
    }

    @Test
    fun `what is missing is only said after the button was pressed`() {
        assertFalse(form.isNameMissing || form.isCountryMissing)
        assertNull(form.toWine())
        assertTrue(form.isNameMissing && form.isCountryMissing)
    }

    @Test
    fun `the wine goes out with the country's English name, and without what nobody knows`() {
        form.name = " Silvaner "
        form.country = WineCountry.GERMANY
        assertEquals(NewWine("Silvaner", "Germany"), form.toWine())
        form.type = WineType.WHITE
        assertEquals(NewWine("Silvaner", "Germany", type = WineType.WHITE), form.toWine())
    }

    @Test
    fun `every country has a name in the member's language`() {
        for (country in WineCountry.entries) {
            assertTrue(country.nameIn(Locale.GERMAN).length > 2, "Android has no name for ${country.english}")
        }
        assertEquals("Deutschland", WineCountry.GERMANY.nameIn(Locale.GERMAN))
    }

    @Test
    fun `the countries that most wines come from stand first, then the others by name, and each of them once`() {
        val countries = WineCountry.sortedIn(Locale.ENGLISH)
        val common = WineCountry.COMMON
        assertEquals(common, countries.take(common.size))
        val others = countries.drop(common.size).map { it.english }
        assertEquals(others.sorted(), others)
        assertEquals(WineCountry.entries.toSet(), countries.toSet())
        assertEquals(WineCountry.entries.size, countries.size)

        val inGerman = WineCountry.sortedIn(Locale.GERMAN)
        assertEquals(common, inGerman.take(common.size))
        assertTrue(inGerman.indexOf(WineCountry.HUNGARY) > inGerman.indexOf(WineCountry.TURKEY), "Ungarn")
    }
}
