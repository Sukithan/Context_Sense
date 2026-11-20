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
    val actualRateHz: Float = 0f,     // DELIVERED hardware rate (smoothed, UI only)
    val totalSamples: Long = 0L
)

/**
 * Delivers EVERY hardware accelerometer event to [onSampleReceived] with a flag [used]:
 * used == false means the RateGuard rejected it as surplus, so it must be logged raw but
 * not fed to the window aggregator.
 */
class SensorCollector(
    context: Context,
    private val onSampleReceived: (timestampNs: Long, x: Float, y: Float, z: Float, lux: Float, used: Boolean) -> Unit
) : SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val accelerometer: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private val lightSensor: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_LIGHT)

    private val _snapshot = MutableStateFlow(LiveSensorSnapshot())
    val snapshot: StateFlow<LiveSensorSnapshot> = _snapshot.asStateFlow()

    // NaN = no light event received yet (never faked as 0 lux). Light sensor is on-change,
    // so the last known value stays valid until the next event.
    private var currentLux: Float = Float.NaN
    private var lastDeliveredTimestampNs: Long = 0L
    private var deliveredCount: Long = 0L
    private var smoothedDeltaNs: Double = 0.0
    private var rateGuard: RateGuard = RateGuard.forRequestedRate(50)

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
        deliveredCount = 0L
        currentLux = Float.NaN
        lastDeliveredTimestampNs = 0L
        smoothedDeltaNs = 0.0
        rateGuard = RateGuard.forRequestedRate(requestedRateHz)

        // Android sampling period in microseconds: 5 Hz -> 200,000 us, 50 Hz -> 20,000 us.
        // This is only a hint; the delivered rate is measured from timestamps.
        val samplingPeriodUs = RateGuard.periodUs(requestedRateHz)

        accelerometer?.let {
            sensorManager.registerListener(this, it, samplingPeriodUs)
        }
        lightSensor?.let {
            sensorManager.registerListener(this, it, samplingPeriodUs)
        }
    }

    fun resetRateGuard(anchorNs: Long = -1L) {
        rateGuard.reset(anchorNs)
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

                // Delivered rate: measured on ALL hardware events (before any dropping)
                if (lastDeliveredTimestampNs > 0L) {
                    val deltaNs = (timestampNs - lastDeliveredTimestampNs).coerceAtLeast(1L)
                    smoothedDeltaNs = if (smoothedDeltaNs == 0.0) deltaNs.toDouble()
                    else 0.9 * smoothedDeltaNs + 0.1 * deltaNs.toDouble()   // UI smoothing only
                }
                lastDeliveredTimestampNs = timestampNs
                deliveredCount++

                val deliveredHz = if (smoothedDeltaNs > 0.0) (1_000_000_000.0 / smoothedDeltaNs).toFloat() else 0f
                _snapshot.value = LiveSensorSnapshot(
                    accelX = x,
                    accelY = y,
                    accelZ = z,
                    magnitude = magnitude,
                    lightLux = if (currentLux.isNaN()) 0f else currentLux,
                    actualRateHz = deliveredHz,
                    totalSamples = deliveredCount
                )

                val used = rateGuard.accept(timestampNs)
                onSampleReceived(timestampNs, x, y, z, currentLux, used)
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
        // No-op
    }
}
