package app.cellarion.addon

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okio.BufferedSink

/** [client] must not log requests: they hold keys. */
class HttpTokenEndpoint(
    private val server: Server,
    client: OkHttpClient = OkHttpClient(),
    private val now: () -> Long = System::currentTimeMillis,
) : TokenEndpoint {
    private val http = Http(client)

    override suspend fun exchange(code: Secret, verifier: Secret, returnAddress: String): Reply<Keys> = newKeys(
        "grant_type" to "authorization_code",
        "code" to code.value,
        "code_verifier" to verifier.value,
        "redirect_uri" to returnAddress,
    )

    override suspend fun refresh(refreshKey: Secret): Reply<Keys> = newKeys(
        "grant_type" to "refresh_token",
        "refresh_token" to refreshKey.value,
    )

    override suspend fun revoke(refreshKey: Secret): Boolean {
        val reply = http.send(form("revoke", "token" to refreshKey.value))
        return reply is Reply.Ok && reply.value.status == 200
    }

    private suspend fun newKeys(vararg fields: Pair<String, String>): Reply<Keys> {
        val sentAt = now()
        return when (val reply = http.send(form("token", *fields))) {
            is Reply.Failed -> reply
            is Reply.Ok -> reply.value.toKeys(sentAt)
        }
    }

    private fun Answer.toKeys(sentAt: Long): Reply<Keys> {
        val keys = if (status == 200) bodyAs<KeysWire>() else null
        return if (keys != null) Reply.Ok(keys.toKeys(sentAt)) else Reply.Failed(failure())
    }

    private fun Answer.failure(): Failure {
        val error = bodyAs<TokenErrorWire>()
        return when {
            // Only this one answer deletes a member's keys, so it must be said in so many words.
            status == 400 && error?.error == "invalid_grant" -> Failure.ConnectionEnded
            status == 401 && error?.error == "invalid_client" -> Failure.AddOnsOff
            status == 429 -> Failure.LimitReached(Limit.THIS_NETWORK, retryAfterSeconds)
            status in 400..499 && error != null -> Failure.Refused(error.error, error.description)
            else -> Failure.ServerTrouble(status)
        }
    }

    private fun form(path: String, vararg fields: Pair<String, String>): Request {
        val body = FormBody.Builder().add("client_id", server.clientId)
        fields.forEach { (name, value) -> body.add(name, value) }
        return Request.Builder().url(server.url("api/mcp/oauth/$path")).post(SentOnce(body.build())).build()
    }
}

/**
 * OkHttp sends some requests again by itself. It must not do that with a refresh key: an older server forgives one
 * repeat, and [KeyKeeper] decides when that one is worth sending.
 */
private class SentOnce(private val body: RequestBody) : RequestBody() {
    override fun contentType() = body.contentType()
    override fun contentLength() = body.contentLength()
    override fun writeTo(sink: BufferedSink) = body.writeTo(sink)
    override fun isOneShot() = true
}

@Serializable
private class KeysWire(
    @SerialName("access_token") val access: Secret,
    @SerialName("refresh_token") val refresh: Secret,
    @SerialName("expires_in") val seconds: Long,
    val scope: String = "",
) {
    fun toKeys(sentAt: Long) = Keys(access, refresh, sentAt + seconds * 1000, Right.inScope(scope))
}

@Serializable
private class TokenErrorWire(
    val error: String? = null,
    @SerialName("error_description") val description: String? = null,
)
