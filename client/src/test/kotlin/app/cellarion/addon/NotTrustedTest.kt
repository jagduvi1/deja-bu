package app.cellarion.addon

import app.cellarion.addon.fake.FakeServer
import app.cellarion.addon.fake.MemoryStore
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate

/** A server that cannot prove who it is gets nothing: not a question, and above all no key. */
class NotTrustedTest {
    private val authority = HeldCertificate.Builder().certificateAuthority(0).build()

    private fun certificateFor(name: String) = HandshakeCertificates.Builder().heldCertificate(
        HeldCertificate.Builder().signedBy(authority).addSubjectAlternativeName(name).build(),
    ).build().sslSocketFactory()

    private val trusting = HandshakeCertificates.Builder().addTrustedCertificate(authority.certificate).build()
        .let { OkHttpClient.Builder().sslSocketFactory(it.sslSocketFactory(), it.trustManager).build() }

    @Test
    fun `a certificate from somebody unknown`() = runTest {
        FakeServer(certificateFor("localhost")).use {
            assertGetsNothing(it, OkHttpClient())
            assertEquals(ServerCheck.Good, it.server.check(trusting), "the same server, for a phone that trusts it")
        }
    }

    @Test
    fun `a certificate for another address`() = runTest {
        FakeServer(certificateFor("other.example")).use { assertGetsNothing(it, trusting) }
    }

    private suspend fun assertGetsNothing(cellarion: FakeServer, client: OkHttpClient) {
        val keys = MemoryStore(cellarion.signIn.connect().copy(expiresAt = 0))
        val keeper = KeyKeeper(keys, HttpTokenEndpoint(cellarion.server, client))

        assertEquals(ServerCheck.NotTrusted, cellarion.server.check(client))
        assertEquals(failed(Failure.NotTrusted), HttpCellarionApi(cellarion.server, keeper, client).me())
        assertNotNull(keys.value, "the connection is not over")
        assertEquals(0, cellarion.requests.size)
    }
}
