package com.contextsense.app.data.model

data class RawSensorRecord(
    val timestampNs: Long,
    val trialId: String,
    val actualContext: String,
    val accelX: Float,
    val accelY: Float,
    val accelZ: Float,
    val lightLux: Float,
    val requestedRateHz: Int
)
