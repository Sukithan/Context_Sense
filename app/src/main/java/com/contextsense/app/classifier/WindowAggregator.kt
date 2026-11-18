package com.contextsense.app.classifier

import com.contextsense.app.data.model.WindowFeatures
import kotlin.math.sqrt

class WindowAggregator(
    private val windowDurationNs: Long = 2_000_000_000L, // 2.0 seconds
    private val onWindowComplete: (WindowFeatures) -> Unit
) {
    private var windowStartIndex: Int = 0
    private var windowStartTimestampNs: Long = -1L
    private val magnitudes = mutableListOf<Float>()
    private val luxValues = mutableListOf<Float>()

    fun reset() {
        windowStartIndex = 0
        windowStartTimestampNs = -1L
        magnitudes.clear()
        luxValues.clear()
    }

    fun addSample(timestampNs: Long, x: Float, y: Float, z: Float, lux: Float) {
        if (windowStartTimestampNs < 0L) {
            windowStartTimestampNs = timestampNs
        }

        val mag = sqrt(x * x + y * y + z * z)
        magnitudes.add(mag)
        luxValues.add(lux)

        val elapsedNs = timestampNs - windowStartTimestampNs
        if (elapsedNs >= windowDurationNs) {
            emitWindow(elapsedNs)
            windowStartTimestampNs = timestampNs
            magnitudes.clear()
            luxValues.clear()
        }
    }

    private fun emitWindow(elapsedNs: Long) {
        if (magnitudes.isEmpty()) return

        val n = magnitudes.size
        val meanMag = magnitudes.average().toFloat()

        // Sample variance of magnitude: Var(||a||) = sum((x - mean)^2) / (N - 1)
        val variance = if (n > 1) {
            val sumSquaredDiff = magnitudes.sumOf {
                val diff = (it - meanMag).toDouble()
                diff * diff
            }
            (sumSquaredDiff / (n - 1)).toFloat()
        } else 0f

        val meanLux = if (luxValues.isNotEmpty()) {
            luxValues.average().toFloat()
        } else 0f

        val startSec = windowStartIndex * 2.0f
        val endSec = startSec + (elapsedNs / 1_000_000_000.0f)

        val features = WindowFeatures(
            windowIndex = windowStartIndex + 1,
            startSec = startSec,
            endSec = endSec,
            meanMagnitude = meanMag,
            motionVariance = variance,
            meanLux = meanLux,
            sampleCount = n
        )

        windowStartIndex++
        onWindowComplete(features)
    }
}
