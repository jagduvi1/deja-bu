package app.cellarion.addon

import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay
import okhttp3.Dispatcher
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/** [CellarionApi] over HTTP. [client] must not log requests: they hold keys. */
class HttpCellarionApi(
    private val server: Server,
    private val keys: KeyKeeper,
    client: OkHttpClient = OkHttpClient(),
) : CellarionApi {
    private val http = Http(client)

    /** With a queue of its own: a question must not wait until slow pictures are there. */
    private val pictures = Http(client.newBuilder().dispatcher(Dispatcher()).build(), PATIENCE_FOR_A_PICTURE)

    override suspend fun me(): Reply<Member> =
        ask(get("api/add-ons/me"), needs = Right.IDENTITY) { bodyAs<MemberWire>()?.toMember() }

    override suspend fun cellars(): Reply<List<Cellar>> =
        ask(get("api/add-ons/cellars"), needs = Right.BOTTLES_ADD) { bodyAs<CellarsWire>()?.toCellars() }

    override suspend fun checkWine(question: WineQuestion): Reply<WineCheck> =
        ask(post("api/wines/check", question.toWire()), needs = Right.WINE_MATCH) {
            bodyAs<CheckWire>()?.toWineCheck(server)
        }

    /** For everybody, like the pictures: so no key goes along. */
    override suspend fun about(id: WineId): AboutWine? {
        val reply = pictures.send(get("api/wines/${id.value}/public").build())
        return (reply as? Reply.Ok)?.value?.takeIf { it.status == 200 }?.bodyAs<PublicWineWire>()?.wine?.toAboutWine()
    }

    /** Pictures are for everybody, so no key goes along. And whatever [address] says, no other server is asked. */
    override suspend fun picture(address: String): ByteArray? {
        val request = Request.Builder().url(server.ownPicture(address) ?: return null).build()
        val reply = pictures.send(request) { if (it.isSuccessful) it.body.atMost(LARGEST_PICTURE).bytes() else null }
        return (reply as? Reply.Ok)?.value
    }

    override suspend fun addToWishlist(wish: NewWish, key: RequestKey): Reply<Adding> =
        ask(post("api/wishlist", wish.toWire(), key), needs = Right.WISHLIST_ADD) { toAdding(server) }

    override suspend fun addBottle(bottle: NewBottle, key: RequestKey): Reply<Adding> =
        ask(post("api/bottles", bottle.toWire(), key), needs = Right.BOTTLES_ADD) { toAdding(server) }

    override suspend fun tell(tip: NewTip, key: RequestKey): Reply<Telling> =
        ask(post("api/wines/tell", tip.toWire(), key), needs = Right.WINE_TELL) { toTelling(server) }

    private fun get(path: String) = Request.Builder().url(server.url(path))

    private inline fun <reified T> post(path: String, body: T, key: RequestKey? = null) =
        Request.Builder().url(server.url(path)).apply {
            post(json.encodeToString(body).toRequestBody(JSON_TYPE))
            if (key != null) header("Idempotency-Key", key.value)
        }

    /** [read] answers null when it cannot read the body. */
    private suspend fun <T : Any> ask(request: Request.Builder, needs: Right, read: Answer.() -> T?): Reply<T> =
        when (val reply = sendWithKey(request)) {
            is Reply.Failed -> reply
            is Reply.Ok -> {
                val answer = reply.value
                if (answer.status in 200..299) {
                    answer.read()?.let { Reply.Ok(it) } ?: Reply.Failed(Failure.ServerTrouble(answer.status))
                } else {
                    Reply.Failed(answer.failure(needs))
                }
            }
        }

    /**
     * A key that is refused is renewed once. When the new one is refused too, the connection is not over: only the
     * place where keys are made can say that, and it has just made one.
     */
    private suspend fun sendWithKey(request: Request.Builder): Reply<Answer> {
        var refused: Secret? = null
        repeat(2) {
            val key = when (val reply = keys.accessKey(refused)) {
                is Reply.Failed -> return reply
                is Reply.Ok -> reply.value
            }
            val reply = sendUntilAnswered(request.header("Authorization", "Bearer ${key.value}").build())
            if (reply is Reply.Failed || (reply is Reply.Ok && reply.value.status != 401)) return reply
            refused = key
        }
        return Reply.Failed(Failure.NotLetIn)
    }

    /** 409: the server is still working on the first request with this [RequestKey]. It has the answer in a moment. */
    private suspend fun sendUntilAnswered(request: Request): Reply<Answer> {
        repeat(BUSY_TRIES) {
            val reply = http.send(request)
            if (reply !is Reply.Ok || reply.value.status != 409) return reply
            delay((reply.value.retryAfterSeconds ?: 2).coerceIn(1, 10).seconds)
        }
        return Reply.Failed(Failure.NoAnswer)
    }

    private companion object {
        val JSON_TYPE = "application/json".toMediaType()
        const val BUSY_TRIES = 5
        const val LARGEST_PICTURE = 5_000_000L
        val PATIENCE_FOR_A_PICTURE = 20.seconds
    }
}
