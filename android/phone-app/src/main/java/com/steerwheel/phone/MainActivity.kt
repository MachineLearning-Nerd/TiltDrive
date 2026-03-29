package com.steerwheel.phone

import android.os.Bundle
import android.util.Log
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.*
import androidx.lifecycle.lifecycleScope
import com.steerwheel.phone.network.ServiceDiscovery
import com.steerwheel.phone.network.WebSocketClient
import com.steerwheel.phone.sensor.SensorController
import com.steerwheel.phone.ui.ControllerScreen
import com.steerwheel.phone.ui.theme.SteerWheelTheme
import com.steerwheel.shared.Constants
import com.steerwheel.shared.SteerMessage
import com.steerwheel.shared.SteeringProcessor
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private lateinit var sensorController: SensorController
    private lateinit var wsClient: WebSocketClient
    private lateinit var serviceDiscovery: ServiceDiscovery
    private val steeringProcessor = SteeringProcessor()

    private var calibrationOffset = 0f
    private var sensitivity = Constants.DEFAULT_SENSITIVITY
    private var lastSendTime = 0L
    private var currentAxisValue = 0f

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        sensorController = SensorController(this)
        wsClient = WebSocketClient()
        serviceDiscovery = ServiceDiscovery(this)

        lifecycleScope.launch {
            serviceDiscovery.discovered.collect { service ->
                if (service != null) {
                    Log.i(TAG, "TV found at ${service.host}:${service.port}")
                    wsClient.connect(service.host, service.port)
                }
            }
        }

        sensorController.setOnTiltListener { angles ->
            val result = steeringProcessor.process(angles.gamma, calibrationOffset, sensitivity)
            currentAxisValue = result.axisValue

            val now = System.currentTimeMillis()
            if (now - lastSendTime >= Constants.SEND_INTERVAL_MS) {
                lastSendTime = now
                wsClient.send(SteerMessage.Orientation(steering = result.axisValue, rawBeta = angles.beta))
            }
        }

        setContent {
            val isConnected by wsClient.connected.collectAsState()
            val latencyMs by wsClient.latencyMs.collectAsState()
            var axisDisplay by remember { mutableFloatStateOf(0f) }
            var sensDisplay by remember { mutableFloatStateOf(sensitivity) }

            LaunchedEffect(Unit) {
                while (true) {
                    axisDisplay = currentAxisValue
                    kotlinx.coroutines.delay(16)
                }
            }

            SteerWheelTheme {
                ControllerScreen(
                    axisValue = axisDisplay,
                    isConnected = isConnected,
                    latencyMs = latencyMs,
                    sensitivity = sensDisplay,
                    onSensitivityChange = { sensDisplay = it; sensitivity = it },
                    onCalibrate = { calibrationOffset = currentAxisValue * Constants.MAX_ANGLE; steeringProcessor.reset() },
                    onButtonPress = { name, pressed -> wsClient.send(SteerMessage.Button(name = name, pressed = pressed)) },
                    onUrlSubmit = { url -> wsClient.send(SteerMessage.Url(url = url)) },
                )
            }
        }
    }

    override fun onResume() { super.onResume(); sensorController.start(); serviceDiscovery.startDiscovery() }
    override fun onPause() { super.onPause(); sensorController.stop(); serviceDiscovery.stopDiscovery() }
    override fun onDestroy() { super.onDestroy(); wsClient.disconnect() }

    companion object { private const val TAG = "PhoneMainActivity" }
}
