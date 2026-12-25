package app.cellarion.addon

import app.cellarion.addon.fake.FakeAnswer
import app.cellarion.addon.fake.FakeServer
import app.cellarion.addon.fake.Samples
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlinx.coroutines.test.runTest

/** How the server's answers become what an app sees. The files stand in src/testFixtures/resources/answers. */
class AnswersTest {
    private val cellarion = FakeServer()
    private val api = TestPhone(cellarion).api
    private val label = Label(listOf("BAROLO"))
    private val page = "${cellarion.server.address}wines/barolo-cannubi"
    private val picture = "${cellarion.server.address}api/uploads/thumbs/processed/cut-out.webp.webp"
    private val sure = Samples.baroloCannubi.let { it.copy(wine = it.wine.copy(picture = picture), page = page) }

    @AfterTest
    fun close() = cellarion.close()

    private suspend fun check(file: String): WineCheck {
        cellarion.answers["/api/wines/check"] = file
        return ok(api.checkWine(label))
    }

    private suspend fun checkAnswered(json: String): WineCheck {
        cellarion.answerNext(FakeAnswer(200, json))
        return ok(api.checkWine(label))
    }

    private fun <T> ok(reply: Reply<T>): T = assertIs<Reply.Ok<T>>(reply).value

    @Test
    fun `a wine it is sure about`() = runTest {
        assertEquals(sure, check("check-sure"))
    }

    @Test
    fun `a label it is sure about, with other wines it could be`() = runTest {
        val read = LabelRead(byBarcode = false, vintage = Vintage.Year(2019))
        assertEquals(sure.copy(others = listOf(Samples.barolo.wine), read = read), check("check-label-sure"))
    }

    /** The first has the lower score: the order is the ranking. */
    @Test
    fun `a label it is not sure about, the likeliest wine first`() = runTest {
        val candidates = listOf(Samples.barolo.wine, sure.wine)
        val read = LabelRead(byBarcode = false, vintage = null)
        assertEquals(WineCheck.NotSure(candidates, read), check("check-not-sure"))
    }

    @Test
    fun `a label it does not know`() = runTest {
        val expected = WineCheck.NotKnown(fit = null, LabelRead(byBarcode = false, vintage = null))
        assertEquals(expected, check("check-not-known"))
    }

    @Test
    fun `a described wine it does not know can still be compared`() = runTest {
        assertEquals(WineCheck.NotKnown(Fit.CloserThan(40), read = null), check("check-new-wine"))
    }

    @Test
    fun `a wine the member never had`() = runTest {
        val answer = checkAnswered(
            """{"wine":{"_id":"a","name":"Barolo","producer":null,"appellation":null,"type":null,"country":null,
                "region":null,"url":null},"candidates":[],"owned":{"bottles":0,"onOrder":0,"vintages":[]},
                "rated":{"ratingScale":"100","vintages":[]},"fit":{"percentile":null,"missing":"too_few_wines"}}""",
        )

        val wine = Wine(WineId("a"), "Barolo", null, null, null, null, null)
        val nothing = Owned(bottles = 0, onOrder = 0, vintages = emptyList())
        val notRated = Rated(outOf = 100, vintages = emptyList())
        val expected = WineCheck.Sure(
            wine, page = null, nothing, notRated, wished = null, Fit.TooFewWines, others = emptyList(), read = null,
        )
        assertEquals(expected, answer)
    }

    @Test
    fun `whether a wine is on the wishlist, and for which years`() = runTest {
        suspend fun wished(key: String) =
            assertIs<WineCheck.Sure>(checkAnswered("""{"wine":{"_id":"a","name":"b"}$key}""")).wished

        val years = listOf(Vintage.Year(2016), Vintage.Year(2018))
        assertEquals(Wished(true, years), wished(""","wished":{"onWishlist":true,"vintages":["2016","2018"]}"""))
        assertEquals(Wished(true, emptyList()), wished(""","wished":{"onWishlist":true,"vintages":[]}"""))
        assertEquals(Wished(false, emptyList()), wished(""","wished":{"onWishlist":false,"vintages":[]}"""))
        assertEquals(null, wished(""","wished":null"""))
        assertEquals(null, wished(""), "an older server does not say")
    }

    @Test
    fun `wines at home that are like it, none of them, and a server that does not say`() = runTest {
        suspend fun similar(json: String) =
            assertIs<WineCheck.Sure>(checkAnswered("""{"wine":{"_id":"a","name":"b"}$json}""")).similar

        val one = """{"wine":{"_id":"c","name":"d"},"owned":{"bottles":1},"rated":null}"""
        val wine = Wine(WineId("c"), "d", null, null, null, null, null)
        assertEquals(listOf(AtHome(wine, Owned(1, 0, emptyList()), rated = null)), similar(""","similar":[$one]"""))
        assertEquals(emptyList(), similar(""","similar":[]"""))
        assertEquals(null, similar(""","similar":null"""))
        assertEquals(null, similar(""), "it was not allowed, or an older server")
        assertEquals(
            WineCheck.NotKnown(Fit.CloserThan(40), read = null, similar = emptyList()),
            checkAnswered("""{"wine":null,"candidates":[],"fit":{"percentile":40},"similar":[]}"""),
        )
    }

