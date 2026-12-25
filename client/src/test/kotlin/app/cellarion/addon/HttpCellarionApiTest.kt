package app.cellarion.addon

import app.cellarion.addon.fake.FakeAnswer
import app.cellarion.addon.fake.FakeServer
import app.cellarion.addon.fake.Samples
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json

/** What is sent, and what each status means. How the answers are read stands in [AnswersTest]. */
@OptIn(ExperimentalCoroutinesApi::class)
class HttpCellarionApiTest {
    private val cellarion = FakeServer()
    private val phone = TestPhone(cellarion)
    private val api = phone.api

    private val wine = KnownWine(Samples.baroloCannubi.wine.id)
    private val wish = NewWish(wine, Vintage.Year(2019))
    private val bottle = NewBottle(Samples.cellars.first().id, wine, Vintage.Year(2019))
    private val tip = NewTip(NewWine("Silvaner", "Germany", "Weingut Niemand"))
    private val key = RequestKey.new()

    /** Every call, with the right it needs. */
    private val calls: List<Pair<Right, suspend () -> Reply<Any>>> = listOf(
        Right.IDENTITY to { api.me() },
        Right.BOTTLES_ADD to { api.cellars() },
        Right.WINE_MATCH to { api.checkWine(wine) },
        Right.WISHLIST_ADD to { api.addToWishlist(wish, RequestKey.new()) },
        Right.BOTTLES_ADD to { api.addBottle(bottle, RequestKey.new()) },
        Right.WINE_TELL to { api.tell(tip, RequestKey.new()) },
    )

    @AfterTest
    fun close() = cellarion.close()

    private fun assertSent(method: String, path: String, body: String?) {
        val request = cellarion.requests.last()
        assertEquals("$method $path", "${request.method} ${request.url.encodedPath}")
        assertEquals("Bearer ${phone.keyStore.value?.access?.value}", request.headers["Authorization"])
        if (body == null) return assertNull(request.body)
        assertEquals(Json.parseToJsonElement(body), Json.parseToJsonElement(checkNotNull(request.body).utf8()))
    }

    @Test
    fun `the two questions without a body`() = runTest {
        assertEquals(Reply.Ok(Samples.member), api.me())
        assertSent("GET", "/api/add-ons/me", body = null)

        assertEquals(Reply.Ok(Samples.cellars), api.cellars())
        assertSent("GET", "/api/add-ons/cellars", body = null)
    }

    @Test
    fun `a wine is asked about in exactly one of three ways`() = runTest {
        api.checkWine(KnownWine(WineId("a01")))
        assertSent("POST", "/api/wines/check", """{"wineDefinition":"a01"}""")

        api.checkWine(NewWine(name = "Barolo", country = "Italy", producer = "Esempio"))
        assertSent(
            "POST", "/api/wines/check",
            """{"newWine":{"name":"Barolo","country":"Italy","producer":"Esempio"}}""",
        )

        api.checkWine(NewWine("Barolo", "Italy", "Esempio", "Piedmont", "Barolo DOCG", WineType.RED, true))
        assertSent(
            "POST", "/api/wines/check",
            """{"newWine":{"name":"Barolo","country":"Italy","producer":"Esempio","region":"Piedmont",
                "appellation":"Barolo DOCG","type":"red","confirmCreate":true}}""",
        )

        api.checkWine(Label(listOf("GRAND VIN", " ", " 2016 "), barcode = "4006381333931"))
        assertSent(
            "POST", "/api/wines/check",
            """{"label":{"lines":["GRAND VIN","2016"],"barcode":"4006381333931"}}""",
        )

        api.checkWine(Label(listOf("GRAND VIN")))
        assertSent("POST", "/api/wines/check", """{"label":{"lines":["GRAND VIN"]}}""")
    }

    @Test
    fun `a label is cut to what the server reads`() = runTest {
        api.checkWine(Label(List(50) { "$it" + "x".repeat(200) }))

        val lines = List(40) { ("$it" + "x".repeat(200)).take(120) }.joinToString("\",\"", "[\"", "\"]")
        assertSent("POST", "/api/wines/check", """{"label":{"lines":$lines}}""")
    }

    private val path = "api/uploads/thumbs/processed/cut-out.webp.webp"
    private val address = "${cellarion.server.address}$path"

    @Test
    fun `what a wine is like comes from its public page, without a key, and is nothing when it does not come`() = runTest {
        val id = Samples.baroloCannubi.wine.id
        assertEquals(Samples.aboutCannubi, api.about(id))
        assertNull(cellarion.requests.last().headers["Authorization"])
        assertNull(api.about(Samples.barolo.wine.id), "it has no page")
        cellarion.answerNext(FakeAnswer(429, "{}"), FakeAnswer(200, "<html>"), FakeAnswer(200, """{"wine":{"name":"b"}}"""))
        assertNull(api.about(id))
        assertNull(api.about(id))
        assertEquals(AboutWine(emptyList(), null, null, null, isByAi = true, serveAt = null), api.about(id))
    }

