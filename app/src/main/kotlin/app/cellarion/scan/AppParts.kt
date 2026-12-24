package app.cellarion.scan

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.cellarion.addon.CellarId
import app.cellarion.addon.CellarionApi
import app.cellarion.addon.Connection
import app.cellarion.addon.Keys
import app.cellarion.addon.Store
import app.cellarion.scan.camera.LabelReader
import kotlinx.coroutines.flow.StateFlow

/**
 * Everything the screens need that is not a screen. The debug build fills it with made-up parts (src/debug), so the
 * app runs without an account, a camera or a bottle.
 */
class AppParts(
    val api: CellarionApi,
    val connection: Connection,
    val keys: Store<Keys>,
    val remembered: Store<Remembered>,
    val labelReader: LabelReader,
    val hasNetwork: StateFlow<Boolean>,
    /** The website, for "Open Cellarion". */
    val cellarionAddress: String,
    /** Opens the page where the member allows the app. False when this phone cannot. */
    val openPage: (Context, String) -> Boolean,
    val cameraPicture: @Composable (Modifier) -> Unit,
)

/** What the phone keeps about the member, beside the keys, until the connection ends. */
data class Remembered(val username: String, val currency: String?, val lastCellar: CellarId? = null)
