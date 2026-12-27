package app.cellarion.scan.phone

import app.cellarion.addon.ServerCheck
import app.cellarion.addon.check
import app.cellarion.addon.fake.FakeServer
import java.net.InetAddress
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.test.runTest
import okhttp3.Dns
import okhttp3.OkHttpClient

class CertificatesTest {
    private val home = HomeAuthority()

    /** Every name leads to this computer. */
    private val client = OkHttpClient.Builder().dns(Dns { listOf(InetAddress.getLoopbackAddress()) }).build()

    @Test
    fun `a certificate the member installed counts for their own server`() = runTest {
        assertEquals(ServerCheck.Good, check("wine.example.com"))
    }

    @Test
    fun `it does not count on a phone where it is not installed`() = runTest {
        val another = HomeAuthority()
        assertEquals(ServerCheck.NotTrusted, check("wine.example.com", phone = another))
    }

    @Test
    fun `it never counts for Cellarion's own addresses, also when they are typed as an own server`() = runTest {
        assertEquals(ServerCheck.NotTrusted, check("cellarion.app"))
        assertEquals(ServerCheck.NotTrusted, check("www.cellarion.app"))
        assertEquals(ServerCheck.NotTrusted, check("cellarion.app.", certificateFor = "cellarion.app"))
    }

    @Test
    fun `a name that only looks like Cellarion's is an own server like any other`() = runTest {
        assertEquals(ServerCheck.Good, check("notcellarion.app"))
    }

    @Test
    fun `it still has to be for the right name`() = runTest {
        assertEquals(ServerCheck.NotTrusted, check("wine.example.com", certificateFor = "other.example.com"))
    }

    private suspend fun check(host: String, phone: HomeAuthority = home, certificateFor: String = host): ServerCheck =
        FakeServer(home.certificateFor(certificateFor), host).use {
            it.server.check(client.trustedAt(it.server.host) { phone.onThePhone })
        }
}
