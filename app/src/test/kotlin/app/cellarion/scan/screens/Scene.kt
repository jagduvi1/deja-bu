package app.cellarion.scan.screens

import androidx.annotation.StringRes
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import app.cellarion.addon.Failure
import app.cellarion.addon.Fit
import app.cellarion.addon.LabelRead
import app.cellarion.addon.Label
import app.cellarion.addon.Limit
import app.cellarion.addon.NewWine
import app.cellarion.addon.Owned
import app.cellarion.addon.OwnedVintage
import app.cellarion.addon.Rated
import app.cellarion.addon.RatedVintage
import app.cellarion.addon.Right
import app.cellarion.addon.ServerCheck
import app.cellarion.addon.Vintage
import app.cellarion.addon.Wine
import app.cellarion.addon.WineCheck
import app.cellarion.addon.WineId
import app.cellarion.addon.WineType
import app.cellarion.addon.Wished
import app.cellarion.addon.fake.Samples
import app.cellarion.ai.AiReply
import app.cellarion.ai.AiTrouble
import app.cellarion.ai.Provider
import app.cellarion.scan.Behaviour
import app.cellarion.scan.R
import app.cellarion.scan.Screen
import app.cellarion.scan.TestApp
import app.cellarion.scan.ai.AiCount
import app.cellarion.scan.ai.OwnAiModel
import app.cellarion.scan.ai.TestAi
import app.cellarion.scan.camera.CameraStatus
import app.cellarion.scan.connect.ConnectMessage
import app.cellarion.scan.connect.OwnServerForm
import app.cellarion.scan.find.WineCountry
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.awaitCancellation

private val everything = Right.entries.toSet()
private val askOnly = setOf(Right.IDENTITY, Right.WINE_MATCH)

/**
 * What there is to see in this app. [lead] takes the app there, [press] is what the member presses then, and [scrollTo]
 * are the words they look for after that.
 */
