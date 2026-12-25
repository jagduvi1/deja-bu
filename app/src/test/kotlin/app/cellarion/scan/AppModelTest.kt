package app.cellarion.scan

import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.lifecycle.ViewModelStore
import app.cellarion.addon.ConnectAttempt
import app.cellarion.addon.Failure
import app.cellarion.addon.Fit
import app.cellarion.addon.KnownWine
import app.cellarion.addon.Label
import app.cellarion.addon.LabelRead
import app.cellarion.addon.NewWine
import app.cellarion.addon.Right
import app.cellarion.addon.Secret
import app.cellarion.addon.Vintage
import app.cellarion.addon.WineCheck
import app.cellarion.addon.WineId
import app.cellarion.addon.fake.Samples
import app.cellarion.scan.ai.AiCount
import app.cellarion.scan.camera.Hint
import app.cellarion.scan.connect.ConnectMessage
import app.cellarion.scan.connect.ConnectState
import app.cellarion.scan.find.Asking
import app.cellarion.scan.find.WineCountry
import app.cellarion.scan.wine.AddState
import app.cellarion.scan.wine.ShownWine
import app.cellarion.scan.wine.TellModel
import app.cellarion.scan.wine.WineModel
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import org.junit.Rule

/** The ways through the app, from screen to screen. */
class AppModelTest {
    @get:Rule
    val mainThread = MainThreadRule()

    private val app = TestApp()
    private val model get() = app.model

    // ---- To a wine

    @Test
    fun `a label that Cellarion is sure about opens the wine, with the year that was read`() {
        app.photoOf("Barolo Cannubi", "Cantina Esempio", "2019")
        assertEquals(Samples.baroloCannubi.wine, wine().known().wine)
        assertEquals(Vintage.Year(2019), wine().year)
    }

    @Test
    fun `a label that fits two wines opens the likeliest, with the other one a tap away and the year that was read`() {
        app.photoOf("Cantina Esempio", "2016")
        assertEquals(Samples.baroloCannubi, wine().known())
        assertEquals(Vintage.Year(2016), wine().year)
        assertEquals(listOf(Samples.barolo.wine), doubt()?.others)

        model.itIs(Samples.barolo.wine)
        assertEquals(Samples.barolo.wine, wine().known().wine)
        assertEquals(Vintage.Year(2016), wine().year)
        assertNull(doubt(), "the member has said it")
        model.back()
        assertEquals(Samples.baroloCannubi.wine, wine().known().wine)
        model.back()
        assertEquals(Screen.Camera, model.screen)
    }

    @Test
    fun `when the likeliest wine does not come, the member can still choose`() {
        app.photoOf("Weingut Niemand")
        model.back()
        app.nextAnswer = WineCheck.NotSure(listOf(Samples.grandVin.wine.copy(id = WineId("gone")), Samples.barolo.wine), read = null)
        app.photoOf("Something")
        assertEquals(2, assertIs<Screen.WhichWine>(model.screen).wines.size)
        assertEquals(Asking.No, model.ask.state)
        model.itIs(Samples.barolo.wine)
        assertEquals(Samples.barolo.wine, wine().known().wine)
    }

    /** It would come back without the "probably". */
    @Test
    fun `a wine that was only guessed is not kept for when Android closes the app`() {
        app.photoOf("Cantina Esempio", "2016")
        assertEquals(Screen.Camera, TestApp(saved = app.saved).model.screen)
    }

    @Test
    fun `what the wine is like comes after the rest, and nothing is said when it does not`() {
        app.photoOf("Barolo Cannubi", "Cantina Esempio")
        assertEquals(Samples.aboutCannubi, wine().about)
        model.back()
        app.photoOf("Riesling Trocken", "Weingut Beispiel")
        assertNull(wine().about)
    }

    @Test
    fun `none of these leads to other ways, and not to a dead end`() {
        app.photoOf("Cantina Esempio")
        model.noneOfThese(doubt()?.asked)
        assertTrue(assertIs<Screen.NotFound>(model.screen).hadCandidates)
    }

    @Test
    fun `not this wine shows the others that came with a label`() {
        app.photoOf("Barolo Cannubi", "Cantina Esempio")
        model.notThisWine(wine().wine)
        assertEquals(listOf(Samples.barolo.wine), assertIs<Screen.WhichWine>(model.screen).wines)
    }