    @Test
    fun `how close a wine is`() = runTest {
        suspend fun fit(json: String) =
            assertIs<WineCheck.Sure>(checkAnswered("""{"wine":{"_id":"a","name":"b"},"fit":$json}""")).fit

        assertEquals(Fit.CloserThan(0), fit("""{"percentile":0,"missing":null}"""))
        assertEquals(Fit.CloserThan(100), fit("""{"percentile":100,"missing":null}"""))
        assertEquals(Fit.TooFewWines, fit("""{"percentile":null,"missing":"too_few_wines"}"""))
        assertEquals(Fit.TypeNeeded, fit("""{"percentile":null,"missing":"type_needed"}"""))
        assertEquals(Fit.NotAvailable, fit("""{"percentile":null,"missing":"not_available"}"""))
        assertEquals(Fit.NotAvailable, fit("""{"percentile":null,"missing":"from_the_future"}"""))
        assertEquals(Fit.NotAvailable, fit("""{"percentile":140}"""))
        assertEquals(null, fit("null"))
    }

    @Test
    fun `what was read from a label`() = runTest {
        suspend fun read(json: String) = checkAnswered("""{"wine":null,"candidates":[],"read":$json}""").read

        assertEquals(LabelRead(byBarcode = true, Vintage.NonVintage), read("""{"by":"barcode","vintage":"NV"}"""))
        assertEquals(LabelRead(byBarcode = false, Vintage.Unknown), read("""{"by":"text","vintage":"Unknown"}"""))
        assertEquals(LabelRead(byBarcode = false, vintage = null), read("""{"by":"smell","vintage":"a year"}"""))
        assertEquals(null, read("null"))
    }

    @Test
    fun `fields and values from the future are left out and break nothing`() = runTest {
        val check = checkAnswered(
            """{"wine":{"_id":"a","name":"b","type":"blue","colour":"x","country":{"_id":"c","name":"Italy","flag":1}},
                "candidates":null,"news":{"a":[1]},
                "owned":{"bottles":3,"vintages":[
                    {"vintage":"2016","bottles":2,"size":"magnum"},{"vintage":"2016/17","bottles":1}]},
                "rated":{"ratingScale":"stars","vintages":[{"vintage":"2016","average":3,"count":1}]},
                "wished":{"onWishlist":true,"vintages":["2015/16","2016"],"since":"2024"}}""",
        )
        val expected = WineCheck.Sure(
            wine = Wine(WineId("a"), "b", null, null, type = null, country = "Italy", region = null),
            page = null,
            owned = Owned(bottles = 3, onOrder = 0, listOf(OwnedVintage(Vintage.Year(2016), bottles = 2, onOrder = 0))),
            rated = null,
            wished = Wished(onWishlist = true, vintages = listOf(Vintage.Year(2016))),
            fit = null,
            others = emptyList(),
            read = null,
        )
        assertEquals(expected, check)

        cellarion.answerNext(
            FakeAnswer(
                200,
                """{"id":"1","username":"anna","ratingScale":"stars","rights":["identity","new_right"],"age":7}""",
            ),
        )
        assertEquals(Member("1", "anna", null, null, null, setOf(Right.IDENTITY)), ok(api.me()))
    }

    /** The app has a button that opens the page, and the button names the member's server. */
    @Test
    fun `a page is only handed on when it is one of the same server`() = runTest {
        suspend fun handedOn(url: String): Pair<String?, String?> {
            cellarion.answerNext(
                FakeAnswer(200, """{"wine":{"_id":"a","name":"b","url":"$url"}}"""),
                FakeAnswer(201, """{"wine":{"_id":"a","name":"b","url":"$url"}}"""),
            )
            val checked = assertIs<WineCheck.Sure>(ok(api.checkWine(label))).page
            return checked to assertIs<Adding.Done>(ok(api.addToWishlist(wish, RequestKey.new()))).wine?.page
        }
        assertEquals(page to page, handedOn(page))
        val elsewhere = listOf(
            "https://other.example/wines/barolo", "tel:+461", "market://details?id=x", "file:///sdcard/x", "",
        )
        elsewhere.forEach { assertEquals(null to null, handedOn(it), it) }
    }

