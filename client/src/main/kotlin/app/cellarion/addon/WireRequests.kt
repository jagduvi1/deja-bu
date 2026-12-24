package app.cellarion.addon

import kotlin.io.encoding.Base64
import kotlinx.serialization.Serializable

// The bodies this app sends, field for field. Null fields are left out.

/** Exactly one of the three. */
@Serializable
internal class CheckBody(
    val wineDefinition: String? = null,
    val newWine: NewWineBody? = null,
    val label: LabelBody? = null,
)

@Serializable
internal class LabelBody(val lines: List<String>, val barcode: String?)

@Serializable
internal class NewWineBody(
    val name: String,
    val producer: String?,
    val country: String,
    val region: String?,
    val appellation: String?,
    val type: String?,
    val confirmCreate: Boolean?,
)

@Serializable
internal class WishBody(
    val wineDefinition: String?,
    val newWine: NewWineBody?,
    val vintage: String?,
    val notes: String?,
    val priority: String?,
    val shopUrl: String?,
)

@Serializable
internal class BottleBody(
    val cellar: String,
    val wineDefinition: String?,
    val newWine: NewWineBody?,
    val vintage: String,
    val price: Double?,
    val currency: String?,
)

/** [photo] in base64. */
@Serializable
internal class TipBody(val newWine: NewWineBody, val photo: String?)

internal fun WineQuestion.toWire() = when (this) {
    is KnownWine -> CheckBody(wineDefinition = id.value)
    is NewWine -> CheckBody(newWine = toWire())
    is Label -> CheckBody(label = toWire())
}

/** The server reads no more than this. A label has far less, and a photo of a whole page is no label. */
private const val MAX_LINES = 40
private const val MAX_LINE_LENGTH = 120

private fun Label.toWire() = LabelBody(
    lines = lines.filter { it.isNotBlank() }.take(MAX_LINES).map { it.trim().take(MAX_LINE_LENGTH) },
    barcode = barcode,
)

private fun NewWine.toWire() = NewWineBody(
    name = name,
    producer = producer,
    country = country,
    region = region,
    appellation = appellation,
    type = type?.wire,
    confirmCreate = true.takeIf { noneOfTheCandidates },
)

private val WineToAdd.knownId get() = (this as? KnownWine)?.id?.value
private val WineToAdd.described get() = (this as? NewWine)?.toWire()

internal fun NewWish.toWire() = WishBody(
    wineDefinition = wine.knownId,
    newWine = wine.described,
    vintage = vintage?.wire,
    notes = notes,
    priority = priority?.wire,
    shopUrl = shopUrl,
)

internal fun NewBottle.toWire() = BottleBody(
    cellar = cellar.value,
    wineDefinition = wine.knownId,
    newWine = wine.described,
    vintage = vintage.wire,
    price = price?.amount,
    currency = price?.currency,
)

internal fun NewTip.toWire() = TipBody(wine.toWire(), photo?.let { Base64.encode(it.jpeg) })
