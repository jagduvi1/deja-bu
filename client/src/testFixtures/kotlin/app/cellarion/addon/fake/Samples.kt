package app.cellarion.addon.fake

import app.cellarion.addon.AboutWine
import app.cellarion.addon.AtHome
import app.cellarion.addon.Cellar
import app.cellarion.addon.CellarId
import app.cellarion.addon.Fit
import app.cellarion.addon.Member
import app.cellarion.addon.Owned
import app.cellarion.addon.OwnedVintage
import app.cellarion.addon.Rated
import app.cellarion.addon.RatedVintage
import app.cellarion.addon.Right
import app.cellarion.addon.Vintage
import app.cellarion.addon.Wine
import app.cellarion.addon.WineCheck
import app.cellarion.addon.WineId
import app.cellarion.addon.WineType
import app.cellarion.addon.Wished

/** Invented wines and an invented member. The first wine is the one in src/testFixtures/resources/answers. */
object Samples {
    /** Two pictures as Cellarion sends them: a bottle without what was behind it, and a photo as somebody took it. */
    const val CUT_OUT = "https://cellarion.example/api/uploads/thumbs/processed/cut-out.webp.webp"
    const val PHOTO = "https://cellarion.example/api/uploads/thumbs/originals/photo.jpg.webp"

    val member = Member(
        id = "6f1d2c3b4a5968778695a4b3c2d1e0f0",
        username = "anna",
        language = "en",
        currency = "EUR",
        ratingOutOf = 5,
        rights = Right.entries.toSet(),
    )

    val cellars = listOf(
        Cellar(CellarId("65f000000000000000000c01"), "Home"),
        Cellar(CellarId("65f000000000000000000c02"), "Summer house", isShared = true),
    )

    /** In the cellar, and much like [baroloCannubi]. */
    private val nebbioloAtHome = AtHome(
        wine("a06", "Langhe Nebbiolo", "Podere Finto", "Langhe", WineType.RED, "Italy", "Piedmont"),
        owned = Owned(bottles = 2, onOrder = 0, vintages = listOf(OwnedVintage(Vintage.Year(2021), 2, 0))),
        rated = Rated(outOf = 5, vintages = listOf(RatedVintage(Vintage.Year(2021), average = 4.5, count = 1))),
    )

    /** Owned, on order, rated, and close to the member's taste. */
    val baroloCannubi = known(
        wine("a01", "Barolo Cannubi", "Cantina Esempio", "Barolo", WineType.RED, "Italy", "Piedmont", CUT_OUT),
        page = "https://cellarion.example/wines/barolo-cannubi",
        owned = Owned(
            bottles = 3,
            onOrder = 1,
            vintages = listOf(
                OwnedVintage(Vintage.Year(2016), bottles = 2, onOrder = 0),
                OwnedVintage(Vintage.Year(2019), bottles = 1, onOrder = 1),
            ),
        ),
        rated = Rated(outOf = 5, vintages = listOf(RatedVintage(Vintage.Year(2016), average = 4.5, count = 2))),
        fit = Fit.CloserThan(85),
        similar = listOf(nebbioloAtHome),
    )

    /** The same producer's other wine: easy to mix up with the first. */
    val barolo = known(
        wine("a02", "Barolo", "Cantina Esempio", "Barolo", WineType.RED, "Italy", "Piedmont"),
        page = "https://cellarion.example/wines/barolo",
        fit = Fit.CloserThan(65),
        similar = listOf(AtHome(baroloCannubi.wine, checkNotNull(baroloCannubi.owned), baroloCannubi.rated), nebbioloAtHome),
    )

    /** Not owned and not rated, and not like the member's other wines. */
    val grandVin = known(
        wine("a03", "Grand Vin", "Château Exemple", "Pauillac", WineType.RED, "France", "Bordeaux", PHOTO),
        page = "https://cellarion.example/wines/grand-vin",
        fit = Fit.CloserThan(20),
    )

    /** Has no year on the label. */
    val cava = known(
        wine("a04", "Cava Brut", "Bodega Ejemplo", "Cava", WineType.SPARKLING, "Spain", null),
        page = null,
        owned = Owned(bottles = 1, onOrder = 0, vintages = listOf(OwnedVintage(Vintage.NonVintage, 1, 0))),
        fit = Fit.TooFewWines,
    )

    /** On the wishlist, and cannot be compared. */
    val riesling = known(
        wine("a05", "Riesling Trocken", "Weingut Beispiel", "Mosel", WineType.WHITE, "Germany", "Mosel"),
        page = "https://cellarion.example/wines/riesling-trocken",
        wished = Wished(onWishlist = true, vintages = listOf(Vintage.Year(2022))),
        fit = Fit.NotAvailable,
    )

    /** What the public page of [baroloCannubi] says: the one in src/testFixtures/resources/answers. */
    val aboutCannubi = AboutWine(
        grapes = listOf("Nebbiolo"),
        classification = "DOCG",
        description = "Roses, sour cherry and a little tar. Firm at first, and it opens in the glass.",
        style = "full-bodied, high tannin, high acidity, dry",
        isByAi = true,
        serveAt = 16..18,
    )

    val wines = listOf(baroloCannubi, barolo, grandVin, cava, riesling)

    /** The barcodes that are known, and their wines. */
    val barcodes = mapOf("4006381333931" to riesling)

    private fun wine(
        id: String,
        name: String,
        producer: String,
        appellation: String,
        type: WineType,
        country: String,
        region: String?,
        picture: String? = null,
    ) = Wine(WineId("65f000000000000000000$id"), name, producer, appellation, type, country, region, picture)

    /** What stands at this address: one of the drawn pictures in src/testFixtures/resources/pictures, or nothing. */
    fun pictureAt(address: String): ByteArray? =
        javaClass.getResource("/pictures/${address.substringAfterLast('/')}")?.readBytes()

    private fun known(
        wine: Wine,
        page: String?,
        owned: Owned = Owned(bottles = 0, onOrder = 0, vintages = emptyList()),
        rated: Rated = Rated(outOf = 5, vintages = emptyList()),
        wished: Wished = Wished(onWishlist = false, vintages = emptyList()),
        fit: Fit,
        similar: List<AtHome> = emptyList(),
    ) = WineCheck.Sure(wine, page, owned, rated, wished, fit, others = emptyList(), read = null, similar)
}
