package app.cellarion.scan.ui

import app.cellarion.addon.fake.Samples
import app.cellarion.scan.R
import app.cellarion.scan.wine.inWords
import app.cellarion.scan.wine.tasteWords
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals

class WordsTest {
    @Test
    fun `minutes are rounded up, and never nothing`() {
        assertEquals(listOf(1, 1, 1, 2, 10), listOf(0L, 1L, 60L, 61L, 600L).map(::minutesIn))
    }

    @Test
    fun `the taste has three words, and none of them is a promise`() {
        assertEquals(R.string.taste_close, tasteWords(100))
        assertEquals(R.string.taste_close, tasteWords(80))
        assertEquals(R.string.taste_not_far, tasteWords(75))
        assertEquals(R.string.taste_not_far, tasteWords(50))
        assertEquals(R.string.taste_different, tasteWords(45))
        assertEquals(R.string.taste_different, tasteWords(0))
    }

    @Test
    fun `a rating is written the way the member writes numbers`() {
        assertEquals("4.5", inWords(4.5, Locale.ENGLISH))
        assertEquals("4,5", inWords(4.46, Locale.GERMAN))
        assertEquals("92", inWords(92.0, Locale.ENGLISH))
    }

    @Test
    fun `a place that has the same name twice is said once`() {
        assertEquals(listOf("Mosel", "Germany"), Samples.riesling.wine.places)
        assertEquals(listOf("Cava", "Spain"), Samples.cava.wine.places)
    }
}
