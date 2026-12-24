package app.cellarion.addon

import kotlinx.serialization.Serializable

/**
 * What a member's Allow gives the app. The access key goes with every call and lives for an hour. The refresh key is
 * for making the next two keys, and works once.
 */
@Serializable
data class Keys(
    val access: Secret,
    val refresh: Secret,
    /** Milliseconds, like System.currentTimeMillis(). */
    val expiresAt: Long,
    /** What the member allowed when these keys were made. */
    val rights: Set<Right>,
)

/**
 * A place on the phone for one thing: the [Keys], or a [ConnectAttempt]. Both hold secrets, so an app encrypts them,
 * and keeps them out of backups: a refresh key that is used on two phones looks like theft to the server.
 */
interface Store<T : Any> {
    /** Null when there is nothing, and also when it can no longer be read: then the member connects again. */
    suspend fun read(): T?

    /** Comes back when [value] is safely stored. */
    suspend fun write(value: T)

    suspend fun clear()
}
