package app.cellarion.scan

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.cellarion.scan.camera.CameraStatus
import app.cellarion.scan.camera.LabelReader
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow

/** The labels to try. [text] is what the menu calls them. */
enum class PretendLabel(val text: Int, val lines: List<String>, val barcode: String? = null) {
    SURE(R.string.debug_label_sure, listOf("CANTINA ESEMPIO", "Barolo Cannubi", "2019", "14% vol")),
    NOT_SURE(R.string.debug_label_not_sure, listOf("CANTINA ESEMPIO", "2016", "Imbottigliato all'origine")),
    BARCODE(R.string.debug_label_barcode, listOf("Weingut Beispiel", "Riesling Trocken", "2022"), "4006381333931"),
    BARCODE_UNKNOWN(
        R.string.debug_label_barcode_unknown,
        listOf("CHÂTEAU EXEMPLE", "GRAND VIN", "2015", "PAUILLAC"),
        "3012345678900",
    ),
    NO_YEAR(R.string.debug_label_no_year, listOf("Bodega Ejemplo", "Cava Brut", "METODO TRADICIONAL")),
    NOT_KNOWN(R.string.debug_label_not_known, listOf("WEINGUT NIEMAND", "SILVANER", "2021", "FRANKEN")),
    EMPTY(R.string.debug_label_empty, emptyList()),
}

/** Stands in for the camera and the text reader: it "sees" the label that the menu puts in front of it. */
class PretendCamera : LabelReader {
    var label by mutableStateOf(PretendLabel.SURE)
    var isLit by mutableStateOf(false)
        private set

    override val status = MutableStateFlow(CameraStatus.WORKS)
    override val hasLight = true

    /** A real camera reports a barcode many times a second, for as long as it is in the picture. */
    override val barcodes: Flow<String> = flow {
        while (true) {
            delay(400.milliseconds)
            label.barcode?.let { emit(it) }
        }
    }

    override suspend fun readLabel(): List<String> {
        delay(500.milliseconds)
        return label.lines
    }

    override fun light(on: Boolean) {
        isLit = on
    }
}
