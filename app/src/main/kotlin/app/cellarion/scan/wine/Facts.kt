package app.cellarion.scan.wine

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.cellarion.addon.Fit
import app.cellarion.addon.Owned
import app.cellarion.addon.OwnedVintage
import app.cellarion.addon.Rated
import app.cellarion.addon.RatedVintage
import app.cellarion.addon.Vintage
import app.cellarion.scan.R
import app.cellarion.scan.ui.LinkButton
import app.cellarion.scan.ui.Section
import app.cellarion.scan.ui.SmallText
import app.cellarion.scan.ui.shortWords
import java.text.NumberFormat
import java.util.Locale

/** For somebody in a shop this is the best news there is, so it has a colour of its own and stands before the rest. */
@Composable
fun OnWishlist(years: List<Vintage.Year>) = Surface(
    Modifier.fillMaxWidth().padding(top = 12.dp),
    shape = MaterialTheme.shapes.large,
    color = MaterialTheme.colorScheme.primaryContainer,
) {
    Text(
        if (years.isEmpty()) stringResource(R.string.wished)
        else stringResource(R.string.wished_years, years.joinToString { it.year.toString() }),
        Modifier.padding(20.dp).semantics { heading() },
        style = MaterialTheme.typography.titleLarge,
    )
}

/** How many bottles the member has. Bottles on order are not at home yet, so they are counted apart. */
@Composable
fun AtHome(owned: Owned, year: Vintage?) = Section(stringResource(R.string.home_title)) {
    val hasAny = owned.bottles > 0 || owned.onOrder > 0
    BigWords(
        when {
            owned.bottles > 0 -> pluralStringResource(R.plurals.home_bottles, owned.bottles, owned.bottles)
            hasAny -> pluralStringResource(R.plurals.home_only_on_order, owned.onOrder, owned.onOrder)
            else -> stringResource(R.string.home_none)
        },
    )
    if (hasAny) owned.lines(year).forEach { VintageLine(it) { about -> bottleWords(about) } }
}

@Composable
private fun bottleWords(owned: OwnedVintage?): String {
    val bottles = owned?.bottles?.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.home_line_bottles, it, it) }
    val onOrder = owned?.onOrder?.takeIf { it > 0 }?.let { stringResource(R.string.home_line_on_order, it) }
    return when {
        bottles != null && onOrder != null -> stringResource(R.string.home_line_both, bottles, onOrder)
        else -> bottles ?: onOrder ?: stringResource(R.string.home_line_none)
    }
}

/**
 * Each year for itself: a good 2016 says nothing about the 2019. In a shared cellar a rating can be somebody else's, so
 * the screen does not call it the member's.
 */
@Composable
fun Ratings(rated: Rated, year: Vintage?) = Section(stringResource(R.string.rating_title)) {
    if (rated.vintages.isEmpty()) BigWords(stringResource(R.string.rating_none))
    else rated.lines(year).forEach { VintageLine(it) { about -> ratingWords(about, rated.outOf) } }
}

@Composable
private fun ratingWords(rated: RatedVintage?, outOf: Int): String {
    if (rated == null) return stringResource(R.string.rating_line_none)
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
fun YourTaste(
    fit: Fit,
    isOwnServer: Boolean,
    onChooseType: () -> Unit,
) = Section(stringResource(R.string.taste_title)) {
    when (fit) {
        is Fit.CloserThan -> {
            BigWords(stringResource(tasteWords(fit.percentile)))
            SmallText(rankWords(fit.percentile))
        }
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

/** "2016   2 bottles". The year in the member's hand stands out. */
@Composable
private fun <T> VintageLine(line: Line<T>, words: @Composable (T?) -> String) {
    // Grows with the member's letters, so that the lines stay under each other.
    val yearWidth = with(LocalDensity.current) { 56.sp.toDp() }
    val weight = if (line.isInHand) FontWeight.Bold else FontWeight.Normal
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp).semantics(mergeDescendants = true) {}) {
        Text(
            shortWords(line.vintage),
            Modifier.widthIn(min = yearWidth).padding(end = 16.dp),
            fontWeight = weight,
            style = MaterialTheme.typography.bodyLarge,
        )
        Text(words(line.about), fontWeight = weight, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun BigWords(text: String) = Text(text, style = MaterialTheme.typography.titleLarge)

@Composable
private fun PlainWords(text: String) = Text(text, style = MaterialTheme.typography.bodyLarge)
