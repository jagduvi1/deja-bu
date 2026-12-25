package app.cellarion.scan

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import app.cellarion.scan.camera.LabelReader
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest

/** The made-up camera or the real one. The menu can change it. */
class TryOutCamera(
    val pretend: PretendCamera,
    private val real: LabelReader,
    /** True with a real server. It must not be asked about a drawn label, unless somebody chose that. */
    private val isServerReal: () -> Boolean,
    val realPicture: @Composable (Modifier) -> Unit,
) : LabelReader {
    private var chosen: Boolean? by mutableStateOf(null)
    var isReal: Boolean
        get() = chosen ?: isServerReal()
        set(value) {
            chosen = value
        }
    private val inUse: LabelReader get() = if (isReal) real else pretend

    override val status get() = inUse.status
    override val hasLight get() = inUse.hasLight
    override val isLit get() = inUse.isLit

    @OptIn(ExperimentalCoroutinesApi::class)
    override val barcodes: Flow<String> = snapshotFlow { inUse }.flatMapLatest { it.barcodes }

    override suspend fun readLabel(withPhoto: Boolean) = inUse.readLabel(withPhoto)
    override suspend fun photoToSend() = inUse.photoToSend()
    override fun light(on: Boolean) = inUse.light(on)
}
