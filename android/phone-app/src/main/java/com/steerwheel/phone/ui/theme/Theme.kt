package com.steerwheel.phone.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val DarkColors = darkColorScheme(
    primary = Color(0xFF3B82F6),
    onPrimary = Color.White,
    background = Color(0xFF0A0A0F),
    onBackground = Color(0xFFE0E0E0),
    surface = Color(0xFF1A1A24),
    onSurface = Color(0xFFE0E0E0),
    error = Color(0xFFF87171),
)

val GasGreen = Color(0xFF4ADE80)
val BrakeRed = Color(0xFFFCA5A5)
val HandbrakeYellow = Color(0xFFFBBF24)
val GasBg = Color(0xFF166534)
val BrakeBg = Color(0xFF991B1B)
val HandbrakeBg = Color(0xFF92400E)

@Composable
fun SteerWheelTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = DarkColors, content = content)
}
