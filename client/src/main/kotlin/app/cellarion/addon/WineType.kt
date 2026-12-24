package app.cellarion.addon

/** [wire] is the server's word. An app shows its own, translated. */
enum class WineType(val wire: String) {
    RED("red"),
    WHITE("white"),
    ROSE("rosé"),
    SPARKLING("sparkling"),

    /** Sweet wine. */
    DESSERT("dessert"),
    FORTIFIED("fortified"),
    ;

    companion object {
        /** Null for a type this version does not know. */
        fun named(wire: String?): WineType? = entries.find { it.wire == wire }
    }
}