enum class Scene(
    val rights: Set<Right>? = everything,
    val mayUseCamera: Boolean = true,
    val isOwnServer: Boolean = false,
    @param:StringRes val press: Int? = null,
    val scrollTo: String? = null,
    /** The same, for words of the app itself: they are longer in one of the looks. */
    @param:StringRes val scrollToWords: Int? = null,
    /** The member's own AI, from before the app starts. */
    val ai: TestAi.() -> Unit = {},
    val lead: (TestApp) -> Unit = {},
) {
    CONNECT(rights = null),
    CONNECT_NO_ANSWER(rights = null, lead = { it.model.connect.say(ConnectMessage.NO_ANSWER) }),
    CONNECT_REMOVED_HERE(rights = null, lead = { it.model.connect.say(ConnectMessage.REMOVED_ONLY_HERE) }),
    CONNECT_OWN(rights = null, isOwnServer = true),
    CONNECT_KEY_LEFT(rights = null, ai = { isOn().count.value = AiCount("2026-12", 11, Samples.member.id) }),
    ASK_MISSING(rights = setOf(Right.IDENTITY)),

    OWN_SERVER(rights = null, lead = { it.model.askForServer() }),
    OWN_SERVER_PLAIN(rights = null, lead = { it.typeServer("http://192.168.1.10:8080") }),
    OWN_SERVER_WRONG(rights = null, lead = { it.typeServer("http://wine.example.com").toServer() }),
    OWN_SERVER_LOOKING(rights = null, lead = {
        it.found = { awaitCancellation() }
        it.typeServer("wine.example.com")
        it.model.connect.start(TestApp.OWN_SERVER)
    }),
    OWN_SERVER_TOO_OLD(rights = null, isOwnServer = true, lead = {
        it.found = { ServerCheck.AddOnUnknown }
        it.model.askForServer()
        it.model.connect.start()
    }),
    OWN_SERVER_ADD_ONS_OFF(rights = null, isOwnServer = true, lead = {
        it.found = { ServerCheck.AddOnsOff }
        it.model.askForServer()
        it.model.connect.start()
    }),
    OWN_SERVER_OTHER_ADDRESS(rights = null, isOwnServer = true, lead = {
        it.found = { ServerCheck.OtherAddress("http://localhost:3000") }
        it.model.askForServer()
        it.model.connect.start()
    }),

    CAMERA,
    CAMERA_SAME_BOTTLE(lead = {
        it.photoOf("WEINGUT NIEMAND", "SILVANER")
        it.model.photoOfTheSame()
    }),
    CAMERA_NO_TEXT(lead = { it.model.camera.takePhoto() }),
    CAMERA_ASKING(lead = {
        it.api.answersAfter = 60.seconds
        it.photoOf("Barolo")
    }),
    CAMERA_WAITS(lead = {
        it.cellarion.behave(Behaviour.NO_NETWORK)
        it.photoOf("Barolo")
    }),
    CAMERA_FAILED(lead = { it.failWith(Failure.LimitReached(Limit.THIS_NETWORK, seconds = 600)) }),
    CAMERA_LIMIT(lead = { it.failWith(Failure.LimitReached(Limit.CALLS_TODAY, seconds = null)) }),
    CAMERA_OWN_OFF(isOwnServer = true, lead = { it.failWith(Failure.AddOnsOff) }),
    CAMERA_NOT_ALLOWED(mayUseCamera = false),
    CAMERA_NO_LIGHT(lead = {
        it.reader.hasLight = false
        it.model.camera.switchLight(on = true)
    }),
    CAMERA_BUSY(lead = { it.reader.status.value = CameraStatus.BUSY }),
    CAMERA_NONE(lead = { it.reader.status.value = CameraStatus.NONE }),
    DEBUG_MENU(press = R.string.debug_menu),

    TYPE_NAME(lead = {
        it.model.typeName()
        (it.model.screen as Screen.TypeName).field.setTextAndPlaceCursorAtEnd("Barolo Cannubi")
    }),
    WHICH_TWO(lead = {
        it.model.typeName()
        it.model.ask.ask(Label(listOf("Cantina Esempio", "2016")))
    }),
    WHICH_FIVE(lead = {
        it.nextAnswer = WineCheck.NotSure(fiveWines, read = null)
        it.model.ask.ask(NewWine("Barolo", "Italy"))
    }),
    NOT_KNOWN(lead = { it.photoOf("WEINGUT NIEMAND", "SILVANER", "2021", "FRANKEN") }),
    NOT_KNOWN_OWN(isOwnServer = true, lead = { it.photoOf("WEINGUT NIEMAND", "SILVANER", "2021", "FRANKEN") }),
    DESCRIBE(lead = {
        it.photoOf("WEINGUT NIEMAND", "WEINGUT NIEMANO", "SILVANER", "2021", "SILVANFR", "FRANKEN")
        it.model.describe()
        (it.model.screen as Screen.Describe).form.run {
            lines.take(2).forEach(::tap)
            country = WineCountry.GERMANY
            type = WineType.WHITE
        }
    }),
    DESCRIBE_MISSING(lead = {
        it.photoOf("WEINGUT NIEMAND", "SILVANER")
        it.model.describe()
        (it.model.screen as Screen.Describe).form.toWine()
    }),

    DESCRIBE_COUNTRY(press = R.string.describe_country, lead = { it.model.describe() }),
    DESCRIBE_OTHER_COUNTRY(
        press = R.string.describe_country, scrollTo = "Belgium", lead = { it.model.describe() },
    ),

    WINE(lead = { it.openBarolo() }),
    WINE_PROBABLY(lead = { it.photoOf("Cantina Esempio", "2016") }),
    WINE_PROBABLY_FIVE(lead = {
        it.isAnswered(WineCheck.NotSure(listOf(Samples.grandVin.wine) + fiveWines.drop(1), read = null))
    }),
    WINE_LIKE_IT(scrollTo = "Langhe Nebbiolo", lead = { it.openBarolo() }),
    WINE_ABOUT(scrollTo = "DOCG", lead = { it.openBarolo() }),
    WINE_NEVER_HAD(lead = { it.photoOf("Grand Vin", "Château Exemple", "2015") }),
    WINE_ON_WISHLIST(lead = { it.photoOf("Riesling Trocken", "Weingut Beispiel", "2022") }),
    WINE_WITHOUT_YEAR(lead = { it.photoOf("Cava Brut", "Bodega Ejemplo") }),
    WINE_NEW(lead = { it.openSilvaner() }),
    WINE_NEW_WISHED(lead = {
        it.openSilvaner()
        it.wine().addToWishlist()
    }),
    PHOTO_TO_SEND(lead = {
        it.openSilvaner()
        it.wine().telling?.let(it.model::photoToSend)
    }),
    TELL_WITH_PHOTO(lead = { it.addPhotoOfSilvaner() }),
    TELL_WITH_PHOTO_LOST(lead = {
        it.addPhotoOfSilvaner()
        it.api.answersToLose = 1
        it.wine().telling?.tell()
    }),
    TELL_LOST(lead = {
        it.api.answersToLose = 1
        it.tellAboutSilvaner()
    }),
    TELL_NOT_ALLOWED(rights = everything - Right.WINE_TELL, lead = { it.tellAboutSilvaner() }),
    TELL_TOO_OLD(rights = everything - Right.WINE_TELL, isOwnServer = true, lead = {
        it.openSilvaner()
        it.api.failure = Failure.AddOnsOff
        it.wine().telling?.tell()
    }),
    TOLD(lead = { it.tellAboutSilvaner() }),
    WINE_LONG_NAME(lead = { it.isAnswered(longNameAndManyYears) }),
    WINE_WISHED(lead = {
        it.openBarolo()
        it.wine().addToWishlist()
    }),
    WINE_WISH_LOST(lead = {
        it.openBarolo()
        it.api.answersToLose = 1
        it.wine().addToWishlist()
    }),
    WINE_NOT_ALLOWED(rights = askOnly, lead = { it.openBarolo() }),

    YEAR(lead = {
        it.openBarolo()
        it.wine().askYear()
    }),
    SHEET(lead = { it.openSheet() }),
    SHEET_MISSING(lead = {
        it.openSheet()
        it.sheet().changePrice("a lot")
        it.sheet().add(null)
    }),
    SHEET_LOST(lead = {
        it.openSheet()
        it.api.answersToLose = 1
        it.addToHome()
    }),
    SHEET_DONE(lead = {
        it.openSheet()
        it.addToHome()
    }),
    SHEET_NO_CELLAR(lead = {
        it.api.cellars = emptyList()
        it.openSheet()
    }),

    SETTINGS(lead = { it.model.openSettings() }),
    SETTINGS_REMOVE(press = R.string.settings_remove, lead = { it.model.openSettings() }),
    SETTINGS_OWN(isOwnServer = true, lead = { it.model.openSettings() }),
    SETTINGS_REMOVE_OWN(isOwnServer = true, press = R.string.settings_remove, lead = { it.model.openSettings() }),
    SETTINGS_SOME(rights = askOnly, lead = { it.model.openSettings() }),
    SETTINGS_AI(ai = { isOn() }, lead = { it.model.openSettings() }),

    AI(lead = { it.openOwnAi() }),
    AI_MISSING(lead = { it.openOwnAi().tryIt() }),
    AI_PROVIDERS(press = R.string.change, lead = { it.openOwnAi().choose(Provider.OPENAI) }),
    AI_OWN(lead = {
        val form = it.openOwnAi()
        form.choose(Provider.OWN)
        form.address.setTextAndPlaceCursorAtEnd("http://192.168.1.10:11434")
        form.chooseModel("gemma4")
    }),
    AI_WRONG_KEY(ai = { reads = AiReply.Failed(AiTrouble.WRONG_KEY) }, lead = {
        it.openOwnAi().run {
            choose(Provider.GOOGLE)
            key.setTextAndPlaceCursorAtEnd("AIza-something")
            tryIt()
        }
    }),
    AI_WORKS(
        ai = {
            isOn(searchesWeb = true)
            count.value = AiCount("2026-12", 11)
        },
        lead = { it.openOwnAi().tryIt() },
    ),
    AI_MODELS(
        ai = {
            isOn(provider = Provider.OPENROUTER)
            offers = AiReply.Ok((1..40).map { number -> "maker/a-model-with-a-long-name-$number" })
        },
        lead = { it.openOwnAi().openModels() },
    ),
    CAMERA_AI(ai = { isOn().answersAfter = 60.seconds }, lead = { it.photoOf("WEINGUT NIEMAND") }),
    CAMERA_AI_TROUBLE(ai = { isOn().reads = AiReply.Failed(AiTrouble.NO_MONEY) }, lead = { it.photoOf() }),
    WHICH_AI_TROUBLE(
        ai = { isOn().reads = AiReply.Failed(AiTrouble.WRONG_KEY) },
        lead = { it.photoOf("Cantina Esempio", "2016") },
    ),
    WINE_FROM_AI(ai = { isOn() }, lead = { it.photoOf("WEINGUT NIEMAND") }),
    WINE_FROM_THE_WEB(ai = { isOn(searchesWeb = true) }, lead = { it.photoOf("WEINGUT NIEMAND") }),
    WINE_COST_OF_AI(
        ai = { isOn(searchesWeb = true) },
        scrollToWords = R.string.ai_cost,
        lead = { it.photoOf("WEINGUT NIEMAND") },
    ),
    WINE_FROM_OWN_AI(ai = { isOn(provider = Provider.OWN) }, lead = { it.photoOf("WEINGUT NIEMAND") }),
    WINE_AI_SEARCHES(ai = { isOn(searchesWeb = true) }, lead = {
        it.photoOf("Cantina Esempio")
        it.ai.answersAfter = 60.seconds
        it.model.noneOfThese((it.model.screen as Screen.OneWine).doubt?.asked)
    }),
}

