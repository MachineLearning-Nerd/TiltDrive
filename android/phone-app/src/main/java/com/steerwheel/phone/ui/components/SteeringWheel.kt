package com.steerwheel.phone.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs

@Composable
fun SteeringWheel(axisValue: Float, modifier: Modifier = Modifier) {
    val intensity = abs(axisValue)
    val color = when {
        intensity > 0.8f -> Color(0xFFEF4444)
        intensity > 0.5f -> Color(0xFFF59E0B)
        else -> Color(0xFF3B82F6)
    }

    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = modifier) {
        Canvas(modifier = Modifier.size(120.dp).padding(4.dp)) {
            val center = Offset(size.width / 2, size.height / 2)
            val radius = size.minDimension / 2 - 8f
            drawCircle(color = color.copy(alpha = 0.3f), radius = radius, center = center, style = Stroke(width = 6f))
            drawCircle(color = color, radius = 8f, center = center)
            val rotationDegrees = axisValue * 90f
            rotate(rotationDegrees, pivot = center) {
                drawLine(
                    color = color,
                    start = Offset(center.x, center.y - radius * 0.2f),
                    end = Offset(center.x, center.y - radius * 0.85f),
                    strokeWidth = 6f, cap = StrokeCap.Round,
                )
            }
        }
        Text(
            text = String.format("%.2f", axisValue),
            fontSize = 20.sp, fontWeight = FontWeight.Bold, color = color,
        )
    }
}
