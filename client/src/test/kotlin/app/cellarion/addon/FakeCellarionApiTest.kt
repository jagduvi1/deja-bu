package app.cellarion.addon

import app.cellarion.addon.fake.FakeCellarionApi
import app.cellarion.addon.fake.FakeServer
import app.cellarion.addon.fake.Samples
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

/** Screens are built on the fake, so it must answer as [HttpCellarionApi] does. */
class FakeCellarionApiTest {
    private val api = FakeCellarionApi()
    private val wine = KnownWine(Samples.baroloCannubi.wine.id)
    private val home = Samples.cellars.first().id

    private fun <T> ok(reply: Reply<T>): T = assertIs<Reply.Ok<T>>(reply).value

    @Test
    fun `the fake and the real client give the same answers`() = runTest {
        FakeServer().use { cellarion ->
            val real = TestPhone(cellarion).api

            /** Each server names its own pages, and the fake has an invented address for them. */
            fun assertSame(real: Reply<Any>, fake: Reply<Any>) =
                assertEquals("$real".replace(cellarion.server.address, "https://cellarion.example/"), "$fake")

            assertSame(real.me(), api.me())
            assertSame(real.cellars(), api.cellars())
            assertSame(real.checkWine(wine), api.checkWine(wine))
            assertEquals(assertNotNull(real.about(wine.id)), api.about(wine.id))
            assertNull(api.about(Samples.barolo.wine.id))
            val wish = NewWish(wine, Vintage.Year(2019))
            assertSame(real.addToWishlist(wish, RequestKey.new()), api.addToWishlist(wish, RequestKey.new()))
            val bottle = NewBottle(home, wine, Vintage.Year(2019))
            assertSame(real.addBottle(bottle, RequestKey.new()), api.addBottle(bottle, RequestKey.new()))
            val tip = NewTip(NewWine("Silvaner", "Germany"))
            assertSame(real.tell(tip, RequestKey.new()), api.tell(tip, RequestKey.new()))

            val address = "${cellarion.server.address}api/uploads/thumbs/processed/cut-out.webp.webp"
            assertContentEquals(real.picture(address), assertNotNull(api.picture(Samples.CUT_OUT)))
            assertNull(api.picture("https://cellarion.example/api/uploads/gone.webp"))
        }
    }

    @Test
    fun `a label ends in one of three ways`() = runTest {
        val label = Label(listOf("CANTINA ESEMPIO", "Barolo Cannubi", "2019"))
        val sure = assertIs<WineCheck.Sure>(ok(api.checkWine(label)))
        assertEquals(Samples.baroloCannubi.wine, sure.wine)
        assertEquals(listOf(Samples.barolo.wine), sure.others)
        assertEquals(LabelRead(byBarcode = false, Vintage.Year(2019)), sure.read)

        val notSure = assertIs<WineCheck.NotSure>(ok(api.checkWine(Label(listOf("Cantina Esempio")))))
        assertEquals(listOf(Samples.baroloCannubi.wine, Samples.barolo.wine), notSure.candidates)

        assertIs<WineCheck.NotKnown>(ok(api.checkWine(Label(listOf("Something else")))))
    }

    @Test
    fun `a known barcode is enough, an unknown one is not`() = runTest {
        val sure = assertIs<WineCheck.Sure>(ok(api.checkWine(Label(emptyList(), barcode = "4006381333931"))))
        assertEquals(LabelRead(byBarcode = true, vintage = null), sure.read)
        assertIs<WineCheck.NotKnown>(ok(api.checkWine(Label(emptyList(), barcode = "96385074"))))
    }

    @Test
    fun `a described wine that comes close to a known one`() = runTest {
        val described = NewWine("Barolo", "Italy")
        assertIs<WineCheck.NotSure>(ok(api.checkWine(described)))
        assertEquals(
            Adding.WhichWine(listOf(Samples.barolo.wine)),
            ok(api.addToWishlist(NewWish(described), RequestKey.new())),
        )
        assertTrue(api.wishes.isEmpty())

        val really = described.copy(noneOfTheCandidates = true)
        assertEquals(WineCheck.NotKnown(Fit.TypeNeeded, read = null), ok(api.checkWine(really)))
        assertEquals(
            WineCheck.NotKnown(Fit.CloserThan(40), read = null),
            ok(api.checkWine(really.copy(type = WineType.RED))),
        )
        assertEquals(true, assertIs<Adding.Done>(ok(api.addToWishlist(NewWish(really), RequestKey.new()))).wine?.isNew)
        assertEquals(1, api.wishes.size)
    }

    @Test
    fun `a lost answer and the same key add one bottle`() = runTest {
        val key = RequestKey.new()
        val bottle = NewBottle(home, wine, Vintage.Unknown)
        api.answersToLose = 1

        assertEquals(failed(Failure.NoAnswer), api.addBottle(bottle, key))
        assertIs<Adding.Done>(ok(api.addBottle(bottle, key)))
        assertEquals(listOf(bottle), api.bottles)
        api.addBottle(bottle, RequestKey.new())
        assertEquals(2, api.bottles.size)
    }

    @Test
    fun `a tip about a wine that is known, or comes close to one, tells nothing`() = runTest {
        val barolo = NewWine("Barolo", "Italy", producer = "Cantina Esempio")
        assertEquals(Telling.Known(Samples.barolo.wine), ok(api.tell(NewTip(barolo), RequestKey.new())))
        val another = barolo.copy(producer = "Somebody else")
        val whichWine = Telling.WhichWine(listOf(Samples.barolo.wine))
        assertEquals(whichWine, ok(api.tell(NewTip(another), RequestKey.new())))
        assertTrue(api.tips.isEmpty())

        val really = NewTip(another.copy(noneOfTheCandidates = true))
        assertEquals(Telling.Done, ok(api.tell(really, RequestKey.new())))
        assertEquals(listOf(really), api.tips)
    }

    @Test
    fun `it can fail in every way a server can`() = runTest {
        api.failure = Failure.NoNetwork
        assertEquals(failed(Failure.NoNetwork), api.me())
        assertEquals(failed(Failure.NoNetwork), api.addToWishlist(NewWish(wine), RequestKey.new()))
        assertTrue(api.wishes.isEmpty())

        api.failure = null
        api.member = Samples.member.copy(rights = setOf(Right.IDENTITY))
        assertEquals(failed(Failure.RightMissing(Right.WINE_MATCH)), api.checkWine(wine))
        assertEquals(failed(Failure.RightMissing(Right.BOTTLES_ADD)), api.cellars())

        api.member = Samples.member
        val gone = NewBottle(CellarId("gone"), wine, Vintage.Unknown)
        assertEquals(failed(Failure.CellarGone), api.addBottle(gone, RequestKey.new()))
        assertEquals(failed(Failure.WineGone), api.checkWine(KnownWine(WineId("gone"))))
    }
}
