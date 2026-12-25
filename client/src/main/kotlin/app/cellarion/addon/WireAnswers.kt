package app.cellarion.addon

import kotlin.math.roundToInt
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// The server's answers, field for field, and how they become what the app sees. An answer cannot be read without the
// fields that are not nullable and have no default. Everything else may be missing or unknown.

@Serializable
internal class MemberWire(
    val id: String,
    val username: String,
    val language: String?,
    val currency: String?,
    val ratingScale: String?,
    val rights: List<String> = emptyList(),
) {
    fun toMember() = Member(
        id, username, language, currency,
        ratingOutOf = ratingScale?.toIntOrNull(),
        rights = rights.mapNotNull { Right.named(it) }.toSet(),
    )
}

@Serializable
internal class CellarsWire(val cellars: List<CellarWire>) {
    fun toCellars() = cellars.map { Cellar(CellarId(it.id), it.name, isShared = it.userRole == "editor") }
}

@Serializable
internal class CellarWire(@SerialName("_id") val id: String, val name: String, val userRole: String?)

@Serializable
internal class CheckWire(
    val wine: WineWire?,
    val candidates: List<CandidateWire> = emptyList(),
    val owned: OwnedWire?,
    val rated: RatedWire?,
    val wished: WishedWire?,
    val fit: FitWire?,
    val read: ReadWire?,
    /** Only when the member allowed it, and not on an older server. */
    val similar: List<AtHomeWire>? = null,
) {
    fun toWineCheck(server: Server): WineCheck {
        val similar = similar?.map { AtHome(it.wine.toWine(server), it.owned.toOwned(), it.rated?.toRated()) }
        val read = read?.let { LabelRead(byBarcode = it.by == "barcode", vintage = Vintage.of(it.vintage)) }
        return when {
            wine != null -> WineCheck.Sure(
                wine = wine.toWine(server),
                page = server.ownPage(wine.url),
                owned = owned?.toOwned(),
                rated = rated?.toRated(),
                wished = wished?.toWished(),
                fit = fit?.toFit(),
                others = candidates.toWines(server),
                read = read,
                similar = similar,
            )
            candidates.isNotEmpty() -> WineCheck.NotSure(candidates.toWines(server), read)
            else -> WineCheck.NotKnown(fit?.toFit(), read, similar)
        }
    }
}

@Serializable
internal class AtHomeWire(val wine: WineWire, val owned: OwnedWire, val rated: RatedWire?)

@Serializable
internal class WineWire(
    @SerialName("_id") val id: String,
    val name: String,
    val producer: String?,
    val appellation: String?,
    val type: String?,
    val country: PlaceWire?,
    val region: PlaceWire?,
    /** A path on the server. */
    val image: String?,
    /** Only on the wine that was found, not on a candidate. */
    val url: String?,
) {
    fun toWine(server: Server) = Wine(
        WineId(id), name, producer, appellation, WineType.named(type), country?.name, region?.name,
        picture = server.ownPicture(image),
    )
}

@Serializable
internal class PlaceWire(val name: String?)

/** The server sends a score too. The order is the ranking and the score is not, so it is not handed on. */
@Serializable
internal class CandidateWire(val wine: WineWire)

private fun List<CandidateWire>.toWines(server: Server) = map { it.wine.toWine(server) }

@Serializable
internal class OwnedWire(val bottles: Int, val onOrder: Int = 0, val vintages: List<OwnedVintageWire> = emptyList()) {
    fun toOwned() = Owned(
        bottles,
        onOrder,
        vintages.mapNotNull { v -> Vintage.of(v.vintage)?.let { OwnedVintage(it, v.bottles, v.onOrder) } },
    )
}

@Serializable
internal class OwnedVintageWire(val vintage: String?, val bottles: Int = 0, val onOrder: Int = 0)

@Serializable
internal class RatedWire(val ratingScale: String?, val vintages: List<RatedVintageWire> = emptyList()) {
    /** Null when the scale is one this version cannot read: a number without its scale says nothing. */
    fun toRated(): Rated? = ratingScale?.toIntOrNull()?.let { outOf ->
        Rated(outOf, vintages.mapNotNull { v -> Vintage.of(v.vintage)?.let { RatedVintage(it, v.average, v.count) } })
    }
}

@Serializable
internal class RatedVintageWire(val vintage: String?, val average: Double, val count: Int)

@Serializable
internal class WishedWire(val onWishlist: Boolean, val vintages: List<String> = emptyList()) {
    fun toWished() = Wished(onWishlist, vintages.mapNotNull { Vintage.of(it) as? Vintage.Year })
}

@Serializable
internal class FitWire(val percentile: Int?, val missing: String?) {
    fun toFit(): Fit = when {
        percentile != null && percentile in 0..100 -> Fit.CloserThan(percentile)
        missing == "too_few_wines" -> Fit.TooFewWines
        missing == "type_needed" -> Fit.TypeNeeded
        else -> Fit.NotAvailable
    }
}

@Serializable
internal class ReadWire(val by: String?, val vintage: String?)

/** The answer to a wish and to a bottle. */
internal fun Answer.toAdding(server: Server): Adding? = when (status) {
    // It was added, whatever the body looks like. An error here would make the member press again.
    201 -> Adding.Done(bodyAs<AddedWire>()?.wine?.toAddedWine(server))
    else -> bodyAs<CandidatesWire>()?.let { Adding.WhichWine(it.candidates.toWines(server)) }
}

internal fun Answer.toTelling(server: Server): Telling? = when (status) {
    201 -> Telling.Done
    else -> bodyAs<CandidatesWire>()?.let { Telling.WhichWine(it.candidates.toWines(server)) }
        ?: bodyAs<KnownWire>()?.let { Telling.Known(it.wine.toWine(server)) }
}

@Serializable
internal class CandidatesWire(val candidates: List<CandidateWire>)

@Serializable
internal class KnownWire(val wine: WineWire)

@Serializable
internal class AddedWire(val wine: AddedWineWire?)

@Serializable
internal class AddedWineWire(
    @SerialName("_id") val id: String,
    val name: String,
    val producer: String?,
    val created: Boolean = false,
    val waitsForCheck: Boolean = false,
    val url: String?,
) {
    fun toAddedWine(server: Server) =
        AddedWine(WineId(id), name, producer, isNew = created, waitsForCheck, page = server.ownPage(url))
}

/** The answer for a wine's public page. Much more is in it. */
@Serializable
internal class PublicWineWire(val wine: AboutWineWire)

@Serializable
internal class AboutWineWire(
    val classification: String?,
    val grapes: List<PlaceWire> = emptyList(),
    val aiProfile: ProfileWire?,
    val serving: ServingWire?,
) {
    fun toAboutWine() = AboutWine(
        grapes = grapes.mapNotNull { it.name },
        classification = classification,
        description = aiProfile?.localized?.description ?: aiProfile?.description,
        style = aiProfile?.style,
        isByAi = aiProfile?.source != "curator",
        serveAt = serving?.temperature?.let { it.min.roundToInt()..it.max.roundToInt() },
    )
}

@Serializable
internal class ProfileWire(val description: String?, val style: String?, val source: String?, val localized: LocalizedWire?)

/** The description in the language of the server, when it has one. */
@Serializable
internal class LocalizedWire(val description: String?)

@Serializable
internal class ServingWire(val temperature: TemperatureWire?)

@Serializable
internal class TemperatureWire(val min: Double, val max: Double)
