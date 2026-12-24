package app.cellarion.scan.find

import app.cellarion.addon.Failure
import app.cellarion.addon.KnownWine
import app.cellarion.addon.Label
import app.cellarion.addon.WineCheck
import app.cellarion.addon.fake.FakeCellarionApi
import app.cellarion.addon.fake.Samples
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

@OptIn(ExperimentalCoroutinesApi::class)
class AskModelTest {
    private val api = FakeCellarionApi()
    private val hasNetwork = MutableStateFlow(true)
    private val answers = mutableListOf<WineCheck>()
    private val question = KnownWine(Samples.barolo.wine.id)

    private fun TestScope.model() = AskModel(api, { hasNetwork }, backgroundScope) { _, answer -> answers += answer }

    @Test
    fun `an answer is passed on, and nothing is open any more`() = runTest {
        val ask = model()
        ask.ask(question)
        runCurrent()
        assertEquals(listOf<WineCheck>(Samples.barolo), answers)
        assertEquals(Asking.No, ask.state)
    }

    @Test
    fun `after five seconds the member hears that it is slow`() = runTest {
        api.answersAfter = 8.seconds
        val ask = model()
        ask.ask(question)
        advanceTimeBy(4.9.seconds)
        assertEquals(Asking.Now(isSlow = false), ask.state)
        advanceTimeBy(0.2.seconds)
        assertEquals(Asking.Now(isSlow = true), ask.state)
        advanceTimeBy(3.seconds)
        assertEquals(1, answers.size)
        assertEquals(Asking.No, ask.state)
    }

    @Test
    fun `without a network the question waits, and is asked when the network is back`() = runTest {
        hasNetwork.value = false
        api.failure = Failure.NoNetwork
        val ask = model()
        ask.ask(question)
        runCurrent()
        assertEquals(Asking.WaitsForNetwork, ask.state)

        api.failure = null
        hasNetwork.value = true
        runCurrent()
        assertEquals(1, answers.size)
    }

    @Test
    fun `a network that reaches nobody is not asked again and again`() = runTest {
        api.failure = Failure.NoNetwork
        val ask = model()
        ask.ask(question)
        runCurrent()
        assertEquals(Asking.Failed(Failure.NoNetwork), ask.state)
    }

    @Test
    fun `after a failure the same question can be asked again`() = runTest {
        api.failure = Failure.NoAnswer
        val ask = model()
        ask.ask(Label(listOf("Barolo")))
        runCurrent()
        assertEquals(Asking.Failed(Failure.NoAnswer), ask.state)

        api.failure = null
        ask.askAgain()
        runCurrent()
        assertEquals(listOf<Any>(Label(listOf("Barolo"))), api.questions)
        assertEquals(1, answers.size)
    }

    @Test
    fun `nothing comes after Cancel`() = runTest {
        api.answersAfter = 2.seconds
        val ask = model()
        ask.ask(question)
        advanceTimeBy(1.seconds)
        ask.cancel()
        advanceTimeBy(9.seconds)
        assertTrue(answers.isEmpty())
        assertEquals(Asking.No, ask.state)
    }
}
