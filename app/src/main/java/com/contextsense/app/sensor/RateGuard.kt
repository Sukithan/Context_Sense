package com.contextsense.app.sensor

/**
 * Timestamp-based surplus-event guard (decimation WITHOUT any low-pass filter).
 *
 * An event is accepted only if at least [minIntervalNs] has elapsed since the LAST ACCEPTED event
 * (hardware event timestamps, not wall-clock). Out-of-order timestamps are rejected.
 * Rejected events are still delivered hardware samples: the caller must keep them in the raw log.
 *
 * Enforces decimation to the requested rate using a timestamp acceptance interval with a defined
 * 5% tolerance to accommodate normal hardware clock jitter (e.g., 190 ms for 200 ms [5 Hz],
 * 19 ms for 20 ms [50 Hz]).
 *
 * IMPORTANT LIMITATION: Simple event dropping does not provide anti-alias filtering. High-frequency
 * motion components above the Nyquist frequency will fold/alias into lower frequencies.
 */
class RateGuard(val minIntervalNs: Long) {
    private var lastAcceptedNs: Long = -1L

    fun reset() { lastAcceptedNs = -1L }

    fun accept(timestampNs: Long): Boolean {
        if (lastAcceptedNs >= 0L) {
            val dt = timestampNs - lastAcceptedNs
            if (dt < minIntervalNs) return false   // also covers dt <= 0 (out of order / duplicate)
        }
        lastAcceptedNs = timestampNs
        return true
    }

    companion object {
        /**
         * Timestamp-based acceptance interval with 5% jitter tolerance.
         * For 5 Hz (target period 200 ms): minInterval = 190 ms.
         *   - If hardware delivers 50 Hz (20 ms), samples are accepted every 200 ms -> 5.0 Hz.
         *   - If hardware delivers nominal 5 Hz with slight jitter (e.g. 195 ms), samples are kept.
         * For 50 Hz (target period 20 ms): minInterval = 19 ms.
         *   - If hardware delivers 50 Hz, all samples are kept -> 50.0 Hz.
         */
        fun forRequestedRate(requestedRateHz: Int, toleranceRatio: Double = 0.05): RateGuard {
            val periodNs = periodUs(requestedRateHz) * 1000L
            val minIntervalNs = (periodNs * (1.0 - toleranceRatio)).toLong()
            return RateGuard(minIntervalNs)
        }

        fun periodUs(requestedRateHz: Int): Int = if (requestedRateHz == 5) 200_000 else 20_000
    }
}
