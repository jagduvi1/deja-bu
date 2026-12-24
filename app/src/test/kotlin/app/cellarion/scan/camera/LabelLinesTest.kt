package app.cellarion.scan.camera

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** With labels in src/test/resources/labels, as the text reader gives them: the height of the letters, and the line. */
class LabelLinesTest {
    @Test
    fun `the large letters come first, and the year is never lost`() {
        val lines = linesToSend(saved("front"))
        assertEquals(listOf("2019", "Barolo", "CANNUBI", "CANTINA ESEMPIO"), lines.take(4))
    }

    @Test
    fun `specks and frames are not lines`() {
        val lines = linesToSend(saved("front"))
        assertEquals(9, lines.size)
        assertTrue(lines.all { line -> line.any(Char::isLetterOrDigit) })
    }

    @Test
    fun `of a full back label, the 80 words that Cellarion reads hold the wine`() {
        val words = linesToSend(saved("back")).flatMap { it.split(' ') }
        assertTrue(words.size > 120, "the label is meant to be too long")
        assertContentEquals(listOf("2015", "CHÂTEAU", "EXEMPLE", "Grand", "Vin", "PAUILLAC"), words.take(6))
    }

    @Test
    fun `a line that is printed twice is sent once`() {
        val twice = listOf(PrintedLine("Barolo ", 20), PrintedLine("Barolo", 40), PrintedLine("2019", 9))
        assertEquals(listOf("2019", "Barolo"), linesToSend(twice))
    }

    private fun saved(label: String): List<PrintedLine> =
        checkNotNull(javaClass.getResource("/labels/$label.txt")).readText().trim().lines().map {
            PrintedLine(it.substringAfter(' '), it.substringBefore(' ').toInt())
        }
}
