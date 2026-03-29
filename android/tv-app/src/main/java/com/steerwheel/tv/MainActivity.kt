package com.steerwheel.tv

import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import com.steerwheel.shared.SteerMessage
import com.steerwheel.tv.discovery.ServiceAdvertiser
import com.steerwheel.tv.server.WebSocketServer
import com.steerwheel.tv.ui.GameScreen
import com.steerwheel.tv.ui.HomeScreen
import com.steerwheel.tv.webview.GameWebView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.File

private val DarkColors = darkColorScheme(
    primary = Color(0xFF3B82F6),
    background = Color(0xFF0A0A0F),
    surface = Color(0xFF1A1A24),
)

class MainActivity : ComponentActivity() {
    private lateinit var wsServer: WebSocketServer
    private lateinit var serviceAdvertiser: ServiceAdvertiser
    private var gameWebView: GameWebView? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val keystoreFile = File(filesDir, "keystore.jks")
        wsServer = WebSocketServer(keystoreFile)
        serviceAdvertiser = ServiceAdvertiser(this)

        wsServer.start()
        serviceAdvertiser.startAdvertising()
        Log.i(TAG, "Server started, mDNS advertising")

        setContent {
            val isConnected by wsServer.connectionState.collectAsState(initial = false)
            var steeringValue by remember { mutableFloatStateOf(0f) }
            var gameUrl by remember { mutableStateOf<String?>(null) }

            LaunchedEffect(Unit) {
                wsServer.messages.collect { msg ->
                    when (msg) {
                        is SteerMessage.Orientation -> {
                            steeringValue = msg.steering
                            gameWebView?.let { wv ->
                                launch(Dispatchers.Main) { wv.updateSteering(msg) }
                            }
                        }
                        is SteerMessage.Button -> {
                            gameWebView?.let { wv ->
                                launch(Dispatchers.Main) { wv.updateButton(msg) }
                            }
                        }
                        is SteerMessage.Url -> {
                            gameUrl = msg.url
                        }
                    }
                }
            }

            MaterialTheme(colorScheme = DarkColors) {
                if (gameUrl != null) {
                    GameScreen(
                        gameUrl = gameUrl!!,
                        steeringValue = steeringValue,
                        isPhoneConnected = isConnected,
                        onWebViewCreated = { gameWebView = it },
                    )
                } else {
                    HomeScreen(
                        isPhoneConnected = isConnected,
                        onNavigateToGame = {},
                    )
                }
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        serviceAdvertiser.stopAdvertising()
        wsServer.stop()
        gameWebView?.destroy()
    }

    companion object {
        private const val TAG = "TVMainActivity"
    }
}
