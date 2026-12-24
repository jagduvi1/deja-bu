package app.cellarion.scan.phone

import app.cellarion.addon.Server
import java.security.KeyStore
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager
import okhttp3.OkHttpClient

/**
 * Which certificates count for a server.
 *
 * Android trusts the authorities that came with the phone. Somebody who runs a server at home may have made their own,
 * and installed it in the phone's settings: for their own server that one counts too. Never for cellarion.app, where
 * it could only mean that somebody is listening. The check itself cannot be switched off.
 */
fun OkHttpClient.trustedBy(server: Server, authorities: () -> KeyStore): OkHttpClient =
    if (server.host.isCellarionApp()) this else trusting(authorities())

/** A dot at the end is allowed in every address, and changes nothing about where it leads. */
private fun String.isCellarionApp() = trimEnd('.').let { it == "cellarion.app" || it.endsWith(".cellarion.app") }

/** What came with the phone, and what the member installed. */
fun authoritiesOnThisPhone(): KeyStore = KeyStore.getInstance("AndroidCAStore").apply { load(null) }

private fun OkHttpClient.trusting(authorities: KeyStore): OkHttpClient {
    val factory = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm()).apply { init(authorities) }
    val trust = factory.trustManagers.filterIsInstance<X509TrustManager>().single()
    val tls = SSLContext.getInstance("TLS").apply { init(null, arrayOf(trust), null) }
    return newBuilder().sslSocketFactory(tls.socketFactory, trust).build()
}