    /** A server at home can keep them in the language of its members. */
    @Test
    fun `the description is the translated one when there is one`() = runTest {
        cellarion.answerNext(
            FakeAnswer(
                200,
                """{"wine":{"aiProfile":{"description":"Cherries","style":"light-bodied","source":"curator",
                    "localized":{"lang":"sv","description":"Körsbär"}}}}""",
            ),
        )
        val about = api.about(Samples.baroloCannubi.wine.id)
        assertEquals("Körsbär" to false, about?.description to about?.isByAi)
    }

    @Test
    fun `a picture is loaded without a key`() = runTest {
        assertContentEquals(Samples.pictureAt(Samples.CUT_OUT), api.picture(address))
        val request = cellarion.requests.single()
        assertEquals("GET /$path", "${request.method} ${request.url.encodedPath}")
        assertNull(request.headers["Authorization"])
    }

    @Test
    fun `no other server is asked for a picture`() = runTest {
        FakeServer().use { other ->
            assertNull(api.picture("${other.server.address}$path"))
            // Nor when the member's own server sends the app there.
            val elsewhere = mapOf("Location" to "${other.server.address}$path")
            cellarion.answerNext(FakeAnswer(302, "", elsewhere))
            assertNull(api.picture(address))
            assertEquals(0, other.requests.size)
        }
    }

    @Test
    fun `a picture that is not there or too large is none`() = runTest {
        assertNull(api.picture("${cellarion.server.address}api/uploads/gone.webp"))
        cellarion.answerNext(FakeAnswer(200, "x".repeat(5_000_001)))
        assertNull(api.picture(address))
        phone.isOffline = true
        assertNull(api.picture(address))
    }

    @Test
    fun `a question does not wait until slow pictures are there`() = runTest {
        cellarion.answersAfterMs = 60_000
        val pictures = List(6) { launch { api.picture(address) } }
        waitUntil { cellarion.requests.size == 5 }
        cellarion.answersAfterMs = 0
        assertIs<Reply.Ok<Member>>(api.me())
        pictures.forEach { it.cancel() }
    }

    @Test
    fun `a wish and a bottle carry their key and nothing that was not chosen`() = runTest {
        api.addToWishlist(NewWish(wine), key)
        assertSent("POST", "/api/wishlist", """{"wineDefinition":"${wine.id.value}"}""")
        assertEquals(key.value, cellarion.requests.last().headers["Idempotency-Key"])

        val notes = NewWish(wine, Vintage.Year(2019), "For Easter", Priority.HIGH, "https://shop.example/1")
        api.addToWishlist(notes, RequestKey.new())
        assertSent(
            "POST", "/api/wishlist",
            """{"wineDefinition":"${wine.id.value}","vintage":"2019","notes":"For Easter","priority":"high",
                "shopUrl":"https://shop.example/1"}""",
        )

        api.addBottle(NewBottle(CellarId("c01"), NewWine("Barolo", "Italy"), Vintage.Unknown), key)
        assertSent(
            "POST", "/api/bottles",
            """{"cellar":"c01","newWine":{"name":"Barolo","country":"Italy"},"vintage":"Unknown"}""",
        )
        assertEquals(key.value, cellarion.requests.last().headers["Idempotency-Key"])

        api.addBottle(NewBottle(CellarId("c01"), wine, Vintage.NonVintage, Price(12.5, "EUR")), RequestKey.new())
        assertSent(
            "POST", "/api/bottles",
            """{"cellar":"c01","wineDefinition":"${wine.id.value}","vintage":"NV","price":12.5,"currency":"EUR"}""",
        )
    }

    @Test
    fun `a wine is told with its key, and with a photo only when there is one`() = runTest {
        val silvaner = """{"name":"Silvaner","country":"Germany","producer":"Weingut Niemand"}"""
        api.tell(tip, key)
        assertSent("POST", "/api/wines/tell", """{"newWine":$silvaner}""")
        assertEquals(key.value, cellarion.requests.last().headers["Idempotency-Key"])

        api.tell(tip.copy(photo = LabelPhoto(byteArrayOf(-1, -40, -1, -32))), RequestKey.new())
        assertSent("POST", "/api/wines/tell", """{"newWine":$silvaner,"photo":"/9j/4A=="}""")
    }

