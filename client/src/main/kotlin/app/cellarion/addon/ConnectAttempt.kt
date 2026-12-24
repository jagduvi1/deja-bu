package app.cellarion.addon

import java.security.MessageDigest
import java.security.SecureRandom
import kotlin.io.encoding.Base64
import kotlinx.serialization.Serializable

/**
 * One press of Connect. The phone stores it before the browser opens, because Android may end the app while the member
 * is signing in, and it needs both values when they come back.
 *
 * [state] proves that the answer belongs to this press. [verifier] is the PKCE secret (RFC 7636): the page only gets
 * its hash, so somebody who catches the code on the way back cannot use it.
 */
@Serializable
data class ConnectAttempt(val verifier: Secret, val state: Secret, val startedAt: Long) {

    /** The address to open in the browser. The member signs in there and chooses what to allow. */
    internal fun page(server: Server, returnAddress: String, rights: Set<Right>): String =
        server.url("api/mcp/oauth/authorize").newBuilder()
            .addQueryParameter("response_type", "code")
            .addQueryParameter("client_id", server.clientId)
            .addQueryParameter("redirect_uri", returnAddress)
            .addQueryParameter("scope", Right.scopeOf(rights + Right.IDENTITY))
            .addQueryParameter("state", state.value)
            .addQueryParameter("code_challenge", challenge())
            .addQueryParameter("code_challenge_method", "S256")
            .build().toString()

    internal fun challenge(): String =
        base64Url.encode(MessageDigest.getInstance("SHA-256").digest(verifier.value.encodeToByteArray()))

    internal fun isTooOld(now: Long): Boolean = now - startedAt !in 0..LIVES_MS

    companion object {
        private const val LIVES_MS = 10 * 60_000L
        private val base64Url = Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT)

        internal fun new(now: Long, random: SecureRandom = SecureRandom()) =
            ConnectAttempt(randomText(random, bytes = 32), randomText(random, bytes = 16), now)

        private fun randomText(random: SecureRandom, bytes: Int) =
            Secret(base64Url.encode(ByteArray(bytes).also(random::nextBytes)))
    }
}
