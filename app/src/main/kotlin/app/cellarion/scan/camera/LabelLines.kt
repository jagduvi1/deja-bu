package app.cellarion.scan.camera

import app.cellarion.addon.Vintage

/** One line on a photo, and how high its letters are in pixels. */
data class PrintedLine(val text: String, val height: Int)

/**
 * The lines of a label that are worth sending. Cellarion reads about 80 words. A back label has more, so the largest
 * letters come first: the name and the producer are printed large, and the law small. A year is one word, however
 * small, and always goes along.
 */
fun linesToSend(printed: List<PrintedLine>): List<String> {
    val lines = printed
        .map { it.copy(text = it.text.trim()) }
        .filter { line -> line.text.count(Char::isLetterOrDigit) >= 2 }
        .sortedByDescending { it.height }
        .map { it.text }
        .distinct()
    val (years, others) = lines.partition { Vintage.of(it) is Vintage.Year }
    return years + others
}