    @Test
    fun `not this wine goes back to the list it came from`() {
        model.ask.ask(NewWine("Barolo", "Italy"))
        val list = model.screen
        model.ask.ask(KnownWine(Samples.barolo.wine.id))
        model.notThisWine(wine().wine)
        assertEquals(list, model.screen)
    }

    @Test
    fun `not this wine without any others leads to other ways`() {
        app.photoOf("Riesling Trocken", "Weingut Beispiel")
        model.notThisWine(wine().wine)
        assertIs<Screen.NotFound>(model.screen)
    }

    @Test
    fun `an unknown barcode stays on the camera and asks for a photo`() {
        model.ask.ask(Label(emptyList(), "3012345678900"))
        assertEquals(Screen.Camera, model.screen)
        assertEquals(Hint.BARCODE_UNKNOWN, model.camera.hint)
    }

    @Test
    fun `going back stops the question that is open`() {
        app.cellarion.hasNetwork.value = false
        app.api.failure = Failure.NoNetwork
        model.typeName()
        model.ask.ask(Label(listOf("Barolo")))
        model.back()
        assertEquals(Asking.No, model.ask.state)
        assertEquals(Screen.Camera, model.screen)
    }

    @Test
    fun `a member who leaves the camera while a photo is read stays where they went`() {
        app.reader.readsAfter = 2.seconds
        app.photoOf("Barolo Cannubi", "Cantina Esempio")
        model.typeName()
        mainThread.waits(5.seconds)
        assertIs<Screen.TypeName>(model.screen)
        assertTrue(app.api.questions.isEmpty())
    }

    @Test
    fun `back while a label is read stops it and stays on the camera, and the next one leaves`() {
        app.reader.readsAfter = 2.seconds
        app.photoOf("Barolo Cannubi", "Cantina Esempio")
        assertTrue(model.canGoBack)
        model.back()
        assertEquals(Screen.Camera, model.screen)
        assertFalse(model.camera.isReading)
        assertFalse(model.canGoBack, "Android takes the next one, and closes the app")
        mainThread.waits(5.seconds)
        assertEquals(Screen.Camera, model.screen)
        assertTrue(app.api.questions.isEmpty())
    }

    @Test
    fun `back while Cellarion is asked about a label stays on the camera too`() {
        app.api.answersAfter = 2.seconds
        app.photoOf("Barolo Cannubi", "Cantina Esempio")
        assertTrue(model.canGoBack)
        model.back()
        assertEquals(Asking.No, model.ask.state)
        assertFalse(model.canGoBack)
        mainThread.waits(5.seconds)
        assertEquals(Screen.Camera, model.screen)
    }

    // ---- Another photo of the same bottle

    @Test
    fun `another photo of the same bottle is sent together with the first`() {
        notFoundAndAgain("Weingut Nieman")
        assertEquals(Hint.SAME_LABEL, model.camera.hint)
        app.photoOf("Silvaner")
        assertEquals(Label(listOf("Silvaner", "Weingut Nieman")), app.api.questions.last())
    }

    @Test
    fun `both readings of a line go to Cellarion, and one of them can be tapped`() {
        notFoundAndAgain("Weingut Nieman", "Weingut Niemand")
        app.photoOf("Weingut Miemand", "Silvaner")
        val sent = listOf("Weingut Miemand", "Weingut Nieman", "Silvaner", "Weingut Niemand")
        assertEquals(Label(sent), app.api.questions.last())
        assertEquals(listOf("Weingut Miemand", "Silvaner"), linesToDescribe())
    }

    @Test
    fun `back from the camera leads to the other ways, with the lines that were read`() {
        val notFound = notFoundAndAgain("Weingut Niemand")
        assertTrue(model.hasScreenBelow)
        model.back()
        assertEquals(notFound, model.screen)
        assertEquals(listOf("Weingut Niemand"), linesToDescribe())
    }

