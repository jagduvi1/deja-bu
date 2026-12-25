package app.cellarion.scan.ai

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import app.cellarion.ai.AiUse
import app.cellarion.scan.R
import app.cellarion.scan.ui.Fact
import java.math.BigDecimal
import java.math.MathContext
import java.text.NumberFormat
import java.util.Locale

/** What the member's own AI took for this bottle. The money only when somebody knows it, the tokens always. */
@Composable
fun CostOfTheAi(use: AiUse?, modifier: Modifier = Modifier) {
    if (use == null) return
    val language = LocalConfiguration.current.locales[0]
    val dollars = use.dollars
    val money = when {
        dollars == null -> null
        dollars > 0 -> stringResource(R.string.ai_cost_cents, centsInWords(dollars, language))
        else -> stringResource(R.string.ai_cost_nothing)
    }
    val tokens = stringResource(R.string.ai_cost_tokens, NumberFormat.getIntegerInstance(language).format(use.tokens))
    val searches = use.searches.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.ai_cost_searches, it, it) }
    Fact(
        stringResource(if (dollars == null) R.string.ai_cost_unknown else R.string.ai_cost),
        listOfNotNull(money, tokens, searches),
        modifier,
        note = if (use.isFromPriceList) stringResource(R.string.ai_prices_from) else null,
    )
}

/** Mostly far less than one cent, so it is the first two figures that say something: 0.043, 2.3 or 14. */
internal fun centsInWords(dollars: Double, language: Locale): String {
    val cents = BigDecimal(dollars * 100).round(MathContext(2))
    return NumberFormat.getNumberInstance(language).apply { maximumFractionDigits = 8 }.format(cents)
}
