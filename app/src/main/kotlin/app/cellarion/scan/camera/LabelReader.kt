package app.cellarion.scan.camera

import app.cellarion.addon.LabelPhoto
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/**
 * The camera, and the two ways to read from it. Reading happens on the phone: a photo is read and then thrown away.
 * It is never stored and never sent. Only [photoToSend] hands one out.
 */
interface LabelReader {
    val status: StateFlow<CameraStatus>

    /** The digits of the barcodes the camera sees. The same one comes again and again while it is in the picture. */
    val barcodes: Flow<String>

    /** Takes a photo and returns the text on it: see [bestFirst]. Empty when there is none, null when it failed. */
    suspend fun readLabel(): List<String>?

    /** Takes a photo that the member wants to add to a wine they tell Cellarion about. Null when it failed. */
    suspend fun photoToSend(): LabelPhoto?

    /** False for a phone without a light beside its camera. */
    val hasLight: Boolean

    /** The light can go off by itself, for example while the member takes a call. */
    val isLit: StateFlow<Boolean>

    fun light(on: Boolean)
}

enum class CameraStatus {
    WORKS,

    /** Another app has it, or the phone does not give it now. It comes back by itself. */
    BUSY,

    /** This phone has none that an app can use. */
    NONE,
}