private fun TestApp.openOwnAi(): OwnAiModel {
    model.openOwnAi()
    return (model.screen as Screen.OwnAi).model
}

private fun TestApp.typeServer(address: String): OwnServerForm {
    model.askForServer()
    return (model.screen as Screen.OwnServer).form.also { it.address.setTextAndPlaceCursorAtEnd(address) }
}

private fun TestApp.isAnswered(answer: WineCheck) {
    nextAnswer = answer
    photoOf("Barolo")
}

private fun TestApp.failWith(why: Failure) {
    api.failure = why
    photoOf("Barolo")
}

private fun TestApp.openBarolo() = photoOf("Barolo Cannubi", "Cantina Esempio", "2019")

private fun TestApp.openSilvaner() =
    model.ask.ask(NewWine("Silvaner", "Germany", "Weingut Niemand", type = WineType.WHITE))

private fun TestApp.tellAboutSilvaner() {
    openSilvaner()
    wine().telling?.tell()
}

private fun TestApp.addPhotoOfSilvaner() {
    openSilvaner()
    wine().telling?.let(model::photoToSend)
    model.takePhoto()
}

private fun TestApp.wine() = (model.screen as Screen.OneWine).model

private fun TestApp.sheet() = checkNotNull(wine().sheet)

private fun TestApp.openSheet() {
    openBarolo()
    wine().openSheet()
}

