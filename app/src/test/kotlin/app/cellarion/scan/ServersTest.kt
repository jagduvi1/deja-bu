package app.cellarion.scan

import app.cellarion.addon.Server
import app.cellarion.addon.fake.MemoryStore
import app.cellarion.scan.TestApp.Companion.OWN_SERVER
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.test.runTest

class ServersTest {
    private val usual = PretendCellarion(Duration.ZERO).toCellarion()
    private val own = MemoryStore<Server>()
    private var made = 0
    private val servers = newServers()

    private fun newServers() = Servers(usual, own, check = { error("Not here") }) { server ->
        made++
        PretendCellarion(Duration.ZERO, server).toCellarion()
    }

    @Test
    fun `the member's own server is still there after a start, and the usual one after they went back`() = runTest {
        servers.use(OWN_SERVER)
        assertEquals(OWN_SERVER, newServers().open().server)

        servers.useUsual()
        assertSame(usual, servers.current)
        assertNull(own.value)
        assertSame(usual, newServers().open())
    }

    @Test
    fun `everybody gets the same one, however often it is opened`() = runTest {
        own.value = OWN_SERVER
        val opened = List(5) { async { servers.open() } }.awaitAll() + servers.use(OWN_SERVER)
        assertEquals(1, opened.toSet().size)
        assertEquals(1, made)
    }

    @Test
    fun `an open attempt with one server is over when the member takes another`() = runTest {
        val before = servers.current.connection
        before.start(emptySet())
        assertTrue(before.isWaiting())
        servers.use(OWN_SERVER)
        assertFalse(before.isWaiting())
    }
}
