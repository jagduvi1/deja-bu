package app.cellarion.addon

import app.cellarion.addon.fake.FakeServer
import app.cellarion.addon.fake.MemoryStore
import java.net.UnknownHostException
import java.util.concurrent.CopyOnWriteArrayList
import okhttp3.OkHttpClient

/** A phone with the whole client on it, connected to [cellarion]. Its clock goes with the server's. */
internal class TestPhone(cellarion: FakeServer, keys: Keys? = cellarion.signIn.connect()) {
    @Volatile
    var isOffline = false

    /** Whether the network comes back while a renewal waits for it, and how long it was ready to wait. */
    var networkComesBack = true
    val waits = CopyOnWriteArrayList<Long>()

    val keyStore = MemoryStore(keys)
    val attemptStore = MemoryStore<ConnectAttempt>()

    val client: OkHttpClient = OkHttpClient.Builder()
        .addInterceptor { if (isOffline) throw UnknownHostException("offline") else it.proceed(it.request()) }
        .build()

    private val now = { cellarion.now }
    private val endpoint = HttpTokenEndpoint(cellarion.server, client, now)

    val keeper = KeyKeeper(keyStore, endpoint, now, networkWithin = { milliseconds ->
        waits += milliseconds
        networkComesBack
    })
    val connection = Connection(cellarion.server, RETURN_ADDRESS, attemptStore, endpoint, keeper, now)
    val api = HttpCellarionApi(cellarion.server, keeper, client)

    companion object {
        const val RETURN_ADDRESS = "https://scan.example/connected"
    }
}

internal fun <T> failed(why: Failure): Reply<T> = Reply.Failed(why)

internal const val MINUTE = 60_000L
