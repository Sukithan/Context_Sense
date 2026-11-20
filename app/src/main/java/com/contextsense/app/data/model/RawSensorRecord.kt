package com.contextsense.app.data.model

/**
 * One accelerometer event exactly as delivered by the hardware.
 * [usedForWindow] is false if the software rate guard dropped it before windowing.
 */
data class RawSensorRecord(
    val timestampNs: Long,
    val trialId: String,
    val actualContext: String,
    val accelX: Float,
    val accelY: Float,
    val accelZ: Float,
    val lightLux: Float,
    val requestedRateHz: Int,
    val usedForWindow: Boolean = true
)
