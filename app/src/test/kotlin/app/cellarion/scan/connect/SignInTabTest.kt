package app.cellarion.scan.connect

import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.net.Uri
import android.os.Bundle
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult
import androidx.browser.auth.AuthTabIntent
import androidx.browser.customtabs.CustomTabsIntent
import androidx.browser.customtabs.CustomTabsService
import androidx.browser.customtabs.CustomTabsSessionToken
import androidx.core.app.ActivityOptionsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.cellarion.scan.RETURN_ADDRESS
import app.cellarion.scan.RETURN_ADDRESS_OWN
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf

@RunWith(AndroidJUnit4::class)
class SignInTabTest {
    private val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
    private val packages = shadowOf(activity.packageManager)
    private val page = pageThatLeadsTo(RETURN_ADDRESS)

    private fun pageThatLeadsTo(returnAddress: String) =
        ConnectState.OpenPage("https://cellarion.app/api/mcp/oauth/authorize?state=x&redirect_uri=$returnAddress")

    private val inAuthTab = mutableListOf<Intent>()
    private val authTab = object : ActivityResultLauncher<Intent>() {
        override val contract: ActivityResultContract<Intent, *> = StartActivityForResult()
        override fun launch(input: Intent, options: ActivityOptionsCompat?) {
            inAuthTab += input
        }
        override fun unregister() = Unit
    }
    private val tab = SignInTab(activity, authTab)

    @Test
    fun `an Auth Tab gets the page and the way back, in the browser that was named`() = runTest {
        installBrowser(hasAuthTab = true)
        assertTrue(tab.open(page))
        val opened = inAuthTab.single()
        assertEquals(BROWSER, opened.`package`)
        assertEquals(page.page, opened.dataString)
        assertEquals("scan.cellarion.app", opened.getStringExtra(AuthTabIntent.EXTRA_HTTPS_REDIRECT_HOST))
        assertEquals("/connected", opened.getStringExtra(AuthTabIntent.EXTRA_HTTPS_REDIRECT_PATH))

        tab.open(pageThatLeadsTo(RETURN_ADDRESS_OWN))
        assertEquals("/connected/own", inAuthTab.last().getStringExtra(AuthTabIntent.EXTRA_HTTPS_REDIRECT_PATH))
    }

    @Test
    fun `a browser without Auth Tab, or one that did not believe the way back, gets an ordinary tab`() = runTest {
        installBrowser(hasAuthTab = false)
        assertTrue(tab.open(page))
        assertOpenedInTab()

        installBrowser(hasAuthTab = true)
        assertTrue(tab.open(page.copy(mayUseAuthTab = false)))
        assertOpenedInTab()
        assertTrue(inAuthTab.isEmpty())
    }

    @Test
    fun `an ordinary tab opens with a session, so the browser knows which app to go back to`() = runTest {
        installBrowser(hasAuthTab = false)
        val service = Robolectric.buildService(TestBrowser::class.java).create().get()
        val binder = service.onBind(Intent(CustomTabsService.ACTION_CUSTOM_TABS_CONNECTION))
        shadowOf(activity.application).run {
            setComponentNameAndServiceForBindService(ComponentName(BROWSER, "Tabs"), binder)
            setBindServiceCallsOnServiceConnectedDirectly(true)
        }
        tab.open(page)
        assertNotNull(assertOpenedInTab().extras?.getBinder(CustomTabsIntent.EXTRA_SESSION))
        assertEquals(1, service.sessions)
        tab.close()
        assertEquals(1, shadowOf(activity.application).unboundServiceConnections.size)
    }

    @Test
    fun `a browser without such tabs opens the page as it is, and never another app`() = runTest {
        assertTrue(tab.open(page))
        val opened = shadowOf(activity).nextStartedActivity
        assertEquals(page.page, opened.dataString)
        assertEquals(setOf(Intent.CATEGORY_APP_BROWSER), opened.selector?.categories)
    }

