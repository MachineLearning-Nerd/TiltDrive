package com.steerwheel.tv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun HomeScreen(isPhoneConnected: Boolean, onNavigateToGame: () -> Unit) {
    Box(
        modifier = Modifier.fillMaxSize().background(Color(0xFF0A0A0F)),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(24.dp)) {
            Text("SteerWheel", fontSize = 48.sp, fontWeight = FontWeight.Bold, color = Color(0xFF3B82F6))
            Text(
                text = if (isPhoneConnected) "Phone Connected!" else "Waiting for phone...",
                fontSize = 20.sp,
                color = if (isPhoneConnected) Color(0xFF4ADE80) else Color(0xFF94A3B8),
            )
            if (!isPhoneConnected) {
                Text("Open SteerWheel app on your phone", fontSize = 16.sp, color = Color(0xFF64748B))
            }
            if (isPhoneConnected) {
                Text("Enter a game URL on your phone to start", fontSize = 16.sp, color = Color(0xFF94A3B8))
            }
        }
    }
}
