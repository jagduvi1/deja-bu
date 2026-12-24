package app.cellarion.scan.camera

import kotlinx.coroutines.flow.Flow

/**
 * The camera, and the two ways to read from it. Reading happens on the phone: a photo is read and then thrown away.
 * It is never stored and never sent.
 */
interface LabelReader {
    /** The digits of the barcodes the camera sees. The same one comes again and again while it is in the picture. */
    val barcodes: Flow<String>

    /** Takes a photo and returns the lines of text on it, in any order. Empty when there is none. */
    suspend fun readLabel(): List<String>

    fun light(on: Boolean)
}