    /** On the first camera it stays, because there is nothing to go back to. */
    @Test
    fun `back while a second photo is read or asked about stops that and leads to the other ways at once`() {
        val notFound = notFoundAndAgain("Weingut Nieman")
        app.reader.readsAfter = 2.seconds
        app.photoOf("Silvaner")
        model.back()
        assertEquals(notFound, model.screen)
        assertFalse(model.camera.isReading)

        app.reader.readsAfter = 0.seconds
        app.api.answersAfter = 2.seconds
        model.photoOfTheSame()
        app.photoOf("Silvaner")
        assertEquals(Asking.Now(isSlow = false), model.ask.state)
        model.back()
        assertEquals(notFound, model.screen)
        assertEquals(Asking.No, model.ask.state)

        mainThread.waits(5.seconds)
        assertEquals(notFound, model.screen)
        model.photoOfTheSame()
        app.photoOf("Silvaner")
        mainThread.waits(5.seconds)
        assertEquals(Label(listOf("Silvaner", "Weingut Nieman")), app.api.questions.last())
    }

    @Test
    fun `however many photos it took, one back leads to the first camera and another bottle`() {
        repeat(10) { notFoundAndAgain("Weingut Nieman $it") }
        app.photoOf("Barolo Cannubi", "Cantina Esempio")
        assertEquals(Samples.baroloCannubi.wine, wine().known().wine)

        model.back()
        assertEquals(Screen.Camera, model.screen)
        assertFalse(model.hasScreenBelow)
        assertEquals(Hint.POINT, model.camera.hint)
        app.photoOf("Silvaner")
        assertEquals(Label(listOf("Silvaner")), app.api.questions.last())
    }

    @Test
    fun `a barcode in the second picture forgets nothing that was read before`() {
        val notFound = notFoundAndAgain("Weingut Niemand", "2019")
        model.ask.ask(Label(emptyList(), "3012345678900"))
        assertEquals(Hint.BARCODE_UNKNOWN, model.camera.hint)
        model.back()
        assertEquals(notFound, model.screen)
        assertEquals(listOf("Weingut Niemand"), linesToDescribe())

        model.back()
        model.photoOfTheSame()
        model.ask.ask(Label(emptyList(), KNOWN_BARCODE))
        assertEquals(Vintage.Year(2019), wine().year)
        model.back()
        model.ask.ask(Label(emptyList(), KNOWN_BARCODE))
        assertNull(wine().year, "This is another bottle")
    }

    @Test
    fun `settings on top of the second camera turn off the light, and lead back to the same bottle`() {
        notFoundAndAgain("Weingut Nieman")
        model.camera.switchLight(on = true)
        model.openSettings()
        assertFalse(model.camera.isLightOn.value)
        app.connect()
        assertEquals(Screen.Settings, model.screen)

        model.back()
        assertTrue(model.hasScreenBelow)
        assertEquals(Hint.SAME_LABEL, model.camera.hint)
        app.photoOf("Silvaner")
        assertEquals(Label(listOf("Silvaner", "Weingut Nieman")), app.api.questions.last())
    }

    @Test
    fun `a typed name forgets nothing that was read on the same bottle`() {
        notFoundAndAgain("Weingut Nieman", "2019")
        typeNameOf("Silvaner Nimand")
        assertIs<Screen.NotFound>(model.screen)
        assertEquals(listOf("Silvaner Nimand", "Weingut Nieman"), linesToDescribe())

        model.back()
        model.photoOfTheSame()
        app.photoOf("Franken")
        val sent = listOf("Franken", "Silvaner Nimand", "Weingut Nieman", "2019")
        assertEquals(Label(sent), app.api.questions.last())

        typeNameOf("Barolo")
        model.ask.ask(KnownWine(Samples.barolo.wine.id))
        assertEquals(Vintage.Year(2019), wine().year)
    }

    @Test
    fun `a year among the typed words counts more than the one that was read`() {
        notFoundAndAgain("Weingut Nieman", "2019")
        app.nextAnswer = Samples.barolo.copy(read = LabelRead(byBarcode = false, vintage = Vintage.Year(2016)))
        typeNameOf("Barolo 2016")
        assertEquals(Vintage.Year(2016), wine().year)
    }

