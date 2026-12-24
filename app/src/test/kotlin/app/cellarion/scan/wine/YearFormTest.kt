package app.cellarion.scan.wine

import app.cellarion.addon.Vintage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class YearFormTest {
    private fun form(before: Vintage? = null) = YearForm(before, thisYear = 2026)

    @Test
    fun `it starts with what is known`() {
        assertEquals("2019", form(Vintage.Year(2019)).digits)
        assertEquals(Vintage.NonVintage, form(Vintage.NonVintage).other)
        assertNull(form().other)
    }

    @Test
    fun `digits and the other two answers take each other's place`() {
        val form = form(Vintage.Year(2019))
        form.choose(Vintage.Unknown)
        assertEquals(Vintage.Unknown, form.result())
        assertEquals("", form.digits)
        form.type("2016")
        assertEquals(Vintage.Year(2016), form.result())
    }

    @Test
    fun `a year that cannot be is refused until it is corrected`() {
        val form = form()
        for (wrong in listOf("", "19", "1899", "2027")) {
            form.type(wrong)
            assertNull(form.result(), wrong)
            assertTrue(form.isWrong)
        }
        form.type("2026")
        assertFalse(form.isWrong)
        assertEquals(Vintage.Year(2026), form.result())
    }

    @Test
    fun `only four digits fit`() {
        val form = form()
        form.type("a20199")
        assertEquals("2019", form.digits)
    }
}
