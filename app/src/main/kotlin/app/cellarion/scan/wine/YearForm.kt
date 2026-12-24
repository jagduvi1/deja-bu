package app.cellarion.scan.wine

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.cellarion.addon.Vintage

/** "Which year?": four digits, or one of two other answers. */
class YearForm(before: Vintage?, private val thisYear: Int) {
    var digits by mutableStateOf((before as? Vintage.Year)?.year?.toString().orEmpty())
        private set

    /** [Vintage.NonVintage], [Vintage.Unknown], or null while the digits count. */
    var other: Vintage? by mutableStateOf(before.takeIf { it !is Vintage.Year })
        private set
    var isWrong by mutableStateOf(false)
        private set

    fun type(text: String) {
        digits = text.filter(Char::isDigit).take(4)
        other = null
        isWrong = false
    }

    fun choose(answer: Vintage) {
        other = answer
        digits = ""
        isWrong = false
    }

    /** Null when the digits are no year. Some wines are sold with the date of next year. */
    fun result(): Vintage? {
        val year = digits.toIntOrNull()?.takeIf { it in OLDEST..thisYear + 1 }
        return (other ?: year?.let { Vintage.Year(it) }).also { isWrong = it == null }
    }

    private companion object {
        /** Cellarion takes no year before this one. */
        const val OLDEST = 1900
    }
}
