package com.steerwheel.phone.network

import android.util.Log
import com.steerwheel.shared.Constants
import com.steerwheel.shared.SteerMessage
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import okhttp3.*
import java.security.cert.X509Certificate
import java.util.concurrent.TimeUnit
import javax.net.ssl.*

class WebSocketClient {
    private var webSocket: WebSocket? = null
    private var scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private var reconnectAttempt = 0

    private val _connected = MutableStateFlow(false)
    val connected: StateFlow<Boolean> = _connected

    private val _latencyMs = MutableStateFlow<Long?>(null)
    val latencyMs: StateFlow<Long?> = _latencyMs

    private var pingStart = 0L
    private var pingJob: Job? = null

    private val trustAllCerts = arrayOf<TrustManager>(object : X509TrustManager {
        override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) {}
        override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) {}
        override fun getAcceptedIssuers(): Array<X509Certificate> = arrayOf()
    })

    private val client: OkHttpClient by lazy {
        val sslContext = SSLContext.getInstance("TLS").apply {
            init(null, trustAllCerts, java.security.SecureRandom())
        }
        OkHttpClient.Builder()
            .sslSocketFactory(sslContext.socketFactory, trustAllCerts[0] as X509TrustManager)
            .hostnameVerifier { _, _ -> true }
            .readTimeout(0, TimeUnit.MILLISECONDS)
            .build()
    }

    fun connect(host: String, port: Int = Constants.SERVER_PORT) {
        val url = "wss://$host:$port${Constants.WS_PATH}"
        val request = Request.Builder().url(url).build()

        webSocket = client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(ws: WebSocket, response: Response) {
                Log.i(TAG, "Connected to $url")
                _connected.value = true
                reconnectAttempt = 0
                startPingLoop()
            }

            override fun onMessage(ws: WebSocket, text: String) {
                if (text == "pong") {
                    _latencyMs.value = System.currentTimeMillis() - pingStart
                }
            }

            override fun onClosed(ws: WebSocket, code: Int, reason: String) {
                _connected.value = false
                stopPingLoop()
            }

            override fun onFailure(ws: WebSocket, t: Throwable, response: Response?) {
                Log.w(TAG, "Connection failed: ${t.message}")
                _connected.value = false
                stopPingLoop()
                scheduleReconnect(host, port)
            }
        })
    }

    fun send(msg: SteerMessage) {
        if (_connected.value) {
            webSocket?.send(SteerMessage.toJson(msg))
        }
    }

    fun disconnect() {
        stopPingLoop()
        webSocket?.close(1000, "bye")
        webSocket = null
        _connected.value = false
    }

    private fun startPingLoop() {
        stopPingLoop()
        pingJob = scope.launch {
            while (isActive) {
                delay(Constants.PING_INTERVAL_MS)
                pingStart = System.currentTimeMillis()
                webSocket?.send("ping")
            }
        }
    }

    private fun stopPingLoop() {
        pingJob?.cancel()
        pingJob = null
    }

    private fun scheduleReconnect(host: String, port: Int) {
        val delay = Constants.RECONNECT_DELAYS_MS[
            reconnectAttempt.coerceAtMost(Constants.RECONNECT_DELAYS_MS.size - 1)
        ]
        reconnectAttempt++
        scope.launch { delay(delay); connect(host, port) }
    }

    companion object {
        private const val TAG = "WebSocketClient"
    }
}
