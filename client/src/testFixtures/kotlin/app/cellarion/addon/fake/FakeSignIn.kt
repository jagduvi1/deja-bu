package app.cellarion.addon.fake

import app.cellarion.addon.Keys
import app.cellarion.addon.Right
import app.cellarion.addon.Secret
import java.security.MessageDigest
import java.util.UUID
import kotlin.io.encoding.Base64
import okhttp3.HttpUrl.Companion.toHttpUrl

/**
 * How a Cellarion server hands out keys, in memory.
 *
 * Every refresh makes two new keys and kills the old two. The refresh key that was just replaced is taken again until
 * the app has called with a new key, because an answer can get lost, and for a minute after that. Used later, it looks
 * stolen, and the connection ends.
 */
class FakeSignIn(private val clientId: String, private val now: () -> Long) {
    private class Code(val text: String, val challenge: String, val returnAddress: String, val rights: Set<Right>)

    private class Connection(val rights: Set<Right>, var access: String, var refresh: String, var accessEndsAt: Long) {
        var replaced: String? = null
        var replacedAt = 0L

        /** Whether the app has called with the keys it was sent last. */
        var hasArrived = false
        var isOver = false
    }

    private val codes = mutableListOf<Code>()
    private val connections = mutableListOf<Connection>()

    /** Every code and every key that was made. None of them may be seen anywhere. */
    val secrets = mutableListOf<String>()

    var renewals = 0
        private set

    val liveConnections: Int get() = connections.count { !it.isOver }

    /** The member presses Allow on the page an app opened. Returns the address the browser goes to. */
    fun allow(page: String, rights: Set<Right>? = null): String {
        val asked = page.toHttpUrl()
        fun field(name: String) = asked.queryParameter(name) ?: error("The page needs $name")
        check(field("client_id") == clientId && field("response_type") == "code")
        check(field("code_challenge_method") == "S256")
        val offered = field("scope").split(' ').mapNotNull { Right.named(it) }.toSet()
        val code = Code(secret("code"), field("code_challenge"), field("redirect_uri"), rights ?: offered)
        codes += code
        return "${code.returnAddress}?code=${code.text}&state=${field("state")}&iss=${addressOf(page)}"
    }

    private fun addressOf(page: String) = page.toHttpUrl().run { "$scheme%3A%2F%2F$host%3A$port" }

    /** The member presses Cancel. */
    fun cancel(page: String): String = page.toHttpUrl().let {
        "${it.queryParameter("redirect_uri")}?error=access_denied&state=${it.queryParameter("state")}"
    }

    /** A connection without a browser, for tests that start with one. */
    fun connect(rights: Set<Right> = Right.entries.toSet()): Keys = newConnection(rights).let {
        Keys(Secret(it.access), Secret(it.refresh), it.accessEndsAt, it.rights)
    }

    /** The member removes the app in Cellarion's settings. */
    fun endAll() = connections.forEach { it.isOver = true }

    /** Null for a key that is dead or unknown. */
    fun rightsOf(accessKey: String?): Set<Right>? =
        connections.find { it.access == accessKey && !it.isOver && now() < it.accessEndsAt }
            ?.also { it.hasArrived = true }?.rights

    fun token(form: Map<String, String?>): FakeAnswer = when {
        form["client_id"] != clientId -> oauthError(401, "invalid_client")
        form["grant_type"] == "authorization_code" -> exchange(form)
        form["grant_type"] == "refresh_token" -> refresh(form["refresh_token"])
        else -> oauthError(400, "unsupported_grant_type")
    }

    fun revoke(form: Map<String, String?>): FakeAnswer {
        if (form["client_id"] != clientId) return oauthError(401, "invalid_client")
        connections.filter { form["token"] in listOf(it.access, it.refresh) }.forEach { it.isOver = true }
        // A key it does not know gets the same answer.
        return FakeAnswer(200, "{}")
    }

    private fun exchange(form: Map<String, String?>): FakeAnswer {
        val code = codes.find { it.text == form["code"] } ?: return oauthError(400, "invalid_grant")
        codes -= code
        val isSameAttempt = hash(form["code_verifier"].orEmpty()) == code.challenge
        val isSameAddress = form["redirect_uri"] == code.returnAddress
        if (!isSameAttempt || !isSameAddress) return oauthError(400, "invalid_grant")
        return newConnection(code.rights).asAnswer()
    }

    private fun refresh(sent: String?): FakeAnswer {
        val live = connections.filter { !it.isOver }
        live.find { it.refresh == sent }?.let {
            it.replaced = it.refresh
            it.replacedAt = now()
            it.hasArrived = false
            return it.renewed()
        }
        val spent = live.find { it.replaced == sent }
        if (spent != null && (!spent.hasArrived || now() - spent.replacedAt <= FORGIVEN_FOR_MS)) return spent.renewed()
        spent?.isOver = true
        return oauthError(400, "invalid_grant")
    }

    private fun Connection.renewed(): FakeAnswer {
        renewals++
        access = secret("access")
        refresh = secret("refresh")
        accessEndsAt = now() + LIFE_S * 1000
        return asAnswer()
    }

    private fun newConnection(rights: Set<Right>) =
        Connection(rights + Right.IDENTITY, secret("access"), secret("refresh"), now() + LIFE_S * 1000)
            .also { connections += it }

    private fun Connection.asAnswer() = FakeAnswer(
        200,
        """{"access_token":"$access","token_type":"bearer","expires_in":$LIFE_S,"refresh_token":"$refresh",""" +
            """"scope":"${rights.joinToString(" ") { it.wire }}"}""",
    )

    private fun oauthError(status: Int, error: String) =
        FakeAnswer(status, """{"error":"$error","error_description":"$error"}""")

    private fun secret(kind: String) = "cel_$kind-${UUID.randomUUID()}".also { secrets += it }

    private fun hash(verifier: String) = Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT)
        .encode(MessageDigest.getInstance("SHA-256").digest(verifier.encodeToByteArray()))

    private companion object {
        const val LIFE_S = 3600L
        const val FORGIVEN_FOR_MS = 60_000L
    }
}
