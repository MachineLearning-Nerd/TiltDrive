package com.steerwheel.phone.network

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.util.Log
import com.steerwheel.shared.Constants
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

data class DiscoveredService(val host: String, val port: Int)

class ServiceDiscovery(context: Context) {
    private val nsdManager = context.getSystemService(Context.NSD_SERVICE) as NsdManager
    private var discoveryListener: NsdManager.DiscoveryListener? = null

    private val _discovered = MutableStateFlow<DiscoveredService?>(null)
    val discovered: StateFlow<DiscoveredService?> = _discovered

    fun startDiscovery() {
        discoveryListener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(serviceType: String) { Log.i(TAG, "Discovery started") }
            override fun onServiceFound(info: NsdServiceInfo) {
                Log.i(TAG, "Service found: ${info.serviceName}")
                if (info.serviceName.contains(Constants.SERVICE_NAME)) {
                    nsdManager.resolveService(info, object : NsdManager.ResolveListener {
                        override fun onResolveFailed(info: NsdServiceInfo, errorCode: Int) { Log.e(TAG, "Resolve failed: $errorCode") }
                        override fun onServiceResolved(info: NsdServiceInfo) {
                            val host = info.host.hostAddress ?: return
                            Log.i(TAG, "Resolved: $host:${info.port}")
                            _discovered.value = DiscoveredService(host, info.port)
                        }
                    })
                }
            }
            override fun onServiceLost(info: NsdServiceInfo) { _discovered.value = null }
            override fun onDiscoveryStopped(serviceType: String) { Log.i(TAG, "Discovery stopped") }
            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) { Log.e(TAG, "Start failed: $errorCode") }
            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) { Log.e(TAG, "Stop failed: $errorCode") }
        }
        nsdManager.discoverServices(Constants.SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, discoveryListener)
    }

    fun stopDiscovery() {
        discoveryListener?.let { try { nsdManager.stopServiceDiscovery(it) } catch (e: Exception) { Log.w(TAG, "Failed to stop", e) } }
        discoveryListener = null
    }

    companion object { private const val TAG = "ServiceDiscovery" }
}
