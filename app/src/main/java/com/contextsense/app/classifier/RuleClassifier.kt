package com.contextsense.app.classifier

import com.contextsense.app.data.model.PhoneContext
import com.contextsense.app.data.model.WindowFeatures

/**
 * Custom rule-based classifier implemented according to the CS4473 Assignment 2 Option C proposal.
 * Strictly relies on raw accelerometer magnitude variance and ambient light level.
 * Does NOT use Google Play Services Activity Recognition API or Android Step Counter.
 */
class RuleClassifier(
    var stationaryVarianceThreshold: Float = 0.08f,   // Solid desk is < 0.08 m²/s⁴
    var walkingVarianceThreshold: Float = 0.85f,      // Active walking gait is >= 0.85 m²/s⁴
    var pocketLuxThreshold: Float = 15.0f,            // Pocket blocks ambient light (< 15 lux)
    var busVarianceMin: Float = 0.20f,                // Real bus engine/road bumps are >= 0.20 m²/s⁴
    var busVarianceMax: Float = 0.80f                 // Upper bound of bus vibration (below walking)
) {

    fun classify(features: WindowFeatures): PhoneContext {
        val variance = features.motionVariance
        val lux = features.meanLux

        return when {
            // Context 1: Desk - almost zero dynamic acceleration variance
            variance < stationaryVarianceThreshold -> {
                PhoneContext.DESK
            }

            // Context 2: Hand Walking - high walking variance + uncovered light sensor
            variance >= walkingVarianceThreshold && lux >= pocketLuxThreshold -> {
                PhoneContext.HAND_WALKING
            }

            // Context 3: Pocket Walking - high walking variance + enclosed dark pocket
            variance >= walkingVarianceThreshold && lux < pocketLuxThreshold -> {
                PhoneContext.POCKET_WALKING
            }

            // Context 4: Moving Bus - mechanical vibration (higher than static desk, lower than vigorous walking)
            variance in busVarianceMin..busVarianceMax -> {
                PhoneContext.MOVING_BUS
            }

            // Ambiguous / transition state
            else -> {
                PhoneContext.UNKNOWN
            }
        }
    }
}
