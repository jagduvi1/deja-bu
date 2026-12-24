package app.cellarion.scan.connect

import android.content.Intent
import android.os.Handler
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.browser.auth.AuthTabIntent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.core.app.ActivityOptionsCompat
import androidx.core.net.toUri
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.cellarion.addon.Right
import app.cellarion.scan.DejaBu
import app.cellarion.scan.Screen
import app.cellarion.scan.TestApp
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.runner.RunWith

/** What the app makes of the ways an Auth Tab can close. */
@RunWith(AndroidJUnit4::class)
class AuthTabResultTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val opened = mutableListOf<ConnectState.OpenPage>()

    /** How the browser closes the tab: a result, and the address for a good one. */
    private var close: (page: String) -> Pair<Int, Intent?> = { AuthTabIntent.RESULT_CANCELED to null }

    private val app = TestApp(rights = null, openPage = { tab, page ->
        opened += page
        if (page.mayUseAuthTab) AuthTabIntent.Builder().build().launch(tab.authTab, page.page.toUri(), "host", "/path")
        true
    })

    private val browser = object : ActivityResultRegistryOwner {
        override val activityResultRegistry = object : ActivityResultRegistry() {
            override fun <I, O> onLaunch(
                requestCode: Int, contract: ActivityResultContract<I, O>, input: I, options: ActivityOptionsCompat?,
            ) {
                val (result, answer) = close((input as Intent).dataString.orEmpty())
                Handler(Looper.getMainLooper()).post { dispatchResult(requestCode, result, answer) }
            }
        }
    }

    private fun connect() {
        rule.setContent {
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides browser) { DejaBu(app.model) }
        }
        app.model.connect.start()
        rule.waitForIdle()
    }

    @Test
    fun `the address that a good tab hands over connects the app`() {
        close = { page ->
            val address = app.cellarion.allow(page, Right.entries.toSet())
            AuthTabIntent.RESULT_OK to Intent().setData(address.toUri())
        }
        connect()
        assertEquals(Screen.Camera, app.model.screen)
    }

    @Test
    fun `a tab that could not check the way back is followed by an ordinary one, once`() {
        close = { AuthTabIntent.RESULT_VERIFICATION_FAILED to null }
        connect()
        assertOrdinaryTabFollowed()

        opened.clear()
        close = { AuthTabIntent.RESULT_VERIFICATION_TIMED_OUT to null }
        app.model.connect.start()
        rule.waitForIdle()
        assertOrdinaryTabFollowed()
    }

    private fun assertOrdinaryTabFollowed() {
        assertEquals(listOf(true, false), opened.map { it.mayUseAuthTab })
        assertEquals(1, opened.map { it.page }.distinct().size)
        assertEquals(ConnectState.InBrowser, app.model.connect.state)
    }

    @Test
    fun `a tab that was closed changes nothing by itself`() {
        connect()
        assertEquals(ConnectState.InBrowser, app.model.connect.state)
        assertEquals(1, opened.size)
    }
}
