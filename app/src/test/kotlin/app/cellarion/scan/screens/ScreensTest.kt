package app.cellarion.scan.screens

import androidx.activity.ComponentActivity
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.cellarion.addon.Failure
import app.cellarion.addon.Fit
import app.cellarion.addon.Label
import app.cellarion.addon.Limit
import app.cellarion.addon.NewWine
import app.cellarion.addon.Owned
import app.cellarion.addon.OwnedVintage
import app.cellarion.addon.Right
import app.cellarion.addon.ServerCheck
import app.cellarion.addon.Vintage
import app.cellarion.addon.WineCheck
import app.cellarion.addon.WineType
import app.cellarion.addon.Wished
import app.cellarion.addon.fake.Samples
import app.cellarion.scan.Behaviour
import app.cellarion.scan.R
import app.cellarion.scan.Screen
import app.cellarion.scan.TestApp
import app.cellarion.scan.camera.CameraStatus
import app.cellarion.scan.connect
import app.cellarion.scan.connect.ConnectMessage
import app.cellarion.scan.connect.ConnectState
import app.cellarion.scan.find.WineCountry
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.awaitCancellation
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Every state of every screen says what it should, and its buttons do what they say. */
@RunWith(AndroidJUnit4::class)
class ScreensTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()
    private val phone = Phone(rule)
    private val app = TestApp()

    // ---- Connecting

    @Test
    fun `the first screen says what the app is for, and Connect opens Cellarion's page`() {
        val new = TestApp(rights = null)
        phone.show(new)
        phone.sees(R.string.connect_title)
        phone.presses(R.string.connect)
        rule.waitForIdle()
        assertEquals(1, new.pages.size)
        assertEquals(ConnectState.InBrowser, new.model.connect.state)
    }

    @Test
    fun `until the browser is there the screen says so, and there is nothing to press twice`() {
        phone.show(TestApp(rights = null, openPage = { _, _ -> awaitCancellation() }))
        phone.presses(R.string.connect)
        phone.sees(R.string.connect_opening)
        phone.doesNotSee(R.string.connect)
    }

    @Test
    fun `every way a connection can fail has its own words`() {
        val new = TestApp(rights = null)
        phone.show(new)
        val name = phone.text(R.string.app_name)
        val words = mapOf(
            ConnectMessage.NO_ANSWER to phone.text(R.string.connect_no_answer),
            ConnectMessage.DECLINED to phone.text(R.string.connect_declined),
            ConnectMessage.TOO_LATE to phone.text(R.string.connect_too_late),
            ConnectMessage.NO_NETWORK to phone.text(R.string.connect_no_network),
            ConnectMessage.NO_BROWSER to phone.text(R.string.connect_no_browser),
            ConnectMessage.NOT_NOW to phone.text(R.string.connect_not_now, name),
            ConnectMessage.SERVER_NO_ANSWER to phone.text(R.string.own_no_answer),
            ConnectMessage.SERVER_NOT_TRUSTED to phone.text(R.string.own_not_trusted),
            ConnectMessage.SERVER_NOT_CELLARION to phone.text(R.string.own_not_cellarion),
            ConnectMessage.SERVER_OTHER_ADDRESS to phone.text(R.string.own_other_address, ""),
            ConnectMessage.SERVER_TOO_OLD to phone.text(R.string.own_too_old),
            ConnectMessage.SERVER_ADD_ONS_OFF to phone.text(R.string.own_add_ons_off),
            ConnectMessage.ENDED to phone.text(R.string.connection_ended),
            ConnectMessage.REMOVED to phone.text(R.string.connection_removed),
            ConnectMessage.REMOVED_ONLY_HERE to phone.text(R.string.connection_removed_here, name),
        )
        for (message in ConnectMessage.entries) {
            new.model.connect.say(message)
            phone.sees(words.getValue(message))
        }
    }

    @Test
    fun `without the right to ask, the screen says what is missing`() {
        phone.show(TestApp(rights = setOf(Right.IDENTITY)))
        phone.sees(R.string.ask_missing_title)
        phone.presses(R.string.settings_remove)
        phone.presses(R.string.settings_remove_yes)
        phone.sees(R.string.connection_removed)
    }

    // ---- The member's own server

    @Test
    fun `a member types their own server and connects to it`() {
        val new = TestApp(rights = null)
        phone.show(new)
        phone.presses(R.string.own_open)
        phone.sees(R.string.own_what)
        phone.presses(R.string.own_connect)
        phone.sees(R.string.own_address_wrong)

        phone.types(phone.text(R.string.own_address), "http://wine.example.com")
        phone.presses(R.string.own_connect)
        phone.sees(R.string.own_address_https)
        assertEquals(0, new.pages.size)

        assertIs<Screen.OwnServer>(new.model.screen).form.address.setTextAndPlaceCursorAtEnd("wine.example.com")
        new.found = { ServerCheck.OtherAddress("http://localhost") }
        phone.presses(R.string.own_connect)
        phone.sees(R.string.own_other_address, "http://localhost")

        new.found = { ServerCheck.Good }
        phone.presses(R.string.own_connect)
        rule.waitForIdle()
        new.model.connect.backWith(new.other.allow(new.pages.single(), Right.entries.toSet()))
        phone.sees(R.string.camera_point)
    }

    @Test
    fun `Enter on the keyboard connects, and does so only with an address`() {
        val new = TestApp(rights = null)
        phone.show(new)
        phone.presses(R.string.own_open)
        val address = rule.onNodeWithText(phone.text(R.string.own_address))
        address.performImeAction()
        phone.sees(R.string.own_address_wrong)

        address.performTextInput("wine.example.com")
        address.performImeAction()
        rule.waitForIdle()
        assertEquals(1, new.pages.size)
    }

    @Test
    fun `the first screen says which server is in use, and the way back to the usual one`() {
        phone.show(TestApp(rights = null, isOwnServer = true))
        phone.sees(R.string.own_line, "wine.example.com")
        phone.sees(R.string.own_connect)
        phone.presses(R.string.change)
        phone.sees(R.string.own_title)
        phone.presses(phone.text(R.string.own_use_usual, "cellarion.app"))
        phone.sees(R.string.connect)
        phone.sees(R.string.own_open)
    }

    @Test
    fun `what a small server cannot do is said about that server`() {
        val own = TestApp(isOwnServer = true)
        phone.show(own)
        own.photoOf("WEINGUT NIEMAND", "SILVANER")
        phone.sees(R.string.not_known_title_own)
        own.model.back()
        own.photoOf("Riesling Trocken", "Weingut Beispiel")
        phone.sees(R.string.taste_not_available_own)
        own.model.back()
        own.model.ask.ask(NewWine("Silvaner", "Germany"))
        phone.sees(R.string.wine_new_own)
    }

    @Test
    fun `while the app gets its keys it says so`() {
        val new = TestApp(rights = null)
        phone.show(new)
        phone.presses(R.string.connect)
        rule.waitForIdle()
        new.api.answersAfter = 5.seconds
        new.model.connect.backWith(new.cellarion.allow(new.pages.single(), Right.entries.toSet()))
        phone.sees(R.string.connecting)
        phone.waits(6)
        phone.sees(R.string.camera_point)
    }

    // ---- The camera

    @Test
    fun `the camera screen takes a photo and opens the wine`() {
        phone.show(app)
        phone.sees(R.string.camera_point)
        app.reader.lines = listOf("Barolo Cannubi", "Cantina Esempio", "2019")
        phone.pressesPicture(R.string.camera_take_photo)
        phone.sees("Barolo Cannubi")
        phone.sees(R.string.home_title)
    }

    @Test
    fun `while the label is read the screen says so`() {
        phone.show(app)
        app.reader.readsAfter = 2.seconds
        phone.pressesPicture(R.string.camera_take_photo)
        phone.sees(R.string.camera_reading)
        phone.waits(3)
        phone.sees(R.string.camera_no_text)
    }

    @Test
    fun `a photo without text says what helps`() {
        phone.show(app)
        phone.pressesPicture(R.string.camera_take_photo)
        phone.sees(R.string.camera_no_text)
    }

    @Test
    fun `a photo that failed and a light that is not there are said`() {
        phone.show(app)
        app.reader.lines = null
        phone.pressesPicture(R.string.camera_take_photo)
        phone.sees(R.string.camera_photo_failed)
        app.reader.hasLight = false
        phone.presses(R.string.camera_light)
        phone.sees(R.string.camera_no_light)
    }

    @Test
    fun `without a picture the screen says why, and it comes back by itself`() {
        phone.show(app)
        app.reader.status.value = CameraStatus.BUSY
        phone.sees(R.string.camera_busy)
        app.reader.status.value = CameraStatus.WORKS
        phone.sees(R.string.camera_point)
        app.reader.status.value = CameraStatus.NONE
        phone.sees(R.string.camera_none)
        phone.presses(R.string.not_found_type)
        phone.sees(R.string.type_title)
    }

    @Test
    fun `an unknown barcode asks for a photo`() {
        phone.show(app)
        rule.waitForIdle()
        app.reader.barcodes.tryEmit("3012345678900")
        phone.sees(R.string.camera_barcode_unknown)
    }

    @Test
    fun `a slow network is said after five seconds, and Cancel leads back to the camera`() {
        phone.show(app)
        app.api.answersAfter = 60.seconds
        app.reader.lines = listOf("Barolo")
        phone.pressesPicture(R.string.camera_take_photo)
        phone.sees(R.string.asking)
        phone.waits(6)
        phone.sees(R.string.asking_slow)
        phone.presses(R.string.cancel)
        phone.sees(R.string.camera_point)
    }

    @Test
    fun `without a network the question waits`() {
        phone.show(app)
        app.cellarion.behave(Behaviour.NO_NETWORK)
        app.reader.lines = listOf("Barolo", "Cantina Esempio")
        phone.pressesPicture(R.string.camera_take_photo)
        phone.sees(R.string.asking_waits)
        app.cellarion.behave(Behaviour.WORKS)
        phone.sees("Barolo")
        phone.sees(R.string.home_title)
    }

    @Test
    fun `every failure has its own words, and only what can pass can be tried again`() {
        phone.show(app)
        val name = phone.text(R.string.app_name)
        fun check(why: Failure, words: String, canTryAgain: Boolean = true) {
            app.api.failure = why
            app.photoOf("Barolo")
            phone.sees(words)
            if (canTryAgain) phone.sees(R.string.try_again) else phone.doesNotSee(R.string.try_again)
            phone.presses(R.string.sheet_close)
        }
        check(Failure.NoNetwork, phone.text(R.string.failed_not_reached))
        check(Failure.NotLetIn, phone.text(R.string.failed_not_let_in), canTryAgain = false)
        check(Failure.NotTrusted, phone.text(R.string.failed_not_trusted))
        check(Failure.NoAnswer, phone.text(R.string.failed_no_answer))
        check(Failure.ServerTrouble(502), phone.text(R.string.failed_no_answer))
        check(Failure.AddOnsOff, phone.text(R.string.failed_add_ons_off))
        check(Failure.Refused("some_code", "for a log"), phone.text(R.string.failed_refused))
        check(Failure.WineGone, phone.text(R.string.failed_wine_gone), canTryAgain = false)
        check(
            Failure.LimitReached(Limit.CALLS_TODAY, seconds = 9_000),
            phone.text(R.string.failed_today), canTryAgain = false,
        )
        check(
            Failure.LimitReached(Limit.THIS_NETWORK, seconds = 600),
            phone.count(R.plurals.failed_this_network_minutes, 10, 10),
        )
        check(Failure.LimitReached(Limit.THIS_NETWORK, seconds = null), phone.text(R.string.failed_this_network))
        check(
            Failure.LimitReached(Limit.THIS_APP, seconds = 300),
            phone.text(R.string.failed_this_app, phone.text(R.string.app_name)),
        )
        check(Failure.RightMissing(Right.BOTTLES_ADD), phone.text(R.string.failed_right, name))
    }

    @Test
    fun `an own server that cannot be reached is told apart from a phone without a network`() {
        val own = TestApp(isOwnServer = true)
        phone.show(own)
        own.photoOf("Grand Vin", "Château Exemple", "2015")
        own.api.failure = Failure.NoNetwork
        phone.presses(R.string.wish_add)
        phone.sees(R.string.failed_not_reached_own)
        own.cellarion.hasNetwork.value = false
        phone.sees(R.string.failed_no_network)
        own.cellarion.hasNetwork.value = true

        own.model.back()
        own.photoOf("Barolo")
        phone.sees(R.string.failed_not_reached_own)
        phone.presses(R.string.sheet_close)
        own.api.failure = Failure.AddOnsOff
        own.photoOf("Barolo")
        phone.sees(R.string.failed_add_ons_off_own)
    }

    @Test
    fun `without the camera the member can still type`() {
        phone.show(app, mayUseCamera = false)
        phone.sees(R.string.camera_why, phone.text(R.string.app_name))
        phone.sees(R.string.camera_allow)
        phone.presses(R.string.not_found_type)
        phone.types(phone.text(R.string.type_field), "Barolo")
        phone.presses(R.string.type_look_up)
        phone.sees(R.string.which_title)
    }

    @Test
    fun `the first camera has no arrow, also while there is something to stop`() {
        phone.show(app)
        phone.doesNotSeePicture(R.string.back)
        app.reader.readsAfter = 2.seconds
        phone.pressesPicture(R.string.camera_take_photo)
        phone.sees(R.string.camera_reading)
        phone.doesNotSeePicture(R.string.back)
    }

    @Test
    fun `the camera for another photo of the same bottle has an arrow back to the other ways`() {
        phone.show(app)
        app.photoOf("WEINGUT NIEMAND", "SILVANER")
        phone.presses(R.string.not_found_photo)
        phone.sees(R.string.camera_same_label)
        app.reader.readsAfter = 2.seconds
        phone.pressesPicture(R.string.camera_take_photo)
        phone.sees(R.string.camera_reading)
        phone.pressesPicture(R.string.back)
        phone.sees(R.string.not_known_title)
        phone.sees(R.string.not_found_describe)
    }

    @Test
    fun `without a picture the arrow is there too`() {
        phone.show(app, mayUseCamera = false)
        app.photoOf("WEINGUT NIEMAND")
        phone.presses(R.string.not_found_photo)
        phone.sees(R.string.camera_allow)
        phone.pressesPicture(R.string.back)
        phone.sees(R.string.not_known_title)
    }

    @Test
    fun `the barcode of a wine that is not theirs does not lead away from the photos after it`() {
        phone.show(app)
        val barcode = Samples.barcodes.keys.first()
        app.model.ask.ask(Label(emptyList(), barcode))
        phone.presses(R.string.wine_not_this)
        phone.presses(R.string.not_found_photo)
        phone.sees(R.string.camera_same_label)
        app.photoOf("WEINGUT NIEMAND")
        phone.presses(R.string.not_found_photo)
        rule.waitForIdle()
        // The camera sees it for the first time, so it is not one that has been in the picture all the time.
        app.reader.barcodes.tryEmit(barcode)
        rule.waitForIdle()
        assertEquals(Screen.Camera, app.model.screen)
    }

    // ---- Which wine

    @Test
    fun `one photo shows everything, also when Cellarion is not sure, and says so`() {
        phone.show(app)
        app.photoOf("Cantina Esempio", "2016")
        phone.sees(R.string.probably, "Barolo Cannubi")
        phone.sees(R.string.home_yes)
        phone.sees(R.string.year, "2016")
        phone.sees(R.string.similar_title)
        phone.sees(R.string.about_title)
        phone.sees(R.string.about_by_ai)
        phone.sees(phone.text(R.string.about_serve_at, 16, 18))

        phone.sees(R.string.doubt_or)
        phone.presses("Barolo")
        phone.doesNotSee(R.string.doubt_or)
        assertEquals(Samples.barolo.wine.id, assertIs<Screen.OneWine>(app.model.screen).model.wine.id)
    }

    @Test
    fun `the likeliest of the wines with a typed name is one press away`() {
        phone.show(app)
        app.model.typeName()
        app.model.ask.ask(Label(listOf("Cantina Esempio")))
        phone.sees(R.string.which_title)
        phone.presses(R.string.which_this)
        assertIs<Screen.OneWine>(app.model.screen)
    }

    @Test
    fun `a wine that is not found can be described, and goes on the wishlist`() {
        phone.show(app)
        app.photoOf("WEINGUT NIEMAND", "SILVANER")
        phone.sees(R.string.not_known_title)
        phone.presses(R.string.not_found_describe)
        phone.presses("WEINGUT NIEMAND")
        phone.presses("SILVANER")
        phone.sees("Silvaner")
        phone.presses(R.string.describe_ask)
        phone.sees(R.string.describe_country_missing)

        assertIs<Screen.Describe>(app.model.screen).form.country = WineCountry.GERMANY
        phone.presses(R.string.wine_white)
        phone.presses(R.string.describe_ask)
        phone.sees(R.string.wine_new)
        phone.sees(R.string.taste_different)
        phone.doesNotSee(R.string.bottle_add)
        phone.presses(R.string.wish_add)
        phone.sees(R.string.wish_done)
        phone.sees(R.string.wish_done_new)
    }

    @Test
    fun `without a type the screen says how to go on`() {
        phone.show(app)
        app.photoOf("Weingut Niemand")
        app.model.describe()
        app.model.ask.ask(NewWine("Silvaner", "Germany"))
        phone.sees(R.string.taste_type_needed)
        phone.presses(R.string.taste_choose_type)
        phone.sees(R.string.describe_title)
    }

    // ---- Telling Cellarion

    private val silvaner = NewWine("Silvaner", "Germany", "Weingut Niemand", type = WineType.WHITE)

    @Test
    fun `one press tells Cellarion about a wine it does not know, and the button is gone`() {
        phone.show(app)
        app.model.ask.ask(silvaner)
        app.api.answersToLose = 1
        phone.presses(R.string.tell)
        phone.sees(R.string.tell_no_answer)
        app.api.answersAfter = 5.seconds
        phone.presses(R.string.tell)
        phone.sees(R.string.tell_sending)
        phone.waits(6)
        phone.sees(R.string.tell_done)
        phone.doesNotSee(R.string.tell)
        assertEquals(1, app.api.tips.size)

        phone.presses(R.string.wish_add)
        phone.waits(6)
        phone.sees(R.string.wish_done_new)
    }

    @Test
    fun `there is nothing to tell about a known wine, nor after a wish`() {
        phone.show(app)
        app.photoOf("Barolo Cannubi", "Cantina Esempio", "2019")
        phone.sees(R.string.home_title)
        phone.doesNotSee(R.string.tell)
        app.model.back()
        app.model.ask.ask(silvaner)
        phone.presses(R.string.wish_add)
        phone.sees(R.string.wish_done)
        phone.doesNotSee(R.string.tell)
    }

    @Test
    fun `a photo goes along only when the member adds one, and they see it first`() {
        phone.show(app)
        app.model.ask.ask(silvaner)
        phone.sees(R.string.tell_photo_why)
        phone.presses(R.string.tell_photo)
        phone.sees(R.string.camera_to_send)
        phone.doesNotSee(R.string.camera_type)
        app.reader.readsAfter = 2.seconds
        phone.pressesPicture(R.string.camera_take_photo)
        phone.sees(R.string.camera_taking)
        phone.waits(3)
        phone.seesPicture(R.string.tell_photo_yours)

        phone.presses(R.string.tell_photo_none)
        phone.doesNotSeePicture(R.string.tell_photo_yours)
        phone.presses(R.string.tell_photo)
        phone.pressesPicture(R.string.camera_take_photo)
        phone.waits(3)
        phone.presses(R.string.tell_photo_again)
        phone.pressesPicture(R.string.camera_take_photo)
        phone.waits(3)
        val photo = rule.onNodeWithContentDescription(phone.text(R.string.tell_photo_yours))
        assertTrue(photo.getUnclippedBoundsInRoot().bottom < topOf(phone.text(R.string.tell)), "it sends the photo")
        phone.presses(R.string.tell)
        phone.sees(R.string.tell_done)
        phone.doesNotSeePicture(R.string.tell_photo_yours)
        assertEquals(app.reader.photo, app.api.tips.single().photo)
    }

    @Test
    fun `a photo is not offered where there is no camera`() {
        phone.show(app)
        app.model.ask.ask(silvaner)
        app.reader.status.value = CameraStatus.NONE
        phone.sees(R.string.tell)
        phone.doesNotSee(R.string.tell_photo)
    }

    @Test
    fun `a member who only typed so far can allow the camera for the photo`() {
        phone.show(app, mayUseCamera = false)
        app.model.ask.ask(silvaner)
        phone.presses(R.string.tell_photo)
        phone.sees(R.string.camera_allow)
        phone.doesNotSee(R.string.not_found_type)
        phone.pressesPicture(R.string.back)
        phone.sees(R.string.tell_photo)
    }

    @Test
    fun `a member who has not allowed telling hears it after a press, and can allow it there`() {
        val some = TestApp(rights = Right.entries.toSet() - Right.WINE_TELL)
        phone.show(some)
        some.model.ask.ask(silvaner)
        phone.doesNotSee(R.string.tell_photo)
        phone.presses(R.string.tell)
        phone.sees(R.string.failed_right, phone.text(R.string.app_name))
        phone.doesNotSee(R.string.tell)

        some.connect(rights = Right.entries.toSet() - Right.WINE_TELL)
        phone.sees(R.string.connect_change_rights)
        some.connect()
        phone.doesNotSee(R.string.connect_change_rights)
        phone.presses(R.string.tell)
        phone.sees(R.string.tell_done)
    }

    @Test
    fun `a server that cannot be told says so, and the member is not sent to allow it`() {
        val own = TestApp(rights = Right.entries.toSet() - Right.WINE_TELL, isOwnServer = true)
        phone.show(own)
        own.model.ask.ask(silvaner)
        phone.sees(R.string.wine_new_own)
        own.api.failure = Failure.AddOnsOff
        phone.presses(R.string.tell)
        phone.sees(R.string.tell_too_old)
        phone.doesNotSee(R.string.tell)
        phone.doesNotSee(R.string.connect_change_rights)

        own.model.openSettings()
        phone.sees(R.string.right_wish)
        phone.doesNotSee(R.string.right_tell)
        phone.doesNotSee(R.string.settings_may_not, phone.text(R.string.app_name))
    }

    @Test
    fun `while Cellarion is asked about a wine it knows after all, the screen says so`() {
        phone.show(app)
        app.nextAnswer = WineCheck.NotKnown(Fit.TypeNeeded, read = null)
        app.model.ask.ask(NewWine("Barolo", "Italy", producer = "Cantina Esempio"))
        app.nextAnswer = null
        phone.sees(R.string.wine_new)
        app.api.answersAfter = 2.seconds
        phone.presses(R.string.tell)
        phone.waits(3)
        phone.sees(R.string.asking)
        phone.waits(3)
        phone.sees(R.string.home_title)
    }

    // ---- One wine

    @Test
    fun `bottles at home, on order and ratings stand there by year, with the year in the hand`() {
        phone.show(app)
        app.photoOf("Barolo Cannubi", "Cantina Esempio", "2019")
        phone.sees(R.string.home_yes)
        phone.sees("3 bottles, 1 on order")
        phone.sees("2 bottles")
        phone.sees("1 bottle, 1 on order")
        phone.sees("4.5 of 5, from 2 ratings")
        phone.sees("Closer to your wines than 85 of 100 others. This is not a rating of the wine.")
    }

    @Test
    @Config(qualifiers = "fr-rFR")
    fun `a French phone gets French words, numbers and countries`() {
        phone.show(app)
        app.photoOf("Barolo Cannubi", "Cantina Esempio", "2019")
        phone.sees("3\u00a0bouteilles, 1\u00a0en\u00a0commande")
        phone.sees("4,5 sur 5, d\u2019après 2 notes")
        phone.sees("Vin rouge · Barolo, Piedmont, Italie")
    }

    @Test
    @Config(qualifiers = "de-rDE")
    fun `and a German phone German ones`() {
        phone.show(app)
        app.photoOf("Barolo Cannubi", "Cantina Esempio", "2019")
        phone.sees("3\u00a0Flaschen, 1\u00a0bestellt")
        phone.sees("4,5 von 5, aus 2 Bewertungen")
        phone.sees("Rotwein · Barolo, Piedmont, Italien")
    }

    @Test
    fun `a wine the member has never had says so`() {
        phone.show(app)
        app.photoOf("Grand Vin", "Château Exemple", "2015")
        phone.sees(R.string.home_no)
        phone.sees(R.string.rating_none)
        phone.sees(R.string.taste_different)
        phone.doesNotSee(R.string.home_none)
    }

    @Test
    fun `bottles on order are no yes`() {
        phone.show(app)
        val coming = Owned(bottles = 0, onOrder = 2, listOf(OwnedVintage(Vintage.Year(2015), bottles = 0, onOrder = 2)))
        app.nextAnswer = Samples.grandVin.copy(owned = coming)
        app.photoOf("Grand Vin", "Château Exemple", "2015")
        phone.sees(R.string.home_not_yet)
        phone.doesNotSee(R.string.home_yes)
    }

    @Test
    fun `none of the year in the hand is said, when there are bottles of another year`() {
        phone.show(app)
        app.photoOf("Barolo Cannubi", "Cantina Esempio", "2017")
        phone.sees(R.string.home_yes)
        phone.sees(R.string.home_none)
    }

    @Test
    fun `a wine on the wishlist says so, with the years there are, and has nothing to press for it`() {
        phone.show(app)
        app.photoOf("Riesling Trocken", "Weingut Beispiel", "2022")
        phone.sees("On your wishlist: 2022")
        assertTrue(topOf("On your wishlist: 2022") < topOf("Riesling Trocken"))
        phone.sees(R.string.wish_done)
        phone.doesNotSee(R.string.wish_add)

        fun wishes(vararg years: Int) {
            app.model.back()
            app.nextAnswer = Samples.grandVin.copy(wished = Wished(true, years.map { Vintage.Year(it) }))
            app.photoOf("Grand Vin")
        }
        wishes(2016, 2018)
        phone.sees("On your wishlist: 2016, 2018")
        wishes()
        phone.sees("It is on your wishlist")
    }

    private fun topOf(text: String) = rule.onNodeWithText(text).getUnclippedBoundsInRoot().top

    @Test
    fun `when another year is on the wishlist, the one in the hand can be added too`() {
        phone.show(app)
        app.photoOf("Riesling Trocken", "Weingut Beispiel", "2019")
        phone.sees("On your wishlist: 2022")
        phone.presses(R.string.wish_add)
        phone.sees(R.string.wish_done)
        phone.sees("On your wishlist: 2022")
    }

    @Test
    fun `what was only just added to the wishlist is no news, and an older Cellarion does not say`() {
        phone.show(app)
        app.nextAnswer = Samples.grandVin.copy(wished = null)
        app.photoOf("Grand Vin")
        phone.doesNotSee(R.string.wished)
        app.model.back()
        app.nextAnswer = Samples.grandVin
        app.photoOf("Grand Vin")
        phone.presses(R.string.wish_add)
        phone.sees(R.string.wish_done)
        phone.doesNotSee(R.string.wished)
    }

    @Test
    fun `at both ends of the taste the screen says nearly all, and never 100 of 100`() {
        phone.show(app)
        fun fits(percentile: Int) {
            app.nextAnswer = Samples.grandVin.copy(fit = Fit.CloserThan(percentile))
            app.photoOf("Grand Vin")
        }
        fits(100)
        phone.sees(R.string.taste_close)
        phone.sees("Closer to your wines than nearly all others. This is not a rating of the wine.")
        app.model.back()
        fits(0)
        phone.sees(R.string.taste_different)
        phone.sees("Nearly all other wines are closer to yours. This is not a rating of the wine.")
    }

    @Test
    fun `wines at home that are like it stand on the screen, with a rating only when it is of one year`() {
        phone.show(app)
        app.nextAnswer = Samples.barolo
        app.photoOf("Barolo")
        phone.sees(R.string.similar_title)
        phone.sees("Langhe Nebbiolo")
        phone.sees("Podere Finto")
        phone.sees("2021: 4.5 of 5")

        app.model.back()
        app.nextAnswer = Samples.grandVin
        app.photoOf("Grand Vin")
        phone.doesNotSee(R.string.similar_title)
    }

    @Test
    fun `when nothing can be compared the screen says why`() {
        phone.show(app)
        app.photoOf("Cava Brut", "Bodega Ejemplo")
        phone.sees(R.string.taste_too_few)
        phone.sees(R.string.year, phone.text(R.string.year_unknown))
        phone.doesNotSee(R.string.wine_open)
        app.model.back()
        app.photoOf("Riesling Trocken", "Weingut Beispiel")
        phone.sees(R.string.taste_not_available)
    }

    @Test
    fun `the member corrects the year`() {
        phone.show(app)
        app.photoOf("Cava Brut", "Bodega Ejemplo")
        phone.presses(R.string.year_add)
        phone.presses(R.string.ok)
        phone.sees(R.string.year_wrong)
        phone.presses(R.string.year_choice_none)
        phone.presses(R.string.ok)
        phone.sees(R.string.year, phone.text(R.string.year_none))
        assertEquals(Vintage.NonVintage, assertIs<Screen.OneWine>(app.model.screen).model.year)
    }

    @Test
    fun `the year can also be corrected in the sheet, and the bottle goes in with it`() {
        openSheet()
        rule.onAllNodesWithText(phone.text(R.string.change)).onLast().performClick()
        phone.presses(R.string.year_choice_unknown)
        phone.presses(R.string.ok)
        phone.presses("Home")
        phone.presses(R.string.sheet_add)
        phone.sees(R.string.sheet_done, "Home")
        assertEquals(Vintage.Unknown, app.api.bottles.single().vintage)
    }

    @Test
    fun `the wishlist button says what it is doing, and what became of it`() {
        phone.show(app)
        app.photoOf("Grand Vin", "Château Exemple", "2015")
        app.api.answersToLose = 1
        phone.presses(R.string.wish_add)
        phone.sees(R.string.add_no_answer)
        app.api.answersAfter = 5.seconds
        phone.presses(R.string.try_again)
        rule.onNodeWithText(phone.text(R.string.adding)).assertIsNotEnabled()
        phone.waits(6)
        phone.sees(R.string.wish_done)
        assertEquals(1, app.api.wishes.size)
    }

    @Test
    fun `what is not allowed is said in place of the button, and can be changed there`() {
        val some = TestApp(rights = setOf(Right.IDENTITY, Right.WINE_MATCH))
        phone.show(some)
        some.photoOf("Grand Vin", "Château Exemple", "2015")
        val name = phone.text(R.string.app_name)
        phone.sees(R.string.add_not_allowed, name)
        phone.doesNotSee(R.string.wish_add)
        phone.doesNotSee(R.string.bottle_add)

        phone.presses(R.string.connect_change_rights)
        rule.waitForIdle()
        some.model.connect.backWith(some.cellarion.cancel(some.pages.last()))
        phone.sees(R.string.connect_nothing_changed)
        some.connect()
        phone.sees(R.string.wish_add)
        phone.sees(R.string.bottle_add)
    }

    // ---- The sheet

    @Test
    fun `a bottle goes into the cellar that was chosen, and one more is one press`() {
        openSheet()
        phone.presses(R.string.sheet_add)
        phone.sees(R.string.sheet_choose_cellar)
        phone.presses("Summer house")
        phone.presses(R.string.sheet_add)
        phone.sees(R.string.sheet_done, "Summer house")
        phone.presses(R.string.sheet_one_more)
        phone.sees(phone.count(R.plurals.sheet_done_more, 2, 2, "Summer house"))
        assertEquals(2, app.api.bottles.size)
        phone.presses(R.string.sheet_close)
        phone.doesNotSee(R.string.sheet_undo)
    }

    @Test
    fun `two cellars with the same name are told apart`() {
        app.api.cellars = listOf(Samples.cellars[0], Samples.cellars[1].copy(name = "Home"))
        openSheet()
        rule.onNodeWithText(phone.text(R.string.sheet_shared)).assert(hasText("Home")).performClick()
        phone.presses(R.string.sheet_add)
        phone.sees(R.string.sheet_done, "Home")
        assertEquals(Samples.cellars[1].id, app.api.bottles.single().cellar)
    }

    @Test
    fun `a member with one cellar is not asked which`() {
        app.api.cellars = Samples.cellars.take(1)
        openSheet()
        phone.sees(R.string.sheet_one_cellar, "Home")
        phone.presses(R.string.sheet_add)
        phone.sees(R.string.sheet_done, "Home")
    }

    @Test
    fun `a member without a cellar is sent to Cellarion`() {
        app.api.cellars = emptyList()
        openSheet()
        phone.sees(R.string.sheet_no_cellar)
        phone.sees(R.string.open_cellarion)
    }

    @Test
    fun `while the cellars are on their way the sheet says so`() {
        phone.show(app)
        app.photoOf("Barolo Cannubi", "Cantina Esempio", "2019")
        app.api.answersAfter = 5.seconds
        phone.presses(R.string.bottle_add)
        phone.sees(R.string.sheet_cellars_loading)
        phone.waits(6)
        phone.sees(R.string.sheet_title)
    }

    @Test
    fun `when the cellars do not come, the sheet can try again`() {
        phone.show(app)
        app.photoOf("Barolo", "Cantina Esempio")
        app.api.failure = Failure.NoAnswer
        phone.presses(R.string.bottle_add)
        phone.sees(R.string.failed_no_answer)
        app.api.failure = null
        phone.presses(R.string.try_again)
        phone.sees(R.string.sheet_title)
    }

    @Test
    fun `a wrong price is said, and the bottle waits`() {
        openSheet()
        phone.presses("Home")
        phone.types(phone.text(R.string.sheet_price, "EUR"), "a lot")
        phone.presses(R.string.sheet_add)
        phone.sees(R.string.sheet_price_wrong)
        assertEquals(0, app.api.bottles.size)
    }

    @Test
    fun `a cellar that is gone is said, and the others are there`() {
        openSheet()
        phone.presses("Home")
        app.api.cellars = Samples.cellars.drop(1)
        phone.presses(R.string.sheet_add)
        phone.sees(R.string.failed_cellar_gone)
        phone.sees(R.string.sheet_one_cellar, "Summer house")
        phone.sees(R.string.sheet_shared)
    }

    private fun openSheet() {
        phone.show(app)
        app.photoOf("Barolo Cannubi", "Cantina Esempio", "2019")
        phone.presses(R.string.bottle_add)
        rule.waitForIdle()
    }

    // ---- Settings

    @Test
    fun `settings say who is connected and what the app may do and may not`() {
        val some = TestApp(rights = Right.entries.toSet() - Right.BOTTLES_ADD)
        phone.show(some)
        phone.pressesPicture(R.string.settings)
        val name = phone.text(R.string.app_name)
        phone.sees(R.string.settings_connected, "anna")
        phone.sees(R.string.settings_server, "cellarion.app")
        phone.sees(R.string.settings_photos, "cellarion.app")
        phone.sees(R.string.settings_may, name)
        phone.sees(R.string.settings_may_not, name)
        phone.sees(R.string.right_bottle)
    }

    @Test
    fun `removing the connection asks first, and says how it ended`() {
        phone.show(app)
        app.model.openSettings()
        phone.presses(R.string.settings_remove)
        phone.sees(R.string.settings_remove_what, phone.text(R.string.app_name))
        phone.presses(R.string.settings_remove_no)
        assertEquals(Screen.Settings, app.model.screen)

        app.cellarion.hasNetwork.value = false
        app.api.answersAfter = 5.seconds
        phone.presses(R.string.settings_remove)
        phone.presses(R.string.settings_remove_yes)
        phone.sees(R.string.settings_removing)
        phone.waits(6)
        phone.sees(R.string.connection_removed_here, phone.text(R.string.app_name))
    }

    @Test
    fun `a member with an own server is asked whether to keep its address`() {
        val own = TestApp(isOwnServer = true)
        phone.show(own)
        own.model.openSettings()
        phone.sees(R.string.settings_server, "wine.example.com")
        phone.presses(R.string.settings_remove)
        phone.presses(R.string.own_keep)
        phone.presses(R.string.settings_remove_yes)
        phone.sees(R.string.connection_removed)
        phone.sees(R.string.own_line, "wine.example.com")
    }
}
