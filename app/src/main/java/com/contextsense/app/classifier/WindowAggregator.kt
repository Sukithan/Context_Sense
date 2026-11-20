package com.contextsense.app.classifier

import com.contextsense.app.data.model.WindowFeatures
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Timestamp-based, half-open 2 s windows: [t0, t0+2), [t0+2, t0+4), ...
 * t0 is the timestamp of the first accelerometer sample after reset().
 * A sample belonging to the next window first closes the previous window
 * and is then retained as the first sample of the new window.
 *
 * Light: the light sensor is on-change, so the value passed in is the last known reading.
 * NaN means "no light reading received yet" and is NOT treated as 0 lux.
 */
class WindowAggregator(
    private val windowDurationNs: Long = 2_000_000_000L,
    private val minSamplesPerWindow: Int = 3,
    private val onWindowComplete: (WindowFeatures) -> Unit
) {
    private var firstTimestampNs: Long = -1L      // start of recording (t0)
    private var windowStartNs: Long = -1L         // start of current window
    private var emittedWindows: Int = 0

    private val times = mutableListOf<Long>()
    private val accelX = mutableListOf<Float>()
    private val accelY = mutableListOf<Float>()
    private val accelZ = mutableListOf<Float>()
    private val magnitudes = mutableListOf<Float>()
    private val luxValues = mutableListOf<Float>()

    fun reset() {
        firstTimestampNs = -1L
        windowStartNs = -1L
        emittedWindows = 0
        clearBuffers()
    }

    private fun clearBuffers() {
        times.clear(); accelX.clear(); accelY.clear(); accelZ.clear()
        magnitudes.clear(); luxValues.clear()
    }

    fun addSample(timestampNs: Long, x: Float, y: Float, z: Float, lux: Float) {
        if (firstTimestampNs < 0L) {
            firstTimestampNs = timestampNs
            windowStartNs = timestampNs
        }

        if (timestampNs - windowStartNs >= windowDurationNs) {
            // Close the previous window BEFORE adding this sample
            emitWindow()
            clearBuffers()
            // Advance to the window that contains this sample (skips fully empty windows)
            val skip = (timestampNs - windowStartNs) / windowDurationNs
            windowStartNs += skip * windowDurationNs
        }

        times.add(timestampNs)
        accelX.add(x); accelY.add(y); accelZ.add(z)
        magnitudes.add(sqrt(x * x + y * y + z * z))
        luxValues.add(lux)
    }

    private fun emitWindow() {
        val n = magnitudes.size
        // Empty / incomplete windows are discarded, not counted as observations
        if (n < minSamplesPerWindow) return

        // Actual sampling rate: n samples define n-1 intervals
        val firstTs = times.first()
        val lastTs = times.last()
        val effectiveFs = if (lastTs > firstTs) (n - 1) * 1_000_000_000.0f / (lastTs - firstTs) else 0f
        if (effectiveFs <= 0f) return

        // 1. Motion variance (sample variance of magnitude)
        val meanMag = magnitudes.average().toFloat()
        val variance = run {
            var s = 0.0
            for (m in magnitudes) { val d = (m - meanMag).toDouble(); s += d * d }
            (s / (n - 1)).toFloat()
        }
        val stdDev = sqrt(variance)

        // 2. Axis motion & verticality
        val meanAx = accelX.average().toFloat()
        val meanAy = accelY.average().toFloat()
        val meanAz = accelZ.average().toFloat()
        val meanTotalAccel = sqrt(meanAx * meanAx + meanAy * meanAy + meanAz * meanAz)
        val verticalRatio = if (meanTotalAccel > 0.01f) abs(meanAy) / meanTotalAccel else 0f
        val absMeanAz = abs(meanAz)

        // 3. Orientation stability
        var dx = 0.0; var dy = 0.0; var dz = 0.0
        for (i in 0 until n) {
            val m = magnitudes[i].coerceAtLeast(0.1f)
            dx += accelX[i] / m; dy += accelY[i] / m; dz += accelZ[i] / m
        }
        dx /= n; dy /= n; dz /= n
        var ov = 0.0
        for (i in 0 until n) {
            val m = magnitudes[i].coerceAtLeast(0.1f)
            val a = accelX[i] / m - dx; val b = accelY[i] / m - dy; val c = accelZ[i] / m - dz
            ov += a * a + b * b + c * c
        }
        val orientationStability = (ov / (n - 1)).toFloat()

        // 4. Step peak count (supporting evidence only)
        var peakCount = 0
        if (n >= 4) {
            val minPeak = meanMag + (0.25f * stdDev).coerceAtLeast(0.15f)
            val minDist = max(1, (effectiveFs * 0.25f).roundToInt())
            var last = -minDist
            for (i in 1 until n - 1) {
                val c = magnitudes[i]
                if (c > magnitudes[i - 1] && c >= magnitudes[i + 1] && c > minPeak && i - last >= minDist) {
                    peakCount++; last = i
                }
            }
        }

        // 5. Periodicity: overlap-normalised autocorrelation (Pearson-style per lag)
        //    P(k) = sum x_i x_{i+k} / sqrt(sum x_i^2 * sum x_{i+k}^2), x = mean-centred magnitude
        //    Cadence estimation uses actual effective sample timing and respects the Nyquist limit (fs / 2).
        var periodicity = 0f
        var dominantFreq = 0f
        val nyquist = effectiveFs / 2.0f
        if (n >= 5 && variance > 0.005f && nyquist > 0f) {
            val x = DoubleArray(n) { (magnitudes[it] - meanMag).toDouble() }
            // minLag must be at least 2 to ensure detected frequency is below the Nyquist limit (fs/2)
            val minLag = max(2, (effectiveFs * 0.35f).roundToInt())
            // Require at least half the window to overlap so short-overlap correlations are not inflated
            val maxLag = min(n / 2, (effectiveFs * 1.15f).roundToInt())
            var best = -1.0
            var bestLag = 0
            if (minLag <= maxLag) {
                for (lag in minLag..maxLag) {
                    var xy = 0.0; var xx = 0.0; var yy = 0.0
                    for (i in 0 until n - lag) {
                        xy += x[i] * x[i + lag]
                        xx += x[i] * x[i]
                        yy += x[i + lag] * x[i + lag]
                    }
                    val denom = sqrt(xx * yy)
                    if (denom > 1e-9) {
                        val score = xy / denom
                        if (score > best) { best = score; bestLag = lag }
                    }
                }
                if (bestLag > 0) {
                    // Calculate cadence using actual effective sample timing across the lag pairs
                    var sumLagNs = 0.0
                    val count = n - bestLag
                    for (i in 0 until count) {
                        sumLagNs += (times[i + bestLag] - times[i]).toDouble()
                    }
                    val avgLagSec = if (count > 0) (sumLagNs / count) / 1_000_000_000.0 else 0.0
                    val estFreq = if (avgLagSec > 0.0) (1.0 / avgLagSec).toFloat() else (effectiveFs / bestLag)

                    // Strictly enforce Nyquist limit: frequency cannot exceed fs / 2
                    if (estFreq in 0.01f..nyquist) {
                        periodicity = best.coerceIn(0.0, 1.0).toFloat()
                        dominantFreq = estFreq
                    }
                }
            }
        }

        // 6. Light: only real readings; null if none received (never faked as 0 lux)
        val validLux = luxValues.filter { !it.isNaN() }
        val meanLux: Float? = if (validLux.isNotEmpty()) validLux.average().toFloat() else null

        // Window boundaries from actual sensor timestamps relative to recording start
        val startSec = (windowStartNs - firstTimestampNs) / 1_000_000_000.0f
        val endSec = startSec + windowDurationNs / 1_000_000_000.0f

        emittedWindows++
        onWindowComplete(
            WindowFeatures(
                windowIndex = emittedWindows,
                startSec = startSec,
                endSec = endSec,
                meanMagnitude = meanMag,
                motionVariance = variance,
                dominantFrequency = dominantFreq,
                periodicity = periodicity,
                peakCount = peakCount,
                verticalRatio = verticalRatio,
                meanAz = absMeanAz,
                orientationStability = orientationStability,
                meanLux = meanLux,
                sampleCount = n,
                effectiveFs = effectiveFs
            )
        )
    }
}