private fun TestApp.addToHome() {
    sheet().choose(Samples.cellars[0])
    sheet().changePrice("48,50")
    sheet().add(Vintage.Year(2019))
}

private fun wine(
    number: Int,
    name: String,
    producer: String,
    place: String,
    region: String,
    country: String,
    picture: String? = null,
) = Wine(WineId("w$number"), name, producer, place, WineType.RED, country, region, picture)

/** The server names a picture, and it does not come. */
private const val NO_PICTURE = "https://cellarion.example/api/uploads/gone.webp"

private val fiveWines = listOf(
    wine(1, "Barolo Cannubi", "Cantina Esempio", "Barolo", "Piedmont", "Italy", NO_PICTURE),
    wine(2, "Barolo", "Cantina Esempio", "Barolo", "Piedmont", "Italy"),
    wine(3, "Barolo Riserva Bricco dell'Esempio", "Cantina Esempio", "Barolo", "Piedmont", "Italy", Samples.PHOTO),
    wine(4, "Barbera d'Alba Superiore", "Cantina Esempio", "Barbera d'Alba", "Piedmont", "Italy", Samples.CUT_OUT),
    wine(5, "Langhe Nebbiolo", "Cantina Esempio", "Langhe", "Piedmont", "Italy"),
)

/** The most that a screen has to hold. */
private val longNameAndManyYears = Samples.baroloCannubi.copy(
    wine = wine(
        6, "Domaine de l'Exemple Vieilles Vignes Cuvée Marguerite Réserve de la Famille",
        "Société Civile du Domaine de l'Exemple et Fils", "Gevrey-Chambertin Premier Cru", "Burgundy", "France",
        Samples.PHOTO,
    ),
    owned = Owned(
        bottles = 131,
        onOrder = 12,
        vintages = (2005..2014).map { OwnedVintage(Vintage.Year(it), bottles = 13, onOrder = 0) } +
            OwnedVintage(Vintage.Unknown, bottles = 1, onOrder = 12),
    ),
    rated = Rated(outOf = 100, vintages = listOf(RatedVintage(Vintage.NonVintage, average = 92.5, count = 11))),
    wished = Wished(onWishlist = true, vintages = (2005..2014).map { Vintage.Year(it) }),
    fit = Fit.CloserThan(50),
    read = LabelRead(byBarcode = false, vintage = Vintage.Year(2018)),
)
