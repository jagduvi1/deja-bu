package app.cellarion.scan.find

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.cellarion.addon.CellarionApi
import app.cellarion.addon.Failure
import app.cellarion.addon.Reply
import app.cellarion.addon.WineCheck
import app.cellarion.addon.WineQuestion
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

sealed interface Asking {
    data object No : Asking
    data class Now(val isSlow: Boolean) : Asking
    data object WaitsForNetwork : Asking
    data class Failed(val why: Failure) : Asking
}

/**
 * Asks Cellarion about one wine at a time. Shops have thick walls: without a network the question waits, and is asked
 * when the network is back.
 */
class AskModel(
    private val api: CellarionApi,
    /** Of the server in use, and that can change. */
    private val hasNetwork: () -> StateFlow<Boolean>,
    private val scope: CoroutineScope,
    /** True when somebody shows the member another way. Else the failure is said here. */
    private val onFailed: (WineQuestion) -> Boolean = { false },
    private val onAnswer: (WineQuestion, WineCheck) -> Unit,
) {
    var state: Asking by mutableStateOf(Asking.No)
        private set

    private var last: WineQuestion? = null
    private var work: Job? = null

    fun ask(question: WineQuestion) {
        work?.cancel()
        last = question
        work = scope.launch {
            when (val reply = answerTo(question)) {
                is Reply.Ok -> {
                    state = Asking.No
                    onAnswer(question, reply.value)
                }
                is Reply.Failed -> state = if (onFailed(question)) Asking.No else Asking.Failed(reply.why)
            }
        }
    }

    fun askAgain() {
        last?.let(::ask)
    }

    fun cancel() {
        work?.cancel()
        state = Asking.No
    }

    private suspend fun answerTo(question: WineQuestion): Reply<WineCheck> {
        while (true) {
            val reply = askOnce(question)
            val canWait = reply == Reply.Failed(Failure.NoNetwork) && !hasNetwork().value
            if (!canWait) return reply
            state = Asking.WaitsForNetwork
            hasNetwork().first { it }
        }
    }

    private suspend fun askOnce(question: WineQuestion): Reply<WineCheck> = coroutineScope {
        state = Asking.Now(isSlow = false)
        val patience = launch {
            delay(SLOW_AFTER)
            state = Asking.Now(isSlow = true)
        }
        api.checkWine(question).also { patience.cancel() }
    }

    private companion object {
        val SLOW_AFTER = 5.seconds
    }
}
