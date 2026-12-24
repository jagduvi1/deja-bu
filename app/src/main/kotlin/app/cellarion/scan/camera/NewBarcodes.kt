package app.cellarion.scan.camera

/** Tells a barcode that has just come into the picture from one that is still there. */
class NewBarcodes(private val now: () -> Long) {
    private var last: String? = null
    private var lastSeen = 0L

    fun isNew(digits: String): Boolean {
        val isStillThere = digits == last && now() - lastSeen < GONE_AFTER_MS
        last = digits
        lastSeen = now()
        return !isStillThere
    }

    /**
     * The camera was off for a while. The phone may still point at the same bottle: without this, going back from a
     * wine would open it again at once.
     */
    fun cameraIsBack() {
        lastSeen = now()
    }

    private companion object {
        const val GONE_AFTER_MS = 3_000L
    }
}
