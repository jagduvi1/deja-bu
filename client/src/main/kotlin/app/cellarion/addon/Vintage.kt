package app.cellarion.addon

/**
 * The year of a wine. A bottle that is sent without one is stored as "no year on the label", which is a statement about
 * the wine: send [Unknown] when nobody read the year.
 */
sealed interface Vintage {
    data class Year(val year: Int) : Vintage

    /** The label has no year. */
    data object NonVintage : Vintage

    /** There may be a year, and nobody knows it. */
    data object Unknown : Vintage

    val wire: String
        get() = when (this) {
            is Year -> year.toString()
            NonVintage -> "NV"
            Unknown -> "Unknown"
        }

    companion object {
        private val yearPattern = Regex("[12][0-9]{3}")

        /** Null when [wire] is no vintage this version can read. */
        fun of(wire: String?): Vintage? = when {
            wire == null -> null
            wire == "NV" -> NonVintage
            wire == "Unknown" -> Unknown
            yearPattern.matches(wire) -> Year(wire.toInt())
            else -> null
        }
    }
}
