package com.steerwheel.shared

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sign

data class SteeringResult(val axisValue: Float, val filteredAngle: Float)

class SteeringProcessor(
    private val filterAlpha: Float = Constants.FILTER_ALPHA,
    private val deadZone: Float = Constants.DEAD_ZONE,
    private val maxAngle: Float = Constants.MAX_ANGLE,
) {
    private var previousFiltered: Float? = null

    fun reset() { previousFiltered = null }

    fun process(rawAngle: Float, calibrationOffset: Float, sensitivity: Float): SteeringResult {
        val calibrated = rawAngle - calibrationOffset
        val filtered = lowPassFilter(calibrated, previousFiltered, filterAlpha)
        previousFiltered = filtered

        var normalized = normalizeAxis(filtered, maxAngle)
        normalized = applyDeadZone(normalized, deadZone)

        val t = (sensitivity - Constants.MIN_SENSITIVITY) /
                (Constants.MAX_SENSITIVITY - Constants.MIN_SENSITIVITY)
        val effectiveExponent = 4.0f - t * 3.0f

        var curved = applyProgressiveCurve(normalized, effectiveExponent)
        curved = max(-1f, min(1f, curved))

        return SteeringResult(axisValue = curved, filteredAngle = filtered)
    }

    companion object {
        fun lowPassFilter(current: Float, previous: Float?, alpha: Float): Float {
            if (previous == null) return current
            return alpha * current + (1f - alpha) * previous
        }

        fun applyDeadZone(value: Float, threshold: Float): Float {
            return if (abs(value) <= threshold) 0f else value
        }

        fun normalizeAxis(angle: Float, maxAngle: Float): Float {
            return max(-1f, min(1f, angle / maxAngle))
        }

        fun applyProgressiveCurve(value: Float, exponent: Float): Float {
            return sign(value) * abs(value).pow(exponent)
        }
    }
}
