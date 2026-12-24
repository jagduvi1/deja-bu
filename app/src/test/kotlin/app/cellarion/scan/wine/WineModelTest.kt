package app.cellarion.scan.wine

import androidx.lifecycle.SavedStateHandle
import app.cellarion.addon.Cellar
import app.cellarion.addon.CellarId
import app.cellarion.addon.Failure
import app.cellarion.addon.KnownWine
import app.cellarion.addon.NewTip
import app.cellarion.addon.NewWine
import app.cellarion.addon.NewWish
import app.cellarion.addon.Reply
import app.cellarion.addon.Vintage
import app.cellarion.addon.Wine
import app.cellarion.addon.Wished
import app.cellarion.addon.fake.FakeCellarionApi
import app.cellarion.addon.fake.MemoryStore
import app.cellarion.addon.fake.Samples
import app.cellarion.scan.Account
import app.cellarion.scan.Remembered
import app.cellarion.scan.Unfinished
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher

@OptIn(ExperimentalCoroutinesApi::class)
class WineModelTest {
    private val api = FakeCellarionApi()
    private val remembered = MemoryStore(Remembered("anna", "EUR"))
    private val account = Account({ MemoryStore() }, { remembered })
    private val closeWines = mutableListOf<List<Wine>>()
    private val knownWines = mutableListOf<Wine>()

    private fun model(
        wine: ShownWine = ShownWine.Known(Samples.baroloCannubi),
        year: Vintage? = Vintage.Year(2019),
    ) = WineModel(
        wine, year, api, account, Unfinished(SavedStateHandle()), TestScope(UnconfinedTestDispatcher()),
        onKnown = { knownWines += it },
    ) { wines, _ -> closeWines += wines }

    // ---- The wishlist

    @Test
    fun `one press puts the wine and its year on the wishlist, and a second press does nothing`() {
        val model = model()
        model.addToWishlist()
        model.addToWishlist()
        assertIs<AddState.Done>(model.wish)
        assertEquals(listOf(NewWish(KnownWine(Samples.baroloCannubi.wine.id), Vintage.Year(2019))), api.wishes)
    }

    @Test
    fun `when the answer is lost, pressing again does not add it twice`() {
        val model = model()
        api.answersToLose = 1
        model.addToWishlist()
        assertEquals(AddState.Failed(Failure.NoAnswer), model.wish)

        model.addToWishlist()
        assertIs<AddState.Done>(model.wish)
        assertEquals(1, api.wishes.size)
    }

    @Test
    fun `a year nobody knows is a wish for any year`() {
        val model = model(year = Vintage.Unknown)
        model.addToWishlist()
        assertNull(api.wishes.single().vintage)
    }

    @Test
    fun `another year is another wish`() {
        val model = model()
        model.addToWishlist()
        model.changeYear(Vintage.Year(2016))
        assertEquals(AddState.NotYet, model.wish)
        model.addToWishlist()
        assertEquals(listOf<Vintage?>(Vintage.Year(2019), Vintage.Year(2016)), api.wishes.map { it.vintage })
    }

    private fun wishedFor(vararg years: Int) = ShownWine.Known(
        Samples.barolo.copy(wished = Wished(onWishlist = true, years.map { Vintage.Year(it) })),
    )

    @Test
    fun `a wine that was on the wishlist before is not added again`() {
        val wishedBefore = listOf(
            model(wishedFor(), Vintage.Year(2019)),
            model(wishedFor(2016, 2019), Vintage.Year(2019)),
            model(wishedFor(2016), year = null),
            model(wishedFor(2016), Vintage.Unknown),
        )
        for (model in wishedBefore) {
            model.addToWishlist()
            assertEquals(AddState.Done(wine = null), model.wish)
        }
        assertTrue(api.wishes.isEmpty())
    }

    @Test
    fun `a wish for another year leaves the button for the one in the hand`() {
        val model = model(wishedFor(2016), Vintage.Year(2019))
        assertEquals(AddState.NotYet, model.wish)
        model.changeYear(Vintage.Year(2016))
        assertEquals(AddState.Done(wine = null), model.wish)
        model.changeYear(Vintage.NonVintage)
        assertEquals(AddState.NotYet, model.wish)
        model.changeYear(Vintage.Year(2018))
        model.addToWishlist()
        assertEquals<Vintage?>(Vintage.Year(2018), api.wishes.single().vintage)
    }

    @Test
    fun `a new wine that is close to known ones asks which one, and adds nothing`() {
        val model = model(ShownWine.New(NewWine("Barolo", "Italy"), fit = null))
        model.addToWishlist()
        assertEquals(listOf(listOf(Samples.barolo.wine)), closeWines)
        assertEquals(AddState.NotYet, model.wish)
        assertTrue(api.wishes.isEmpty())
    }

    // ---- Telling Cellarion

    private val silvaner = NewWine("Silvaner", "Germany", "Weingut Niemand")

    private fun WineModel.tell() = telling!!.run {
        tell()
        state
    }

    @Test
    fun `nothing is told until the member presses, and a second press tells nothing more`() {
        val model = model(ShownWine.New(silvaner, fit = null))
        assertTrue(api.tips.isEmpty())
        repeat(2) { assertEquals(AddState.Done(wine = null), model.tell()) }
        assertEquals(listOf(NewTip(silvaner)), api.tips)
    }

