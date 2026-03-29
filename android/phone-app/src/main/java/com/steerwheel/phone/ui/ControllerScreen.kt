package com.steerwheel.phone.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.steerwheel.phone.ui.components.DriveButton
import com.steerwheel.phone.ui.components.SteeringWheel
import com.steerwheel.phone.ui.theme.*

@Composable
fun ControllerScreen(
    axisValue: Float,
    isConnected: Boolean,
    latencyMs: Long?,
    sensitivity: Float,
    onSensitivityChange: (Float) -> Unit,
    onCalibrate: () -> Unit,
    onButtonPress: (name: String, pressed: Boolean) -> Unit,
    onUrlSubmit: (String) -> Unit,
) {
    var urlText by remember { mutableStateOf("https://slowroads.io") }

    Column(modifier = Modifier.fillMaxSize().background(Color(0xFF0A0A0F))) {
        Row(
            modifier = Modifier.fillMaxWidth().background(Color(0xFF1A1A24)).padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = if (isConnected) "Connected" else "Searching TV...",
                fontSize = 11.sp,
                color = if (isConnected) Color(0xFF4ADE80) else Color(0xFFF87171),
            )
            Text(latencyMs?.let { "${it}ms" } ?: "--ms", fontSize = 11.sp, color = Color(0xFF64748B), fontFamily = FontFamily.Monospace)
        }

        Row(modifier = Modifier.weight(1f)) {
            Column(modifier = Modifier.weight(1f).padding(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                DriveButton("GAS", GasBg, GasGreen, { onButtonPress("gas", it) }, Modifier.weight(1f).fillMaxWidth())
                DriveButton("BRAKE", BrakeBg, BrakeRed, { onButtonPress("brake", it) }, Modifier.weight(1f).fillMaxWidth())
            }

            Column(
                modifier = Modifier.weight(2f).padding(6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                SteeringWheel(axisValue = axisValue)
                Spacer(Modifier.height(4.dp))
                Button(onClick = onCalibrate, colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1E293B)), modifier = Modifier.fillMaxWidth(0.7f)) {
                    Text("CALIBRATE", fontSize = 12.sp, letterSpacing = 1.sp)
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth(0.7f)) {
                    Text("Sens", fontSize = 10.sp, color = Color(0xFF64748B))
                    Slider(value = sensitivity, onValueChange = onSensitivityChange, valueRange = 0.05f..2f, modifier = Modifier.weight(1f).padding(horizontal = 4.dp))
                    Text(String.format("%.2f", sensitivity), fontSize = 11.sp, color = Color(0xFF94A3B8), fontFamily = FontFamily.Monospace)
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth(0.8f)) {
                    OutlinedTextField(
                        value = urlText, onValueChange = { urlText = it },
                        label = { Text("Game URL", fontSize = 10.sp) },
                        singleLine = true, modifier = Modifier.weight(1f),
                        textStyle = LocalTextStyle.current.copy(fontSize = 12.sp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Button(onClick = { onUrlSubmit(urlText) }, enabled = isConnected && urlText.isNotBlank()) {
                        Text("GO", fontSize = 12.sp)
                    }
                }
            }

            Column(modifier = Modifier.weight(1f).padding(6.dp), verticalArrangement = Arrangement.Center) {
                DriveButton("HB", HandbrakeBg, HandbrakeYellow, { onButtonPress("handbrake", it) }, Modifier.fillMaxHeight(0.5f).fillMaxWidth())
            }
        }
    }
}
