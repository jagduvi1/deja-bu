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
        assertEquals("192.168.1.10:8080", Server("http://192.168.1.10:8080/", "app").name)
    }

    @Test
    fun `keys are never sent to an address without https`() {
        val outside = listOf(
            "http://cellarion.example",
            "http://localhost.example",
            "http://172.32.0.1",
            "http://192.169.1.10",
            "http://11.0.0.1",
            "http://192.168.1.10.example",
            "http://local.example",
            // 1.1.1.1, written as one number.
            "http://16843009",
            "http://[2001:db8::1]",
            "cellarion.example",
        )
        outside.forEach { assertFailsWith<IllegalArgumentException>(it) { Server(it, "app") } }
    }

    @Test
    fun `a server at home may be plain http`() {
        val atHome = listOf(
            "http://localhost:8080",
            "http://127.0.0.1:8080",
            "http://192.168.1.10",
            "http://10.0.0.5:8080",
            "http://172.16.0.1",
            "http://172.31.255.255",
            "http://[fd12:3456:789a::1]",
            "http://raspberrypi",
            "http://wine.local",
            "http://nas.home.arpa",
        )
        atHome.forEach { Server(it, "app") }
    }

    @Test
    fun `an address is read the way people type it`() {
        fun good(address: String, isEncrypted: Boolean = true) = TypedAddress.Good(address, isEncrypted)
        val typed = mapOf(
            "wine.example.com" to good("https://wine.example.com/"),
            " https://wine.example.com " to good("https://wine.example.com/"),
            "HTTPS://Wine.Example.com/cellars?a=b#c" to good("https://wine.example.com/"),
            "wine.example.com:8443" to good("https://wine.example.com:8443/"),
            "http://192.168.1.10:8080" to good("http://192.168.1.10:8080/", isEncrypted = false),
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
