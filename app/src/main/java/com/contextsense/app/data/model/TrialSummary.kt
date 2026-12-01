package com.contextsense.app.data.model

import com.contextsense.app.sensor.RateGuard

data class TrialSummary(
    val trialId: String,
    val timestamp: Long,
    val actualContext: String,
    val requestedRateHz: Float,
    val repetition: Int,
    val totalWindows: Int,
    val correctWindows: Int,
    val accuracyPercent: Float,
    val deliveredRateHz: Float,      // all hardware events, from raw timestamps
    val processedRateHz: Float,      // events kept for windowing, from raw timestamps
    val deliveredEvents: Int,
    val processedEvents: Int,
    val unknownWindows: Int
) {
    val droppedEvents: Int get() = deliveredEvents - processedEvents
    val formattedRateHz: String get() = RateGuard.formatRate(requestedRateHz)
    /** Delivered rate noticeably above processed rate = something else forced a higher rate. */
    val rateContaminated: Boolean get() = processedRateHz > 0f && deliveredRateHz > 1.25f * processedRateHz
}
