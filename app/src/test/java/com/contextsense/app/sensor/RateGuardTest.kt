package com.contextsense.app.sensor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/**
 * RateGuard behaviour on SYNTHETIC timestamp sequences (not sensor measurements).
 * Tests native 6.25 Hz retention (0 dropped), 50 Hz OS burst decimation to 6.25 Hz (exact 8x),
 * 50 Hz retention, jittered input, interrupted delivery, and out-of-order rejection.
 */
class RateGuardTest {

    private fun run(guard: RateGuard, intervalMs: Long, count: Int, startTsNs: Long = 1_000_000_000L): Pair<Int, List<Long>> {
        val kept = mutableListOf<Long>()
        for (i in 0 until count) {
            val ts = startTsNs + i * intervalMs * 1_000_000L
            if (guard.accept(ts)) kept += ts
        }
        return kept.size to kept
    }

    private fun hz(ts: List<Long>): Double {
        if (ts.size < 2) return 0.0
        return (ts.size - 1) * 1e9 / (ts.last() - ts.first())
    }

    @Test fun nativeSixPointTwoFiveHzStreamRetainsAllSamplesUniformly() {
        // Samsung Galaxy A25 native low rate: 6.25 Hz (160 ms interval, 251 samples over 40s)
        val (n, kept) = run(RateGuard.forRequestedRate(RateGuard.LOW_RATE_HZ), 160, 251)
        assertEquals("All 251 native 6.25 Hz samples must be retained with 0 drops", 251, n)
        assertEquals(6.25, hz(kept), 0.001)
    }

    @Test fun native50HzStreamIsNotAltered() {
        val (n, kept) = run(RateGuard.forRequestedRate(RateGuard.HIGH_RATE_HZ), 20, 2000)
        assertEquals(2000, n)
        assertEquals(50.0, hz(kept), 0.001)
    }

    @Test fun fiftyHzLeakingIntoSixPointTwoFiveHzTrialIsDecimatedUniformlyByEight() {
        // 40 s of 50 Hz (20 ms interval) fed to 6.25 Hz guard (160 ms = 8 x 20 ms)
        val (n, kept) = run(RateGuard.forRequestedRate(RateGuard.LOW_RATE_HZ), 20, 2001)
        val rate = hz(kept)
        assertEquals("Should accept every 8th sample (251 events in 40s)", 251, n)
        assertEquals(6.25, rate, 0.01)
    }

    @Test fun independentTargetScheduleDoesNotResetToEachAcceptedEvent() {
        // Verify general anchored schedule behaviour on a 200 ms schedule with 160 ms arrivals
        val guard = RateGuard(targetPeriodNs = 200_000_000L)
        assertTrue("Event at 0ms is accepted (T0)", guard.accept(0L))
        assertFalse("Event at 160ms is surplus before T1 (threshold 190ms)", guard.accept(160_000_000L))
        assertTrue("Event at 320ms is accepted for T1", guard.accept(320_000_000L))
        assertTrue("Event at 480ms MUST be accepted for T2", guard.accept(480_000_000L))
        assertTrue("Event at 640ms is accepted for T3", guard.accept(640_000_000L))
        assertTrue("Event at 800ms is accepted for T4", guard.accept(800_000_000L))
    }

    @Test fun jitteredSixPointTwoFiveHzInputRetainsNearAllSamples() {
        // Hardware delivers 6.25 Hz with clock jitter (+/- 5 ms, within 8 ms 5% tolerance)
        val guard = RateGuard.forRequestedRate(RateGuard.LOW_RATE_HZ)
        val rng = Random(42)
        val kept = mutableListOf<Long>()
        var curr = 1_000_000_000L
        for (i in 0 until 251) {
            if (guard.accept(curr)) kept += curr
            curr = 1_000_000_000L + (i + 1) * 160_000_000L + rng.nextLong(-5_000_000L, 5_000_000L)
        }
        val rate = hz(kept)
        assertEquals("All 251 jittered samples within tolerance should be retained", 251, kept.size)
        assertEquals(6.25, rate, 0.05)
    }

    @Test fun interruptedDeliveryResumesWithoutBurstOrDrift() {
        val guard = RateGuard.forRequestedRate(RateGuard.LOW_RATE_HZ)
        val kept = mutableListOf<Long>()
        var curr = 1_000_000_000L

        // First 10 seconds: 63 events at 160 ms
        for (i in 0 until 63) {
            if (guard.accept(curr)) kept += curr
            curr += 160_000_000L
        }
        val countBeforeGap = kept.size

        // 5 second gap
        curr += 5_000_000_000L

        // Next 25 seconds: 156 events at 160 ms
        for (i in 0 until 156) {
            if (guard.accept(curr)) kept += curr
            curr += 160_000_000L
        }
        val countAfterGap = kept.size - countBeforeGap

        assertEquals(63, countBeforeGap)
        assertEquals(156, countAfterGap)
    }

    @Test fun mixedSixPointTwoFiveHzAndFiftyHzInputDecimatesConsistentlyToSixPointTwoFiveHz() {
        // 10s of 6.25 Hz (63 events), 10s of 50 Hz (500 events), 20s of 6.25 Hz (125 events)
        val guard = RateGuard.forRequestedRate(RateGuard.LOW_RATE_HZ)
        val kept = mutableListOf<Long>()
        var curr = 1_000_000_000L

        for (i in 0 until 63) {
            if (guard.accept(curr)) kept += curr
            curr += 160_000_000L
        }
        for (i in 0 until 500) {
            if (guard.accept(curr)) kept += curr
            curr += 20_000_000L
        }
        for (i in 0 until 125) {
            if (guard.accept(curr)) kept += curr
            curr += 160_000_000L
        }

        val rate = hz(kept)
        assertTrue("Kept count across 40s mixed should approach 251 (was ${kept.size})", kept.size in 249..252)
        assertEquals("Mixed input output rate should be ~6.25 Hz", 6.25, rate, 0.05)
    }

    @Test fun outOfOrderAndDuplicateTimestampsAreRejected() {
        val g = RateGuard.forRequestedRate(RateGuard.HIGH_RATE_HZ)
        assertTrue(g.accept(100_000_000L))
        assertFalse("Duplicate timestamp should be rejected", g.accept(100_000_000L))
        assertFalse("Decreasing/out-of-order timestamp should be rejected", g.accept(90_000_000L))
        assertTrue("Increasing timestamp should be evaluated", g.accept(120_000_000L))
    }
}