    @Test
    fun `a request key is one the server takes, and never the same twice`() {
        assertNotNull(Regex("[A-Za-z0-9_-]{16,100}").matchEntire(key.value))
        assertEquals(100, List(100) { RequestKey.new() }.toSet().size)
    }

    @Test
    fun `every status and code has its failure`() = runTest {
        val table = listOf(
            FakeAnswer(400, """{"error":"Bad","code":"addon_field_refused"}""") to
                Failure.Refused("addon_field_refused", "Bad"),
            FakeAnswer(400, """{"error":"Bad"}""") to Failure.Refused(code = null, "Bad"),
            FakeAnswer(403, """{"error":"No","code":"addon_right_missing","right":"wishlist_add"}""") to
                Failure.RightMissing(Right.WISHLIST_ADD),
            FakeAnswer(403, """{"error":"No","code":"addon_right_missing","right":"from_the_future"}""") to
                Failure.RightMissing(Right.WINE_MATCH),
            FakeAnswer(403, """{"error":"No"}""") to Failure.AddOnsOff,
            FakeAnswer(403, """{"error":"No","code":"addon_stopped"}""") to Failure.AddOnsOff,
            FakeAnswer(403, """{"error":"No","code":"from_the_future"}""") to Failure.Refused("from_the_future", "No"),
            FakeAnswer(403, "<html>Firewall</html>") to Failure.ServerTrouble(403),
            FakeAnswer(404, """{"error":"Gone","code":"wine_not_found"}""") to Failure.WineGone,
            FakeAnswer(404, """{"error":"Gone","code":"cellar_not_found"}""") to Failure.CellarGone,
            FakeAnswer(404, """{"error":"Route not found"}""") to Failure.AddOnsOff,
            FakeAnswer(404, "Cannot POST /api/wines/check") to Failure.AddOnsOff,
            FakeAnswer(404, """{"error":"Gone","code":"from_the_future"}""") to
                Failure.Refused("from_the_future", "Gone"),
            FakeAnswer(422, """{"error":"Idempotency-Key was already used for a different request"}""") to
                Failure.Refused(code = null, "Idempotency-Key was already used for a different request"),
            FakeAnswer(429, """{"error":"Enough","code":"addon_daily_limit","limit":200}""", retryAfter("3600")) to
                Failure.LimitReached(Limit.CALLS_TODAY, seconds = 3600),
            FakeAnswer(429, """{"error":"Enough","code":"new_wine_limit","limit":0}""") to
                Failure.LimitReached(Limit.NEW_WINES_TODAY, seconds = null),
            FakeAnswer(429, """{"error":"Enough","code":"told_wines_waiting","limit":30}""") to
                Failure.LimitReached(Limit.TOLD_WAITING, seconds = null),
            FakeAnswer(429, """{"error":"Enough","code":"addon_busy"}""", retryAfter("300")) to
                Failure.LimitReached(Limit.THIS_APP, seconds = 300),
            FakeAnswer(429, """{"error":"Too many requests"}""", retryAfter("900")) to
                Failure.LimitReached(Limit.THIS_NETWORK, seconds = 900),
            FakeAnswer(429, "Too many", retryAfter("Thu, 24 Dec 2099 00:00:00 GMT")) to
                Failure.LimitReached(Limit.THIS_NETWORK, seconds = null),
            FakeAnswer(500, """{"error":"Oops"}""") to Failure.ServerTrouble(500),
            FakeAnswer(502, "<html>Bad gateway</html>") to Failure.ServerTrouble(502),
            FakeAnswer(302, "", mapOf("Location" to "https://other.example")) to Failure.ServerTrouble(302),
            FakeAnswer(200, "<html>Welcome</html>") to Failure.ServerTrouble(200),
            FakeAnswer(200, """{"wine":{"name":"A wine without an id"}}""") to Failure.ServerTrouble(200),
        )

        table.forEach { (answer, failure) ->
            cellarion.answerNext(answer)
            assertEquals(failed(failure), api.checkWine(wine), "${answer.status} ${answer.body}")
        }
        assertEquals(table.size, cellarion.requests.size, "none of them is sent again")
        assertIs<Reply.Ok<Member>>(api.me(), "none of them ends the connection")
    }

    private fun retryAfter(value: String) = mapOf("Retry-After" to value)

    @Test
    fun `a call without its right says which one is missing`() = runTest {
        phone.keyStore.value = cellarion.signIn.connect(rights = emptySet())

        calls.filter { (right, _) -> right != Right.IDENTITY }.forEach { (right, call) ->
            assertEquals(failed(Failure.RightMissing(right)), call())
        }
        assertIs<Reply.Ok<Member>>(api.me())
    }

