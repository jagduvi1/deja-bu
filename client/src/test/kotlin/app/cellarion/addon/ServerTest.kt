package app.cellarion.addon

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class ServerTest {
    @Test
    fun `an address works with and without a slash at the end`() {
        listOf("https://cellarion.example", "https://cellarion.example/").forEach {
            assertEquals("https://cellarion.example/api/add-ons/me", Server(it, "app").url("api/add-ons/me").toString())
        }
    }

    @Test
    fun `keys are never sent to an address without https`() {
        assertFailsWith<IllegalArgumentException> { Server("http://cellarion.example", "app") }
        assertFailsWith<IllegalArgumentException> { Server("http://localhost.example", "app") }
        assertFailsWith<IllegalArgumentException> { Server("cellarion.example", "app") }
    }

    @Test
    fun `this device may be plain http`() {
        Server("http://localhost:8080", "app")
        Server("http://127.0.0.1:8080", "app")
    }
}