    @Test
    fun `there is nothing to tell about a wine that Cellarion knows, nor after a wish for a new one`() {
        assertNull(model().telling)
        val model = model(ShownWine.New(silvaner, fit = null))
        model.addToWishlist()
        assertNull(model.telling)
        model.changeYear(Vintage.Year(2016))
        assertEquals(AddState.NotYet, model.wish)
        assertNull(model.telling)
    }

    @Test
    fun `when the answer to a tip is lost, pressing again does not tell it twice`() {
        val model = model(ShownWine.New(silvaner, fit = null))
        api.answersToLose = 1
        assertEquals(AddState.Failed(Failure.NoAnswer), model.tell())
        assertEquals(AddState.Done(wine = null), model.tell())
        assertEquals(1, api.tips.size)
    }

    @Test
    fun `a wine that is known after all, or close to others, is not told`() {
        val barolo = NewWine("Barolo", "Italy", producer = "Cantina Esempio")
        assertEquals(AddState.NotYet, model(ShownWine.New(barolo, fit = null)).tell())
        assertEquals(listOf(Samples.barolo.wine), knownWines)

        val another = barolo.copy(producer = "Somebody else")
        assertEquals(AddState.NotYet, model(ShownWine.New(another, fit = null)).tell())
        assertEquals(listOf(listOf(Samples.barolo.wine)), closeWines)
        assertTrue(api.tips.isEmpty())
    }

    // ---- The sheet

    @Test
    fun `the only cellar is chosen, and of several the one of last time`() {
        api.cellars = Samples.cellars.take(1)
        assertEquals(Samples.cellars[0], openSheet(model()).chosen)

        api.cellars = Samples.cellars
        assertNull(openSheet(model()).chosen)

        openAccount()
        val sheet = openSheet(model())
        sheet.choose(Samples.cellars[1])
        sheet.add(null)
        assertEquals(Samples.cellars[1], openSheet(model()).chosen)
    }

    @Test
    fun `the member's own cellars come first, and otherwise the order of the server stays`() {
        val names = listOf("Ann's", "Home", "Bob's", "Attic")
        api.cellars = names.map { Cellar(CellarId(it), it, isShared = "'" in it) }
        val shown = assertIs<Reply.Ok<List<Cellar>>>(openSheet(model()).cellars).value
        assertEquals(listOf("Home", "Attic", "Ann's", "Bob's"), shown.map { it.name })
    }

    @Test
    fun `without a cellar nothing is sent, and the sheet says what is missing`() {
        val sheet = openSheet(model())
        assertFalse(sheet.isCellarMissing)
        sheet.add(null)
        assertTrue(sheet.isCellarMissing)
        assertTrue(api.bottles.isEmpty())
    }

    @Test
    fun `a year nobody read is sent as unknown, and never as a wine without a year`() {
        val sheet = openSheet(model(year = null))
        sheet.choose(Samples.cellars[0])
        sheet.add(null)
        assertEquals(Vintage.Unknown, api.bottles.single().vintage)
    }

    @Test
    fun `the price goes along in the member's currency, and a wrong one stops the bottle`() {
        openAccount()
        val sheet = openSheet(model())
        sheet.choose(Samples.cellars[0])
        sheet.changePrice("twelve")
        sheet.add(null)
        assertTrue(sheet.isPriceWrong)
        assertTrue(api.bottles.isEmpty())

        sheet.changePrice("12,50")
        sheet.add(null)
        assertEquals(12.5, api.bottles.single().price?.amount)
        assertEquals("EUR", api.bottles.single().price?.currency)
    }

    @Test
    fun `a lost answer locks the form, and trying again does not add a second bottle`() {
        val model = model()
        val sheet = openSheet(model)
        sheet.choose(Samples.cellars[0])
        api.answersToLose = 1
        sheet.add(Vintage.Year(2019))
        assertTrue(sheet.isLocked)

        sheet.add(Vintage.Year(2019))
        assertFalse(sheet.isLocked)
        assertEquals(1, api.bottles.size)
        assertEquals(1, sheet.added)
    }

    @Test
    fun `one more is a second bottle, and the wine screen counts both`() {
        val model = model()
        val sheet = openSheet(model)
        sheet.choose(Samples.cellars[0])
        repeat(2) { sheet.add(Vintage.Year(2019)) }
        assertEquals(2, api.bottles.size)
        assertEquals(2, sheet.added)
        assertEquals(5, model.owned?.bottles)
        assertEquals(3, model.owned?.vintages?.single { it.vintage == Vintage.Year(2019) }?.bottles)
    }

    @Test
    fun `when the cellar is gone, the list is fetched again and nothing is chosen`() {
        val sheet = openSheet(model())
        sheet.choose(Samples.cellars[0])
        api.cellars = Samples.cellars.drop(1) + Samples.cellars[1].copy(name = "Attic")
        sheet.add(null)
        assertEquals(AddState.Failed(Failure.CellarGone), sheet.state)
        assertNull(sheet.chosen)
    }

    @Test
    fun `prices with a comma, a dot or neither`() {
        assertEquals(12.5, amountIn(" 12,50 "))
        assertEquals(12.5, amountIn("12.50"))
        assertEquals(12.0, amountIn("12"))
        for (wrong in listOf("", "abc", "-1", "1.200,50", "NaN", "Infinity")) assertNull(amountIn(wrong), wrong)
    }

    private fun openSheet(model: WineModel): AddBottleModel {
        model.openSheet()
        return model.sheet!!
    }

    private fun openAccount() = runBlocking { account.update(Samples.member) }
}
