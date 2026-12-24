package app.cellarion.scan

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.cellarion.addon.CellarionApi
import app.cellarion.addon.Connection
import app.cellarion.addon.Keys
import app.cellarion.addon.Server
import app.cellarion.addon.ServerCheck
import app.cellarion.addon.Store
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * The id that Cellarion gives this app when it is registered at cellarion.app. It is no secret. Empty means that this
 * has not happened yet: the app then says so, and works with a member's own server.
 */
const val CELLARION_APP_CLIENT_ID = ""

/** The server that most members use. */
val CELLARION_APP = Server("https://cellarion.app/", CELLARION_APP_CLIENT_ID)

/** One Cellarion server, and everything the app needs to talk to it. */
class Cellarion(
    val server: Server,
    val api: CellarionApi,
    val connection: Connection,
    val keys: Store<Keys>,
    val remembered: Store<Remembered>,
    val hasNetwork: StateFlow<Boolean>,
)

/**
 * Which server the app talks to: the [usual] one, or the member's own. The app has one of these, and one [Cellarion]
 * at a time: two key keepers would renew the same keys twice, and the server would end the connection.
 */
class Servers(
    private val usual: Cellarion,
    /** Remembers the member's own server. Empty for the usual one. */
    private val own: Store<Server>,
    /** Looks at a server before the browser opens it. */
    val check: suspend (Server) -> ServerCheck,
    private val cellarionAt: suspend (Server) -> Cellarion,
) {
    var current: Cellarion by mutableStateOf(usual)
        private set
    val isOwn: Boolean get() = !isUsual(current.server)

    /** For a member who wants to go back to it. */
    val usualName: String get() = usual.server.name

    private var isOpen = false
    private val oneAtATime = Mutex()

    fun isUsual(server: Server): Boolean = server == usual.server

    /** Reads which server the member chose last. Until then nothing may be asked: it would go to the wrong one. */
    suspend fun open(): Cellarion = oneAtATime.withLock {
        if (!isOpen) own.read()?.let { current = cellarionAt(it) }
        isOpen = true
        current
    }

    /** Only while nobody is connected. An attempt to connect to the server before is forgotten. */
    suspend fun use(server: Server): Cellarion = oneAtATime.withLock {
        if (server != current.server) withContext(NonCancellable) { switchTo(server) }
        current
    }

    private suspend fun switchTo(server: Server) {
        current.connection.cancel()
        if (isUsual(server)) own.clear() else own.write(server)
        current = if (isUsual(server)) usual else cellarionAt(server)
    }

    suspend fun useUsual() = use(usual.server)
}
