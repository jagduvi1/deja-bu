package app.cellarion.scan.connect

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.cellarion.addon.Connected
import app.cellarion.addon.Connection
import app.cellarion.addon.Failure
import app.cellarion.addon.Right
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

sealed interface ConnectState {
    data class Ready(val message: ConnectMessage? = null) : ConnectState

    /** The browser has to open [page] now. */
    class OpenPage(val page: String) : ConnectState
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
    ENDED,
    REMOVED,
    REMOVED_ONLY_HERE,
}

/** The way to Cellarion's page in the browser, where the member allows the app, and back again. */
class ConnectModel(
    private val connection: Connection,
    private val scope: CoroutineScope,
    private val onConnected: suspend () -> Unit,
) {
    var state: ConnectState by mutableStateOf(ConnectState.Ready())
        private set

    fun say(message: ConnectMessage) {
        state = ConnectState.Ready(message)
    }

    /** The app asks for everything it can use, each time: new keys hold only what was asked for. */
    fun start() {
        if (state == ConnectState.Finishing) return
        scope.launch { state = ConnectState.OpenPage(connection.start(Right.entries.toSet())) }
    }

    fun pageIsOpen(opened: Boolean) {
        state = if (opened) ConnectState.InBrowser else ConnectState.Ready(ConnectMessage.NO_BROWSER)
    }

    /** The browser came back with [address]. Any app can send one: [Connection] knows which one is ours. */
    fun backWith(address: String) {
        state = ConnectState.Finishing
        scope.launch {
            when (val answer = connection.finish(address)) {
                is Connected.Yes -> {
                    onConnected()
                    state = ConnectState.Ready()
                }
                Connected.Declined -> say(ConnectMessage.DECLINED)
                Connected.TooLate -> say(ConnectMessage.TOO_LATE)
                Connected.NotOurs -> state = ConnectState.Ready()
                is Connected.Failed -> say(
                    if (answer.why == Failure.NoNetwork) ConnectMessage.NO_NETWORK else ConnectMessage.NOT_NOW,
                )
            }
        }
    }

    /** The app is in front again. When it was waiting for the browser, the member closed the page. */
    fun backWithoutAnswer() {
        if (state == ConnectState.InBrowser) say(ConnectMessage.NO_ANSWER)
    }

    /** The same for an app that Android closed while the browser was open: it starts anew and has to look. */
    suspend fun lookForOpenAttempt() {
        if (connection.isWaiting() && state == ConnectState.Ready()) say(ConnectMessage.NO_ANSWER)
    }

    fun forgetMessage() {
        if (state is ConnectState.Ready) state = ConnectState.Ready()
    }
}
