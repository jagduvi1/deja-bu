package app.cellarion.addon

import java.util.UUID

/**
 * What an add-on may ask Cellarion. One call is one method, and none of them throws for something that can happen in a
 * shop: a [Failure] comes back instead.
 *
 * [HttpCellarionApi] talks to a server. FakeCellarionApi in src/testFixtures answers from memory, so screens can be
 * built and tested without an account.
 */
interface CellarionApi {
    /** Who is connected, and what they allowed. */
    suspend fun me(): Reply<Member>

    /** The cellars a bottle can go to: the member's own, and shared ones they may change. Needs [Right.BOTTLES_ADD]. */
    suspend fun cellars(): Reply<List<Cellar>>

    /**
     * Is this wine theirs, how did they rate it, is it on their wishlist, how close is it to their taste? Adds
     * nothing. Needs [Right.WINE_MATCH].
     */
    suspend fun checkWine(question: WineQuestion): Reply<WineCheck>

    /**
     * What the wine is like: what its public page tells everybody. Null when it does not come, whatever the reason, and
     * for a wine that only the member can see. This call is not part of what Cellarion promises to add-ons, so it can
     * change: an app must do without it.
     */
    suspend fun about(id: WineId): AboutWine?

    /**
     * The picture at a [Wine.picture]: a small one, a WebP of at most 400 x 640 pixels. Null when it does not come,
     * whatever the reason: nobody needs a picture to go on.
     */
    suspend fun picture(address: String): ByteArray?

    /** Needs [Right.WISHLIST_ADD]. The same [key] sent again adds nothing twice. */
    suspend fun addToWishlist(wish: NewWish, key: RequestKey): Reply<Adding>

    /** Needs [Right.BOTTLES_ADD]. The same [key] sent again adds nothing twice. */
    suspend fun addBottle(bottle: NewBottle, key: RequestKey): Reply<Adding>

    /**
     * Tells Cellarion about a wine it does not know. Needs [Right.WINE_TELL]. The same [key] sent again tells nothing
     * twice.
     *
     * An older server cannot hand out that right. It answers [Failure.AddOnsOff], and a server where the member could
     * allow it [Failure.RightMissing]: so ask for the right again only after the second.
     */
    suspend fun tell(tip: NewTip, key: RequestKey): Reply<Telling>
}

/**
 * The name of one thing to add. Make one for each press of a button and keep it until the answer is there: when no
 * answer came, send the same thing with the same key. For another wine, year or cellar make a new one.
 */
@JvmInline
value class RequestKey(val value: String) {
    companion object {
        fun new() = RequestKey(UUID.randomUUID().toString())
    }
}
