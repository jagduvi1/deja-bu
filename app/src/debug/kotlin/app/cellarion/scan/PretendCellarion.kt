package app.cellarion.scan

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.cellarion.addon.CellarionApi
import app.cellarion.addon.ConnectAttempt
import app.cellarion.addon.Connection
import app.cellarion.addon.Failure
import app.cellarion.addon.KeyKeeper
import app.cellarion.addon.Keys
import app.cellarion.addon.Limit
import app.cellarion.addon.Reply
import app.cellarion.addon.Right
import app.cellarion.addon.Secret
import app.cellarion.addon.Server
import app.cellarion.addon.TokenEndpoint
import app.cellarion.addon.fake.FakeCellarionApi
import app.cellarion.addon.fake.FakeSignIn
import app.cellarion.addon.fake.MemoryStore
import app.cellarion.addon.fake.Samples
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow

/** Cellarion and the network, from memory. The tests of the screens use it too. */
class PretendCellarion(private val usualDelay: Duration = 700.milliseconds, val server: Server = SERVER) {
    val api = FakeCellarionApi().apply { answersAfter = usualDelay }
    val hasNetwork = MutableStateFlow(true)
    val keys = MemoryStore<Keys>()
    val remembered = MemoryStore<Remembered>()
    val attempts = MemoryStore<ConnectAttempt>()

    /** Not null: how it fails when the app asks for keys. */
    var keysFailWith: Failure? = null
    private val signIn = FakeSignIn(server.clientId, System::currentTimeMillis)

    /** The member presses Allow on Cellarion's page. Returns the address the browser goes back to. */
    fun allow(page: String, rights: Set<Right>): String {
        api.member = api.member.copy(rights = rights + Right.IDENTITY)
        return signIn.allow(page, api.member.rights)
    }

    fun cancel(page: String): String = signIn.cancel(page)

    /** A phone that was connected before, for tests that start there. */
    fun isConnected(rights: Set<Right> = Right.entries.toSet()) {
        api.member = api.member.copy(rights = rights)
        keys.value = signIn.connect(rights)
    }

    var behaviour: Behaviour by mutableStateOf(Behaviour.WORKS)
        private set

    fun behave(how: Behaviour) {
        behaviour = how
        api.failure = how.failure
        api.answersAfter = if (how == Behaviour.SLOW) 8.seconds else usualDelay
        api.answersToLose = if (how == Behaviour.LOSES_AN_ANSWER) 1 else 0
        api.cellars = if (how == Behaviour.NO_CELLAR) emptyList() else Samples.cellars
        // Last: a question that waits for the network is asked at once.
        hasNetwork.value = how != Behaviour.NO_NETWORK
    }

    fun toCellarion(api: CellarionApi = this.api): Cellarion {
        val endpoint = PretendKeys()
        val connection = Connection(server, RETURN_ADDRESS, attempts, endpoint, KeyKeeper(keys, endpoint))
        return Cellarion(server, api, connection, keys, remembered, hasNetwork)
    }

    /** Hands out keys that open nothing, as fast as everything else here answers. */
    private inner class PretendKeys : TokenEndpoint {
        override suspend fun exchange(code: Secret, verifier: Secret, returnAddress: String) = newKeys()

        override suspend fun refresh(refreshKey: Secret) = newKeys()

        override suspend fun revoke(refreshKey: Secret): Boolean {
            delay(api.answersAfter)
            return hasNetwork.value
        }

        private suspend fun newKeys(): Reply<Keys> {
            delay(api.answersAfter)
            keysFailWith?.let { return Reply.Failed(it) }
            return Reply.Ok(signIn.connect(api.member.rights))
        }
    }

    companion object {
        val SERVER = Server("https://cellarion.app/", clientId = "nobody")
    }
}

/** What Cellarion does with the next questions. */
enum class Behaviour(val text: Int, val failure: Failure? = null) {
    WORKS(R.string.debug_works),
    SLOW(R.string.debug_slow),
    NO_NETWORK(R.string.debug_no_network, Failure.NoNetwork),
    NO_ANSWER(R.string.debug_no_answer, Failure.NoAnswer),
    LOSES_AN_ANSWER(R.string.debug_lost),
    LIMIT_TODAY(R.string.debug_today, Failure.LimitReached(Limit.CALLS_TODAY, seconds = 30_000)),
    LIMIT_NETWORK(R.string.debug_this_network, Failure.LimitReached(Limit.THIS_NETWORK, seconds = 600)),
    ADD_ONS_OFF(R.string.debug_off, Failure.AddOnsOff),
    NO_CELLAR(R.string.debug_no_cellar),
    CONNECTION_ENDED(R.string.debug_ended, Failure.ConnectionEnded),
}
