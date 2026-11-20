package com.contextsense.app.data.model

data class WindowFeatures(
    val windowIndex: Int,
    val startSec: Float,
    val endSec: Float,
    val meanMagnitude: Float,
    val motionVariance: Float,       // V in m²/s⁴
    val dominantFrequency: Float,    // f in Hz (detected step cadence)
    val periodicity: Float,          // P in [0, 1] normalized autocorrelation score
    val peakCount: Int,              // Number of step impact peaks in window
    val verticalRatio: Float,        // |meanAy| / meanMag (vertical pocket alignment)
    val meanAz: Float,               // Screen tilt component (in m/s²)
    val orientationStability: Float, // Direction cosine variance across window
    val meanLux: Float?,             // Ambient illuminance in lux; null = no light reading
    val sampleCount: Int,
    val effectiveFs: Float = 0f      // (n-1)/(lastTs-firstTs) in Hz
)
