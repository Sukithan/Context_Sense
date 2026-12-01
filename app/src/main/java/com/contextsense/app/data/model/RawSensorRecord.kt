package com.contextsense.app.data.model

/**
 * One accelerometer event exactly as delivered by the hardware.
 * [usedForWindow] is false if the software rate guard dropped it before windowing.
 * [sampleType] explicitly distinguishes:
 *   - "accepted": real hardware sensor event accepted for window aggregation
 *   - "raw_dropped": real hardware sensor event dropped as surplus by rate guard
 *   - "interpolated": synthetic resampled event (if any resampling is performed)
 */
data class RawSensorRecord(
    val timestampNs: Long,
    val trialId: String,
    val actualContext: String,
    val accelX: Float,
    val accelY: Float,
    val accelZ: Float,
    val lightLux: Float,
    val requestedRateHz: Float,
    val usedForWindow: Boolean = true,
    val sampleType: String = if (usedForWindow) "accepted" else "raw_dropped"
)
