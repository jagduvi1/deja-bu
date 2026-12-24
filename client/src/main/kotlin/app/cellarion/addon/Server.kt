package app.cellarion.addon

import kotlinx.serialization.Serializable
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * A Cellarion server and the id this app has there. Two values, so another server is data and not code. The id is no
 * secret: an app on a phone cannot keep one.
 *
 * Keys are sent to [address], so it starts with https://. Only a server at home may do without.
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
    /** [address] is what a [Server] takes. [isEncrypted] is false for plain http at home. */
    data class Good(val address: String, val isEncrypted: Boolean) : TypedAddress

    /** http:// and not at home: everybody on the way could read the keys. */
    data object NeedsHttps : TypedAddress
    data object NotAnAddress : TypedAddress

    companion object {
        /** "wine.example.com" means https. Of a copied address only the server counts, and not the page. */
        fun of(typed: String): TypedAddress {
            val text = typed.trim()
            val url = (if ("://" in text) text else "https://$text").toHttpUrlOrNull()
            return when {
                url == null || url.username.isNotEmpty() -> NotAnAddress
                !url.mayHoldKeys() -> NeedsHttps
                else -> Good(url.start().toString(), url.isHttps)
            }
        }
    }
}

internal fun HttpUrl.start(): HttpUrl = HttpUrl.Builder().scheme(scheme).host(host).port(port).build()

private fun HttpUrl.mayHoldKeys() = isHttps || isAtHome(host)

/** The addresses that routers give out at home, and the names that mean nothing on the internet. */
private fun isAtHome(host: String): Boolean {
    val numbers = host.split('.').map { it.toIntOrNull() ?: -1 }
    val isNumeric = numbers.size == 4 && numbers.all { it in 0..255 }
    return when {
        isNumeric -> when (numbers[0]) {
            10, 127 -> true
            172 -> numbers[1] in 16..31
            192 -> numbers[1] == 168
            else -> false
        }
        ':' in host -> host == "::1" || host.startsWith("fc") || host.startsWith("fd")
        // A number can be an address of the internet written in another way.
        '.' !in host -> host.first().isLetter()
        else -> HOME_NAMES.any(host::endsWith)
    }
}

private val HOME_NAMES = listOf(".local", ".lan", ".internal", ".home.arpa")
