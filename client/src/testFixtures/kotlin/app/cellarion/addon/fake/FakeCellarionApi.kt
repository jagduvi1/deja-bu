package app.cellarion.addon.fake

import app.cellarion.addon.AddedWine
import app.cellarion.addon.AboutWine
import app.cellarion.addon.Adding
import app.cellarion.addon.Cellar
import app.cellarion.addon.CellarionApi
import app.cellarion.addon.Failure
import app.cellarion.addon.Fit
import app.cellarion.addon.KnownWine
import app.cellarion.addon.Label
import app.cellarion.addon.LabelRead
import app.cellarion.addon.Member
import app.cellarion.addon.NewBottle
import app.cellarion.addon.NewTip
import app.cellarion.addon.NewWine
import app.cellarion.addon.NewWish
import app.cellarion.addon.Reply
import app.cellarion.addon.RequestKey
import app.cellarion.addon.Right
import app.cellarion.addon.Telling
import app.cellarion.addon.Vintage
import app.cellarion.addon.WineCheck
import app.cellarion.addon.WineId
import app.cellarion.addon.WineQuestion
import app.cellarion.addon.WineToAdd
import kotlin.time.Duration
import kotlinx.coroutines.delay

/**
 * [CellarionApi] from memory: for screens, and for tests of what they do. It knows the [Samples].
 *
 * Set [failure] for every way a call can fail, take a right away from [member], or make it slow with [answersAfter].
 */
class FakeCellarionApi : CellarionApi {
    var member: Member = Samples.member
    var cellars: List<Cellar> = Samples.cellars

    /** While this is set, every call fails with it and nothing is added. */
    var failure: Failure? = null

    /** How many of the next adds work and then lose their answer on the way back. */
    var answersToLose = 0
    var answersAfter: Duration = Duration.ZERO

    /** What the app asked, added and told, in order. */
    val questions = mutableListOf<WineQuestion>()
    val wishes = mutableListOf<NewWish>()
    val bottles = mutableListOf<NewBottle>()
    val tips = mutableListOf<NewTip>()

    private val answered = mutableMapOf<RequestKey, Adding>()

    override suspend fun me(): Reply<Member> = answer(Right.IDENTITY) { Reply.Ok(member) }

    override suspend fun cellars(): Reply<List<Cellar>> = answer(Right.BOTTLES_ADD) { Reply.Ok(cellars) }

    /** The wines that have something on their public page. */
    val about = mutableMapOf(Samples.baroloCannubi.wine.id to Samples.aboutCannubi)

    override suspend fun about(id: WineId): AboutWine? {
        delay(answersAfter)
        return about[id].takeIf { failure == null }
    }

    override suspend fun checkWine(question: WineQuestion): Reply<WineCheck> = answer(Right.WINE_MATCH) {
        questions += question
        when (question) {
            is KnownWine -> known(question.id)?.let { Reply.Ok(it) } ?: Reply.Failed(Failure.WineGone)
            is Label -> Reply.Ok(checkLabel(question))
            is NewWine -> Reply.Ok(checkNewWine(question))
        }
    }

    override suspend fun picture(address: String): ByteArray? {
        delay(answersAfter)
        return if (failure == null) Samples.pictureAt(address) else null
    }

    override suspend fun addToWishlist(wish: NewWish, key: RequestKey): Reply<Adding> =
        answer(Right.WISHLIST_ADD) { add(wish.wine, key) { wishes += wish } }

    override suspend fun addBottle(bottle: NewBottle, key: RequestKey): Reply<Adding> = answer(Right.BOTTLES_ADD) {
        if (cellars.none { it.id == bottle.cellar }) return@answer Reply.Failed(Failure.CellarGone)
        add(bottle.wine, key) { bottles += bottle }
    }

    /** It knows a wine after all when the producer is right too. */
    override suspend fun tell(tip: NewTip, key: RequestKey): Reply<Telling> = answer(Right.WINE_TELL) {
        near(tip.wine).find { it.producer.equals(tip.wine.producer, ignoreCase = true) }
            ?.let { return@answer Reply.Ok(Telling.Known(it)) }
        when (val reply = add(tip.wine, key) { tips += tip }) {
            is Reply.Failed -> reply
            is Reply.Ok -> when (val adding = reply.value) {
                is Adding.Done -> Reply.Ok(Telling.Done)
                is Adding.WhichWine -> Reply.Ok(Telling.WhichWine(adding.candidates))
            }
        }
    }

    private suspend fun <T> answer(needs: Right, work: () -> Reply<T>): Reply<T> {
        delay(answersAfter)
        failure?.let { return Reply.Failed(it) }
        if (needs !in member.rights) return Reply.Failed(Failure.RightMissing(needs))
        return work()
    }

    private fun known(id: WineId) = Samples.wines.find { it.wine.id == id }

    /** Sure when a line has the name and another the producer, not sure when only one of the two is there. */
    private fun checkLabel(label: Label): WineCheck {
        val year = label.lines.map(String::trim).singleOrNull { Vintage.of(it) is Vintage.Year }?.let { Vintage.of(it) }
        Samples.barcodes[label.barcode]?.let { return it.copy(read = LabelRead(byBarcode = true, vintage = year)) }

        val read = LabelRead(byBarcode = false, vintage = year)
        fun onLabel(text: String?) = label.lines.any { it.trim().equals(text, ignoreCase = true) }
        val near = Samples.wines.filter { onLabel(it.wine.name) || onLabel(it.wine.producer) }
        val sure = near.singleOrNull { onLabel(it.wine.name) && onLabel(it.wine.producer) }
        return when {
            sure != null -> sure.copy(others = near.map { it.wine } - sure.wine, read = read)
            near.isNotEmpty() -> WineCheck.NotSure(near.map { it.wine }, read)
            else -> WineCheck.NotKnown(fit = null, read)
        }
    }

    private fun checkNewWine(wine: NewWine): WineCheck {
        val near = near(wine)
        val same = Samples.wines.find { it.wine in near && it.wine.producer.equals(wine.producer, ignoreCase = true) }
        return when {
            same != null -> same.copy(others = emptyList(), read = null)
            near.isEmpty() -> WineCheck.NotKnown(wine.type?.let { Fit.CloserThan(40) } ?: Fit.TypeNeeded, read = null)
            else -> WineCheck.NotSure(near, read = null)
        }
    }

    private fun near(wine: NewWine) =
        if (wine.noneOfTheCandidates) emptyList()
        else Samples.wines.map { it.wine }.filter { it.name.equals(wine.name, ignoreCase = true) }

    /** The same [key] gets the same answer, and [store] runs once. */
    private fun add(wine: WineToAdd, key: RequestKey, store: () -> Unit): Reply<Adding> {
        val adding = answered[key] ?: when (wine) {
            is KnownWine -> known(wine.id)?.let { Adding.Done(it.asAdded()) } ?: return Reply.Failed(Failure.WineGone)
            is NewWine -> near(wine).ifEmpty { null }?.let { Adding.WhichWine(it) } ?: Adding.Done(wine.asAdded())
        }.also {
            if (it is Adding.Done) {
                store()
                answered[key] = it
            }
        }
        if (answersToLose > 0) {
            answersToLose--
            return Reply.Failed(Failure.NoAnswer)
        }
        return Reply.Ok(adding)
    }

    private fun WineCheck.Sure.asAdded() =
        AddedWine(wine.id, wine.name, wine.producer, isNew = false, waitsForCheck = false, page = page)

    private fun NewWine.asAdded() = AddedWine(
        WineId("65f000000000000000000aff"), name, producer, isNew = true, waitsForCheck = true, page = null,
    )
}
