package app.cellarion.addon

import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlinx.serialization.json.Json

class SecretTest {
    private val keys = Keys(Secret("access-key"), Secret("refresh-key"), expiresAt = 1, rights = setOf(Right.IDENTITY))
    private val attempt = ConnectAttempt(Secret("the-verifier"), Secret("the-state"), startedAt = 1)

    @Test
    fun `nothing that holds a secret prints it`() {
        val printed = listOf(
            keys, Reply.Ok(keys), Reply.Ok(keys.access), listOf(keys), attempt,
            Answer(200, """{"access_token":"access-key","refresh_token":"refresh-key"}""", retryAfterSeconds = null),
            Reply.Ok(Answer(200, "access-key", retryAfterSeconds = null)),
        ).joinToString()

        listOf("access-key", "refresh-key", "the-verifier", "the-state").forEach { assertFalse(it in printed, printed) }
        assertContains(keys.toString(), "access=(hidden)")
    }

    @Test
    fun `keys and an attempt survive being stored as text`() {
        assertEquals(keys, Json.decodeFromString<Keys>(Json.encodeToString(keys)))
        assertEquals(attempt, Json.decodeFromString<ConnectAttempt>(Json.encodeToString(attempt)))
    }
}
