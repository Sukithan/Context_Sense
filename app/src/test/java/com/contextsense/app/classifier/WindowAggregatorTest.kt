package com.contextsense.app.classifier

import com.contextsense.app.data.model.WindowFeatures
import com.contextsense.app.sensor.RateGuard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sin

class WindowAggregatorTest {

    @Test
    fun twoSecondWindowsHaveExpectedSampleCountAndBoundariesAtSixPointTwoFiveHz() {
        // Samsung Galaxy A25 delivers native 6.25 Hz (160 ms) for 40 seconds (251 raw events).
        // RateGuard at 6.25 Hz retains 100% of native samples uniformly without artificial dropping.
        val guard = RateGuard.forRequestedRate(RateGuard.LOW_RATE_HZ)
        val windows = mutableListOf<WindowFeatures>()
        val aggregator = WindowAggregator(windowDurationNs = 2_000_000_000L) { feat ->
            windows.add(feat)
        }

        for (i in 0 until 251) {
            val ts = 1_000_000_000L + i * 160_000_000L
            val used = guard.accept(ts)
            if (used) {
                aggregator.addSample(ts, 0f, 0f, 9.8f, 100f)
            }
        }

        assertEquals("Should emit exactly 20 completed 2-second windows across 40 seconds", 20, windows.size)

        for (idx in windows.indices) {
            val w = windows[idx]
            assertEquals("Window index should match", idx + 1, w.windowIndex)
            assertEquals("Start boundary should be ${idx * 2.0f}s", idx * 2.0f, w.startSec, 0.001f)
            assertEquals("End boundary should be ${(idx + 1) * 2.0f}s", (idx + 1) * 2.0f, w.endSec, 0.001f)
            assertTrue("Each 2s window at 6.25 Hz must have 12 or 13 samples (was ${w.sampleCount})", w.sampleCount in 12..13)
            assertEquals("Effective sampling rate inside window should be 6.25 Hz", 6.25f, w.effectiveFs, 0.05f)
        }
    }

    @Test
    fun twoSecondWindowsHaveExpectedSampleCountAndBoundariesAt50Hz() {
        val guard = RateGuard.forRequestedRate(RateGuard.HIGH_RATE_HZ)
        val windows = mutableListOf<WindowFeatures>()
        val aggregator = WindowAggregator(windowDurationNs = 2_000_000_000L) { feat ->
            windows.add(feat)
        }

        for (i in 0 until 2001) {
            val ts = 1_000_000_000L + i * 20_000_000L
            val used = guard.accept(ts)
            if (used) {
                aggregator.addSample(ts, 0f, 0f, 9.8f, 100f)
            }
        }

        assertEquals("Should emit exactly 20 completed 2-second windows across 40 seconds", 20, windows.size)

        for (idx in windows.indices) {
            val w = windows[idx]
            assertEquals("Window index should match", idx + 1, w.windowIndex)
            assertEquals("Start boundary should be ${idx * 2.0f}s", idx * 2.0f, w.startSec, 0.001f)
            assertEquals("End boundary should be ${(idx + 1) * 2.0f}s", (idx + 1) * 2.0f, w.endSec, 0.001f)
            assertEquals("Each 2s window at 50 Hz must have 100 samples", 100, w.sampleCount)
            assertEquals("Effective sampling rate inside window should be 50.0 Hz", 50.0f, w.effectiveFs, 0.01f)
        }
    }

    @Test
    fun cadenceEstimationRespectsNyquistFrequency() {
        val windows = mutableListOf<WindowFeatures>()
        val aggregator = WindowAggregator(windowDurationNs = 2_000_000_000L) { feat ->
            windows.add(feat)
        }

        // 6.25 Hz sampling (160 ms interval), Nyquist = 3.125 Hz
        for (i in 0 until 65) {
            val ts = 1_000_000_000L + i * 160_000_000L
            val tSec = i * 0.16
            val accel = (sin(2.0 * Math.PI * 3.8 * tSec) * 3.0).toFloat()
            aggregator.addSample(ts, 0f, accel, 9.8f, 50f)
        }

        assertTrue("Should have emitted windows", windows.isNotEmpty())
        for (w in windows) {
            val nyquist = w.effectiveFs / 2.0f
            assertTrue(
                "Dominant frequency (${w.dominantFrequency}) must not exceed Nyquist ($nyquist)",
                w.dominantFrequency <= nyquist
            )
        }
    }

    @Test
    fun cadenceEstimationDetectsWalkingCadenceAtSixPointTwoFiveHz() {
        val windows = mutableListOf<WindowFeatures>()
        val aggregator = WindowAggregator(windowDurationNs = 2_000_000_000L) { feat ->
            windows.add(feat)
        }

        // 6.25 Hz sampling (160 ms interval), 1.6 Hz step signal
        for (i in 0 until 70) {
            val ts = 1_000_000_000L + i * 160_000_000L
            val tSec = i * 0.16
            val stepSignal = (sin(2.0 * Math.PI * 1.6 * tSec) * 2.5).toFloat()
            aggregator.addSample(ts, 0.5f, 9.8f + stepSignal, 0.5f, 50f)
        }

        assertTrue("Should have emitted windows", windows.isNotEmpty())
        val validWindows = windows.filter { it.dominantFrequency > 0f }
        assertTrue("Windows should detect walking cadence", validWindows.isNotEmpty())
        for (w in validWindows) {
            assertTrue("Detected frequency should be within walking cadence range [0.75, 2.55]", w.dominantFrequency in 0.75f..2.55f)
            assertTrue("Dominant frequency must respect Nyquist", w.dominantFrequency <= w.effectiveFs / 2.0f)
        }
    }
}