    @Test
    fun `back from a wine that was typed at the second camera leads to the first one, for another bottle`() {
        val anotherBottle = listOf(
            Label(listOf("Riesling Trocken", "Weingut Beispiel")),
            Label(emptyList(), KNOWN_BARCODE),
        )
        for (seen in anotherBottle) {
            notFoundAndAgain("Weingut Nieman", "2019")
            typeNameOf("Barolo Cannubi")
            model.ask.ask(KnownWine(Samples.baroloCannubi.wine.id))
            model.back()
            assertIs<Screen.WhichWine>(model.screen)
            model.back()
            assertIs<Screen.TypeName>(model.screen)
            model.back()
            assertEquals(Screen.Camera, model.screen)
            assertFalse(model.hasScreenBelow)
            assertEquals(Hint.POINT, model.camera.hint)

            if (seen.barcode == null) app.photoOf(*seen.lines.toTypedArray()) else model.ask.ask(seen)
            assertEquals(seen, app.api.questions.last())
            assertNull(wine().year)
            model.back()
        }
    }

    @Test
    fun `another name on the same page can be of another bottle, and gets nothing of this one`() {
        notFoundAndAgain("Weingut Nieman", "2019")
        typeNameOf("Barolo Cannubi")
        model.back()
        model.ask.ask(Label(listOf("Riesling Trocken")))
        model.ask.ask(KnownWine(Samples.riesling.wine.id))
        assertNull(wine().year)
    }

    @Test
    fun `however many names were typed, back leads to the last one and then to the first camera`() {
        repeat(5) {
            notFoundAndAgain("Weingut Nieman")
            typeNameOf("Silvaner Nimand")
        }
        val typed = List(2) {
            model.back()
            model.screen
        }
        assertIs<Screen.TypeName>(typed.first())
        assertEquals(Screen.Camera, typed.last())
        assertFalse(model.canGoBack)
    }

    @Test
    fun `when the app may not ask any more, nothing is left below the screen that says so`() {
        for ((why, screen) in listOf(
            Failure.RightMissing(Right.WINE_MATCH) to Screen.AskMissing,
            Failure.ConnectionEnded to Screen.Connect,
        )) {
            notFoundAndAgain("Weingut Nieman")
            app.api.failure = why
            app.photoOf("Silvaner")
            assertEquals(screen, model.screen)
            assertFalse(model.canGoBack)

            app.api.failure = null
            app.connect()
            assertEquals(Screen.Camera, model.screen)
            assertFalse(model.hasScreenBelow)
            assertEquals(Hint.POINT, model.camera.hint)
        }
    }

    /** The member takes a photo, Cellarion does not know the wine, and they press "Take a photo" there. */
    private fun notFoundAndAgain(vararg lines: String): Screen {
        app.photoOf(*lines)
        val notFound = assertIs<Screen.NotFound>(model.screen)
        model.photoOfTheSame()
        assertEquals(Screen.Camera, model.screen)
        return notFound
    }

    private fun typeNameOf(wine: String) {
        model.typeName()
        model.ask.ask(Label(listOf(wine)))
    }

    private fun linesToDescribe(): List<String> {
        model.describe()
        return assertIs<Screen.Describe>(model.screen).form.lines
    }

    // ---- A wine that Cellarion does not know

    @Test
    fun `a described wine is compared, and can go on the wishlist`() {
        describeUnknownWine()
        val shown = assertIs<ShownWine.New>(wine().wine)
        assertEquals("Italy", shown.wine.country)

        wine().addToWishlist()
        assertTrue(assertIs<AddState.Done>(wine().wish).wine!!.waitsForCheck)
    }

    @Test
    fun `a described wine that is close to a known one asks first`() {
        model.ask.ask(NewWine("Barolo", "Italy"))
        val list = assertIs<Screen.WhichWine>(model.screen)

        model.noneOfThese(list.asked)
        assertTrue(assertIs<NewWine>(app.api.questions.last()).noneOfTheCandidates)
        assertIs<ShownWine.New>(wine().wine)
    }

    @Test
    fun `saying more about a wine goes back to what was already said`() {
        describeUnknownWine()
        model.describeMore()
        assertEquals("Niemand", assertIs<Screen.Describe>(model.screen).form.name)
    }

