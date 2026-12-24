package app.cellarion.scan.camera

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** With labels in src/test/resources/labels, as the text reader gives them: the height of the letters, and the line. */
class LabelLinesTest {
    @Test
    fun `the large letters come first, and the year is never lost`() {
        val lines = bestFirst(saved("front"))
        assertEquals(listOf("2019", "Barolo", "CANNUBI", "CANTINA ESEMPIO"), lines.take(4))
    }

    @Test
    fun `specks and frames are not lines`() {
        val lines = bestFirst(saved("front"))
        assertEquals(9, lines.size)
        assertTrue(lines.all { line -> line.any(Char::isLetterOrDigit) })
    }

    @Test
    fun `of a full back label, the words that are sent hold the wine`() {
        val label = saved("back")
        assertTrue(label.wordCount() > 120, "the label is meant to be too long")
        val words = linesToSend(bestFirst(label)).flatMap { it.split(' ') }
        assertTrue(words.size <= 80)
        assertContentEquals(listOf("2015", "CHÂTEAU", "EXEMPLE", "Grand", "Vin", "PAUILLAC"), words.take(6))
    }

    /** The worst case: no line was read the same way twice. */
    @Test
    fun `a second reading does not push out the best lines of the first`() {
        val first = saved("back")
        val second = first.map { it.copy(text = it.text.replace('E', 'F').replace('e', 'c') + " x") }
        val sent = linesToSend(bestFirst(first + second))
        assertTrue(sent.flatMap { it.split(' ') }.size <= 80)
        val best = linesToSend(bestFirst(first)).filter { it in sent }
        assertContentEquals(listOf("2015", "CHÂTEAU EXEMPLE", "Grand Vin", "PAUILLAC"), best.take(4))
    }

    @Test
    fun `a line that is read twice is sent once, however it is written`() {
        val twice = listOf(PrintedLine("BAROLO ", 40), PrintedLine("Barolo.", 38), PrintedLine("2019", 9))
        assertEquals(listOf("2019", "BAROLO"), linesToSend(bestFirst(twice)))
    }

    @Test
    fun `no more lines are sent than Cellarion reads`() {
        assertEquals(List(40) { "line$it" }, linesToSend(List(60) { "line$it" }))
    }

    private fun List<PrintedLine>.wordCount() = sumOf { it.text.split(' ').size }

    private fun saved(label: String): List<PrintedLine> =
        checkNotNull(javaClass.getResource("/labels/$label.txt")).readText().trim().lines().map {
            PrintedLine(it.substringAfter(' '), it.substringBefore(' ').toInt())
        }
}
