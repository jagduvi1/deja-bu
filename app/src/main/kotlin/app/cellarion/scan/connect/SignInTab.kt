package app.cellarion.scan.connect

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.ActivityResultLauncher
import androidx.browser.auth.AuthTabIntent
import androidx.browser.auth.AuthTabIntent.AuthenticateUserResultContract
import androidx.browser.customtabs.CustomTabsClient
import androidx.browser.customtabs.CustomTabsIntent
import androidx.browser.customtabs.CustomTabsService
import androidx.browser.customtabs.CustomTabsServiceConnection
import androidx.browser.customtabs.CustomTabsSession
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.net.toUri
import kotlin.coroutines.resume
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Opens the page where the member allows the app. It opens in the member's own browser: they are signed in there, and
 * this app never sees their password.
 *
 * There are two ways back. An Auth Tab hands the address to this app itself. After any other tab, Android opens the
 * app with it, because the return address belongs to the app (an App Link, see AndroidManifest.xml).
 *
 * The page never goes to just any app that can show it. Another app that shows this server's pages, such as Cellarion's
 * own from the Play Store, would never bring the answer back. And the member types their password there, so an app that
 * only says it is a browser must not get it.
 */
class SignInTab(val context: Context, val authTab: ActivityResultLauncher<Intent>) {
    private var service: CustomTabsServiceConnection? = null

    /** False when there is no browser. */
    suspend fun open(page: ConnectState.OpenPage): Boolean {
        val address = page.page.toUri()
        val browser = browser()
        return try {
            when {
                browser == null -> context.startActivity(anyBrowser(address))
                page.mayUseAuthTab && CustomTabsClient.isAuthTabSupported(context, browser) ->
                    openAuthTab(browser, address)
                else -> openCustomTab(browser, address)
            }
            true
        } catch (_: ActivityNotFoundException) {
            false
        }
    }

    /**
     * The member's usual browser if it has such tabs, else one that came with the phone. Null when there is neither:
     * then the page opens in a browser the member chooses.
     */
    private fun browser(): String? {
        CustomTabsClient.getPackageName(context, null)?.let { return it }
        val packages = context.packageManager
        return packages.queryIntentServices(Intent(CustomTabsService.ACTION_CUSTOM_TABS_CONNECTION), 0)
            .map { it.serviceInfo.packageName }
            .firstOrNull { packages.getApplicationInfo(it, 0).flags and ApplicationInfo.FLAG_SYSTEM != 0 }
    }

    private fun openAuthTab(browser: String, address: Uri) {
        // The page says itself where its answer goes: that differs between Cellarion and a member's own server.
        val back = checkNotNull(address.getQueryParameter("redirect_uri")).toUri()
        AuthTabIntent.Builder().build().run {
            intent.setPackage(browser)
            launch(authTab, address, checkNotNull(back.host), checkNotNull(back.path))
        }
    }

    /**
     * With a session the browser knows which app opened the tab, and lets the return address open it however long the
     * member took. Without one it does so only for some seconds after a press.
     */
    private suspend fun openCustomTab(browser: String, address: Uri) {
        val session = withTimeoutOrNull(PATIENCE) { sessionWith(browser) }
        CustomTabsIntent.Builder(session).build().run {
            intent.setPackage(browser)
            launchUrl(context, address)
        }
    }

    private suspend fun sessionWith(browser: String): CustomTabsSession? = suspendCancellableCoroutine { waiting ->
        close()
        val connection = object : CustomTabsServiceConnection() {
            override fun onCustomTabsServiceConnected(name: ComponentName, client: CustomTabsClient) {
                // It can come again when the browser was closed in between.
                if (waiting.isActive) waiting.resume(client.newSession(null))
            }

            override fun onServiceDisconnected(name: ComponentName) = Unit
        }
        service = connection
        if (!CustomTabsClient.bindCustomTabsService(context, browser, connection)) waiting.resume(null)
    }

    fun close() {
        service?.let(context::unbindService)
        service = null
    }

    private companion object {
        val PATIENCE = 2.seconds

        /** For a phone whose only browser has no such tabs. */
        fun anyBrowser(address: Uri): Intent =
            Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_BROWSER).setData(address)
    }
}

@Composable
fun rememberSignInTab(connect: ConnectModel): SignInTab {
    val context = LocalContext.current
    val authTab = rememberLauncherForActivityResult(AuthenticateUserResultContract()) { back ->
        when (back.resultCode) {
            AuthTabIntent.RESULT_OK -> back.resultUri?.let { connect.backWith(it.toString()) }
            AuthTabIntent.RESULT_VERIFICATION_FAILED, AuthTabIntent.RESULT_VERIFICATION_TIMED_OUT ->
                connect.authTabFailed()
            // The member closed the tab. MainActivity sees that they are back.
            else -> Unit
        }
    }
    val tab = remember(context) { SignInTab(context, authTab) }
    DisposableEffect(tab) { onDispose(tab::close) }
    return tab
}
