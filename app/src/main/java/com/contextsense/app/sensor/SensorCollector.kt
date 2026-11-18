package com.contextsense.app.sensor

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class SensorStatus(
    val hasAccelerometer: Boolean,
    val hasLightSensor: Boolean,
    val accelerometerName: String,
    val lightSensorName: String
)

data class LiveSensorSnapshot(
    val accelX: Float = 0f,
    val accelY: Float = 0f,
    val accelZ: Float = 0f,
    val magnitude: Float = 0f,
    val lightLux: Float = 0f,
    val actualRateHz: Float = 0f,
    val totalSamples: Long = 0L
)

class SensorCollector(
    context: Context,
    private val onSampleReceived: (timestampNs: Long, x: Float, y: Float, z: Float, lux: Float) -> Unit
) : SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val accelerometer: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private val lightSensor: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_LIGHT)

    private val _snapshot = MutableStateFlow(LiveSensorSnapshot())
    val snapshot: StateFlow<LiveSensorSnapshot> = _snapshot.asStateFlow()

    private var currentLux: Float = 0f
    private var lastAccelTimestampNs: Long = 0L
    private var sampleCount: Long = 0L
    private var smoothedDeltaNs: Double = 0.0

    @Volatile
    private var isCollecting: Boolean = false

    fun getSensorStatus(): SensorStatus {
        return SensorStatus(
            hasAccelerometer = accelerometer != null,
            hasLightSensor = lightSensor != null,
            accelerometerName = accelerometer?.name ?: "Unavailable",
            lightSensorName = lightSensor?.name ?: "Unavailable"
        )
    }

    fun start(requestedRateHz: Int) {
        if (isCollecting) return
        isCollecting = true
        sampleCount = 0L
        lastAccelTimestampNs = 0L
        smoothedDeltaNs = 0.0

        // Android sensor delays in microseconds:
        // 5 Hz  -> 200,000 µs (200 ms)
        // 50 Hz ->  20,000 µs (20 ms)
        val samplingPeriodUs = if (requestedRateHz == 5) 200_000 else 20_000

        accelerometer?.let {
            sensorManager.registerListener(this, it, samplingPeriodUs)
        }
        lightSensor?.let {
            sensorManager.registerListener(this, it, samplingPeriodUs)
        }
    }

    fun stop() {
        if (!isCollecting) return
        isCollecting = false
        sensorManager.unregisterListener(this)
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (!isCollecting || event == null) return

        when (event.sensor.type) {
            Sensor.TYPE_LIGHT -> {
                currentLux = event.values[0]
            }
            Sensor.TYPE_ACCELEROMETER -> {
                val x = event.values[0]
                val y = event.values[1]
                val z = event.values[2]
                val timestampNs = event.timestamp
                val magnitude = kotlin.math.sqrt(x * x + y * y + z * z)

                // Calculate instantaneous and moving-average sampling rate
                if (lastAccelTimestampNs > 0L) {
                    val deltaNs = (timestampNs - lastAccelTimestampNs).coerceAtLeast(1L)
                    smoothedDeltaNs = if (smoothedDeltaNs == 0.0) {
                        deltaNs.toDouble()
                    } else {
                        // Exponential smoothing for stable UI display
                        0.9 * smoothedDeltaNs + 0.1 * deltaNs.toDouble()
                    }
                }
                lastAccelTimestampNs = timestampNs
                sampleCount++

                val actualHz = if (smoothedDeltaNs > 0.0) {
                    (1_000_000_000.0 / smoothedDeltaNs).toFloat()
                } else 0f

                _snapshot.value = LiveSensorSnapshot(
                    accelX = x,
                    accelY = y,
                    accelZ = z,
                    magnitude = magnitude,
                    lightLux = currentLux,
                    actualRateHz = actualHz,
                    totalSamples = sampleCount
                )

                onSampleReceived(timestampNs, x, y, z, currentLux)
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
        // No-op
    }
}
