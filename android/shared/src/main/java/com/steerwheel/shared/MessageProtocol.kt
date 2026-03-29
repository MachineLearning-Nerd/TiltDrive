package com.steerwheel.shared

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

sealed class SteerMessage {
    @Serializable
    data class Orientation(
        val type: String = "orientation",
        val steering: Float,
        val rawBeta: Float = 0f,
    ) : SteerMessage()

    @Serializable
    data class Button(
        val type: String = "button",
        val name: String,
        val pressed: Boolean,
    ) : SteerMessage()

    @Serializable
    data class Url(
        val type: String = "url",
        val url: String,
    ) : SteerMessage()

    companion object {
        fun toJson(msg: SteerMessage): String = when (msg) {
            is Orientation -> json.encodeToString(Orientation.serializer(), msg)
            is Button -> json.encodeToString(Button.serializer(), msg)
            is Url -> json.encodeToString(Url.serializer(), msg)
        }

        fun fromJson(text: String): SteerMessage? {
            return try {
                val obj = json.parseToJsonElement(text).jsonObject
                val type = obj["type"]?.jsonPrimitive?.content ?: return null
                when (type) {
                    "orientation" -> json.decodeFromString(Orientation.serializer(), text)
                    "button" -> json.decodeFromString(Button.serializer(), text)
                    "url" -> json.decodeFromString(Url.serializer(), text)
                    else -> null
                }
            } catch (e: Exception) { null }
        }
    }
}
