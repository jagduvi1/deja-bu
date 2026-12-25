package app.cellarion.scan.find

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.cellarion.addon.NewWine
import app.cellarion.addon.WineType
import app.cellarion.ai.LabelFacts
import app.cellarion.scan.ai.knownCountry

/**
 * A wine that Cellarion does not know, in the member's words. [read] is what the phone read on the label: a tap puts a
 * line of it into the form. Only the member can say which of them is the producer and which the name. [facts]: their
 * own AI has said it already, and they correct it.
 */
class DescribeForm(read: List<String>, private val facts: LabelFacts? = null) {
    val lines = linesToTap(read)
    var producer by mutableStateOf(facts?.producer.orEmpty())
    var name by mutableStateOf(facts?.name.orEmpty())
    var country: WineCountry? by mutableStateOf(facts?.knownCountry())
    var type: WineType? by mutableStateOf(facts?.type)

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
        // The form has no field for the places. They belong to the wine that was read, and not to another one.
        val places = facts?.takeIf { it.knownCountry() == country && it.name == name.trim() }
        return NewWine(
            name.trim(), country.english, producer.trim().ifEmpty { null }, places?.region, places?.appellation, type,
        )
    }
}

/** Labels shout. "CHÂTEAU EXEMPLE" becomes "Château Exemple", and a line that has small letters stays as it is. */
fun asName(line: String): String {
    if (line.any(Char::isLowerCase)) return line
    return line.lowercase().replace(Regex("(^|[\\s'’-])\\p{L}")) { it.value.uppercase() }
}
