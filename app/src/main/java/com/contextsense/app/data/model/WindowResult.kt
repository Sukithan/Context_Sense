package com.contextsense.app.data.model

/** Saved WindowFeatures (all classifier inputs) plus truth/prediction, so predictions can be re-run offline. */
data class WindowResult(
    val trialId: String,
    val windowId: String,
    val startSec: Float,
    val endSec: Float,
    val meanMagnitude: Float,
    val motionVariance: Float,
    val dominantFrequency: Float,
    val periodicity: Float,
    val peakCount: Int,
    val verticalRatio: Float,
    val meanAz: Float,
    val orientationStability: Float,
    val meanLux: Float?,
    val sampleCount: Int,
    val effectiveFs: Float,          // processed rate inside this window
    val actualContext: String,
    val predictedContext: String,
    val isCorrect: Boolean,
    val rulesVersion: String
)
