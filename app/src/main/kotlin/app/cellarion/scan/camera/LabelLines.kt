package app.cellarion.scan.camera

import app.cellarion.addon.Vintage

/** One line on a photo, and how high its letters are in pixels. */
data class PrintedLine(val text: String, val height: Int)

/** As many lines of a label as Cellarion reads. It ignores the rest. */
private const val MOST_LINES = 40

private val Word = Regex("[\\p{L}\\p{N}]+")

/**
 * What stands on a photo, the largest letters first: the name and the producer are printed large, and the law small.
 * Only a year comes before them, because it is one word and can be small.
 */
fun bestFirst(printed: List<PrintedLine>): List<String> {
    val lines = printed
        .map { it.copy(text = it.text.trim()) }
        .filter { line -> line.text.count(Char::isLetterOrDigit) >= 2 }
        .sortedByDescending { it.height }
        .map { it.text }
    val (years, others) = lines.partition { Vintage.of(it) is Vintage.Year }
    return years + others
}

/**
 * The lines of a new photo and those of earlier ones of the same bottle, both with the best first. They take turns, so
 * that a long story on the back leaves room for the name on the front. Each line is sent once. Which of them name the
 * wine is for Cellarion to find out: it knows what a story looks like, and what stands on every label.
 */
fun linesToSend(newLines: List<String>, linesBefore: List<String>): List<String> =
    listOf(newLines, linesBefore)
        .flatMap { it.withIndex() }
        .sortedBy { it.index }
        .map { it.value }
        .distinctBy { line -> Word.findAll(line.lowercase()).joinToString(" ") { it.value } }
        .take(MOST_LINES)
