package com.contextsense.app.sensor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/**
 * RateGuard behaviour on SYNTHETIC timestamp sequences (not sensor measurements).
 * Tests independent target schedule decimation, 6.25 Hz hardware delivery, 50 Hz delivery,
 * jittered input, interrupted delivery, and out-of-order rejection.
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

    @Test fun nativeFiveHzStreamIsNotAltered() {
        // Nominal 5 Hz input (200 ms interval)
        val (n, kept) = run(RateGuard.forRequestedRate(5), 200, 201)
        assertEquals(201, n)
        assertEquals(5.0, hz(kept), 0.001)
    }

    @Test fun native50HzStreamIsNotAltered() {
        // Nominal 50 Hz input (20 ms interval)
        val (n, kept) = run(RateGuard.forRequestedRate(50), 20, 2000)
        assertEquals(2000, n)
        assertEquals(50.0, hz(kept), 0.001)
    }

    @Test fun fiftyHzLeakingIntoFiveHzTrialIsDecimatedToFiveHz() {
        // 40 s of 50 Hz (20 ms interval) fed to a 5 Hz guard (200 ms target schedule)
        val (n, kept) = run(RateGuard.forRequestedRate(5), 20, 2001)
        val rate = hz(kept)
        assertEquals(201, n)
        assertEquals(5.00, rate, 0.01)
    }

    @Test fun sixPointTwoFiveHzDeliveredRateDecimatesToFiveHzApproachingTwoHundredSamplesNotThreePointOneTwoFiveHz() {
        // Hardware delivers 6.25 Hz (~160 ms between samples) for 40 seconds: 251 raw events.
        // Old buggy RateGuard accepted only 126 events (3.125 Hz).
        // New independent-schedule RateGuard must accept ~201 events (~5.00 Hz).
        val guard = RateGuard.forRequestedRate(5)
        val (n, kept) = run(guard, 160, 251)

        assertEquals("Should accept ~201 events across 40 seconds (not 126)", 201, n)
        val rate = hz(kept)
        assertEquals("Processed rate must approach 5.0 Hz, not 3.125 Hz", 5.00, rate, 0.01)
    }

    @Test fun independentTargetScheduleDoesNotResetToEachAcceptedEvent() {
        // Target schedule: T0=0, T1=200ms, T2=400ms, T3=600ms, T4=800ms
        // Arrivals: 0, 160ms, 320ms, 480ms, 640ms, 800ms
        val guard = RateGuard.forRequestedRate(5)
        assertTrue("Event at 0ms is accepted (T0)", guard.accept(0L))
        assertFalse("Event at 160ms is surplus before T1 (threshold 190ms)", guard.accept(160_000_000L))
        assertTrue("Event at 320ms is accepted for T1", guard.accept(320_000_000L))

        // In the buggy implementation, lastAccepted was reset to 320ms, requiring >= 510ms for next event,
        // which dropped 480ms. With the independent schedule, T2 is 400ms (threshold 390ms).
        assertTrue("Event at 480ms MUST be accepted for T2 (target timeline not reset to 320ms)", guard.accept(480_000_000L))
        assertTrue("Event at 640ms is accepted for T3", guard.accept(640_000_000L))
        assertTrue("Event at 800ms is accepted for T4", guard.accept(800_000_000L))
    }

    @Test fun jitteredSixPointTwoFiveHzInputDecimatesToFiveHz() {
        // Hardware delivers 6.25 Hz with random clock jitter (+/- 10 ms)
        val guard = RateGuard.forRequestedRate(5)
        val rng = Random(42)
        val kept = mutableListOf<Long>()
        var curr = 1_000_000_000L
        for (i in 0 until 251) {
            if (guard.accept(curr)) kept += curr
            curr += 160_000_000L + rng.nextLong(-10_000_000L, 10_000_000L)
        }
        val rate = hz(kept)
        assertTrue("Kept count should be close to 200 (was ${kept.size})", kept.size in 195..205)
        assertEquals("Processed rate under jitter must approach 5.0 Hz", 5.0, rate, 0.1)
    }

    @Test fun interruptedDeliveryResumesWithoutBurstOrDrift() {
        // 10 seconds of 6.25 Hz, then a 5-second gap (no samples), then 25 seconds of 6.25 Hz
        val guard = RateGuard.forRequestedRate(5)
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

        // In 10s of active sampling: ~51 samples accepted.
        // In 25s of active sampling: ~126 samples accepted.
        // During 5s gap: 0 samples accepted (no catch-up burst).
        assertTrue("Active 10s should yield ~51 samples", countBeforeGap in 50..52)
        assertTrue("Active 25s should yield ~125 samples", countAfterGap in 124..127)
    }

    @Test fun mixedSixPointTwoFiveHzAndFiftyHzInputDecimatesConsistentlyToFiveHz() {
        // 10s of 6.25 Hz (63 events), 10s of 50 Hz (500 events), 20s of 6.25 Hz (125 events)
        val guard = RateGuard.forRequestedRate(5)
        val kept = mutableListOf<Long>()
        var curr = 1_000_000_000L

        // 10s of 6.25 Hz
        for (i in 0 until 63) {
            if (guard.accept(curr)) kept += curr
            curr += 160_000_000L
        }
        // 10s of 50 Hz
        for (i in 0 until 500) {
            if (guard.accept(curr)) kept += curr
            curr += 20_000_000L
        }
        // 20s of 6.25 Hz
        for (i in 0 until 125) {
            if (guard.accept(curr)) kept += curr
            curr += 160_000_000L
        }

        val rate = hz(kept)
        assertTrue("Kept count across 40s mixed should approach 200 (was ${kept.size})", kept.size in 198..202)
        assertEquals("Mixed input output rate should be ~5.0 Hz", 5.00, rate, 0.05)
    }

    @Test fun outOfOrderAndDuplicateTimestampsAreRejected() {
        val g = RateGuard.forRequestedRate(50)
        assertTrue(g.accept(100_000_000L))
        assertFalse("Duplicate timestamp should be rejected", g.accept(100_000_000L))
        assertFalse("Decreasing/out-of-order timestamp should be rejected", g.accept(90_000_000L))
        assertTrue("Increasing timestamp should be evaluated", g.accept(120_000_000L))
    }
}
