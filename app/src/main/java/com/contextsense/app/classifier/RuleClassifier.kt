package com.contextsense.app.classifier

import com.contextsense.app.data.model.PhoneContext
import com.contextsense.app.data.model.WindowFeatures

/**
 * Rule-based classifier (CS4473 Option C).
 *
 * CALIBRATION STATUS (applies to EVERY numeric threshold below):
 *   PILOT-CALIBRATED, NOT INDEPENDENTLY VALIDATED.
 *   - Desk / hand-walking / pocket-walking thresholds were set from the pilot recordings on the
 *     Samsung Galaxy A25 (one participant, one trial per condition). They have not been tested on
 *     separate data and must not be reported as validated accuracy.
 *   - MOVING BUS thresholds are NOT calibrated on any bus recording (no bus pilot data exists).
 *     They are placeholders. Bus recognition is UNVALIDATED until real bus pilot data is used.
 *   - The final evaluation dataset must never be used to change these values. Keep this file
 *     identical to the Python mirror (rule_classifier.py); parity is tested.
 *
 * Evidence hierarchy:
 *  1. Movement pattern: variance, cadence, peaks and a minimal periodicity floor.
 *     Strong variance ALONE never means walking (rough bus vibration is also high variance).
 *  2. Orientation (vertical ratio) separates hand from pocket. Ambiguous orientation -> UNKNOWN.
 *  3. Light is a consistency check only. Darkness never selects hand or pocket; a bright reading
 *     contradicting pocket orientation downgrades the result to UNKNOWN (never to HAND).
 *  Anything ambiguous -> UNKNOWN.
 */
class RuleClassifier(
    // --- pilot-calibrated, not independently validated ---
    var stationaryVarianceThreshold: Float = 0.045f,
    var stationaryStabilityThreshold: Float = 0.020f,
    var walkVarianceMin: Float = 0.60f,
    var gaitPeriodicityMin: Float = 0.10f,      // minimal evidence of repeated structure
    var gaitMinPeaks: Int = 1,
    var cadenceFreqMin: Float = 0.8f,
    var cadenceFreqMax50Hz: Float = 2.6f,
    var cadenceFreqMax5Hz: Float = 2.4f,        // 5 Hz sampling: Nyquist limit is 2.5 Hz; human walking cadence is <= 2.4 Hz
    var pocketVerticalRatioMin: Float = 0.80f,
    var handVerticalRatioMax: Float = 0.65f,    // between hand max and pocket min -> UNKNOWN
    var pocketLuxContradiction: Float = 30.0f,  // bright light contradicts pocket -> UNKNOWN
    // --- NOT calibrated: no bus pilot data. Placeholder only. ---
    var busVarianceMin: Float = 0.045f,
    var busVarianceMax: Float = 2.00f
) {

    companion object {
        const val RULES_VERSION = "pilot-v4"
        const val CALIBRATION_STATUS =
            "Walking/desk thresholds: pilot-calibrated, not independently validated. " +
            "Moving Bus thresholds: uncalibrated placeholders (no bus pilot data)."
    }

    fun classify(f: WindowFeatures): PhoneContext {
        val v = f.motionVariance
        val lux: Float? = f.meanLux
        val vert = f.verticalRatio
        val isLowRate = f.effectiveFs in 0.01f..15f || f.sampleCount < 20

        // Step 1: Stationary -> DESK
        if (v < stationaryVarianceThreshold && f.orientationStability < stationaryStabilityThreshold) {
            return PhoneContext.DESK
        }

        // Step 2: Gait needs ALL of: motion energy, plausible cadence, peaks, some periodicity.
        val cadenceMax = if (isLowRate) cadenceFreqMax5Hz else cadenceFreqMax50Hz
        val hasGait = v >= walkVarianceMin &&
            f.dominantFrequency in cadenceFreqMin..cadenceMax &&
            f.peakCount >= gaitMinPeaks &&
            f.periodicity >= gaitPeriodicityMin

        if (hasGait) {
            return when {
                vert >= pocketVerticalRatioMin ->
                    if (lux != null && lux > pocketLuxContradiction) PhoneContext.UNKNOWN
                    else PhoneContext.POCKET_WALKING
                vert <= handVerticalRatioMax -> PhoneContext.HAND_WALKING
                else -> PhoneContext.UNKNOWN   // ambiguous orientation
            }
        }

        // Step 3: Non-gait vibration in a moderate band -> MOVING_BUS (UNVALIDATED placeholder).
        if (v >= busVarianceMin && v <= busVarianceMax) {
            return PhoneContext.MOVING_BUS
        }

        // Step 4: Everything else (e.g. strong non-gait vibration) is ambiguous.
        return PhoneContext.UNKNOWN
    }
}
