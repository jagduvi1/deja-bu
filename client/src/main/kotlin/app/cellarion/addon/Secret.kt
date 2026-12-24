package app.cellarion.addon

import kotlinx.serialization.Serializable

/**
 * A text nobody may see: a key, a code, a verifier. It prints as "(hidden)", and so does every object that holds one,
 * so a log line or a crash report cannot give it away. Read [value] only to send it, or to store it encrypted.
 */
@Serializable
@JvmInline
value class Secret(val value: String) {
    override fun toString() = "(hidden)"
}
