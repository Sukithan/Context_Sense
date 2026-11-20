package com.contextsense.app.sensor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** RateGuard behaviour on SYNTHETIC timestamp sequences (not sensor measurements). */
class RateGuardTest {

    private fun run(guard: RateGuard, intervalMs: Long, count: Int): Pair<Int, List<Long>> {
        val kept = mutableListOf<Long>()
        for (i in 0 until count) {
            val ts = 1_000_000_000L + i * intervalMs * 1_000_000L
            if (guard.accept(ts)) kept += ts
        }
        return kept.size to kept
    }

    private fun hz(ts: List<Long>) = (ts.size - 1) * 1e9 / (ts.last() - ts.first())

    @Test fun nativeFiveHzStreamIsNotAltered() {
        // Nominal 5 Hz input (200 ms interval)
        val (n, kept) = run(RateGuard.forRequestedRate(5), 200, 201)
        assertEquals(201, n)
        assertEquals(5.0, hz(kept), 0.001)
    }

    @Test fun native50HzStreamIsNotAltered() {
        val (n, kept) = run(RateGuard.forRequestedRate(50), 20, 2000)
        assertEquals(2000, n)
        assertEquals(50.0, hz(kept), 0.001)
    }

    @Test fun fiftyHzLeakingIntoFiveHzTrialIsDecimatedToFiveHz() {
        // 40 s of 50 Hz (20 ms interval) fed to a 5 Hz guard (190 ms minInterval)
        val (n, kept) = run(RateGuard.forRequestedRate(5), 20, 2000)
        val rate = hz(kept)
        // With 190 ms minInterval, every 10th sample (200 ms) is accepted
        assertEquals(200, n)
        assertEquals(5.00, rate, 0.01)
    }

    @Test fun outOfOrderAndDuplicateTimestampsAreRejected() {
        val g = RateGuard.forRequestedRate(50)
        assertTrue(g.accept(100_000_000L))
        assertFalse(g.accept(100_000_000L))
        assertFalse(g.accept(90_000_000L))
        assertTrue(g.accept(120_000_000L))
    }
}
