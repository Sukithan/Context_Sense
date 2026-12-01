package com.contextsense.app.classifier

import com.contextsense.app.data.model.PhoneContext
import com.contextsense.app.data.model.WindowFeatures
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/** Behavioural checks on the pilot-v5 rule structure. Feature vectors are synthetic, not sensor data. */
class ClassifierRulesTest {
    private val c = RuleClassifier()

    private fun f(
        v: Float = 3.5f,
        freq: Float = 1.6f,
        per: Float = 0.5f,
        peaks: Int = 4,
        vert: Float = 0.35f,
        az: Float = 9.0f,
        lux: Float? = 100f,
        fs: Float = 50f,
        n: Int = 100,
        stab: Float = 0.04f
    ) = WindowFeatures(0, 0f, 2f, 9.8f, v, freq, per, peaks, vert, az, stab, lux, n, fs)

    @Test fun strongVarianceWithoutGaitIsNotWalking() {
        val r = c.classify(f(v = 20f, freq = 0f, per = 0f, peaks = 0, stab = 0.10f))
        assertNotEquals(PhoneContext.HAND_WALKING, r)
        assertNotEquals(PhoneContext.POCKET_WALKING, r)
        assertEquals(PhoneContext.UNKNOWN, r)
    }

    @Test fun seatedBusVibrationWithSteadyOrientationIsMovingBusNotHandWalking() {
        // Real bus behaviour: moderate road bump variance (0.9) and apparent periodicity,
        // but steady seated phone angle (stab = 0.006 < 0.015) -> MOVING_BUS, not HAND_WALKING!
        val busBump = f(v = 0.9f, freq = 1.4f, per = 0.45f, peaks = 4, vert = 0.38f, stab = 0.006f)
        assertEquals(PhoneContext.MOVING_BUS, c.classify(busBump))

        // Rough road section on bus (variance = 3.2) with steady seated angle (stab = 0.008) -> MOVING_BUS
        val roughBus = f(v = 3.2f, freq = 1.5f, per = 0.30f, peaks = 5, vert = 0.35f, stab = 0.008f)
        assertEquals(PhoneContext.MOVING_BUS, c.classify(roughBus))
    }

    @Test fun gaitWithHandOrientationAndArmSwingIsHand() {
        // Mode A1: normal arm swing in front (vert = 0.35, stab >= 0.015, v >= 1.10)
        assertEquals(PhoneContext.HAND_WALKING, c.classify(f(vert = 0.35f, v = 3.5f, stab = 0.03f)))
        // Mode A2: carrying phone down at side without looking (diagonal grip vert = 0.74, stab = 0.045, v = 2.8)
        assertEquals(PhoneContext.HAND_WALKING, c.classify(f(vert = 0.74f, az = 0.5f, v = 2.8f, stab = 0.045f, lux = 300f)))
        // Mode B: watching phone screen while walking (steadier wrist stab = 0.011, clear 2-step rhythm per = 0.55, peaks = 5)
        assertEquals(PhoneContext.HAND_WALKING, c.classify(f(vert = 0.30f, v = 1.3f, stab = 0.011f, per = 0.55f, peaks = 5)))
        // Watching phone screen while SEATED on a Moving Bus (body on seat -> stab = 0.004 < 0.0085) -> MOVING_BUS!
        assertEquals(PhoneContext.MOVING_BUS, c.classify(f(vert = 0.35f, v = 0.9f, stab = 0.004f, per = 0.50f, peaks = 5)))
    }

    @Test fun gaitWithUprightOrientationAndLegSwingIsPocket() {
        assertEquals(PhoneContext.POCKET_WALKING, c.classify(f(vert = 0.95f, az = 0.7f, v = 12f, stab = 0.20f, lux = 1f)))
    }

    @Test fun ambiguousOrientationIsUnknown() {
        assertEquals(PhoneContext.UNKNOWN, c.classify(f(vert = 0.86f, stab = 0.08f, lux = 0f)))
        assertEquals(PhoneContext.UNKNOWN, c.classify(f(vert = 0.86f, stab = 0.08f, lux = 500f)))
    }

    @Test fun darknessAloneNeverDecides() {
        assertEquals(PhoneContext.HAND_WALKING, c.classify(f(vert = 0.35f, stab = 0.03f, lux = 0f)))
        assertEquals(PhoneContext.UNKNOWN, c.classify(f(vert = 0.86f, stab = 0.08f, lux = 0f)))
        assertEquals(PhoneContext.POCKET_WALKING, c.classify(f(vert = 0.95f, az = 0.7f, v = 12f, stab = 0.20f, lux = null)))
    }

    @Test fun brightLightContradictingPocketGivesUnknownNotHand() {
        assertEquals(PhoneContext.UNKNOWN, c.classify(f(vert = 0.95f, az = 0.7f, v = 12f, stab = 0.20f, lux = 300f)))
    }

    @Test fun cadenceAboveNyquistAtSixPointTwoFiveHzIsRejected() {
        // At 6.25 Hz (fs=6.25f, n=12), cadence 3.2 Hz exceeds Nyquist (3.125 Hz) and cadenceMaxLowRate (2.55 Hz)
        val highCadenceLowRate = f(v = 7f, freq = 3.2f, per = 0.5f, peaks = 3, vert = 0.35f, stab = 0.05f, fs = 6.25f, n = 12)
        assertEquals(PhoneContext.UNKNOWN, c.classify(highCadenceLowRate))

        // Normal walking cadence (1.6 Hz) at 6.25 Hz is accepted -> HAND_WALKING
        val validCadenceLowRate = f(v = 4f, freq = 1.6f, per = 0.5f, peaks = 3, vert = 0.35f, stab = 0.03f, fs = 6.25f, n = 12)
        assertEquals(PhoneContext.HAND_WALKING, c.classify(validCadenceLowRate))
    }

    @Test fun deskNeedsFlatZGravityLowVarianceAndStableOrientation() {
        // Flat on desk (az = 9.95, vert = 0.03, tiny variance & stability) -> DESK regardless of lux
        assertEquals(PhoneContext.DESK, c.classify(f(v = 0.001f, stab = 0.0001f, az = 9.95f, vert = 0.03f, freq = 0f, per = 0f, peaks = 0, lux = 5f)))
        assertEquals(PhoneContext.DESK, c.classify(f(v = 0.001f, stab = 0.0001f, az = 9.95f, vert = 0.03f, freq = 0f, per = 0f, peaks = 0, lux = 800f)))

        // Tilted phone on a smooth/stopped bus (vert = 0.30 > 0.25, v = 0.02) must NOT be DESK -> MOVING_BUS
        assertEquals(PhoneContext.MOVING_BUS, c.classify(f(v = 0.02f, stab = 0.001f, az = 9.4f, vert = 0.30f, freq = 0f, per = 0f, peaks = 0)))
    }
}
