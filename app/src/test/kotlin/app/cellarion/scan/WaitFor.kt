package app.cellarion.scan

import android.os.Looper
import org.robolectric.Shadows.shadowOf

/** For the real parts: the network and the file work on other threads, and the screens on this one. */
fun waitFor(what: String, isThere: () -> Boolean) {
    val end = System.currentTimeMillis() + 10_000
    while (!isThere()) {
        check(System.currentTimeMillis() < end) { "Still waiting for $what" }
        shadowOf(Looper.getMainLooper()).idle()
        Thread.sleep(5)
    }
}
