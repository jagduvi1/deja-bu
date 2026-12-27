package app.cellarion.addon

import kotlinx.serialization.Serializable
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * A Cellarion server and the id this app has there. Two values, so another server is data and not code. The id is no
 * secret: an app on a phone cannot keep one.
 *
 * Keys are sent to [address], so it starts with https://, at home too. Only this device itself may do without, because
 * nothing leaves it then: that is how a test talks to a server.
 */
@Serializable
data class Server(val address: String, val clientId: String) {
    init {
        require(base.mayHoldKeys()) { "The address of a server must start with https://" }
    }

    private val base: HttpUrl get() = address.toHttpUrl()

    val host: String get() = base.host

    /** The address in short, for people: "wine.example.com", or "192.168.1.10:8080". */
    val name: String get() = address.substringAfter("://").trimEnd('/')

    internal fun url(path: String): HttpUrl = base.newBuilder().addPathSegments(path).build()

    /** True when [other] is an address of this server too, whatever page it leads to. */
    internal fun isAt(other: HttpUrl): Boolean = other.start() == base.start()

    /** A picture that the server named by its path. Null when that leads away from this server. */
    internal fun ownPicture(path: String?): String? = path?.let(base::resolve)?.takeIf(::isAt)?.toString()

    /** A page that the server named, or null when it is not a page of this server: nobody would expect that. */
    internal fun ownPage(address: String?): String? = address?.toHttpUrlOrNull()?.takeIf(::isAt)?.toString()
}

/** The address of a server, the way a person types it. */
sealed interface TypedAddress {
    /** [address] is what a [Server] takes. It starts with https://. */
    data class Good(val address: String) : TypedAddress

    /** http://: everybody on the way could read the keys, also at home. */
    data object NeedsHttps : TypedAddress
    data object NotAnAddress : TypedAddress

    companion object {
        /** "wine.example.com" means https. Of a copied address only the server counts, and not the page. */
        fun of(typed: String): TypedAddress {
            val text = typed.trim()
            val url = (if ("://" in text) text else "https://$text").toHttpUrlOrNull()
            return when {
                url == null || url.username.isNotEmpty() -> NotAnAddress
                !url.isHttps -> NeedsHttps
                else -> Good(url.start().toString())
            }
        }
    }
}

internal fun HttpUrl.start(): HttpUrl = HttpUrl.Builder().scheme(scheme).host(host).port(port).build()

/** Whether keys may be sent there. */
internal fun HttpUrl.mayHoldKeys() = isHttps || host in THIS_DEVICE

private val THIS_DEVICE = setOf("localhost", "127.0.0.1", "::1")
