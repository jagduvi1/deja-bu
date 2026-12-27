package app.cellarion.scan.connect

import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import app.cellarion.scan.TestApp.Companion.OWN_SERVER
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class OwnServerFormTest {
    private fun form(address: String) = OwnServerForm().apply { this.address.setTextAndPlaceCursorAtEnd(address) }

    @Test
    fun `an address without https in front is https`() {
        assertEquals(OWN_SERVER, form("wine.example.com").toServer())
    }

    @Test
    fun `what is wrong is only said after the button`() {
        val form = form("")
        assertFalse(form.isAddressWrong || form.needsHttps)
        assertNull(form.toServer())
        assertTrue(form.isAddressWrong)
        assertFalse(form.needsHttps)
    }

    @Test
    fun `plain http is refused, at home too`() {
        for (address in listOf("http://wine.example.com", "http://192.168.1.10:8080", "http://localhost")) {
            val form = form(address)
            assertNull(form.toServer(), address)
            assertTrue(form.needsHttps, address)
            assertFalse(form.isAddressWrong, address)
        }
        assertEquals("192.168.1.10:8080", form("192.168.1.10:8080").toServer()?.name)
    }

    @Test
    fun `the form opens with the server that is in use`() {
        assertEquals(OWN_SERVER, OwnServerForm(OWN_SERVER).toServer())
    }
}
