package app.cellarion.scan.phone

import android.app.Application
import android.net.ConnectivityManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class PhoneNetworkTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val connectivity = context.getSystemService(ConnectivityManager::class.java)
    private val home = checkNotNull(connectivity.activeNetwork)
    private val network = PhoneNetwork(context)
    private val phone = shadowOf(connectivity).networkCallbacks.single()

    @Test
    fun `the network comes and goes`() {
        assertTrue(network.isThere.value)
        phone.onLost(home)
        assertFalse(network.isThere.value)
        phone.onAvailable(home)
        assertTrue(network.isThere.value)
    }

    @Test
    fun `waiting ends when the network is back, or when the time is over`() = runTest {
        assertTrue(network.within(50_000))
        phone.onLost(home)

        val back = async { network.within(50_000) }
        advanceTimeBy(20_000)
        phone.onAvailable(home)
        assertTrue(back.await())

        phone.onLost(home)
        val before = currentTime
        assertFalse(network.within(50_000))
        assertEquals(50_000, currentTime - before)
    }
}
