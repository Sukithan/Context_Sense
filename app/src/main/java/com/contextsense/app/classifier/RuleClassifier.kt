package com.contextsense.app.classifier

import com.contextsense.app.data.model.PhoneContext
import com.contextsense.app.data.model.WindowFeatures

/**
 * Rule-based classifier (CS4473 Option C) — rules_version: pilot-v6.
 *
 * CALIBRATION STATUS:
 *   Pilot-calibrated on Samsung Galaxy A25 pilot recordings covering Desk, Pocket Walking,
 *   Moving Bus (watching screen while seated), and both modes of Hand Walking (natural arm swing
 *   AND steady-hand watching screen while walking) at 6.25 Hz and 50 Hz.
 *   Keep this file identical to rule_classifier.py; parity is verified by ClassifierParityTest.
 *
 * Physical Decision Hierarchy (in simple terms):
 *  1. DESK: Almost zero bounce (variance < 0.045), rock-steady angle (stability < 0.005),
 *     and flat on a surface (|meanAz| >= 8.80 m/s², verticalRatio <= 0.25). Any brightness.
 *  2. WALKING (POCKET vs TWO-MODE HAND WALKING):
 *     - POCKET_WALKING: upright in pocket (verticalRatio >= 0.78), step cadence (0.72..2.55/2.60 Hz),
 *       peaks >= 1, periodicity >= 0.10, thigh bounce (variance >= 1.45), leg swing (stability >= 0.030),
 *       and not contradicted by bright light (lux > 30 -> UNKNOWN).
 *     - HAND_WALKING Mode A (Natural arm/hand swing): hand orientation (verticalRatio <= 0.65),
 *       step cadence, peaks >= 1, periodicity >= 0.10, bounce (variance >= 1.20), wrist swing (stability >= 0.015).
 *     - HAND_WALKING Mode B (Watching phone screen while walking): screen-viewing tilt (verticalRatio <= 0.55),
 *       step cadence, CLEAR 2-step footstep rhythm (periodicity >= 0.28, peaks >= 2), footstep bounce
 *       (variance >= 0.75), and subtle torso/wrist rock (stability >= 0.0085 — ~2x–3x higher than seated bus!).
 *  3. MOVING_BUS: Seated passenger transit vibration (0.010 <= variance <= 6.00) with steady seated
 *     phone angle (orientationStability < 0.035). When watching the phone on a bus, your body rests
 *     on the seat so stability stays very low (~0.002..0.008) without left-right footstep rocking.
 *  4. UNKNOWN: Ambiguous walking orientation, extreme non-gait jolts (> 6.00), or transitions.
 */
class RuleClassifier(
    var stationaryVarianceThreshold: Float = 0.045f,
    var stationaryStabilityThreshold: Float = 0.005f,
    var deskMinAz: Float = 8.80f,
    var deskMaxVerticalRatio: Float = 0.25f,

    // Mode A: Normal swinging-hand walking
    var handWalkVarianceMin: Float = 1.20f,
    var handStabilityMin: Float = 0.015f,
    var handVerticalRatioMax: Float = 0.65f,

    // Mode B: Steady-hand screen-watching walking
    var screenWalkVarianceMin: Float = 0.75f,
    var screenWalkStabilityMin: Float = 0.0085f,
    var screenWalkPeriodicityMin: Float = 0.28f,
    var screenWalkMinPeaks: Int = 2,
    var screenWalkVerticalRatioMax: Float = 0.55f,

    // Pocket walking
    var pocketWalkVarianceMin: Float = 1.45f,
    var pocketStabilityMin: Float = 0.030f,
    var pocketVerticalRatioMin: Float = 0.78f,
    var pocketLuxContradiction: Float = 30.0f,

    // Shared cadence bounds
    var gaitPeriodicityMin: Float = 0.10f,
    var gaitMinPeaks: Int = 1,
    var cadenceFreqMin: Float = 0.72f,
    var cadenceFreqMaxHighRate: Float = 2.60f,
    var cadenceFreqMaxLowRate: Float = 2.55f,   // 6.25 Hz sampling: Nyquist limit is 3.125 Hz

    // Seated Moving Bus
    var busVarianceMin: Float = 0.010f,
    var busVarianceMax: Float = 6.00f,
    var busStabilityMax: Float = 0.035f
) {

    companion object {
        const val RULES_VERSION = "pilot-v6"
        const val CALIBRATION_STATUS =
            "Pilot-calibrated on Samsung Galaxy A25 pilot trials (Desk, Pocket, Moving Bus, and " +
            "both arm-swing & screen-watching Hand Walking). Evaluate on separate 24-trial final dataset."
    }

    fun classify(f: WindowFeatures): PhoneContext {
        val v = f.motionVariance
        val stab = f.orientationStability
        val lux: Float? = f.meanLux
        val vert = f.verticalRatio
        val az = f.meanAz
        val isLowRate = f.effectiveFs in 0.01f..15f || f.sampleCount < 20

        // Step 1: Flat & stationary on a table -> DESK (brightness can be anything)
        if (v < stationaryVarianceThreshold &&
            stab < stationaryStabilityThreshold &&
            az >= deskMinAz &&
            vert <= deskMaxVerticalRatio
        ) {
            return PhoneContext.DESK
        }

        // Step 2: Active human walking (Pocket Walking, or Mode A / Mode B Hand Walking)
        val cadenceMax = if (isLowRate) cadenceFreqMaxLowRate else cadenceFreqMaxHighRate
        val inCadenceBand = f.dominantFrequency in cadenceFreqMin..cadenceMax
        val hasBasicCadence = inCadenceBand &&
            f.peakCount >= gaitMinPeaks &&
            f.periodicity >= gaitPeriodicityMin

        if (hasBasicCadence) {
            // 2a. Pocket Walking (upright in pocket + thigh swing + dark check)
            if (vert >= pocketVerticalRatioMin && v >= pocketWalkVarianceMin && stab >= pocketStabilityMin) {
                return if (lux != null && lux > pocketLuxContradiction) PhoneContext.UNKNOWN
                else PhoneContext.POCKET_WALKING
            }

            // 2b. Hand Walking Mode A: natural hand/arm swing
            val isSwingingHandWalk = vert <= handVerticalRatioMax &&
                v >= handWalkVarianceMin &&
                stab >= handStabilityMin

            // 2c. Hand Walking Mode B: watching the screen while walking (steadier wrist, strong 2-step rhythm)
            val isScreenWatchingWalk = vert <= screenWalkVerticalRatioMax &&
                v >= screenWalkVarianceMin &&
                stab >= screenWalkStabilityMin &&
                f.periodicity >= screenWalkPeriodicityMin &&
                f.peakCount >= screenWalkMinPeaks

            if (isSwingingHandWalk || isScreenWatchingWalk) {
                return PhoneContext.HAND_WALKING
            }

            // Ambiguous orientation between hand and pocket while clearly swinging -> UNKNOWN
            if (vert > handVerticalRatioMax && vert < pocketVerticalRatioMin &&
                v >= handWalkVarianceMin && stab >= busStabilityMax
            ) {
                return PhoneContext.UNKNOWN
            }
        }

        // Step 3: Seated transit vibration (moderate variance + steady seated phone angle) -> MOVING_BUS
        if (v in busVarianceMin..busVarianceMax && stab < busStabilityMax) {
            return PhoneContext.MOVING_BUS
        }

        // Step 4: Everything else (transitions, extreme jolts, ambiguous orientation) -> UNKNOWN
        return PhoneContext.UNKNOWN
    }
}
