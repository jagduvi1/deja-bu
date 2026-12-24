package app.cellarion.scan.connect

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.cellarion.addon.Server
import app.cellarion.addon.TypedAddress
import app.cellarion.scan.CLIENT_ID

/** The member's own server, as they type its address. What is wrong is only said after they pressed the button. */
class OwnServerForm(server: Server? = null) {
    val address = TextFieldState(server?.address.orEmpty())
    private var isChecked by mutableStateOf(false)

    private val typed: TypedAddress get() = TypedAddress.of(address.text.toString())

    /** Plain http, at home. The member hears that others there could read along. */
    val isNotEncrypted: Boolean get() = (typed as? TypedAddress.Good)?.isEncrypted == false
    val needsHttps: Boolean get() = isChecked && typed == TypedAddress.NeedsHttps
    val isAddressWrong: Boolean get() = isChecked && typed == TypedAddress.NotAnAddress

    /** Null when the address is missing or wrong. */
    fun toServer(): Server? {
        isChecked = true
        return (typed as? TypedAddress.Good)?.let { Server(it.address, CLIENT_ID) }
    }
}
