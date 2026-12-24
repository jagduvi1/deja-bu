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

/** The made-up camera, until somebody chooses the real one in the menu. */
class TryOutCamera(
    val pretend: PretendCamera,
    private val real: LabelReader,
    val realPicture: @Composable (Modifier) -> Unit,
) : LabelReader {
    var isReal by mutableStateOf(false)
    private val inUse: LabelReader get() = if (isReal) real else pretend

    override val status get() = inUse.status
    override val hasLight get() = inUse.hasLight

    @OptIn(ExperimentalCoroutinesApi::class)
    override val barcodes: Flow<String> = snapshotFlow { inUse }.flatMapLatest { it.barcodes }

    override suspend fun readLabel() = inUse.readLabel()
    override fun light(on: Boolean) = inUse.light(on)
}