    @Test
    fun `wines that come close to a wish are shown on the page of that wine, and nowhere else`() {
        app.photoOf("Weingut Niemand")
        model.describe()
        app.nextAnswer = WineCheck.NotKnown(Fit.TypeNeeded, read = null)
        app.api.answersAfter = 4.seconds
        val barolo = NewWine("Barolo", "Italy")
        model.ask.ask(barolo)
        wine().addToWishlist()
        model.back()
        model.back()
        model.photoOfTheSame()
        mainThread.waits(5.seconds)
        assertEquals(Screen.Camera, model.screen)

        model.back()
        model.describe()
        model.ask.ask(barolo)
        wine().addToWishlist()
        mainThread.waits(5.seconds)
        val close = assertIs<Screen.WhichWine>(model.screen)
        assertEquals(listOf(Samples.barolo.wine), close.wines)
        model.noneOfThese(close.asked)
        assertIs<ShownWine.New>(wine().wine)
        model.describeMore()
        assertIs<Screen.Describe>(model.screen)
    }

    @Test
    fun `a wine that is told and known after all opens as every known wine does`() {
        showAsUnknown(NewWine("Barolo", "Italy", producer = "Cantina Esempio"))
        wine().telling!!.tell()
        assertEquals(Samples.barolo.wine, wine().known().wine)
    }

    @Test
    fun `wines that come close to a tip are shown, and after none of these it can be told`() {
        showAsUnknown(NewWine("Barolo", "Italy", producer = "Somebody else"))
        wine().telling!!.tell()
        val list = assertIs<Screen.WhichWine>(model.screen)
        assertEquals(listOf(Samples.barolo.wine), list.wines)

        model.noneOfThese(list.asked)
        wine().telling!!.tell()
        assertTrue(app.api.tips.single().wine.noneOfTheCandidates)
    }

    @Test
    fun `the answer to a tip leads nowhere when the member has left the wine`() {
        showAsUnknown(NewWine("Barolo", "Italy", producer = "Cantina Esempio"))
        app.api.answersAfter = 2.seconds
        wine().telling!!.tell()
        model.back()
        mainThread.waits(5.seconds)
        assertEquals(Screen.Camera, model.screen)
        assertEquals(Asking.No, model.ask.state)
    }

    @Test
    fun `a photo is taken for one wine, and is gone when it is sent`() {
        val telling = tellWithPhoto()
        assertEquals(app.reader.photo, telling.photo)
        telling.tell()
        assertEquals(app.reader.photo, app.api.tips.single().photo)
        assertNull(telling.photo)
    }

    @Test
    fun `without an answer the photo is kept for another try, and that tells nothing twice`() {
        val telling = tellWithPhoto()
        app.api.answersToLose = 1
        telling.tell()
        assertEquals(app.reader.photo, telling.photo)
        telling.tell()
        assertEquals(AddState.Done(wine = null), telling.state)
        assertEquals(1, app.api.tips.size)
    }

    @Test
    fun `back from the camera adds no photo, also when it is just being taken`() {
        describeUnknownWine()
        val telling = wine().telling!!
        app.reader.readsAfter = 2.seconds
        model.photoToSend(telling)
        assertEquals(Hint.TO_SEND, model.camera.hint)
        model.takePhoto()
        model.back()
        mainThread.waits(5.seconds)
        assertEquals(telling, wine().telling)
        assertNull(telling.photo)
    }

    @Test
    fun `the photo of one wine does not go along with the next`() {
        tellWithPhoto()
        model.describeMore()
        model.ask.ask(NewWine("Another", "Italy"))
        assertNull(wine().telling!!.photo)
    }

    private fun tellWithPhoto(): TellModel {
        describeUnknownWine()
        val telling = wine().telling!!
        model.photoToSend(telling)
        model.takePhoto()
        assertEquals(telling, wine().telling, "the wine is on the screen again")
        return telling
    }

    /** Between a wine check and what is done then, Cellarion can learn a wine. */
    private fun showAsUnknown(wine: NewWine) {
        app.nextAnswer = WineCheck.NotKnown(Fit.TypeNeeded, read = null)
        model.ask.ask(wine)
        app.nextAnswer = null
    }

