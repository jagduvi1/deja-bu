package app.cellarion.ai

import app.cellarion.addon.LabelPhoto
import app.cellarion.addon.Vintage
import app.cellarion.addon.WineType
import okhttp3.HttpUrl.Companion.toHttpUrl

/**
 * An AI that the member pays for with a key of their own. Nothing here goes through Cellarion: the photo, the question
 * and the key go to the provider the member chose, and to nobody else. An app works without it.
 */
interface LabelAi {
    /** What is printed on the label. The photo should be as small as [LabelPhoto] says. */
    suspend fun read(photo: LabelPhoto): AiReply<LabelFacts>

    /** What the web says about a wine, with at most two searches. Only for a [Provider] that can. */
    suspend fun search(wine: LabelFacts): AiReply<AboutWine>

    /** The names of the models that this key can use for [read], as far as the provider says which those are. */
    suspend fun models(): AiReply<List<String>>
}

/** [use]: what it took, if the provider said so. An answer that helps nobody is paid for too. */
sealed interface AiReply<out T> {
    val use: AiUse?

    data class Ok<T>(val value: T, override val use: AiUse? = null) : AiReply<T>
    data class Failed(val why: AiTrouble, override val use: AiUse? = null) : AiReply<Nothing>
}

internal fun <T> AiReply<T>.took(use: AiUse?): AiReply<T> = when (this) {
    is AiReply.Ok -> copy(use = use)
    is AiReply.Failed -> copy(use = use)
}

/** Every way it can fail that an app would explain differently. */
enum class AiTrouble {
    NO_NETWORK,

    /** The address could not prove who it is, so nothing was sent. */
    NOT_TRUSTED,

    /** The question was sent, and nothing came back in time. It may still cost the member something. */
    NO_ANSWER,

    /** The provider does not take this key. */
    WRONG_KEY,

    /** The member's money, or the limit they set, is used up. */
    NO_MONEY,

    /** Too many questions at the moment. */
    TOO_MANY,

    /** There is no such model, or this key may not use it. */
    NO_SUCH_MODEL,

    /** The model refuses the question itself. Mostly it cannot read pictures, or cannot answer in fixed fields. */
    CANNOT_DO_THIS,

    /** The provider's own rules stopped the answer. */
    DECLINED,

    /** There was an answer, and it is not what was asked for. */
    NOT_UNDERSTOOD,

    /** The provider is in trouble. */
    PROVIDER_DOWN,
}

/** What an AI read from a label. It can be wrong. Null: not on the label, and not certain from it. */
data class LabelFacts(
    val name: String?,
    val producer: String?,
    /** In English, like Cellarion wants it. */
    val country: String?,
    val region: String?,
    val appellation: String?,
    val vintage: Vintage?,
    val type: WineType?,
    val grapes: List<String>,
    /** Two or three sentences about such a wine, from what the model knows. */
    val about: String?,
)

/** A few sentences, and the pages they come from. Without [sources] they come from the model alone. */
data class AboutWine(val text: String, val sources: List<Source> = emptyList())

/** A page on the web. [address] starts with https:// or http://. */
data class Source(val title: String, val address: String) {
    val host: String get() = address.toHttpUrl().host.removePrefix("www.")
}
