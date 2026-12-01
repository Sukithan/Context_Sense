package com.contextsense.app.sensor

import java.util.Locale
import kotlin.math.abs

/**
 * Timestamp-based surplus-event guard using an independent target schedule anchored to the trial
 * start timestamp (decimation WITHOUT low-pass filtering).
 *
 * An independent target schedule:
 *     T_k = t_0 + k * targetPeriodNs  (k = 0, 1, 2, ...)
 * is anchored to the trial start timestamp (t_0). Incoming hardware events are accepted if they
 * reach the threshold for the next expected schedule slot (T_k - toleranceNs).
 *
 * SAMSUNG GALAXY A25 HARDWARE DESIGN (6.25 Hz vs 50 Hz):
 * On the Samsung Galaxy A25 (Exynos 1280), the sensor hub's lowest supported accelerometer rate is
 * 6.25 Hz (160,000 us = 160 ms). Rather than dropping every 5th sample to force 5.0 Hz (which introduces
 * uneven 160 ms / 320 ms jitter without saving hardware energy), we use the phone's native 6.25 Hz
 * schedule (160 ms):
 *   - Under normal 6.25 Hz hardware delivery (~160.1 ms), 100% of samples are accepted uniformly (0 dropped).
 *   - If Android SensorService temporarily multiplexes to 50 Hz (20 ms) due to another system listener,
 *     160 ms = 8 x 20 ms, so RateGuard accepts every 8th sample cleanly at a uniform 6.25 Hz rate.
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
        if (lastTimestampNs >= 0L && timestampNs <= lastTimestampNs) {
            return false
        }
        lastTimestampNs = timestampNs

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
            return false
        }

        val elapsedNs = timestampNs - anchorTimestampNs
        val currentSlot = (elapsedNs + toleranceNs) / targetPeriodNs
        nextTargetIndex = maxOf(nextTargetIndex + 1L, currentSlot + 1L)
        lastAcceptedNs = timestampNs
        return true
    }

    companion object {
        const val LOW_RATE_HZ: Float = 6.25f
        const val HIGH_RATE_HZ: Float = 50.0f
        const val LOW_PERIOD_US: Int = 160_000   // 6.25 Hz (160 ms) native hardware clock
        const val HIGH_PERIOD_US: Int = 20_000   // 50.0 Hz (20 ms)

        fun forRequestedRate(requestedRateHz: Float, toleranceRatio: Double = 0.05): RateGuard {
            val periodNs = periodUs(requestedRateHz) * 1000L
            return RateGuard(periodNs, toleranceRatio)
        }

        fun forRequestedRate(requestedRateHz: Int, toleranceRatio: Double = 0.05): RateGuard {
            return forRequestedRate(requestedRateHz.toFloat(), toleranceRatio)
        }

        fun periodUs(requestedRateHz: Float): Int =
            if (requestedRateHz <= 10f) LOW_PERIOD_US else HIGH_PERIOD_US

        fun formatRate(rateHz: Float): String {
            val roundedInt = rateHz.toInt()
            return if (abs(rateHz - roundedInt) < 0.01f) "$roundedInt"
            else String.format(Locale.US, "%.2f", rateHz)
        }

        fun isLowRateSlot(rateHz: Float): Boolean = rateHz <= 10f
    }
}
