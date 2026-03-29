package com.steerwheel.shared

object Constants {
    const val SERVICE_TYPE = "_steerwheel._tcp."
    const val SERVICE_NAME = "SteerWheel"
    const val SERVER_PORT = 8443
    const val WS_PATH = "/ws/phone"
    const val PROTOCOL_VERSION = 1
    const val FILTER_ALPHA = 0.08f
    const val DEAD_ZONE = 0.06f
    const val MAX_ANGLE = 80.0f
    const val DEFAULT_SENSITIVITY = 0.55f
    const val MIN_SENSITIVITY = 0.05f
    const val MAX_SENSITIVITY = 2.0f
    const val BASE_EXPONENT = 1.6f
    const val SEND_INTERVAL_MS = 16L
    const val PING_INTERVAL_MS = 2000L
    val RECONNECT_DELAYS_MS = longArrayOf(500, 1000, 2000, 4000, 8000)
}
