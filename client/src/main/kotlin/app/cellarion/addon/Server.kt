package app.cellarion.addon

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl

/**
 * A Cellarion server and the id this app has there. Two values, so another server is data and not code. The id is no
 * secret: an app on a phone cannot keep one.
 *
 * Keys are sent to [address], so it must start with https://. Only this device itself may be plain http, for tests.
 */
data class Server(val address: String, val clientId: String) {
    private val base: HttpUrl = address.toHttpUrl()

    init {
        require(base.isHttps || base.host in THIS_DEVICE) { "The address of a server must start with https://" }
    }

    internal fun url(path: String): HttpUrl = base.newBuilder().addPathSegments(path).build()

    private companion object {
        val THIS_DEVICE = setOf("localhost", "127.0.0.1")
    }
}