    @Test
    fun `when add-ons are switched off every call says so, and the keys stay`() = runTest {
        cellarion.addOnsOff = true
        calls.forEach { (_, call) -> assertEquals(failed(Failure.AddOnsOff), call()) }

        cellarion.addOnsOff = false
        calls.forEach { (_, call) -> assertIs<Reply.Ok<Any>>(call()) }
    }

    @Test
    fun `without a network every call says so`() = runTest {
        phone.isOffline = true
        calls.forEach { (_, call) -> assertEquals(failed(Failure.NoNetwork), call()) }
    }

    @Test
    fun `a refused key is renewed once and the call is sent again`() = runTest {
        cellarion.answerNext(FakeAnswer(401, """{"error":"Token expired"}"""))

        assertEquals(Reply.Ok(Samples.member), api.me())
        assertEquals(1, cellarion.signIn.renewals)
        assertEquals(2, cellarion.requestsTo("/api/add-ons/me").size)
    }

    /** A member who has asked to delete their account can still change their mind. */
    @Test
    fun `a new key that is refused too is kept, and works when the member is back`() = runTest {
        val refused = FakeAnswer(401, """{"error":"Invalid token"}""")
        val renewed = cellarion.signIn.connect().let {
            """{"access_token":"${it.access.value}","refresh_token":"${it.refresh.value}","expires_in":3600}"""
        }
        cellarion.answerNext(refused, FakeAnswer(200, renewed), refused)

        assertEquals(failed(Failure.NotLetIn), api.me())
        assertEquals(3, cellarion.requests.size)
        assertIs<Reply.Ok<Member>>(api.me())
    }

    @Test
    fun `the member removes the app in Cellarion`() = runTest {
        cellarion.signIn.endAll()

        assertEquals(failed(Failure.ConnectionEnded), api.checkWine(wine))
        assertNull(phone.keyStore.value)
    }

    @Test
    fun `when the answer to an add is lost, the same key adds nothing twice`() = runTest {
        cellarion.answersToLose = 1
        assertEquals(failed(Failure.NoAnswer), api.addBottle(bottle, key))
        assertEquals(1, cellarion.added)

        assertIs<Adding.Done>(assertIs<Reply.Ok<Adding>>(api.addBottle(bottle, key)).value)
        assertEquals(1, cellarion.added)
    }

    @Test
    fun `when the answer to a tip is lost, the same key tells nothing twice`() = runTest {
        cellarion.answersToLose = 1
        assertEquals(failed(Failure.NoAnswer), api.tell(tip, key))
        assertEquals(Reply.Ok(Telling.Done), api.tell(tip, key))
        assertEquals(1, cellarion.added)
    }

    @Test
    fun `a server without this call is told apart from a member who has not allowed it`() = runTest {
        phone.keyStore.value = cellarion.signIn.connect(rights = Right.entries.toSet() - Right.WINE_TELL)
        assertEquals(failed(Failure.RightMissing(Right.WINE_TELL)), api.tell(tip, key))
        cellarion.answerNext(FakeAnswer(404, """{"error":"Route not found"}"""))
        assertEquals(failed(Failure.AddOnsOff), api.tell(tip, key))
    }

    @Test
    fun `while the first request is still being answered, it waits and asks with the same key`() = runTest {
        val busy = FakeAnswer(409, """{"error":"Request in progress"}""", retryAfter("3"))
        cellarion.answerNext(busy, busy)

        assertIs<Reply.Ok<Adding>>(api.addToWishlist(wish, key))
        assertEquals(listOf(key.value, key.value, key.value), cellarion.requests.map { it.headers["Idempotency-Key"] })
        assertEquals(6_000, currentTime)
    }

    @Test
    fun `it does not wait for a busy server without an end`() = runTest {
        cellarion.answerNext(*Array(20) { FakeAnswer(409, "{}", retryAfter("86400")) })

        assertEquals(failed(Failure.NoAnswer), api.addToWishlist(wish, key))
        assertEquals(5, cellarion.requests.size)
        assertEquals(50_000, currentTime, "a wait is ten seconds at the most")
    }

    @Test
    fun `a call that nobody waits for any more is stopped`() = runTest {
        cellarion.answersAfterMs = 60_000
        val screen = launch { api.checkWine(wine) }
        waitUntil { cellarion.requests.size == 1 }
        screen.cancelAndJoin()

        waitUntil { phone.client.dispatcher.runningCallsCount() == 0 }
    }

    @Test
    fun `a call is not carried on to another address`() = runTest {
        FakeServer().use { other ->
            cellarion.answerNext(FakeAnswer(302, "", mapOf("Location" to other.server.address + "api/add-ons/me")))

            assertEquals(failed(Failure.ServerTrouble(302)), api.me())
            assertEquals(0, other.requests.size)
        }
    }
}
