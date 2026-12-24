package app.cellarion.scan

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.net.toUri

/**
 * Where the browser sends the member after they allowed the app at cellarion.app. It belongs to this app: see the App
 * Link in AndroidManifest.xml.
 */
const val RETURN_ADDRESS = "https://scan.cellarion.app/connected"

/**
 * The same for a member's own server. It is another address, and this app never registers it at cellarion.app: a
 * dishonest server could send the member on to Cellarion's real page, and would be handed the answer. This way
 * Cellarion refuses to open that page, and an answer that comes to the other address does not count.
 */
const val RETURN_ADDRESS_OWN = "https://scan.cellarion.app/connected/own"

/** The privacy page of this app. Cellarion shows the same address to the member before they allow the app. */
const val PRIVACY_ADDRESS = "https://scan.cellarion.app/privacy"

/** Opens a web page. An app that shows Cellarion's pages may take it, which is fine here. */
fun Context.openLink(address: String) = open(Intent(Intent.ACTION_VIEW, address.toUri()))

/** The page in the phone's settings where the camera can be turned on again. */
fun Context.openPhoneSettings() =
    open(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))

private fun Context.open(intent: Intent) {
    try {
        startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        // A phone without a browser. There is nothing better to offer.
    }
}
