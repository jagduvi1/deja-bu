package app.cellarion.addon

/**
 * A wine that Cellarion does not know, for the people who check new wines there. Send it only when the member presses
 * a button that says so: looking a wine up keeps nothing. The [photo] is theirs to add, and an app shows it to them
 * before it goes.
 */
data class NewTip(val wine: NewWine, val photo: LabelPhoto? = null)

/**
 * The front label as a JPEG, at most 600 kB of it: 1280 pixels on the longer side are enough. Draw it anew from its
 * pixels. The file that a camera writes can say where and when it was taken.
 */
class LabelPhoto(val jpeg: ByteArray)

/** What became of a [NewTip]. */
sealed interface Telling {
    /** Somebody will check the wine. The same answer comes when the member has told it before. */
    data object Done : Telling

    /** Nothing was told: Cellarion knows this wine. */
    data class Known(val wine: Wine) : Telling

    /** Nothing was told: see [Adding.WhichWine]. */
    data class WhichWine(val candidates: List<Wine>) : Telling
}