    private fun describeUnknownWine() {
        app.photoOf("Weingut Niemand")
        model.describe()
        val form = assertIs<Screen.Describe>(model.screen).form
        assertEquals(listOf("Weingut Niemand"), form.lines)
        form.name = "Niemand"
        form.country = WineCountry.ITALY
        model.ask.ask(form.toWine()!!)
    }

    // ---- Android closes the app in the background

    @Test
    fun `an app that Android closed comes back to the wine and its year`() {
        app.photoOf("Barolo Cannubi", "Cantina Esempio")
        wine().changeYear(Vintage.Year(2016))

        val again = TestApp(saved = app.saved)
        assertEquals(Samples.baroloCannubi.wine, assertIs<Screen.OneWine>(again.model.screen).model.known().wine)
        assertEquals(Vintage.Year(2016), assertIs<Screen.OneWine>(again.model.screen).model.year)
    }

    @Test
    fun `an app that Android closed on the camera comes back to the camera`() {
        app.photoOf("Barolo Cannubi", "Cantina Esempio")
        model.back()
        assertEquals(Screen.Camera, TestApp(saved = app.saved).model.screen)
    }

    @Test
    fun `the year of the wine from before is not the year of the next bottle`() {
        app.photoOf("Barolo Cannubi", "Cantina Esempio", "2019")
        val again = TestApp(saved = app.saved)
        again.api.answersAfter = 2.seconds
        assertEquals(Asking.Now(isSlow = false), again.model.ask.state)
        again.model.ask.cancel()
        again.model.ask.ask(Label(emptyList(), KNOWN_BARCODE))
        mainThread.waits(5.seconds)
        assertNull(assertIs<Screen.OneWine>(again.model.screen).model.year)
    }

    // ---- The connection

    @Test
    fun `connecting leads to the camera`() {
        val new = TestApp(rights = null)
        assertEquals(Screen.Connect, new.model.screen)
        new.connect()
        assertEquals(Screen.Camera, new.model.screen)
        assertEquals("anna", new.model.account.remembered?.username)
    }

    @Test
    fun `without the right to ask the app says what is missing, and connecting again repairs it`() {
        val new = TestApp(rights = setOf(Right.IDENTITY, Right.WISHLIST_ADD))
        assertEquals(Screen.AskMissing, new.model.screen)
        new.connect()
        assertEquals(Screen.Camera, new.model.screen)
    }

    @Test
    fun `allowing more keeps the wine on the screen`() {
        val new = TestApp(rights = setOf(Right.IDENTITY, Right.WINE_MATCH))
        new.photoOf("Barolo Cannubi", "Cantina Esempio")
        val before = new.model.screen
        new.connect()
        assertEquals(before, new.model.screen)
        assertTrue(Right.BOTTLES_ADD in new.model.account.rights)
    }

    @Test
    fun `what became of the last try is not said again on the next screen`() {
        model.openSettings()
        model.connect.start()
        model.connect.pageIsOpen(true)
        model.connect.backWithoutAnswer()
        assertEquals(ConnectState.Ready(ConnectMessage.NO_ANSWER), model.connect.state)
        model.back()
        assertEquals(ConnectState.Ready(), model.connect.state)
    }

    @Test
    fun `any call can find out that the connection has ended, and then only the member's AI key is left on the phone`() {
        assertEquals("anna", model.account.remembered?.username)
        app.api.failure = Failure.ConnectionEnded
        app.photoOf("Barolo")
        assertEquals(Screen.Connect, model.screen)
        assertEquals(ConnectState.Ready(ConnectMessage.ENDED), model.connect.state)
        assertNull(model.account.remembered)
        assertEquals(Asking.No, model.ask.state)
    }

    @Test
    fun `the AI key is there again for the member who gave it, and gone when somebody else connects the app`() {
        for (isSame in listOf(true, false)) {
            val app = TestApp()
            app.ai.isOn()
            assertTrue(app.model.ai.isOn)
            app.endConnection()
            assertTrue(app.model.ai.hasKey)
            assertFalse(app.model.ai.isOn, "nobody is connected")

            if (!isSame) app.api.member = ben
            app.connect()
            assertEquals(isSame, app.model.ai.isOn)
            assertEquals(isSame, app.ai.settings.value != null)
        }
    }

