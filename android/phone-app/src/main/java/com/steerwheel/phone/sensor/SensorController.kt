package com.steerwheel.phone.sensor

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlin.math.atan2
import kotlin.math.sqrt

data class TiltAngles(val gamma: Float, val beta: Float)

class SensorController(context: Context) : SensorEventListener {
    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private var listener: ((TiltAngles) -> Unit)? = null
    private val RAD_TO_DEG = (180.0 / Math.PI).toFloat()

    fun setOnTiltListener(callback: (TiltAngles) -> Unit) { listener = callback }

    fun start() {
        accelerometer?.let {
            sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME)
        }
    }

    fun stop() { sensorManager.unregisterListener(this) }

    override fun onSensorChanged(event: SensorEvent) {
        if (event.sensor.type != Sensor.TYPE_ACCELEROMETER) return
        val ax = event.values[0]
        val ay = event.values[1]
        val az = event.values[2]
        val gamma = atan2(ax, sqrt(ay * ay + az * az)) * RAD_TO_DEG
        val beta = atan2(ay, sqrt(ax * ax + az * az)) * RAD_TO_DEG
        listener?.invoke(TiltAngles(gamma = gamma, beta = beta))
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
}
