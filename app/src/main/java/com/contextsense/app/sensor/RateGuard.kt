package com.contextsense.app.sensor

/**
 * Timestamp-based surplus-event guard using an independent target schedule anchored to the trial
 * start timestamp (decimation WITHOUT low-pass filtering).
 *
 * An independent target schedule:
 *     T_k = t_0 + k * targetPeriodNs  (k = 0, 1, 2, ...)
 * is anchored to the trial start timestamp (t_0). Incoming hardware events are accepted if they
 * reach the threshold for the next expected schedule slot (T_k - toleranceNs).
 *
 * CRITICAL ARCHITECTURAL DESIGN:
 * The target timeline advances independently along the schedule (nextTargetIndex = currentSlot + 1)
 * and is NEVER reset to the timestamp of an accepted event. This prevents the compound decimation bug
 * where hardware delivering ~6.25 Hz (~160 ms) was decimated down to ~3.125 Hz (~320 ms) instead of 5 Hz.
 *
 * IMPORTANT LIMITATIONS & SAMPLE SPACING DOCUMENTATION:
 * 1. Anti-aliasing limitation: Simple timestamp-based event decimation does not provide analog or digital
 *    low-pass anti-alias filtering. High-frequency motion components above the Nyquist frequency
 *    (e.g., above 2.5 Hz for 5 Hz target sampling) fold/alias into lower frequencies.
 * 2. Irregular sample spacing: When hardware delivers events at ~6.25 Hz (~160 ms interval) against a 5 Hz
 *    target schedule (200 ms), the accepted stream has irregular sample spacing alternating between
 *    160 ms and 320 ms intervals (averaging 200 ms = 5.0 Hz, yielding ~200 samples over a 40 s trial and
 *    ~10 samples per 2 s window). This stream has non-uniform spacing and MUST NOT be claimed as equivalent
 *    to uniform 5 Hz sampling.
 */
class RateGuard(
    val targetPeriodNs: Long,
    val toleranceRatio: Double = 0.05
) {
    val toleranceNs: Long = (targetPeriodNs * toleranceRatio).toLong()
    val minIntervalNs: Long get() = targetPeriodNs - toleranceNs

    private var anchorTimestampNs: Long = -1L
    private var lastAcceptedNs: Long = -1L
    private var lastTimestampNs: Long = -1L
    private var nextTargetIndex: Long = 0L

    /**
     * Resets the target timeline.
     * @param anchorNs The anchor timestamp (e.g. trial start timestamp). If negative, the schedule
     *                 anchors to the timestamp of the first received event.
     */
    fun reset(anchorNs: Long = -1L) {
        anchorTimestampNs = anchorNs
        lastAcceptedNs = -1L
        lastTimestampNs = -1L
        nextTargetIndex = 0L
    }

    /**
     * Evaluates whether an incoming hardware sensor event at [timestampNs] should be accepted.
     * Duplicate or out-of-order timestamps (dt <= 0) are strictly rejected.
     */
    fun accept(timestampNs: Long): Boolean {
        // Reject non-monotonic timestamps (duplicates or out-of-order hardware delivery)
        if (lastTimestampNs >= 0L && timestampNs <= lastTimestampNs) {
            return false
        }
        lastTimestampNs = timestampNs

        // Anchor schedule to the first valid sample if not already explicitly anchored
        if (anchorTimestampNs < 0L) {
            anchorTimestampNs = timestampNs
            nextTargetIndex = 0L
        }

        if (timestampNs < anchorTimestampNs) {
            return false
        }

        val targetTimeNs = anchorTimestampNs + nextTargetIndex * targetPeriodNs
        val thresholdNs = targetTimeNs - toleranceNs

        if (timestampNs < thresholdNs) {
            // Surplus event arriving prior to the next target interval window
            return false
        }

        // Accept this event and advance schedule to the slot following this event.
        // Advancing based on elapsed time prevents burst re-triggering after delivery gaps/interruptions.
        val elapsedNs = timestampNs - anchorTimestampNs
        val currentSlot = (elapsedNs + toleranceNs) / targetPeriodNs
        nextTargetIndex = maxOf(nextTargetIndex + 1L, currentSlot + 1L)
        lastAcceptedNs = timestampNs
        return true
    }

    companion object {
        /**
         * Creates a RateGuard for the requested rate with jitter tolerance.
         * For 5 Hz (target period 200 ms): tolerance = 10 ms (5%).
         *   - Hardware delivering 6.25 Hz (160 ms) yields ~5.0 Hz (201 samples / 40 s, ~10 per 2 s window).
         *   - Hardware delivering 50 Hz (20 ms) yields exactly 5.0 Hz.
         * For 50 Hz (target period 20 ms): tolerance = 1 ms (5%).
         *   - Hardware delivering 50 Hz retains all samples -> 50.0 Hz.
         */
        fun forRequestedRate(requestedRateHz: Int, toleranceRatio: Double = 0.05): RateGuard {
            val periodNs = periodUs(requestedRateHz) * 1000L
            return RateGuard(periodNs, toleranceRatio)
        }

        fun periodUs(requestedRateHz: Int): Int = if (requestedRateHz == 5) 200_000 else 20_000
    }
}