    @Test
    fun `an app that opens without a connection keeps the AI key for its member, and they can remove it there`() {
        val app = TestApp(rights = null)
        app.ai.isOn().count.value = AiCount("2026-12", 3, Samples.member.id)
        assertEquals(Screen.Connect, app.model.screen)
        assertTrue(app.model.ai.hasKey)
        assertFalse(app.model.ai.isOn)
        app.model.removeKeptKey()
        assertFalse(app.model.ai.hasKey)
        assertNull(app.ai.settings.value)
    }

    @Test
    fun `as long as Cellarion has not said who connected, the AI key of somebody before is neither used nor shown`() {
        val app = TestApp()
        app.ai.isOn()
        app.model
        app.endConnection()
        app.api.member = ben
        app.whoIsItFails = Failure.NoAnswer
        app.connect()
        assertEquals(Screen.Camera, app.model.screen)
        assertNull(app.model.ai.settings)
        app.photoOf("WEINGUT NIEMAND")
        assertTrue(app.ai.photos.isEmpty())

        // The app was closed in between.
        val again = app.openedAgain()
        assertTrue(again.model.ai.hasKey)
        assertFalse(again.model.ai.isOn)
        again.whoIsItFails = null
        again.photoOf("WEINGUT NIEMAND")
        assertTrue(again.ai.photos.isEmpty())
        assertNull(again.ai.settings.value, "the next answer said who it is")
    }

    @Test
    fun `an AI key that is given before Cellarion has said who connected is theirs`() {
        val app = TestApp()
        app.ai.isOn().count.value = AiCount("2026-12", 9, "somebody before")
        app.whoIsItFails = Failure.NoAnswer
        app.model.openOwnAi()
        val form = assertIs<Screen.OwnAi>(app.model.screen).model
        assertTrue(form.isTypingKey)
        assertEquals("", form.keyEnd)
        form.key.setTextAndPlaceCursorAtEnd("sk-ant-new-key-1234")
        form.tryIt()
        assertTrue(app.model.ai.isOn)
        assertEquals(0, app.model.ai.labelsThisMonth, "what the one before has read is not theirs")

        app.whoIsItFails = null
        val again = app.openedAgain()
        assertEquals("sk-ant-new-key-1234", again.model.ai.settings?.key?.value)
        assertEquals(Samples.member.id, again.ai.count.value?.member)
    }

    @Test
    fun `without a network the AI key is there for the member of last time`() {
        val app = TestApp()
        app.ai.isOn()
        app.model
        val again = app.openedAgain()
        again.whoIsItFails = Failure.NoNetwork
        assertTrue(again.model.ai.isOn)
    }

    @Test
    fun `an AI key goes with its connection when nobody ever heard whose it is`() {
        val app = TestApp()
        app.ai.isOn()
        app.whoIsItFails = Failure.NoAnswer
        assertTrue(app.model.ai.isOn)
        app.endConnection()
        assertNull(app.ai.settings.value)
    }

    private val ben = Samples.member.copy(id = "somebody else", username = "ben")

    private fun TestApp.endConnection() {
        api.failure = Failure.ConnectionEnded
        photoOf("Barolo")
        assertEquals(Screen.Connect, model.screen)
        api.failure = null
    }

    /** The same phone, with what is kept on it. */
    private fun TestApp.openedAgain(): TestApp {
        val before = this
        return TestApp(rights = null, cellarion = cellarion).apply {
            ai.settings.value = before.ai.settings.value
            ai.count.value = before.ai.count.value
            whoIsItFails = before.whoIsItFails
        }
    }

    @Test
    fun `a right that was taken away in Cellarion is noticed`() {
        app.photoOf("Barolo Cannubi", "Cantina Esempio")
        app.api.failure = Failure.RightMissing(Right.WISHLIST_ADD)
        wine().addToWishlist()
        assertTrue(Right.WISHLIST_ADD !in model.account.rights)

        app.api.failure = Failure.RightMissing(Right.WINE_MATCH)
        model.ask.ask(Label(listOf("Barolo")))
        assertEquals(Screen.AskMissing, model.screen)
    }

