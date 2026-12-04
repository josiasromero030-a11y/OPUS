package app.podium

import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

private fun NetworkCapabilities?.hasValidatedInternet(): Boolean =
    this?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true &&
        hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)

@Composable
internal fun rememberValidatedInternet(): Boolean {
    val manager = LocalContext.current.getSystemService(ConnectivityManager::class.java)
    val connected = remember(manager) {
        mutableStateOf(manager?.getNetworkCapabilities(manager.activeNetwork).hasValidatedInternet())
    }
    DisposableEffect(manager) {
        if (manager == null) return@DisposableEffect onDispose {}
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
                if (manager.activeNetwork == network) connected.value = capabilities.hasValidatedInternet()
            }

            override fun onLost(network: Network) {
                connected.value = manager.getNetworkCapabilities(manager.activeNetwork).hasValidatedInternet()
            }
        }
        manager.registerDefaultNetworkCallback(callback)
        connected.value = manager.getNetworkCapabilities(manager.activeNetwork).hasValidatedInternet()
        onDispose { manager.unregisterNetworkCallback(callback) }
    }
    return connected.value
}
