package app.cellarion.addon

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class ServerTest {
    @Test
    fun `an address works with and without a slash at the end`() {
        listOf("https://cellarion.example", "https://cellarion.example/").forEach {
            assertEquals("https://cellarion.example/api/add-ons/me", Server(it, "app").url("api/add-ons/me").toString())
            assertEquals("cellarion.example", Server(it, "app").name)
        }
        assertEquals("192.168.1.10:8080", Server("https://192.168.1.10:8080/", "app").name)
    }

    @Test
    fun `keys are never sent to an address without https, at home neither`() {
        val refused = listOf(
            "http://cellarion.example",
            "http://192.168.1.10",
            "http://10.0.0.5:8080",
            "http://[fd12:3456:789a::1]",
            "http://raspberrypi",
            "http://wine.local",
            "http://localhost.example",
            "http://127.0.0.1.example",
            // 1.1.1.1, written as one number.
            "http://16843009",
            "cellarion.example",
        )
        refused.forEach { assertFailsWith<IllegalArgumentException>(it) { Server(it, "app") } }
    }

    @Test
    fun `only this device itself may do without, and nobody can type it`() {
        for (address in listOf("http://localhost:8080", "http://127.0.0.1:8080", "http://[::1]:8080")) {
            Server(address, "app")
            assertEquals(TypedAddress.NeedsHttps, TypedAddress.of(address), address)
        }
    }

    @Test
    fun `an address is read the way people type it`() {
        fun good(address: String) = TypedAddress.Good(address)
        val typed = mapOf(
            "wine.example.com" to good("https://wine.example.com/"),
            " https://wine.example.com " to good("https://wine.example.com/"),
            "HTTPS://Wine.Example.com/cellars?a=b#c" to good("https://wine.example.com/"),
            "wine.example.com:8443" to good("https://wine.example.com:8443/"),
            "http://192.168.1.10:8080" to TypedAddress.NeedsHttps,
            "192.168.1.10" to good("https://192.168.1.10/"),
            "http://wine.example.com" to TypedAddress.NeedsHttps,
            "" to TypedAddress.NotAnAddress,
            "my server" to TypedAddress.NotAnAddress,
            "ftp://wine.example.com" to TypedAddress.NotAnAddress,
            "https://me:secret@wine.example.com" to TypedAddress.NotAnAddress,
        )
        typed.forEach { (text, address) -> assertEquals(address, TypedAddress.of(text), text) }
    }
}
