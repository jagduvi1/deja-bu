package app.cellarion.scan.camera

import app.cellarion.addon.Vintage

/** One line on a photo, and how high its letters are in pixels. */
data class PrintedLine(val text: String, val height: Int)

/** What Cellarion reads of a label. It ignores the rest. */
private const val MOST_LINES = 40
private const val MOST_WORDS = 80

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
 * The first of these lines, each once, and no more than Cellarion reads. Of a longer label it would take the shortest
 * lines, and not the best: every speck that was read twice would push out a long name.
 */
fun linesToSend(lines: List<String>): List<String> {
    var words = 0
    return lines
        .distinctBy { line -> Word.findAll(line.lowercase()).joinToString(" ") { it.value } }
        .take(MOST_LINES)
        .takeWhile { line ->
            words += Word.findAll(line).count()
            words <= MOST_WORDS
        }
}
