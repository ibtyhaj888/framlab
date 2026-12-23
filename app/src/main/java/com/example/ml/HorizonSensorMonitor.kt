package com.example.ml

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.display.DisplayManager
import android.view.Display
import android.view.Surface
import com.example.domain.HorizonReading
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.sqrt

/**
 * Monitors device gravity/accelerometer sensors to compute smooth camera roll & pitch
 * for the real-time horizon level overlay. Reads rotation via DisplayManager.
 */
class HorizonSensorMonitor(private val context: Context) {

    fun observeHorizon(): Flow<HorizonReading> = callbackFlow {
        val sensorManager = context.getSystemService(SensorManager::class.java)
        val displayManager = context.getSystemService(DisplayManager::class.java)
        val sensor = sensorManager?.getDefaultSensor(Sensor.TYPE_GRAVITY)
            ?: sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

        if (sensorManager == null || sensor == null) {
            trySend(HorizonReading(0f, 0f, isAvailable = false))
            awaitClose { }
            return@callbackFlow
        }

        var smoothedRoll = 0f
        var smoothedPitch = 0f
        var initialized = false

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val rawX = event.values[0]
                val rawY = event.values[1]
                val rawZ = event.values[2]

                val rotation = displayManager
                    ?.getDisplay(Display.DEFAULT_DISPLAY)
                    ?.rotation ?: Surface.ROTATION_0

                val (ax, ay) = when (rotation) {
                    Surface.ROTATION_90 -> -rawY to rawX
                    Surface.ROTATION_180 -> -rawX to -rawY
                    Surface.ROTATION_270 -> rawY to -rawX
                    else -> rawX to rawY
                }

                // Ignore roll calculation when device is nearly flat facing straight up/down
                val xyNorm = sqrt(ax * ax + ay * ay)
                val rollDeg = if (xyNorm < 2.2f) {
                    0f
                } else {
                    Math.toDegrees(atan2(ax.toDouble(), ay.toDouble())).toFloat()
                        .coerceIn(-45f, 45f)
                }

                val pitchDeg = Math.toDegrees(
                    atan2(rawZ.toDouble(), sqrt((ax * ax + ay * ay).toDouble()))
                ).toFloat()

                if (!initialized) {
                    smoothedRoll = rollDeg
                    smoothedPitch = pitchDeg
                    initialized = true
                } else {
                    val alpha = if (abs(rollDeg - smoothedRoll) > 8f) 0.35f else 0.14f
                    smoothedRoll += (rollDeg - smoothedRoll) * alpha
                    smoothedPitch += (pitchDeg - smoothedPitch) * alpha
                }

                trySend(
                    HorizonReading(
                        rollDegrees = smoothedRoll,
                        pitchDegrees = smoothedPitch,
                        isAvailable = true
                    )
                )
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }

        sensorManager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_GAME)
        awaitClose { sensorManager.unregisterListener(listener) }
    }
}
