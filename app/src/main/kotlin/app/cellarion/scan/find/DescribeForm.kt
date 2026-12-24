package app.cellarion.scan.find

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.cellarion.addon.NewWine
import app.cellarion.addon.WineType

/**
 * A wine that Cellarion does not know, in the member's words. [read] is what the phone read on the label: a tap puts a
 * line of it into the form. Only the member can say which of them is the producer and which the name.
 */
class DescribeForm(read: List<String>) {
    /** A year or a number is neither a producer nor a name. */
    val lines = read.filter { line -> line.any(Char::isLetter) }
    var producer by mutableStateOf("")
    var name by mutableStateOf("")
    var country: WineCountry? by mutableStateOf(null)
    var type: WineType? by mutableStateOf(null)

    /** The field that the next tap on a line fills. */
    var isProducerNext by mutableStateOf(true)
        private set

    /** What is missing is only said after the member pressed the button. */
    var isChecked by mutableStateOf(false)
        private set

    val isNameMissing: Boolean get() = isChecked && name.isBlank()
    val isCountryMissing: Boolean get() = isChecked && country == null

    fun tap(line: String) {
        if (isProducerNext) producer = asName(line) else name = asName(line)
        isProducerNext = !isProducerNext
    }

    /** Null when something is missing. The type may be missing: Cellarion then cannot compare the wine. */
    fun toWine(): NewWine? {
        isChecked = true
        val country = country ?: return null
        if (name.isBlank()) return null
        return NewWine(name.trim(), country.english, producer.trim().ifEmpty { null }, type = type)
    }
}

/** Labels shout. "CHÂTEAU EXEMPLE" becomes "Château Exemple", and a line that has small letters stays as it is. */
fun asName(line: String): String {
    if (line.any(Char::isLowerCase)) return line
    return line.lowercase().replace(Regex("(^|[\\s'’-])\\p{L}")) { it.value.uppercase() }
}
