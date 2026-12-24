package app.cellarion.scan.connect

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.cellarion.addon.Server
import app.cellarion.addon.TypedAddress

/** The member's own server, as they type it. What is wrong is only said after they pressed the button. */
class OwnServerForm(server: Server? = null) {
    val address = TextFieldState(server?.address.orEmpty())
    val clientId = TextFieldState(server?.clientId.orEmpty())
    private var isChecked by mutableStateOf(false)

    private val typed: TypedAddress get() = TypedAddress.of(address.text.toString())

    /** Plain http, at home. The member hears that others there could read along. */
    val isNotEncrypted: Boolean get() = (typed as? TypedAddress.Good)?.isEncrypted == false
    val needsHttps: Boolean get() = isChecked && typed == TypedAddress.NeedsHttps
    val isAddressWrong: Boolean get() = isChecked && typed == TypedAddress.NotAnAddress
    val isIdMissing: Boolean get() = isChecked && clientId.text.isBlank()

    /** Null when something is missing or wrong. */
    fun toServer(): Server? {
        isChecked = true
        val good = typed as? TypedAddress.Good ?: return null
        val id = clientId.text.trim().toString()
        return if (id.isEmpty()) null else Server(good.address, id)
    }
}
