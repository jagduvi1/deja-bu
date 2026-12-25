package app.cellarion.addon

import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * Connecting to a member's account, and ending that.
 *
 * Open the address from [start] in the browser. When the member comes back to [returnAddress], give the whole address
 * to [finish]. Between the two the app may have been closed.
 */
class Connection(
    private val server: Server,
    private val returnAddress: String,
    private val attempts: Store<ConnectAttempt>,
    private val endpoint: TokenEndpoint,
    private val keys: KeyKeeper,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val oneAtATime = Mutex()

    /**
     * The address of the page where the member allows the app. Ask for every right the app uses, each time: new keys
     * hold only what was asked for and ticked.
     */
    suspend fun start(rights: Set<Right>): String = oneAtATime.withLock {
        val attempt = ConnectAttempt.new(now())
        attempts.write(attempt)
        attempt.page(server, returnAddress, rights)
    }

    /**
     * True while the member can still come back. Ask this when the app opens: it also deletes an attempt that is too
     * old.
     */
    suspend fun isWaiting(): Boolean = oneAtATime.withLock {
        val attempt = attempts.read()
        if (attempt?.isTooOld(now()) == true) attempts.clear()
        attempt != null && !attempt.isTooOld(now())
    }

    /** Forgets an attempt that is still open: an answer to it changes nothing any more. */
    suspend fun cancel() = oneAtATime.withLock { attempts.clear() }

    /**
     * Takes the [address] the browser came back with. The same address may arrive twice: the second is
     * [Connected.NotOurs].
     */
    suspend fun finish(address: String): Connected = oneAtATime.withLock {
        val attempt = attempts.read()
        val answer = address.toHttpUrlOrNull()
        // Any app can send this one an address. One that does not know the state changes nothing.
        if (attempt == null || answer == null || !answer.belongsTo(attempt)) return Connected.NotOurs
        // The new keys must be stored even if the screen is closed now.
        withContext(NonCancellable) {
            attempts.clear()
            if (attempt.isTooOld(now())) Connected.TooLate else answer.toKeys(attempt)
        }
    }

    /**
     * Deletes the keys from the phone, and then tells the server. False when the server did not hear it: the member can
     * remove the app in Cellarion's settings.
     */
    suspend fun remove(): Boolean = withContext(NonCancellable) {
        // First: the sign-in page may still be open, and its answer would connect the app again.
        cancel()
        val old = keys.forget()
        old == null || endpoint.revoke(old.refresh)
    }

    private fun HttpUrl.belongsTo(attempt: ConnectAttempt): Boolean =
        newBuilder().query(null).fragment(null).build() == returnAddress.toHttpUrl() &&
            queryParameter("state") == attempt.state.value

    /**
     * A server says in `iss` that the answer is its own (RFC 9207). A member can change between servers: a code of one
     * must never be sent to another. An older Cellarion does not say it, and none does after Cancel.
     */
    private fun HttpUrl.isFromHere(): Boolean {
        val from = queryParameter("iss") ?: return true
        return from.toHttpUrlOrNull()?.let(server::isAt) == true
    }

    private suspend fun HttpUrl.toKeys(attempt: ConnectAttempt): Connected {
        val error = queryParameter("error")
        val code = queryParameter("code")
        return when {
            error == "access_denied" -> Connected.Declined
            !isFromHere() -> Connected.Failed(Failure.Refused("other_server", null))
            code == null -> Connected.Failed(Failure.Refused(error, queryParameter("error_description")))
            else -> exchange(Secret(code), attempt.verifier)
        }
    }

    private suspend fun exchange(code: Secret, verifier: Secret): Connected =
        when (val answer = endpoint.exchange(code, verifier, returnAddress)) {
            is Reply.Ok -> {
                val old = keys.replaceWith(answer.value)
                // Else every new connection leaves a key behind, and a member can have five.
                if (old != null) endpoint.revoke(old.refresh)
                Connected.Yes(answer.value.rights)
            }
            is Reply.Failed -> when (answer.why) {
                Failure.ConnectionEnded -> Connected.TooLate
                else -> Connected.Failed(answer.why)
            }
        }
}

/** What came of a press of Connect. */
sealed interface Connected {
    /** [rights]: what the member allowed. It can be less than the app asked for. */
    data class Yes(val rights: Set<Right>) : Connected

    /** The member pressed Cancel. */
    data object Declined : Connected

    /** The answer came after ten minutes, or the server no longer takes its code. Connect again. */
    data object TooLate : Connected

    /** Not the answer to the open question, or one that was used before. Ignore it. */
    data object NotOurs : Connected

    data class Failed(val why: Failure) : Connected
}
