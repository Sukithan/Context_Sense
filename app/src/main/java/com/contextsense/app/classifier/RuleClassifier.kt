package com.contextsense.app.classifier

import com.contextsense.app.data.model.PhoneContext
import com.contextsense.app.data.model.WindowFeatures

/**
 * Rule-based classifier (CS4473 Option C) — rules_version: pilot-v7.
 *
 * CALIBRATION STATUS:
 *   Pilot-calibrated on Samsung Galaxy A25 pilot recordings covering:
 *     - Desk (flat stationary)
 *     - Hand Walking Mode A (carrying/swinging phone at side, up to 84% vertical tilt)
 *     - Hand Walking Mode B (holding & watching phone screen while walking, <= 55% tilt)
 *     - Pocket Walking (upright inside trouser pocket, >= 88% vertical tilt + dark check)
 *     - Moving Bus (seated passenger transit vibration with steady seated angle)
 *   Keep this file identical to rule_classifier.py; parity is verified by ClassifierParityTest.
 */
class RuleClassifier(
    var stationaryVarianceThreshold: Float = 0.050f,
    var stationaryStabilityThreshold: Float = 0.005f,
    var deskMinAz: Float = 8.80f,
    var deskMaxVerticalRatio: Float = 0.25f,

    // Mode A: Carrying/swinging phone in hand (includes 45-deg side-hand carry ~0.67..0.84)
    var handWalkVarianceMin: Float = 1.10f,
    var handStabilityMin: Float = 0.015f,
    var handVerticalRatioMax: Float = 0.84f,

    // Mode B: Watching phone screen while walking (viewing tilt <= 0.55, steadier wrist, 2-step rhythm)
    var screenWalkVarianceMin: Float = 0.75f,
    var screenWalkStabilityMin: Float = 0.0085f,
    var screenWalkPeriodicityMin: Float = 0.28f,
    var screenWalkMinPeaks: Int = 2,
    var screenWalkVerticalRatioMax: Float = 0.55f,

    // Pocket walking (straight upright in pocket ~0.94..1.00)
    var pocketWalkVarianceMin: Float = 1.45f,
    var pocketStabilityMin: Float = 0.030f,
    var pocketVerticalRatioMin: Float = 0.88f,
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
        const val RULES_VERSION = "pilot-v7"
        const val CALIBRATION_STATUS =
            "Pilot-calibrated on Samsung Galaxy A25 pilot trials (Desk, Pocket, Moving Bus, and " +
            "both screen-watching & side-carry Hand Walking). Evaluate on separate 24-trial final dataset."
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
            // 2a. Pocket Walking (upright in pocket >= 88% + thigh swing + dark check)
            if (vert >= pocketVerticalRatioMin && v >= pocketWalkVarianceMin && stab >= pocketStabilityMin) {
                return if (lux != null && lux > pocketLuxContradiction) PhoneContext.UNKNOWN
                else PhoneContext.POCKET_WALKING
            }

            // 2b. Hand Walking Mode A: carrying/swinging phone in hand (including down at side <= 84%)
            val isSwingingHandWalk = vert <= handVerticalRatioMax &&
                v >= handWalkVarianceMin &&
                stab >= handStabilityMin

            // 2c. Hand Walking Mode B: watching the screen while walking (viewing tilt <= 55%, 2-step rhythm)
            val isScreenWatchingWalk = vert <= screenWalkVerticalRatioMax &&
                v >= screenWalkVarianceMin &&
                stab >= screenWalkStabilityMin &&
                f.periodicity >= screenWalkPeriodicityMin &&
                f.peakCount >= screenWalkMinPeaks

            if (isSwingingHandWalk || isScreenWatchingWalk) {
                return PhoneContext.HAND_WALKING
            }

            // Narrow ambiguous orientation slice (0.84..0.88) while clearly swinging -> UNKNOWN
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
