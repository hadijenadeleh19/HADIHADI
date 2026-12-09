package com.example.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import com.example.data.NetworkStatus
import com.example.data.NetworkTransport
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class NetworkMonitor(context: Context) {

  private val cm =
    context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

  private val _status = MutableStateFlow(readCurrentStatus())
  val status: StateFlow<NetworkStatus> = _status.asStateFlow()

  private var registered = false

  private val callback =
    object : ConnectivityManager.NetworkCallback() {
      override fun onAvailable(network: Network) {
        _status.value = readCurrentStatus()
      }

      override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
        _status.value = readCurrentStatus()
      }

      override fun onLost(network: Network) {
        _status.value = readCurrentStatus()
      }
    }

  fun start() {
    if (registered) return
    _status.value = readCurrentStatus()
    runCatching {
      cm.registerDefaultNetworkCallback(callback)
      registered = true
    }
  }

  fun stop() {
    if (!registered) return
    runCatching { cm.unregisterNetworkCallback(callback) }
    registered = false
  }

  @Suppress("DEPRECATION")
  private fun readCurrentStatus(): NetworkStatus {
    val active = cm.activeNetwork
    val caps = active?.let { cm.getNetworkCapabilities(it) }
    val allNetworks = cm.allNetworks
    val anyVpn =
      (caps?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true) ||
        allNetworks.any { net ->
          cm.getNetworkCapabilities(net)?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true
        }

    val transport =
      when {
        caps == null -> NetworkTransport.OFFLINE
        !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) -> NetworkTransport.OFFLINE
        caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> NetworkTransport.WIFI
        caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> NetworkTransport.CELLULAR
        else -> NetworkTransport.OTHER
      }

    return NetworkStatus(transport = transport, isVpnActive = anyVpn)
  }
}
