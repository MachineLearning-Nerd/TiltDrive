package com.steerwheel.shared

import org.junit.Assert.*
import org.junit.Test

class MessageProtocolTest {
    @Test
    fun `serialize orientation message`() {
        val msg = SteerMessage.Orientation(steering = 0.55f, rawBeta = 5.0f)
        val json = SteerMessage.toJson(msg)
        assertTrue(json.contains("\"type\":\"orientation\""))
        assertTrue(json.contains("\"steering\":0.55"))
    }

    @Test
    fun `deserialize orientation message`() {
        val json = """{"type":"orientation","steering":0.55,"rawBeta":5.0}"""
        val msg = SteerMessage.fromJson(json)
        assertTrue(msg is SteerMessage.Orientation)
        assertEquals(0.55f, (msg as SteerMessage.Orientation).steering, 0.01f)
    }

    @Test
    fun `serialize button message`() {
        val msg = SteerMessage.Button(name = "gas", pressed = true)
        val json = SteerMessage.toJson(msg)
        assertTrue(json.contains("\"type\":\"button\""))
        assertTrue(json.contains("\"name\":\"gas\""))
    }

    @Test
    fun `deserialize button message`() {
        val json = """{"type":"button","name":"gas","pressed":true}"""
        val msg = SteerMessage.fromJson(json)
        assertTrue(msg is SteerMessage.Button)
        assertEquals("gas", (msg as SteerMessage.Button).name)
        assertTrue(msg.pressed)
    }

    @Test
    fun `serialize url message`() {
        val msg = SteerMessage.Url(url = "https://slowroads.io")
        val json = SteerMessage.toJson(msg)
        assertTrue(json.contains("\"type\":\"url\""))
    }

    @Test
    fun `deserialize url message`() {
        val json = """{"type":"url","url":"https://slowroads.io"}"""
        val msg = SteerMessage.fromJson(json)
        assertTrue(msg is SteerMessage.Url)
        assertEquals("https://slowroads.io", (msg as SteerMessage.Url).url)
    }

    @Test
    fun `deserialize unknown type returns null`() {
        assertNull(SteerMessage.fromJson("""{"type":"unknown"}"""))
    }

    @Test
    fun `deserialize invalid json returns null`() {
        assertNull(SteerMessage.fromJson("not json"))
    }
}
