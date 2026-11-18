package com.contextsense.app.data.model

data class WindowResult(
    val trialId: String,
    val windowId: String,
    val startSec: Float,
    val endSec: Float,
    val meanMagnitude: Float,
    val motionVariance: Float,
    val meanLux: Float,
    val actualContext: String,
    val predictedContext: String,
    val isCorrect: Boolean
)
