package app.cellarion.addon

import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * The one place that hands out the access key and renews it. An app has one of these, and everything that needs a key
 * asks it.
 *
 * One renewal runs at a time: the server can refuse one of two that are sent together. It runs to its end even when the
 * screen that asked is closed: the answer holds the only copy of the new keys, and the old ones are dead.
 */
class KeyKeeper(
    private val store: Store<Keys>,
    private val endpoint: TokenEndpoint,
    private val now: () -> Long = System::currentTimeMillis,
    /** Waits until the phone has a network, at most this many milliseconds. True when it has one. */
    private val networkWithin: suspend (Long) -> Boolean = { true },
) {
    private val oneAtATime = Mutex()

    /** A key to call with. [refused]: the key that a call was just refused with. A newer one is used as it is. */
    suspend fun accessKey(refused: Secret? = null): Reply<Secret> = undisturbed {
        val keys = store.read()
        when {
            keys == null -> Reply.Failed(Failure.ConnectionEnded)
            keys.access != refused && now() < keys.expiresAt - RENEW_EARLY_MS -> Reply.Ok(keys.access)
            else -> renew(keys)
        }
    }

    /** Stores the keys of a new connection and returns the ones that were here. */
    internal suspend fun replaceWith(keys: Keys): Keys? = undisturbed { store.read().also { store.write(keys) } }

    /** Deletes the keys and returns them. Waits for a renewal: only the newest key can end the connection. */
    internal suspend fun forget(): Keys? = undisturbed { store.read().also { store.clear() } }

    /** Deletes the keys if [refused] is still the one in use. */
    internal suspend fun forgetRefused(refused: Secret) = undisturbed {
        if (store.read()?.access == refused) store.clear()
    }

    private suspend fun renew(keys: Keys): Reply<Secret> =
        when (val answer = refreshOnceMoreIfLost(keys.refresh)) {
            is Reply.Ok -> {
                store.write(answer.value)
                Reply.Ok(answer.value.access)
            }
            is Reply.Failed -> {
                if (answer.why == Failure.ConnectionEnded) store.clear()
                answer
            }
        }

    /**
     * When the answer is lost, the server may have made new keys that nobody holds. It takes the old key once more
     * within a minute of making them. Once: so this waits for the network first.
     */
    private suspend fun refreshOnceMoreIfLost(refreshKey: Secret): Reply<Keys> {
        val sentAt = now()
        val answer = endpoint.refresh(refreshKey)
        val lost = answer is Reply.Failed && (answer.why == Failure.NoAnswer || answer.why is Failure.ServerTrouble)
        if (!lost) return answer
        val left = ONCE_MORE_WITHIN_MS - (now() - sentAt)
        return if (left > 0 && networkWithin(left)) endpoint.refresh(refreshKey) else answer
    }

    /** One at a time, and not stopped halfway. A caller that is still waiting for its turn can leave. */
    private suspend fun <T> undisturbed(work: suspend () -> T): T =
        oneAtATime.withLock { withContext(NonCancellable) { work() } }

    private companion object {
        const val RENEW_EARLY_MS = 5 * 60_000L

        /** Less than the server's minute, so that the second request arrives in time. */
        const val ONCE_MORE_WITHIN_MS = 50_000L
    }
}