    /** A server names it by its path, and an older one does not name it at all. */
    @Test
    fun `a picture is only handed on when it is one of the same server`() = runTest {
        suspend fun handedOn(image: String): String? {
            val wine = """{"_id":"a","name":"b","image":"$image"}"""
            val sure = assertIs<WineCheck.Sure>(checkAnswered("""{"wine":$wine}""")).wine.picture
            val notSure = checkAnswered("""{"wine":null,"candidates":[{"wine":$wine}]}""")
            assertEquals(sure, assertIs<WineCheck.NotSure>(notSure).candidates.single().picture)
            return sure
        }
        assertEquals(picture, handedOn("/api/uploads/thumbs/processed/cut-out.webp.webp"))
        assertEquals(picture, handedOn(picture))
        val port = cellarion.server.name.substringAfter(':').toInt()
        val elsewhere = listOf(
            "//other.example/a.webp", "https://other.example/a.webp", "///other.example/a.webp",
            "http://localhost:${port - 1}/a.webp", "https://localhost:$port/a.webp", "file:///sdcard/a.webp", "data:,a",
        )
        elsewhere.forEach { assertEquals(null, handedOn(it), it) }
    }

    private val wish = NewWish(KnownWine(sure.wine.id))
    private val bottle = NewBottle(CellarId("c"), KnownWine(sure.wine.id), Vintage.Unknown)

    @Test
    fun `a wish and a bottle that were added`() = runTest {
        val wine = AddedWine(
            sure.wine.id, "Barolo Cannubi", "Cantina Esempio", isNew = false, waitsForCheck = false, page = sure.page,
        )

        assertEquals(Adding.Done(wine), ok(api.addToWishlist(wish, RequestKey.new())))
        assertEquals(Adding.Done(wine), ok(api.addBottle(bottle, RequestKey.new())))
    }

    @Test
    fun `a wine that was new waits for a check`() = runTest {
        cellarion.answerNext(
            FakeAnswer(
                201,
                """{"onWishlist":true,"vintage":null,"wine":{"_id":"n","name":"New","producer":null,"created":true,
                    "waitsForCheck":true,"url":null}}""",
            ),
        )

        val wine = AddedWine(WineId("n"), "New", producer = null, isNew = true, waitsForCheck = true, page = null)
        assertEquals(Adding.Done(wine), ok(api.addToWishlist(wish, RequestKey.new())))
    }

    @Test
    fun `several wines come close, and nothing is added`() = runTest {
        cellarion.answers["/api/wishlist"] = "which-wine"
        cellarion.answers["/api/bottles"] = "which-wine"
        val whichWine = Adding.WhichWine(listOf(sure.wine))
        val key = RequestKey.new()

        assertEquals(whichWine, ok(api.addToWishlist(wish, key)))
        assertEquals(whichWine, ok(api.addBottle(bottle, RequestKey.new())))
        assertEquals(0, cellarion.added)

        cellarion.answers["/api/wishlist"] = "wish-added"
        assertIs<Adding.Done>(ok(api.addToWishlist(wish, key)), "the key was not used up")
    }

    /** Else the member would press again for something that is there. */
    @Test
    fun `a wine is told, is known after all, or comes close to others`() = runTest {
        val tip = NewTip(NewWine("Barolo", "Italy"))
        val answers = mapOf(
            "wine-told" to Telling.Done,
            "wine-known" to Telling.Known(sure.wine),
            "which-wine" to Telling.WhichWine(listOf(sure.wine)),
        )
        for ((file, telling) in answers) {
            cellarion.answers["/api/wines/tell"] = file
            assertEquals(telling, ok(api.tell(tip, RequestKey.new())))
        }
        assertEquals(1, cellarion.added)
    }

    @Test
    fun `an add that worked is never told as a failure`() = runTest {
        listOf("""{"replayed":true}""", "", """{"wine":{"name":"without an id"}}""").forEach {
            cellarion.answerNext(FakeAnswer(201, it))
            assertEquals(Adding.Done(wine = null), ok(api.addBottle(bottle, RequestKey.new())))
        }
    }

    @Test
    fun `types in the server's words and back`() {
        val words = listOf("red", "white", "rosé", "sparkling", "dessert", "fortified")
        assertEquals(words, WineType.entries.map { it.wire })
        assertEquals<List<WineType?>>(WineType.entries, words.map { WineType.named(it) })
        listOf(null, "", "Red", "sweet").forEach { assertEquals(null, WineType.named(it)) }
    }

    @Test
    fun `vintages in the server's words and back`() {
        val all = listOf(Vintage.Year(2019), Vintage.NonVintage, Vintage.Unknown)
        assertEquals(listOf("2019", "NV", "Unknown"), all.map { it.wire })
        assertEquals<List<Vintage?>>(all, all.map { Vintage.of(it.wire) })
        listOf(null, "", "19", "20199", "nv", "3019").forEach { assertEquals(null, Vintage.of(it)) }
    }
}
