package app.cellarion.scan

import app.cellarion.addon.AboutWine
import app.cellarion.addon.Adding
import app.cellarion.addon.Cellar
import app.cellarion.addon.CellarionApi
import app.cellarion.addon.Failure
import app.cellarion.addon.Member
import app.cellarion.addon.NewBottle
import app.cellarion.addon.NewTip
import app.cellarion.addon.NewWish
import app.cellarion.addon.Reply
import app.cellarion.addon.RequestKey
import app.cellarion.addon.Telling
import app.cellarion.addon.WineCheck
import app.cellarion.addon.WineId
import app.cellarion.addon.WineQuestion

/**
 * Passes every call on and tells [onFailure] about each one that fails. Any call can be the one that finds out that
 * the connection has ended, so this is looked for here once and not on every screen.
 */
class WatchedApi(private val current: () -> CellarionApi, private val onFailure: (Failure) -> Unit) : CellarionApi {
    private val api get() = current()

    override suspend fun me(): Reply<Member> = watch(api.me())

    override suspend fun cellars(): Reply<List<Cellar>> = watch(api.cellars())

    override suspend fun checkWine(question: WineQuestion): Reply<WineCheck> = watch(api.checkWine(question))

    /** Like a picture: nobody needs it to go on. */
    override suspend fun about(id: WineId): AboutWine? = api.about(id)

    /** A picture that does not come says nothing about the connection. */
    override suspend fun picture(address: String): ByteArray? = api.picture(address)

    override suspend fun addToWishlist(wish: NewWish, key: RequestKey): Reply<Adding> =
        watch(api.addToWishlist(wish, key))

    override suspend fun addBottle(bottle: NewBottle, key: RequestKey): Reply<Adding> =
        watch(api.addBottle(bottle, key))

    override suspend fun tell(tip: NewTip, key: RequestKey): Reply<Telling> = watch(api.tell(tip, key))

    private fun <T> watch(reply: Reply<T>): Reply<T> {
        if (reply is Reply.Failed) onFailure(reply.why)
        return reply
    }
}
