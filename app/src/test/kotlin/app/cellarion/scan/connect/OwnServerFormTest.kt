package app.cellarion.scan.connect

import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import app.cellarion.addon.Server
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class OwnServerFormTest {
    private fun form(address: String, id: String = "addon_1") = OwnServerForm().apply {
        this.address.setTextAndPlaceCursorAtEnd(address)
        clientId.setTextAndPlaceCursorAtEnd(id)
    }

    @Test
    fun `an address without https in front is https`() {
        val server = form("wine.example.com", " addon_1 ").toServer()
        assertEquals(Server("https://wine.example.com/", "addon_1"), server)
    }

    @Test
    fun `what is wrong is only said after the button`() {
        val form = form("", id = "")
        assertFalse(form.isAddressWrong || form.needsHttps || form.isIdMissing)
        assertNull(form.toServer())
        assertTrue(form.isAddressWrong && form.isIdMissing)
        assertFalse(form.needsHttps)
    }

    @Test
    fun `plain http is for home, and the form says what it means`() {
        val atHome = form("http://192.168.1.10:8080")
        assertTrue(atHome.isNotEncrypted)
        assertEquals("192.168.1.10:8080", atHome.toServer()?.name)

        val outside = form("http://wine.example.com")
        assertFalse(outside.isNotEncrypted)
        assertNull(outside.toServer())
        assertTrue(outside.needsHttps)
        assertFalse(outside.isAddressWrong)
    }

    @Test
    fun `the form opens with the server that is in use`() {
        val server = Server("https://wine.example.com/", "addon_1")
        assertEquals(server, OwnServerForm(server).toServer())
    }
}
