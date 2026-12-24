package app.cellarion.scan.phone

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/** Whether the phone has a network. Not whether it reaches the internet: a server at home does not need that. */
class PhoneNetwork(context: Context) {
    private val connectivity = context.getSystemService(ConnectivityManager::class.java)
    private val state = MutableStateFlow(connectivity.activeNetwork != null)
    val isThere: StateFlow<Boolean> get() = state

    init {
        connectivity.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                state.value = true
            }

            /** Only when no other network has taken its place. */
            override fun onLost(network: Network) {
                state.value = false
            }
        })
    }

    /** Waits until there is a network. False when there is still none after that time. */
    suspend fun within(milliseconds: Long): Boolean =
        withTimeoutOrNull(milliseconds.milliseconds) { state.first { it } } ?: false
}
