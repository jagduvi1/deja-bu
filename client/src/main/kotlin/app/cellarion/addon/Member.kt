package app.cellarion.addon

import kotlinx.serialization.Serializable

/** The member who connected the app. */
data class Member(
    /** Always the same for this member in this app. It is not the number of their account. */
    val id: String,
    val username: String,
    val language: String?,
    val currency: String?,
    /** The top of the scale they rate on: 5, 20 or 100. */
    val ratingOutOf: Int?,
    val rights: Set<Right>,
)

@Serializable
@JvmInline
value class CellarId(val value: String)

/** A cellar the member may add to. */
data class Cellar(
    val id: CellarId,
    val name: String,
    /** It belongs to somebody else. Say so on the screen: it can have the same name as one of the member's own. */
    val isShared: Boolean = false,
)
