package com.contextsense.app.data.model

data class TrialSummary(
    val trialId: String,
    val timestamp: Long,
    val actualContext: String,
    val requestedRateHz: Int,
    val repetition: Int,
    val totalWindows: Int,
    val correctWindows: Int,
    val accuracyPercent: Float,
    val averageActualHz: Float
)
