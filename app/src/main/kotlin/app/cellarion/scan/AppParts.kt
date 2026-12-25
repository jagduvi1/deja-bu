package app.cellarion.scan

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.cellarion.addon.CellarId
import app.cellarion.scan.ai.AiParts
import app.cellarion.scan.camera.LabelReader
import app.cellarion.scan.connect.ConnectState
import app.cellarion.scan.connect.SignInTab
import kotlinx.serialization.Serializable

/**
 * Everything the screens need that is not a screen. [app.cellarion.scan.phone.PhoneParts] makes the real ones. The
 * debug build puts made-up ones in front of them (src/debug), so the app runs without an account, a camera or a bottle.
 */
class AppParts(
    val servers: Servers,
    val labelReader: LabelReader,
    val ai: AiParts,
    /** Opens the page where the member allows the app. False when this phone cannot. */
    val openPage: suspend (SignInTab, ConnectState.OpenPage) -> Boolean,
    val cameraPicture: @Composable (Modifier) -> Unit,
)

/**
 * What the phone keeps about the member, beside the keys, until the connection ends. [id] is the number that Cellarion
 * gives them in this app.
 */
@Serializable
data class Remembered(
    val username: String,
    val currency: String?,
    val lastCellar: CellarId? = null,
    val id: String? = null,
)
