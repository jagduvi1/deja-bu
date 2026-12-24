package app.cellarion.addon

import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

/**
 * Waits in real time for something on another thread. Time in runTest is not real. Five seconds are less than the ten
 * after which OkHttp gives up by itself.
 */
internal suspend fun waitUntil(isTrue: () -> Boolean) = withContext(Dispatchers.Default) {
    withTimeout(5.seconds) { while (!isTrue()) delay(5) }
}
