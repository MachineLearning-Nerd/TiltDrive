package com.steerwheel.tv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.steerwheel.tv.webview.GameWebView

@Composable
fun GameScreen(
    gameUrl: String,
    steeringValue: Float,
    isPhoneConnected: Boolean,
    onWebViewCreated: (GameWebView) -> Unit,
) {
    val context = LocalContext.current

    Box(modifier = Modifier.fillMaxSize()) {
        AndroidView(
            factory = {
                GameWebView(context).also { wv ->
                    onWebViewCreated(wv)
                    wv.loadUrl(gameUrl)
                }
            },
            modifier = Modifier.fillMaxSize(),
        )

        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(12.dp)
                .background(Color.Black.copy(alpha = 0.7f), RoundedCornerShape(8.dp))
                .padding(horizontal = 12.dp, vertical = 6.dp),
        ) {
            Text(
                text = "Steer: ${String.format("%.2f", steeringValue)} | Phone: ${if (isPhoneConnected) "OK" else "..."}",
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace,
                color = if (isPhoneConnected) Color(0xFF4ADE80) else Color(0xFFF87171),
            )
        }
    }
}
