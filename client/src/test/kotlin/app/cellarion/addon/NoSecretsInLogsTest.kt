package app.cellarion.addon

import app.cellarion.addon.fake.FakeAnswer
import app.cellarion.addon.fake.FakeServer
import app.cellarion.addon.fake.Samples
import java.io.ByteArrayOutputStream
import java.io.PrintStream
import java.util.logging.Handler
import java.util.logging.Level
import java.util.logging.LogRecord
import java.util.logging.Logger
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

/**
 * Runs through a whole connection, with everything that can go wrong on the way, and writes down all that is logged at
 * any level, all that is printed and all that is returned. No key, code or verifier may be in it.
 */
class NoSecretsInLogsTest {
    private val cellarion = FakeServer()
    private val phone = TestPhone(cellarion, keys = null)
    private val written = ByteArrayOutputStream()
    private val printer = PrintStream(written, true, Charsets.UTF_8)
    private val rootLogger = Logger.getLogger("")
    private val oldLevel = rootLogger.level
    private val oldOut = System.out
    private val oldErr = System.err
    private val writeDown = object : Handler() {
        override fun publish(record: LogRecord) {
            printer.println("${record.loggerName}: ${record.message} ${record.parameters?.toList().orEmpty()}")
            record.thrown?.printStackTrace(printer)
        }
        override fun flush() = Unit
        override fun close() = Unit
    }.apply { level = Level.ALL }

    @AfterTest
    fun putBack() {
        rootLogger.level = oldLevel
        rootLogger.removeHandler(writeDown)
        System.setOut(oldOut)
        System.setErr(oldErr)
        cellarion.close()
    }

    @Test
    fun `no key, code or verifier is logged, printed or shown`() = runTest {
        rootLogger.level = Level.ALL
        rootLogger.addHandler(writeDown)
        System.setOut(printer)
        System.setErr(printer)

        val verifiers = connectUseAndRemove()

        val secrets = cellarion.signIn.secrets + verifiers
        val text = written.toString(Charsets.UTF_8)
        assertTrue(secrets.size > 10 && "TaskRunner" in text && "(hidden)" in text, "the test must see something")
        secrets.forEach { assertFalse(it in text, "found in the log: $it") }
    }

    /** Returns the verifiers that were used. */
    private suspend fun connectUseAndRemove(): List<String> {
        val verifiers = mutableListOf<String>()
        suspend fun connect(): Connected {
            // The page is the address for the browser. It has the hash of the verifier, and the state.
            val page = phone.connection.start(Right.entries.toSet())
            verifiers += checkNotNull(phone.attemptStore.value).verifier.value
            show(page)
            show(phone.attemptStore.value)
            return phone.connection.finish(cellarion.signIn.allow(page)).also(::show)
        }
        val wine = KnownWine(Samples.baroloCannubi.wine.id)

        cellarion.answersToLose = 1
        connect()
        connect()
        connect()
        show(phone.keyStore.value)
        show(phone.keeper.accessKey())
        show(phone.api.me())
        show(phone.api.checkWine(wine))
        show(phone.api.addToWishlist(NewWish(wine), RequestKey.new()))

        // A renewal whose answer gets lost, one that cannot be read although it holds keys, and one that is refused.
        cellarion.now += 60 * MINUTE
        cellarion.answersToLose = 1
        show(phone.api.me())
        cellarion.now += 60 * MINUTE
        val unreadable = cellarion.signIn.connect().let {
            """{"access_token":"${it.access.value}","refresh_token":"${it.refresh.value}","expires_in":"soon"}"""
        }
        cellarion.answerNext(FakeAnswer(200, unreadable), FakeAnswer(200, unreadable))
        show(phone.api.me())
        cellarion.signIn.endAll()
        show(phone.api.me())

        connect()
        show(phone.connection.remove())
        return verifiers
    }

    private fun show(value: Any?) = printer.println(value)
}
