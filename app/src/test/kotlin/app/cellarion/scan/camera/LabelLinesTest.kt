package app.cellarion.scan.camera

import kotlin.test.Test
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

    /** As when a text reader reads each line twice, and never the same way. */
    private fun List<PrintedLine>.readTwice() =
        this + map { it.copy(text = it.text.replace('E', 'F').replace('e', 'c') + " x") }

    @Test
    fun `however long a back label is, the wine on it is sent`() {
        val label = saved("back").readTwice()
        assertTrue(label.size > 40, "the label is meant to be too long")
        val sent = linesToSend(bestFirst(label), emptyList())
        assertEquals(40, sent.size)
        assertTrue(sent.containsAll(listOf("2015", "CHÂTEAU EXEMPLE", "Grand Vin", "PAUILLAC")))
    }

    @Test
    fun `the front is still sent after a long back label`() {
        val front = linesToSend(bestFirst(saved("front")), emptyList())
        val story = saved("back").filter { it.height == 9 }.readTwice()
        val withBack = linesToSend(bestFirst(story), front)
        assertTrue(withBack.containsAll(front))
        // And once more, with the back in better light.
        assertTrue(linesToSend(bestFirst(story.map { it.copy(text = it.text + " y") }), withBack).containsAll(front))
    }

    @Test
    fun `the photos take turns, and what one does not need is for the other`() {
        val sent = linesToSend(listOf("a1", "a2", "a3"), listOf("b1", "A2.", "b3", "b4", "b5"))
        assertEquals(listOf("a1", "b1", "a2", "a3", "b3", "b4", "b5"), sent)
    }

    @Test
    fun `a line that is read twice is sent once, however it is written`() {
        val twice = listOf(PrintedLine("BAROLO ", 40), PrintedLine("Barolo.", 38), PrintedLine("2019", 9))
        assertEquals(listOf("2019", "BAROLO"), linesToSend(bestFirst(twice), emptyList()))
    }

    @Test
    fun `no more lines are sent than Cellarion reads`() {
        assertEquals(List(40) { "line$it" }, linesToSend(List(60) { "line$it" }, emptyList()))
    }

    private fun saved(label: String): List<PrintedLine> =
        checkNotNull(javaClass.getResource("/labels/$label.txt")).readText().trim().lines().map {
            PrintedLine(it.substringAfter(' '), it.substringBefore(' ').toInt())
        }
}
