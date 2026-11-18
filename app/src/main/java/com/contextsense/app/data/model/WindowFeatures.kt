package com.contextsense.app.data.model

data class WindowFeatures(
    val windowIndex: Int,
    val startSec: Float,
    val endSec: Float,
    val meanMagnitude: Float,
    val motionVariance: Float,
    val meanLux: Float,
    val sampleCount: Int
)
