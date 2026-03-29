package com.steerwheel.phone.ui.components

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.gestures.awaitEachGesture

@Composable
fun DriveButton(
    label: String,
    backgroundColor: Color,
    textColor: Color,
    onPressChange: (pressed: Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    var isPressed by remember { mutableStateOf(false) }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (isPressed) backgroundColor.copy(alpha = 0.85f) else backgroundColor)
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitPointerEvent()
                    isPressed = true
                    onPressChange(true)
                    view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                    do {
                        val event = awaitPointerEvent()
                    } while (event.changes.any { it.pressed })
                    isPressed = false
                    onPressChange(false)
                }
            },
    ) {
        Text(text = label, fontSize = 18.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp, color = textColor)
    }
}
