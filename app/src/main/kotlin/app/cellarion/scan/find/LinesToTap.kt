package app.cellarion.scan.find

import java.text.Normalizer

/**
 * The lines of a label that can be its producer or its name, each of them once. The phone reads every photo at two
 * sizes, and there can be two photos of a bottle: so a line comes again, with a letter or two misread. Cellarion gets
 * them all, because each reading helps it to find the wine.
 */
fun linesToTap(read: List<String>): List<String> {
    val lines = mutableListOf<String>()
    for (line in read) {
        // A year or a number is neither a producer nor a name.
        val isWords = line.any(Char::isLetter)
        if (isWords && lines.none { isNearlySame(it, line) }) lines += line
    }
    return lines
}

/**
 * One letter in six may differ. If more could, a long line would push out the one that says the same and adds the name
 * of a vineyard. A very short name is lost all the same.
 */
private fun isNearlySame(one: String, other: String): Boolean {
    val a = lettersOf(one)
    val b = lettersOf(other)
    return differences(a, b) * 6 <= maxOf(a.length, b.length)
}

/** Without spaces, points and accents: a text reader often sees them where there are none, or misses them. */
private fun lettersOf(line: String) =
    Normalizer.normalize(line, Normalizer.Form.NFD).filter(Char::isLetterOrDigit).lowercase()

/** How many letters have to be changed, added or left out to make one word of the other. */
private fun differences(one: String, other: String): Int {
    var above = IntArray(other.length + 1) { it }
    for ((row, letter) in one.withIndex()) {
        val here = IntArray(other.length + 1)
        here[0] = row + 1
        for ((column, otherLetter) in other.withIndex()) {
            val changed = above[column] + if (letter == otherLetter) 0 else 1
            here[column + 1] = minOf(changed, above[column + 1] + 1, here[column] + 1)
        }
        above = here
    }
    return above.last()
}