    /** The member types their password on this page. */
    @Test
    fun `an app that only says it has such tabs does not get the page, one that came with the phone does`() = runTest {
        installTabs(OTHER, hasAuthTab = true)
        assertTrue(tab.open(page))
        assertNull(shadowOf(activity).nextStartedActivity.`package`)
        assertTrue(inAuthTab.isEmpty())

        packages.getInternalMutablePackageInfo(OTHER).applicationInfo!!.run { flags = flags or ApplicationInfo.FLAG_SYSTEM }
        assertTrue(tab.open(page))
        assertEquals(OTHER, inAuthTab.single().`package`)
    }

    @Test
    fun `a phone without any browser is told apart`() = runTest {
        shadowOf(activity.application).checkActivities(true)
        assertFalse(tab.open(page))
        assertNull(shadowOf(activity).nextStartedActivity)
    }

    private fun assertOpenedInTab(): Intent {
        val opened = shadowOf(activity).nextStartedActivity
        assertEquals(BROWSER, opened.`package`)
        assertEquals(page.page, opened.dataString)
        assertTrue(opened.hasExtra(CustomTabsIntent.EXTRA_SESSION), "It is an ordinary tab")
        return opened
    }

    /** Beside it stands the app from the Play Store, which opens the pages of cellarion.app itself. */
    private fun installBrowser(hasAuthTab: Boolean) {
        fun activityThatOpens(app: String, change: IntentFilter.() -> Unit) {
            val name = ComponentName(app, "$app.Main")
            packages.addActivityIfNotPresent(name)
            val filter = IntentFilter(Intent.ACTION_VIEW).apply {
                addCategory(Intent.CATEGORY_DEFAULT)
                addCategory(Intent.CATEGORY_BROWSABLE)
                addDataScheme("https")
                change()
            }
            packages.addIntentFilterForActivity(name, filter)
        }
        activityThatOpens(BROWSER) { addDataScheme("http") }
        activityThatOpens("app.cellarion.twa") { addDataAuthority("cellarion.app", null) }

        installTabs(BROWSER, hasAuthTab)
    }

    private fun installTabs(app: String, hasAuthTab: Boolean) {
        val service = ComponentName(app, "$app.Tabs")
        packages.addServiceIfNotPresent(service)
        val tabs = IntentFilter(CustomTabsService.ACTION_CUSTOM_TABS_CONNECTION)
        if (hasAuthTab) tabs.addCategory(CustomTabsService.CATEGORY_AUTH_TAB)
        packages.clearIntentFilterForService(service)
        packages.addIntentFilterForService(service, tabs)
    }

    /** The part of a browser that hands out sessions. */
    class TestBrowser : CustomTabsService() {
        var sessions = 0

        override fun newSession(sessionToken: CustomTabsSessionToken): Boolean {
            sessions++
            return true
        }
        override fun warmup(flags: Long) = true
        override fun mayLaunchUrl(
            sessionToken: CustomTabsSessionToken, url: Uri?, extras: Bundle?, otherLikelyBundles: MutableList<Bundle>?,
        ) = true
        override fun extraCommand(commandName: String, args: Bundle?): Bundle? = null
        override fun updateVisuals(sessionToken: CustomTabsSessionToken, bundle: Bundle?) = true
        override fun requestPostMessageChannel(sessionToken: CustomTabsSessionToken, postMessageOrigin: Uri) = true
        override fun postMessage(sessionToken: CustomTabsSessionToken, message: String, extras: Bundle?) = 0
        override fun validateRelationship(
            sessionToken: CustomTabsSessionToken, relation: Int, origin: Uri, extras: Bundle?,
        ) = true
        override fun receiveFile(sessionToken: CustomTabsSessionToken, uri: Uri, purpose: Int, extras: Bundle?) = true
    }

    private companion object {
        const val BROWSER = "org.example.browser"
        const val OTHER = "org.example.other"
    }
}
