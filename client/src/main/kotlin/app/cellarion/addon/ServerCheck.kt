package app.cellarion.addon

import kotlinx.serialization.Serializable
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody

/** What is found at the address of a server. */
sealed interface ServerCheck {
    /** A Cellarion, and members can connect to it. */
    data object Good : ServerCheck

    /** Nothing answers there, or not from where this phone is now. */
    data object NoAnswer : ServerCheck

    /** The phone does not trust its certificate. */
    data object NotTrusted : ServerCheck

    /** Something else answers, or a Cellarion that is much too old. */
    data object NotCellarion : ServerCheck

    /** Its sign-in page would open at [address], and that may not lead back here. */
    data class OtherAddress(val address: String) : ServerCheck

    /** Add-ons are switched off, or this Cellarion is from before there were any. */
    data object AddOnsOff : ServerCheck

    /** It has add-ons, and not yet the calls that this client makes. */
    data object TooOld : ServerCheck
}

/**
 * Looks at a server whose address a member typed, before the browser opens: a page that does not load explains
 * nothing. Nothing about the member is sent.
 */
suspend fun Server.check(client: OkHttpClient = OkHttpClient()): ServerCheck {
    val http = Http(client)
    val health = when (val reply = http.send(Request.Builder().url(url("api/health")).build())) {
        is Reply.Failed -> return if (reply.why == Failure.NotTrusted) ServerCheck.NotTrusted else ServerCheck.NoAnswer
        is Reply.Ok -> reply.value.bodyAs<HealthWire>() ?: return ServerCheck.NotCellarion
    }
    // It is starting or stopping, or its database is away.
    if (health.status != "ok") return ServerCheck.NoAnswer

    val signIn = http.answerTo(url(".well-known/oauth-authorization-server")) ?: return ServerCheck.NoAnswer
    val itself = signIn.bodyAs<SignInWire>()?.issuer?.toHttpUrlOrNull() ?: return ServerCheck.NotCellarion
    // Only the start of it, because the member reads it: the rest can be any text.
    if (!isAt(itself)) return ServerCheck.OtherAddress(itself.start().toString().trimEnd('/'))
    return checkAddOns(http)
}

/** With add-ons switched off or too old, the member could connect, and then every question would fail. */
private suspend fun Server.checkAddOns(http: Http): ServerCheck {
    val answer = http.answerTo(url("api/site/features")) ?: return ServerCheck.NoAnswer
    val features = answer.bodyAs<FeaturesWire>()?.features.orEmpty()
    if (features.none { it.key == "addOns" }) return ServerCheck.AddOnsOff

    // Nobody gets an answer without a key. But only a server that has this call asks for one.
    val question = http.answerTo(url("api/wines/check"), RequestBody.EMPTY) ?: return ServerCheck.NoAnswer
    return if (question.status == 404) ServerCheck.TooOld else ServerCheck.Good
}

/** Null when no answer came. */
private suspend fun Http.answerTo(url: HttpUrl, body: RequestBody? = null): Answer? {
    val request = Request.Builder().url(url)
    if (body != null) request.post(body)
    return (send(request.build()) as? Reply.Ok)?.value
}

/** [mongo] is only read to tell a Cellarion from another program that says that it is well. */
@Serializable
private class HealthWire(val status: String, val mongo: String)

@Serializable
private class SignInWire(val issuer: String)

/** A feature that is switched off is not in the list. */
@Serializable
private class FeaturesWire(val features: List<FeatureWire>)

@Serializable
private class FeatureWire(val key: String)
