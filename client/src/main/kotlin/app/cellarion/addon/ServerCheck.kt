package app.cellarion.addon

import kotlinx.serialization.Serializable
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request

/** What is found at the address of a server. */
sealed interface ServerCheck {
    /** A Cellarion, and members can connect to it. */
    data object Good : ServerCheck

    /** Nothing answers there, or not from where this phone is now. */
    data object NoAnswer : ServerCheck

    /** The phone does not trust its certificate. */
    data object NotTrusted : ServerCheck

    /** Something else answers, or a Cellarion that is too old for add-ons. */
    data object NotCellarion : ServerCheck

    /** Its sign-in page would open at [address], and that may not lead back here. */
    data class OtherAddress(val address: String) : ServerCheck
}

/**
 * Looks at a server whose address a member typed, before the browser opens: a page that does not load explains
 * nothing. Nothing about the member is sent.
 */
suspend fun Server.check(client: OkHttpClient = OkHttpClient()): ServerCheck {
    val http = Http(client)
    suspend fun get(path: String) = http.send(Request.Builder().url(url(path)).build())

    val health = when (val reply = get("api/health")) {
        is Reply.Failed -> return if (reply.why == Failure.NotTrusted) ServerCheck.NotTrusted else ServerCheck.NoAnswer
        is Reply.Ok -> reply.value.bodyAs<HealthWire>() ?: return ServerCheck.NotCellarion
    }
    // It is starting or stopping, or its database is away.
    if (health.status != "ok") return ServerCheck.NoAnswer

    val signIn = when (val reply = get(".well-known/oauth-authorization-server")) {
        is Reply.Failed -> return ServerCheck.NoAnswer
        is Reply.Ok -> reply.value.bodyAs<SignInWire>() ?: return ServerCheck.NotCellarion
    }
    return if (signIn.issuer.toHttpUrlOrNull()?.let(::isAt) == true) ServerCheck.Good
    else ServerCheck.OtherAddress(signIn.issuer)
}

/** [mongo] is only read to tell a Cellarion from another program that says that it is well. */
@Serializable
private class HealthWire(val status: String, val mongo: String)

@Serializable
private class SignInWire(val issuer: String)
