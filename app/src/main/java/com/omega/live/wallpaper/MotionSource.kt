package com.omega.live.wallpaper

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler

/**
 * Reports the direction of gravity. Prefers the fused gyroscope and accelerometer sensor,
 * then gravity, then the plain accelerometer. Registered only between [start] and [stop].
 */
class MotionSource(
    context: Context,
    private val handler: Handler,
    private val onGravity: (gx: Float, gy: Float, timeNanos: Long) -> Unit,
) : SensorEventListener {
    private val manager = context.getSystemService(SensorManager::class.java)
    private val sensor: Sensor? = listOf(
        Sensor.TYPE_GAME_ROTATION_VECTOR,
        Sensor.TYPE_GRAVITY,
        Sensor.TYPE_ACCELEROMETER,
    ).firstNotNullOfOrNull { manager?.getDefaultSensor(it) }
    private val matrix = FloatArray(9)
    private var running = false

    fun start() {
        if (running || sensor == null) return
        running = manager.registerListener(this, sensor, SAMPLE_MICROS, handler)
    }

    fun stop() {
        if (!running) return
        manager.unregisterListener(this)
        running = false
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (event.sensor.type == Sensor.TYPE_GAME_ROTATION_VECTOR) {
            // The bottom row of the rotation matrix is "up" as seen by the phone, the same thing the accelerometer measures.
            SensorManager.getRotationMatrixFromVector(matrix, event.values)
            onGravity(matrix[6], matrix[7], event.timestamp)
        } else {
            val g = SensorManager.GRAVITY_EARTH
            onGravity(event.values[0] / g, event.values[1] / g, event.timestamp)
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    private companion object {
        const val SAMPLE_MICROS = 33_000 // 30 per second. The drawing is smoothed to the screen rate.
    }
}
