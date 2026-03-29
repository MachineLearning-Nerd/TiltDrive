package com.steerwheel.shared

import org.junit.Assert.*
import org.junit.Test

class SteeringProcessorTest {
    @Test
    fun `lowPassFilter first value passes through`() {
        assertEquals(10f, SteeringProcessor.lowPassFilter(10f, null, 0.3f), 0.001f)
    }

    @Test
    fun `lowPassFilter smooths sudden change`() {
        assertEquals(3f, SteeringProcessor.lowPassFilter(10f, 0f, 0.3f), 0.001f)
    }

    @Test
    fun `applyDeadZone zeros small values`() {
        assertEquals(0f, SteeringProcessor.applyDeadZone(0.02f, 0.05f), 0.001f)
    }

    @Test
    fun `applyDeadZone passes large values`() {
        assertEquals(0.5f, SteeringProcessor.applyDeadZone(0.5f, 0.05f), 0.001f)
    }

    @Test
    fun `normalizeAxis maps correctly`() {
        assertEquals(1f, SteeringProcessor.normalizeAxis(80f, 80f), 0.001f)
        assertEquals(-1f, SteeringProcessor.normalizeAxis(-80f, 80f), 0.001f)
        assertEquals(0.5f, SteeringProcessor.normalizeAxis(40f, 80f), 0.001f)
    }

    @Test
    fun `normalizeAxis clamps beyond max`() {
        assertEquals(1f, SteeringProcessor.normalizeAxis(120f, 80f), 0.001f)
    }

    @Test
    fun `progressiveCurve reduces center values`() {
        assertEquals(0.25f, SteeringProcessor.applyProgressiveCurve(0.5f, 2f), 0.001f)
    }

    @Test
    fun `progressiveCurve preserves sign`() {
        assertEquals(-0.25f, SteeringProcessor.applyProgressiveCurve(-0.5f, 2f), 0.001f)
    }

    @Test
    fun `progressiveCurve full tilt is always 1`() {
        assertEquals(1f, SteeringProcessor.applyProgressiveCurve(1f, 3f), 0.001f)
        assertEquals(-1f, SteeringProcessor.applyProgressiveCurve(-1f, 3f), 0.001f)
    }

    @Test
    fun `processSteering full pipeline`() {
        val processor = SteeringProcessor()
        val result = processor.process(rawAngle = 40f, calibrationOffset = 0f, sensitivity = 1f)
        assertTrue(result.axisValue > 0f)
        assertTrue(result.axisValue < 0.5f)
    }

    @Test
    fun `processSteering within dead zone returns zero`() {
        val processor = SteeringProcessor()
        val result = processor.process(rawAngle = 2f, calibrationOffset = 0f, sensitivity = 1f)
        assertEquals(0f, result.axisValue, 0.001f)
    }

    @Test
    fun `processSteering full tilt reaches full lock at any sensitivity`() {
        val processor = SteeringProcessor()
        val lowSens = processor.process(rawAngle = 80f, calibrationOffset = 0f, sensitivity = 0.1f)
        assertEquals(1f, lowSens.axisValue, 0.01f)
        val processor2 = SteeringProcessor()
        val highSens = processor2.process(rawAngle = 80f, calibrationOffset = 0f, sensitivity = 2f)
        assertEquals(1f, highSens.axisValue, 0.01f)
    }
}
