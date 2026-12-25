package app.cellarion.scan.find

import java.text.Collator
import java.util.Locale

/**
 * Countries that make wine. Cellarion takes the [english] name. The member sees the name in the phone's own language,
 * which Android knows for every [code].
 */
enum class WineCountry(val english: String, private val code: String) {
    ALGERIA("Algeria", "DZ"),
    ARGENTINA("Argentina", "AR"),
    ARMENIA("Armenia", "AM"),
    AUSTRALIA("Australia", "AU"),
    AUSTRIA("Austria", "AT"),
    BELGIUM("Belgium", "BE"),
    BRAZIL("Brazil", "BR"),
    BULGARIA("Bulgaria", "BG"),
    CANADA("Canada", "CA"),
    CHILE("Chile", "CL"),
    CHINA("China", "CN"),
    CROATIA("Croatia", "HR"),
    CYPRUS("Cyprus", "CY"),
    CZECH_REPUBLIC("Czech Republic", "CZ"),
    DENMARK("Denmark", "DK"),
    FRANCE("France", "FR"),
    GEORGIA("Georgia", "GE"),
    GERMANY("Germany", "DE"),
    GREECE("Greece", "GR"),
    HUNGARY("Hungary", "HU"),
    INDIA("India", "IN"),
    ISRAEL("Israel", "IL"),
    ITALY("Italy", "IT"),
    JAPAN("Japan", "JP"),
    LEBANON("Lebanon", "LB"),
    LUXEMBOURG("Luxembourg", "LU"),
    MEXICO("Mexico", "MX"),
    MOLDOVA("Moldova", "MD"),
    MONTENEGRO("Montenegro", "ME"),
    MOROCCO("Morocco", "MA"),
    NETHERLANDS("Netherlands", "NL"),
    NEW_ZEALAND("New Zealand", "NZ"),
    NORTH_MACEDONIA("North Macedonia", "MK"),
    PERU("Peru", "PE"),
    POLAND("Poland", "PL"),
    PORTUGAL("Portugal", "PT"),
    ROMANIA("Romania", "RO"),
    SERBIA("Serbia", "RS"),
    SLOVAKIA("Slovakia", "SK"),
    SLOVENIA("Slovenia", "SI"),
    SOUTH_AFRICA("South Africa", "ZA"),
    SPAIN("Spain", "ES"),
    SWEDEN("Sweden", "SE"),
    SWITZERLAND("Switzerland", "CH"),
    TUNISIA("Tunisia", "TN"),
    TURKEY("Turkey", "TR"),
    UKRAINE("Ukraine", "UA"),
    UNITED_KINGDOM("United Kingdom", "GB"),
    UNITED_STATES("United States", "US"),
    URUGUAY("Uruguay", "UY"),
    ;

    fun nameIn(language: Locale): String = Locale.Builder().setRegion(code).build().getDisplayCountry(language)

    companion object {
        /** Null for a country that is not here. An AI may write the names of some in another way. */
        fun named(english: String?): WineCountry? =
            entries.find { it.english.equals(OTHER_NAMES[english?.lowercase()] ?: english, ignoreCase = true) }

        private val OTHER_NAMES = mapOf(
            "usa" to "United States", "united states of america" to "United States", "czechia" to "Czech Republic",
            "uk" to "United Kingdom", "england" to "United Kingdom", "türkiye" to "Turkey",
            "the netherlands" to "Netherlands", "republic of moldova" to "Moldova",
        )

        /** Where most wines come from, the likeliest first. */
        val COMMON = listOf(
            FRANCE, ITALY, SPAIN, PORTUGAL, GERMANY, AUSTRIA, UNITED_STATES, AUSTRALIA, NEW_ZEALAND, SOUTH_AFRICA,
            CHILE, ARGENTINA,
        )

        /** The [COMMON] ones, and then all others by name. */
        fun sortedIn(language: Locale): List<WineCountry> =
            COMMON + (entries - COMMON).sortedWith(compareBy(Collator.getInstance(language)) { it.nameIn(language) })
    }
}
