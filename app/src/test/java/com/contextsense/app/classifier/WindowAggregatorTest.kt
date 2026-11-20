package com.contextsense.app.classifier

import com.contextsense.app.data.model.WindowFeatures
import com.contextsense.app.sensor.RateGuard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sin

class WindowAggregatorTest {

    @Test
    fun twoSecondWindowsHaveExpectedSampleCountAndBoundariesAt5Hz() {
        // Hardware delivers 6.25 Hz (160 ms) for 40 seconds.
        // RateGuard decimates to 5 Hz target schedule.
        val guard = RateGuard.forRequestedRate(5)
        val windows = mutableListOf<WindowFeatures>()
        val aggregator = WindowAggregator(windowDurationNs = 2_000_000_000L) { feat ->
            windows.add(feat)
        }

        // 251 raw hardware events at 160 ms interval
        for (i in 0 until 251) {
            val ts = 1_000_000_000L + i * 160_000_000L
            val used = guard.accept(ts)
            if (used) {
                aggregator.addSample(ts, 0f, 9.8f, 0f, 100f)
            }
        }

        assertEquals("Should emit exactly 20 completed 2-second windows across 40 seconds", 20, windows.size)

        for (idx in windows.indices) {
            val w = windows[idx]
            assertEquals("Window index should match", idx + 1, w.windowIndex)
            assertEquals("Start boundary should be exactly ${idx * 2.0f}s", idx * 2.0f, w.startSec, 0.001f)
            assertEquals("End boundary should be exactly ${(idx + 1) * 2.0f}s", (idx + 1) * 2.0f, w.endSec, 0.001f)
            assertEquals("Each 2s window at 5 Hz must have ~10 samples", 10, w.sampleCount)
            assertEquals("Effective sampling rate inside window should be ~5.0 Hz", 5.0f, w.effectiveFs, 0.5f)
        }
    }

    @Test
    fun twoSecondWindowsHaveExpectedSampleCountAndBoundariesAt50Hz() {
        val guard = RateGuard.forRequestedRate(50)
        val windows = mutableListOf<WindowFeatures>()
        val aggregator = WindowAggregator(windowDurationNs = 2_000_000_000L) { feat ->
            windows.add(feat)
        }

        // 2001 raw hardware events at 20 ms interval (40 seconds)
        for (i in 0 until 2001) {
            val ts = 1_000_000_000L + i * 20_000_000L
            val used = guard.accept(ts)
            if (used) {
                aggregator.addSample(ts, 0f, 9.8f, 0f, 100f)
            }
        }

        assertEquals("Should emit exactly 20 completed 2-second windows across 40 seconds", 20, windows.size)

        for (idx in windows.indices) {
            val w = windows[idx]
            assertEquals("Window index should match", idx + 1, w.windowIndex)
            assertEquals("Start boundary should be exactly ${idx * 2.0f}s", idx * 2.0f, w.startSec, 0.001f)
            assertEquals("End boundary should be exactly ${(idx + 1) * 2.0f}s", (idx + 1) * 2.0f, w.endSec, 0.001f)
            assertEquals("Each 2s window at 50 Hz must have 100 samples", 100, w.sampleCount)
            assertEquals("Effective sampling rate inside window should be 50.0 Hz", 50.0f, w.effectiveFs, 0.01f)
        }
    }

    @Test
    fun cadenceEstimationRespectsNyquistFrequency() {
        // Test that any detected frequency is strictly <= Nyquist frequency (effectiveFs / 2)
        val windows = mutableListOf<WindowFeatures>()
        val aggregator = WindowAggregator(windowDurationNs = 2_000_000_000L) { feat ->
            windows.add(feat)
        }

        // 5 Hz sampling (200 ms interval)
        // High frequency vibration at 3.0 Hz (above Nyquist of 2.5 Hz)
        for (i in 0 until 50) {
            val ts = 1_000_000_000L + i * 200_000_000L
            val tSec = i * 0.2
            val accel = (sin(2.0 * Math.PI * 3.0 * tSec) * 3.0).toFloat()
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
    fun cadenceEstimationDetectsWalkingCadenceAt5Hz() {
        // Walking cadence at 1.6 Hz (plausible human walking cadence < 2.4 Hz, below 2.5 Hz Nyquist)
        val windows = mutableListOf<WindowFeatures>()
        val aggregator = WindowAggregator(windowDurationNs = 2_000_000_000L) { feat ->
            windows.add(feat)
        }

        // 5 Hz sampling (200 ms interval)
        for (i in 0 until 60) {
            val ts = 1_000_000_000L + i * 200_000_000L
            val tSec = i * 0.2
            // 1.6 Hz sinusoidal signal simulating steps + gravity
            val stepSignal = (sin(2.0 * Math.PI * 1.6 * tSec) * 2.5).toFloat()
            aggregator.addSample(ts, 0.5f, 9.8f + stepSignal, 0.5f, 50f)
        }

        assertTrue("Should have emitted windows", windows.isNotEmpty())
        val validWindows = windows.filter { it.dominantFrequency > 0f }
        assertTrue("At least some windows should detect cadence", validWindows.isNotEmpty())
        for (w in validWindows) {
            assertTrue("Detected frequency should be within walking cadence range [0.8, 2.4]", w.dominantFrequency in 0.8f..2.4f)
            assertTrue("Dominant frequency must respect Nyquist", w.dominantFrequency <= w.effectiveFs / 2.0f)
        }
    }
}
