package app.cellarion.addon

/** What a member can allow an add-on. [wire] is the name in the server's language. */
enum class Right(val wire: String) {
    /** User name, language, currency and rating scale. Every add-on has it. */
    IDENTITY("identity"),
    WISHLIST_ADD("wishlist_add"),
    BOTTLES_ADD("bottles_add"),

    /** Ask about one wine at a time. */
    WINE_MATCH("wine_match"),

    /** With [WINE_MATCH]: name the member's own wines that are most like the asked one. */
    WINE_SIMILAR("wine_similar"),

    /** Tell Cellarion about a wine it does not know. */
    WINE_TELL("wine_tell"),
    ;

    companion object {
        /** Null for a right this version does not know, so a new one on the server breaks nothing. */
        fun named(wire: String?): Right? = entries.find { it.wire == wire }

        /** Rights as sign-in writes them: names with a space between. */
        internal fun inScope(scope: String): Set<Right> = scope.split(' ').mapNotNull { named(it) }.toSet()

        internal fun scopeOf(rights: Set<Right>): String = rights.sorted().joinToString(" ") { it.wire }
    }
}
