package app.cellarion.ai

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull

/** What a question took, as the provider counts it in its answer. */
data class AiUse(
    /** All of them: the question with its photo, the answer, and what the model thought in between. */
    val tokens: Int,
    val searches: Int = 0,
    /** Null when nobody knows: a model that the member chose themselves, or a program at home. */
    val dollars: Double? = null,
    /** [dollars] is worked out with [Price], and that list can be old by now. Otherwise the provider said it. */
    val isFromPriceList: Boolean = false,
)

/** Two questions about the same bottle. What only one of them cost is not the price of both. */
operator fun AiUse?.plus(other: AiUse?): AiUse? {
    if (this == null) return other
    if (other == null) return this
    val both = if (dollars != null && other.dollars != null) dollars + other.dollars else null
    return AiUse(
        tokens + other.tokens, searches + other.searches, both,
        isFromPriceList = both != null && (isFromPriceList || other.isFromPriceList),
    )
}

/**
 * What a recommended model costs, in dollars for a million tokens, and for one search of the web. From the providers'
 * own lists in December 2026: after a change, say the new month in the app too (`ai_prices_from`).
 */
internal class Price(private val tokensIn: Double, private val tokensOut: Double, private val search: Double = 0.0) {
    fun of(tokensIn: Int, tokensOut: Int, searches: Int): Double =
        (tokensIn * this.tokensIn + tokensOut * this.tokensOut) / 1_000_000 + searches * search
}

/** [said]: what it cost, when the provider itself says so. */
internal fun Provider.useOf(model: String, tokensIn: Int, tokensOut: Int, searches: Int = 0, said: Double? = null): AiUse {
    val list = price.takeIf { said == null && model == recommended && tokensIn <= LARGEST_QUESTION }
    return AiUse(
        tokensIn + tokensOut, searches, said ?: list?.of(tokensIn, tokensOut, searches), isFromPriceList = list != null,
    )
}

/** Above this, some models cost more for each token. */
private const val LARGEST_QUESTION = 100_000

/** A number in an answer. Null when it is not there, or is something else: what a question took is never worth an error. */
internal fun JsonElement?.count(name: String): Int? = ((this as? JsonObject)?.get(name) as? JsonPrimitive)?.intOrNull
