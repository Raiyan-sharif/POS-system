package com.supperpos.core.sync

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.CopyOnWriteArrayList
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

interface NetworkStateProvider {
    val isOnline: StateFlow<Boolean>
    val isUnmetered: StateFlow<Boolean>
    fun addOnRegainedListener(listener: () -> Unit)
}

@Singleton
class AndroidNetworkMonitor @Inject constructor(@ApplicationContext context: Context) : NetworkStateProvider {

    private val connectivityManager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
    private val listeners = CopyOnWriteArrayList<() -> Unit>()

    private val _isOnline = MutableStateFlow(readOnlineNow())
    override val isOnline: StateFlow<Boolean> = _isOnline.asStateFlow()

    private val _isUnmetered = MutableStateFlow(readUnmeteredNow())
    override val isUnmetered: StateFlow<Boolean> = _isUnmetered.asStateFlow()

    init {
        registerCallbackSafely()
    }

    override fun addOnRegainedListener(listener: () -> Unit) {
        listeners += listener
    }

    private fun readOnlineNow(): Boolean {
        val cm = connectivityManager ?: return false
        return runCatching {
            val net = cm.activeNetwork ?: return@runCatching false
            val caps = cm.getNetworkCapabilities(net) ?: return@runCatching false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        }.getOrDefault(false)
    }

    private fun readUnmeteredNow(): Boolean {
        val cm = connectivityManager ?: return false
        return runCatching {
            val net = cm.activeNetwork ?: return@runCatching false
            val caps = cm.getNetworkCapabilities(net) ?: return@runCatching false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
        }.getOrDefault(false)
    }

    private fun registerCallbackSafely() {
        val cm = connectivityManager ?: return
        runCatching {
            val req = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            cm.registerNetworkCallback(
                req,
                object : ConnectivityManager.NetworkCallback() {
                    override fun onAvailable(network: Network) {
                        val wasOffline = !_isOnline.value
                        _isOnline.value = true
                        _isUnmetered.value = readUnmeteredNow()
                        if (wasOffline) listeners.forEach { it() }
                    }

                    override fun onLost(network: Network) {
                        _isOnline.value = readOnlineNow()
                        _isUnmetered.value = readUnmeteredNow()
                    }

                    override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                        _isOnline.value = networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                        _isUnmetered.value = networkCapabilities.hasCapability(
                            NetworkCapabilities.NET_CAPABILITY_NOT_METERED
                        )
                    }
                }
            )
        }
    }
}
