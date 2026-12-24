package app.cellarion.scan.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import app.cellarion.addon.Failure
import app.cellarion.addon.Limit
import app.cellarion.addon.Vintage
import app.cellarion.addon.Wine
import app.cellarion.addon.WineType
import app.cellarion.scan.R

// What Cellarion says, in the words of strings.xml.

@Composable
fun appName(): String = stringResource(R.string.app_name)

/** Why a call failed, and what the member can do about it. */
@Composable
fun words(why: Failure): String = when (why) {
    Failure.NoNetwork -> stringResource(R.string.failed_no_network)
    Failure.NotTrusted -> stringResource(R.string.failed_not_trusted)
    Failure.NoAnswer, is Failure.ServerTrouble -> stringResource(R.string.failed_no_answer)
    Failure.ConnectionEnded -> stringResource(R.string.connection_ended)
    Failure.AddOnsOff -> stringResource(R.string.failed_add_ons_off)
    Failure.WineGone -> stringResource(R.string.failed_wine_gone)
    Failure.CellarGone -> stringResource(R.string.failed_cellar_gone)
    is Failure.RightMissing -> stringResource(R.string.failed_right, appName())
    is Failure.Refused -> stringResource(R.string.failed_refused)
    is Failure.LimitReached -> words(why)
}

@Composable
private fun words(reached: Failure.LimitReached): String {
    val minutes = reached.seconds?.let { minutesIn(it) }
    return when {
        reached.limit == Limit.CALLS_TODAY -> stringResource(R.string.failed_today)
        reached.limit == Limit.NEW_WINES_TODAY -> stringResource(R.string.failed_new_wines_today)
        minutes == null -> stringResource(R.string.failed_this_network)
        else -> pluralStringResource(R.plurals.failed_this_network_minutes, minutes, minutes)
    }
}

/** Rounded up: "in 0 minutes" would be a lie. */
internal fun minutesIn(seconds: Long): Int = ((seconds + 59) / 60).toInt().coerceAtLeast(1)

/** Where the wine is from, the smallest place first: "Barolo", "Piedmont", "Italy". */
val Wine.places: List<String> get() = listOfNotNull(appellation, region, country).distinct()

/** "Red wine from Barolo, Piedmont, Italy". Null when nothing is known. */
@Composable
fun typeAndPlace(type: WineType?, places: List<String>): String? {
    val place = places.joinToString().ifEmpty { null }
    return when {
        type != null && place != null -> stringResource(R.string.wine_type_and_place, words(type), place)
        type != null -> words(type)
        else -> place
    }
}

@Composable
fun words(type: WineType): String = stringResource(
    when (type) {
        WineType.RED -> R.string.wine_red
        WineType.WHITE -> R.string.wine_white
        WineType.ROSE -> R.string.wine_rose
        WineType.SPARKLING -> R.string.wine_sparkling
        WineType.DESSERT -> R.string.wine_sweet
        WineType.FORTIFIED -> R.string.wine_fortified
    },
)

/** At the start of a line about one vintage. */
@Composable
fun shortWords(vintage: Vintage): String = when (vintage) {
    is Vintage.Year -> vintage.year.toString()
    Vintage.NonVintage -> stringResource(R.string.year_none_short)
    Vintage.Unknown -> stringResource(R.string.year_unknown_short)
}
