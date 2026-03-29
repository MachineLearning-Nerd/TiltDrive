package com.steerwheel.tv.discovery

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.util.Log
import com.steerwheel.shared.Constants

class ServiceAdvertiser(context: Context) {
    private val nsdManager = context.getSystemService(Context.NSD_SERVICE) as NsdManager
    private var registrationListener: NsdManager.RegistrationListener? = null

    fun startAdvertising() {
        val serviceInfo = NsdServiceInfo().apply {
            serviceName = Constants.SERVICE_NAME
            serviceType = Constants.SERVICE_TYPE
            port = Constants.SERVER_PORT
        }
        registrationListener = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(info: NsdServiceInfo) { Log.i(TAG, "mDNS registered: ${info.serviceName}") }
            override fun onRegistrationFailed(info: NsdServiceInfo, errorCode: Int) { Log.e(TAG, "mDNS registration failed: $errorCode") }
            override fun onServiceUnregistered(info: NsdServiceInfo) { Log.i(TAG, "mDNS unregistered") }
            override fun onUnregistrationFailed(info: NsdServiceInfo, errorCode: Int) { Log.e(TAG, "mDNS unregistration failed: $errorCode") }
        }
        nsdManager.registerService(serviceInfo, NsdManager.PROTOCOL_DNS_SD, registrationListener)
    }

    fun stopAdvertising() {
        registrationListener?.let { try { nsdManager.unregisterService(it) } catch (e: Exception) { Log.w(TAG, "Failed to unregister", e) } }
        registrationListener = null
    }

    companion object { private const val TAG = "ServiceAdvertiser" }
}
