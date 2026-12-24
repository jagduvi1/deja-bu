package app.cellarion.scan.connect

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.cellarion.addon.Connected
import app.cellarion.addon.Connection
import app.cellarion.addon.Failure
import app.cellarion.addon.Right
import app.cellarion.addon.Server
import app.cellarion.addon.ServerCheck
import app.cellarion.scan.Servers
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

sealed interface ConnectState {
    /** [otherAddress]: what the server says, for [ConnectMessage.SERVER_OTHER_ADDRESS]. */
    data class Ready(val message: ConnectMessage? = null, val otherAddress: String? = null) : ConnectState

    /** The member pressed Connect, and their browser is about to open. */
    data object Opening : ConnectState

    /** The app looks whether the member's own server is there. */
    data object Looking : ConnectState

    /** The browser has to open [page] now. */
    data class OpenPage(val page: String, val mayUseAuthTab: Boolean = true) : ConnectState
    data object InBrowser : ConnectState

    /** The member is back, and the app gets its keys. */
    data object Finishing : ConnectState
}

/** Why there is no connection, or no new one. */
enum class ConnectMessage {
    NO_ANSWER,
    DECLINED,
    TOO_LATE,
    NO_NETWORK,
    NO_BROWSER,
    NOT_NOW,

    /** This app has no id at the usual server yet. */
    NOT_REGISTERED,

    SERVER_NO_ANSWER,
    SERVER_NOT_TRUSTED,
    SERVER_NOT_CELLARION,
    SERVER_OTHER_ADDRESS,
    SERVER_ADD_ONS_OFF,
    SERVER_TOO_OLD,

    ENDED,
    REMOVED,
    REMOVED_ONLY_HERE,
}

/** The way to Cellarion's page in the browser, where the member allows the app, and back again. */
class ConnectModel(
    private val servers: Servers,
    private val scope: CoroutineScope,
    private val onConnected: suspend () -> Unit,
) {
    var state: ConnectState by mutableStateOf(ConnectState.Ready())
        private set

    private var page = ""
    private var opening: Job? = null

    fun say(message: ConnectMessage) {
        state = ConnectState.Ready(message)
    }

    /** The app asks for everything it can use, each time: new keys hold only what was asked for. */
    fun start(server: Server = servers.current.server) {
        // A browser can take its time. A second page would make the first one worthless, and both would be open.
        if (state !is ConnectState.Ready && state != ConnectState.InBrowser) return
        state = ConnectState.Opening
        opening = scope.launch {
            val problem = problemWith(server)
            if (problem != null) {
                state = problem
                return@launch
            }
            state = ConnectState.Opening
            page = servers.use(server).connection.start(Right.entries.toSet())
            state = ConnectState.OpenPage(page)
        }
    }

    /** The usual server is known to be there. A member's own can be switched off, or behind a VPN that is not on. */
    private suspend fun problemWith(server: Server): ConnectState.Ready? {
        if (server.clientId.isEmpty()) return ConnectState.Ready(ConnectMessage.NOT_REGISTERED)
        if (servers.isUsual(server)) return null
        state = ConnectState.Looking
        return when (val found = servers.check(server)) {
            ServerCheck.Good -> null
            ServerCheck.NoAnswer -> ConnectState.Ready(ConnectMessage.SERVER_NO_ANSWER)
            ServerCheck.NotTrusted -> ConnectState.Ready(ConnectMessage.SERVER_NOT_TRUSTED)
            ServerCheck.NotCellarion -> ConnectState.Ready(ConnectMessage.SERVER_NOT_CELLARION)
            is ServerCheck.OtherAddress -> ConnectState.Ready(ConnectMessage.SERVER_OTHER_ADDRESS, found.address)
            ServerCheck.AddOnsOff -> ConnectState.Ready(ConnectMessage.SERVER_ADD_ONS_OFF)
            ServerCheck.TooOld -> ConnectState.Ready(ConnectMessage.SERVER_TOO_OLD)
        }
    }

    fun pageIsOpen(opened: Boolean) {
        state = if (opened) ConnectState.InBrowser else ConnectState.Ready(ConnectMessage.NO_BROWSER)
    }

    /**
     * An Auth Tab did not believe that the way back leads to this app. An ordinary tab does not ask, so the page is
     * opened once more in one. When Android has closed the app meanwhile, the member presses Connect again.
     */
    fun authTabFailed() {
        if (page.isEmpty()) say(ConnectMessage.NO_ANSWER)
        else state = ConnectState.OpenPage(page, mayUseAuthTab = false)
    }

    /**
     * Every way back ends here, with the [address] the browser was sent to. It may arrive twice, and any app can send
     * one: [Connection] knows which one is ours.
     */
    fun backWith(address: String) {
        state = ConnectState.Finishing
        scope.launch {
            // Android may have closed the app meanwhile, and then this is the first thing it does.
            when (val answer = servers.open().connection.finish(address)) {
                is Connected.Yes -> {
                    onConnected()
                    state = ConnectState.Ready()
                }
                Connected.Declined -> say(ConnectMessage.DECLINED)
                Connected.TooLate -> say(ConnectMessage.TOO_LATE)
                Connected.NotOurs -> state = ConnectState.Ready()
                is Connected.Failed -> say(messageFor(answer.why))
            }
        }
    }

    private fun messageFor(why: Failure): ConnectMessage = when {
        why != Failure.NoNetwork -> ConnectMessage.NOT_NOW
        !servers.current.hasNetwork.value -> ConnectMessage.NO_NETWORK
        servers.isOwn -> ConnectMessage.SERVER_NO_ANSWER
        else -> ConnectMessage.NOT_NOW
    }

    /** The app is in front again. When it was waiting for the browser, the member closed the page. */
    fun backWithoutAnswer() {
        if (state == ConnectState.InBrowser) say(ConnectMessage.NO_ANSWER)
    }

    /** The same for an app that Android closed while the browser was open: it starts anew and has to look. */
    suspend fun lookForOpenAttempt() {
        if (servers.current.connection.isWaiting() && state == ConnectState.Ready()) say(ConnectMessage.NO_ANSWER)
    }

    /** The member goes to another screen: what was said is over, and the browser must not open there. */
    fun leave() {
        if (state == ConnectState.InBrowser || state == ConnectState.Finishing) return
        opening?.cancel()
        state = ConnectState.Ready()
    }
}