    @Test
    fun `an attempt that nobody finished is deleted for a member who is connected, too`() {
        app.cellarion.attempts.value = ConnectAttempt(Secret("verifier"), Secret("state"), startedAt = 0)
        assertEquals(Screen.Camera, model.screen)
        assertNull(app.cellarion.attempts.value)
    }

    /** What the member allowed comes again from Cellarion a moment after the app has opened. */
    @Test
    fun `a member who presses Connect at once is not stopped by news about their rights`() {
        val new = TestApp(rights = setOf(Right.IDENTITY))
        new.api.answersAfter = 2.seconds
        assertEquals(Screen.AskMissing, new.model.screen)
        new.model.connect.start()
        val opening = assertIs<ConnectState.OpenPage>(new.model.connect.state)
        mainThread.waits(5.seconds)
        assertEquals(opening, new.model.connect.state)
    }

    @Test
    fun `connecting to an own server leads to the camera as well`() {
        val new = TestApp(rights = null)
        new.model.askForServer()
        new.model.connect.start(TestApp.OWN_SERVER)
        val page = assertIs<ConnectState.OpenPage>(new.model.connect.state).page
        new.model.connect.backWith(new.other.allow(page, Right.entries.toSet()))
        assertEquals(Screen.Camera, new.model.screen)
        assertEquals(false, new.model.canGoBack)
        assertTrue(new.model.servers.isOwn)
    }

    @Test
    fun `removing the connection forgets the own server, unless the member keeps it`() {
        val forgetting = TestApp(isOwnServer = true)
        forgetting.model.removeConnection(keepServer = false)
        assertNull(forgetting.ownServer.value)
        assertEquals(false, forgetting.model.servers.isOwn)

        val keeping = TestApp(isOwnServer = true)
        keeping.model.removeConnection(keepServer = true)
        assertNull(keeping.cellarion.keys.value)
        assertEquals(TestApp.OWN_SERVER, keeping.ownServer.value)
        assertEquals(Screen.Connect, keeping.model.screen)
    }

    @Test
    fun `an own server is still there when the connection ended by itself`() {
        val own = TestApp(isOwnServer = true)
        own.api.failure = Failure.ConnectionEnded
        own.photoOf("Barolo")
        assertEquals(Screen.Connect, own.model.screen)
        assertTrue(own.model.servers.isOwn)

        own.model.useUsualServer()
        assertEquals(false, own.model.servers.isOwn)
        assertNull(own.ownServer.value)
    }

    @Test
    fun `everything of the member is deleted, also when the app is closed while Cellarion is told`() {
        assertEquals("anna", model.account.remembered?.username)
        app.api.answersAfter = 5.seconds
        model.removeConnection(keepServer = false)
        assertTrue(model.isRemoving)
        ViewModelStore().run {
            put("app", model)
            clear()
        }
        mainThread.waits(6.seconds)
        assertNull(app.cellarion.keys.value)
        assertNull(app.cellarion.remembered.value)
    }

    @Test
    fun `removing the connection deletes the keys and says so`() {
        model.removeConnection(keepServer = false)
        assertNull(app.cellarion.keys.value)
        assertEquals(Screen.Connect, model.screen)
        assertEquals(ConnectState.Ready(ConnectMessage.REMOVED), model.connect.state)
    }

    @Test
    fun `removing without a network says that Cellarion has not heard it`() {
        app.cellarion.hasNetwork.value = false
        model.removeConnection(keepServer = false)
        assertNull(app.cellarion.keys.value)
        assertEquals(ConnectState.Ready(ConnectMessage.REMOVED_ONLY_HERE), model.connect.state)
    }

    private fun wine(): WineModel = assertIs<Screen.OneWine>(model.screen).model

    private fun doubt(): Doubt? = assertIs<Screen.OneWine>(model.screen).doubt

    private fun WineModel.known() = assertIs<ShownWine.Known>(wine).check

    private companion object {
        val KNOWN_BARCODE = Samples.barcodes.keys.first()
    }
}

/** The member presses Connect and allows everything. */
fun TestApp.connect(rights: Set<Right> = Right.entries.toSet()) {
    model.connect.start()
    val page = assertIs<ConnectState.OpenPage>(model.connect.state).page
    model.connect.pageIsOpen(true)
    model.connect.backWith(cellarion.allow(page, rights))
}
