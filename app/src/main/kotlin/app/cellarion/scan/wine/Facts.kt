package app.cellarion.scan.wine

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.cellarion.addon.AboutWine
import app.cellarion.addon.AtHome
import app.cellarion.addon.Fit
import app.cellarion.addon.Owned
import app.cellarion.addon.Rated
import app.cellarion.addon.RatedVintage
import app.cellarion.addon.Vintage
import app.cellarion.scan.R
import app.cellarion.scan.ui.Fact
import app.cellarion.scan.ui.LinkButton
import app.cellarion.scan.ui.SmallText
import app.cellarion.scan.ui.shortWords
import java.text.NumberFormat
import java.util.Locale

/**
 * What there is of each year, and how it was rated. Each year for itself: a good 2016 says nothing about the 2019. In a
 * shared cellar a rating can be somebody else's, so the screen does not call it the member's.
 */
@Composable
fun ByYear(owned: Owned?, rated: Rated?, year: Vintage?) {
    val hasBottles = owned != null && (owned.bottles > 0 || owned.onOrder > 0)
    yearsOf(owned, rated, year).forEach { line ->
        val bottles = line.owned?.let { amount(it.bottles, it.onOrder) }
            // They ask for the year in their hand, so nothing is an answer too.
            ?: if (line.isInHand && hasBottles) stringResource(R.string.home_none) else null
        val rating = line.rated?.let { ratingWords(it, checkNotNull(rated).outOf) }
        val words = listOfNotNull(bottles, rating)
        if (words.isNotEmpty()) Fact(shortWords(line.vintage), words, isBold = line.isInHand)
    }
    if (rated != null && rated.vintages.isEmpty()) {
        Fact(stringResource(R.string.rating_title), listOf(stringResource(R.string.rating_none)))
    }
}

@Composable
private fun ratingWords(rated: RatedVintage, outOf: Int): String {
    val average = inWords(rated.average, LocalConfiguration.current.locales[0])
    if (rated.count == 1) return stringResource(R.string.rating_line, average, outOf)
    return pluralStringResource(R.plurals.rating_line_average, rated.count, average, outOf, rated.count)
}

internal fun inWords(average: Double, language: Locale): String =
    NumberFormat.getNumberInstance(language).apply { maximumFractionDigits = 1 }.format(average)

/**
 * How close the wine is to the wines the member has had. This does not say how they would rate it, so the screen says
 * so, and shows no stars, no points and no green or red.
 */
@Composable
fun YourTaste(fit: Fit, isOwnServer: Boolean, onChooseType: () -> Unit) {
    val title = stringResource(R.string.taste_title)
    if (fit is Fit.CloserThan) {
        Fact(title, listOf(stringResource(tasteWords(fit.percentile))))
        return SmallText(rankWords(fit.percentile))
    }
    Fact(title, emptyList())
    when (fit) {
        is Fit.CloserThan -> Unit
        Fit.TooFewWines -> PlainWords(stringResource(R.string.taste_too_few))
        // A small server may never have enough wines to compare with, so there it is not "right now".
        Fit.NotAvailable -> PlainWords(
            stringResource(if (isOwnServer) R.string.taste_not_available_own else R.string.taste_not_available),
        )
        Fit.TypeNeeded -> {
            PlainWords(stringResource(R.string.taste_type_needed))
            LinkButton(stringResource(R.string.taste_choose_type), onChooseType)
        }
    }
}

internal fun tasteWords(percentile: Int): Int = when {
    percentile >= 80 -> R.string.taste_close
    percentile >= 50 -> R.string.taste_not_far
    else -> R.string.taste_different
}

/** The figure is rounded, so at both ends it is "nearly all": there can be a wine or two on the other side. */
@Composable
private fun rankWords(percentile: Int): String = when (percentile) {
    0 -> stringResource(R.string.taste_furthest)
    100 -> stringResource(R.string.taste_closest)
    else -> stringResource(R.string.taste_closer_than, percentile)
}

/**
 * Wines the member has that are much like this one. Shows nothing when there are none: that somebody has nothing like it
 * is no reason to buy it, and none to leave it.
 */
@Composable
fun LikeItAtHome(similar: List<AtHome>) {
    if (similar.isEmpty()) return
    PartTitle(stringResource(R.string.similar_title))
    similar.forEach { (wine, owned, rated) ->
        // Several years with ratings of their own are never put together, and there is no room for a line for each.
        val rating = rated?.vintages?.singleOrNull()?.let {
            stringResource(R.string.similar_rated, shortWords(it.vintage), ratingWords(it, rated.outOf))
        }
        val words = listOfNotNull(amount(owned.bottles, owned.onOrder), rating)
        Fact(wine.name, words, note = wine.producer, share = 0.64f)
    }
}

/** What the wine is like, in Cellarion's words. They come from its public page, and never say when to drink it. */
@Composable
fun AboutTheWine(about: AboutWine) {
    val serveAt = about.serveAt?.let { stringResource(R.string.about_serve_at, it.first, it.last) }
    val facts = listOf(
        R.string.about_style to listOfNotNull(about.style?.replaceFirstChar(Char::uppercase)),
        R.string.about_grapes to about.grapes,
        R.string.about_classification to listOfNotNull(about.classification),
        R.string.about_serve to listOfNotNull(serveAt),
    ).filter { (_, words) -> words.isNotEmpty() }
    if (about.description == null && facts.isEmpty()) return
    PartTitle(stringResource(R.string.about_title))
    about.description?.let {
        Text(it, style = MaterialTheme.typography.bodyLarge)
        if (about.isByAi) SmallText(stringResource(R.string.about_by_ai), Modifier.padding(top = 4.dp))
        Spacer(Modifier.height(16.dp))
    }
    facts.forEach { (title, words) -> Fact(stringResource(title), words) }
}

@Composable
private fun PartTitle(text: String) = Text(
    text,
    Modifier.padding(top = 20.dp, bottom = 8.dp).semantics { heading() },
    style = MaterialTheme.typography.titleLarge,
)

@Composable
private fun PlainWords(text: String) =
    Text(text, Modifier.padding(bottom = 4.dp), style = MaterialTheme.typography.bodyLarge)
