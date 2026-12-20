package com.example.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import com.example.model.UpstreamNetworkType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Monitors the phone's active upstream internet connection (Mobile Data, Wi-Fi, Ethernet, VPN)
 * using ConnectivityManager.NetworkCallback so the proxy always knows which source is active.
 */
class UpstreamNetworkMonitor(context: Context) {

    private val connectivityManager =
        context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    private val _upstreamType = MutableStateFlow(detectCurrentType())
    val upstreamType: StateFlow<UpstreamNetworkType> = _upstreamType.asStateFlow()

    @Volatile
    var activeUpstreamNetwork: Network? = connectivityManager.activeNetwork
        private set

    private var registered = false

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            refreshState(network)
        }

        override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
            refreshState(network, networkCapabilities)
        }

        override fun onLost(network: Network) {
            if (activeUpstreamNetwork == network) {
                activeUpstreamNetwork = null
            }
            _upstreamType.value = detectCurrentType()
        }
    }

    fun startMonitoring() {
        if (registered) return
        val request = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()
        try {
            connectivityManager.registerNetworkCallback(request, networkCallback)
            registered = true
        } catch (_: SecurityException) {
            _upstreamType.value = detectCurrentType()
        } catch (_: RuntimeException) {
            _upstreamType.value = detectCurrentType()
        }
        refreshState()
    }

    fun stopMonitoring() {
        if (!registered) return
        try {
            connectivityManager.unregisterNetworkCallback(networkCallback)
        } catch (_: IllegalArgumentException) {
            // Already unregistered
        } finally {
            registered = false
        }
    }

    fun refreshState(
        candidateNetwork: Network? = null,
        candidateCaps: NetworkCapabilities? = null,
    ) {
        val network = candidateNetwork ?: connectivityManager.activeNetwork
        val caps = candidateCaps ?: network?.let { connectivityManager.getNetworkCapabilities(it) }
        activeUpstreamNetwork = if (caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true) {
            network
        } else {
            connectivityManager.activeNetwork
        }
        _upstreamType.value = classifyCapabilities(
            activeUpstreamNetwork?.let { connectivityManager.getNetworkCapabilities(it) }
        )
    }

    private fun detectCurrentType(): UpstreamNetworkType {
        val network = connectivityManager.activeNetwork ?: return UpstreamNetworkType.OFFLINE
        val caps = connectivityManager.getNetworkCapabilities(network) ?: return UpstreamNetworkType.OFFLINE
        return classifyCapabilities(caps)
    }

    private fun classifyCapabilities(caps: NetworkCapabilities?): UpstreamNetworkType {
        if (caps == null) return UpstreamNetworkType.OFFLINE
        val hasInternet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        if (!hasInternet) return UpstreamNetworkType.OFFLINE
        return when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> UpstreamNetworkType.VPN
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> UpstreamNetworkType.WIFI
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> UpstreamNetworkType.MOBILE_DATA
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> UpstreamNetworkType.ETHERNET
            else -> UpstreamNetworkType.OFFLINE
        }
    }
}
