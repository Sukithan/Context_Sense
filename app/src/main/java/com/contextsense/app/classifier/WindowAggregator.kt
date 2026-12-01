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
        if (n < minSamplesPerWindow) return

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

        // 3. Orientation stability (variance of 3D unit direction cosine vector)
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

        // 4. Step peak count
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

        // 5. Periodicity & dominant frequency (overlap-normalised Pearson autocorrelation)
        //    - Evaluates actual timestamp cadence per lag BEFORE selecting bestLag so an above-Nyquist lag
        //      never steals bestLag and wipes out valid gait periodicity.
        //    - At 50 Hz, searches down to 0.25s (~4.0 Hz) so fast vehicle/engine vibrations (> 2.6 Hz)
        //      are reported accurately outside the walking cadence band instead of forced into [0.8, 2.6] Hz.
        //    - At low rate (6.25 Hz), allows full single-leg pocket strides up to ~1.25s while keeping >= 4 pairs.
        var periodicity = 0f
        var dominantFreq = 0f
        val nyquist = effectiveFs / 2.0f
        val isLowRate = effectiveFs <= 15.0f || n < 20
        if (n >= 5 && variance > 0.005f && nyquist > 0f) {
            val x = DoubleArray(n) { (magnitudes[it] - meanMag).toDouble() }
            val minLag = max(2, (effectiveFs * if (isLowRate) 0.38f else 0.25f).roundToInt())
            val maxOverlapCap = if (isLowRate) max(n / 2, n - 4) else (n * 0.65f).roundToInt()
            val maxLag = min(maxOverlapCap, (effectiveFs * 1.25f).roundToInt())
            val minPairs = if (n >= 8) 4 else 3

            var best = -1.0
            var bestFreq = 0f
            if (minLag <= maxLag) {
                for (lag in minLag..maxLag) {
                    val count = n - lag
                    if (count < minPairs) continue

                    var sumLagNs = 0.0
                    for (i in 0 until count) {
                        sumLagNs += (times[i + lag] - times[i]).toDouble()
                    }
                    val avgLagSec = (sumLagNs / count) / 1_000_000_000.0
                    val estFreq = if (avgLagSec > 0.0) (1.0 / avgLagSec).toFloat() else (effectiveFs / lag)

                    // Enforce Nyquist limit per candidate lag (and bound low-rate search to plausible gait < 2.6 Hz)
                    if (estFreq !in 0.01f..nyquist) continue
                    if (isLowRate && estFreq > 2.60f) continue

                    var xy = 0.0; var xx = 0.0; var yy = 0.0
                    for (i in 0 until count) {
                        xy += x[i] * x[i + lag]
                        xx += x[i] * x[i]
                        yy += x[i + lag] * x[i + lag]
                    }
                    val denom = sqrt(xx * yy)
                    if (denom > 1e-9) {
                        val score = xy / denom
                        if (score > best) {
                            best = score
                            bestFreq = estFreq
                        }
                    }
                }
                if (best > 0.0) {
                    periodicity = best.coerceIn(0.0, 1.0).toFloat()
                    dominantFreq = bestFreq
                }
            }
        }

        // 6. Light: only real readings; null if none received (never faked as 0 lux)
        val validLux = luxValues.filter { !it.isNaN() }
        val meanLux: Float? = if (validLux.isNotEmpty()) validLux.average().toFloat() else null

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
