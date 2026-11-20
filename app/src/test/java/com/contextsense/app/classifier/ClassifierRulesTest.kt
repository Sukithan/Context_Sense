package com.contextsense.app.classifier

import com.contextsense.app.data.model.PhoneContext
import com.contextsense.app.data.model.WindowFeatures
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/** Behavioural checks on the rule structure. Feature vectors are synthetic, not sensor data. */
class ClassifierRulesTest {
    private val c = RuleClassifier()

    private fun f(
        v: Float = 3f, freq: Float = 1.5f, per: Float = 0.5f, peaks: Int = 4, vert: Float = 0.3f,
        lux: Float? = 100f, fs: Float = 50f, n: Int = 100, stab: Float = 0.3f
    ) = WindowFeatures(0, 0f, 2f, 9.8f, v, freq, per, peaks, vert, 0f, stab, lux, n, fs)

    @Test fun strongVarianceWithoutGaitIsNotWalking() {
        // rough-bus-like: huge variance, no cadence / peaks / periodicity
        val r = c.classify(f(v = 20f, freq = 0f, per = 0f, peaks = 0))
        assertNotEquals(PhoneContext.HAND_WALKING, r)
        assertNotEquals(PhoneContext.POCKET_WALKING, r)
        assertEquals(PhoneContext.UNKNOWN, r)
    }

    @Test fun moderateNonGaitVibrationIsBusPlaceholderNotWalking() {
        assertEquals(PhoneContext.MOVING_BUS, c.classify(f(v = 1.0f, freq = 0f, per = 0f, peaks = 0)))
    }

    @Test fun gaitWithHandOrientationIsHand() = assertEquals(PhoneContext.HAND_WALKING, c.classify(f(vert = 0.3f)))
    @Test fun gaitWithUprightOrientationIsPocket() = assertEquals(PhoneContext.POCKET_WALKING, c.classify(f(vert = 0.95f, lux = 2f)))

    @Test fun ambiguousOrientationIsUnknown() {
        assertEquals(PhoneContext.UNKNOWN, c.classify(f(vert = 0.72f, lux = 0f)))
        assertEquals(PhoneContext.UNKNOWN, c.classify(f(vert = 0.72f, lux = 500f)))
    }

    @Test fun darknessAloneNeverDecides() {
        // dark + hand orientation stays HAND; dark + ambiguous orientation stays UNKNOWN; missing light still works
        assertEquals(PhoneContext.HAND_WALKING, c.classify(f(vert = 0.3f, lux = 0f)))
        assertEquals(PhoneContext.UNKNOWN, c.classify(f(vert = 0.72f, lux = 0f)))
        assertEquals(PhoneContext.POCKET_WALKING, c.classify(f(vert = 0.95f, lux = null)))
    }

    @Test fun brightLightContradictingPocketGivesUnknownNotHand() {
        assertEquals(PhoneContext.UNKNOWN, c.classify(f(vert = 0.95f, lux = 300f)))
    }

    @Test fun cadenceAboveNyquistAtFiveHzIsRejected() {
        // At 5 Hz (fs=5f, n=10), cadence 3.0 Hz is above Nyquist (2.5 Hz) and above cadenceFreqMax5Hz (2.4 Hz) -> UNKNOWN
        val highCadence5Hz = f(v = 3f, freq = 3.0f, per = 0.5f, peaks = 3, vert = 0.3f, fs = 5f, n = 10)
        assertEquals(PhoneContext.UNKNOWN, c.classify(highCadence5Hz))

        // Normal walking cadence (1.6 Hz) at 5 Hz is accepted -> HAND_WALKING
        val validCadence5Hz = f(v = 3f, freq = 1.6f, per = 0.5f, peaks = 3, vert = 0.3f, fs = 5f, n = 10)
        assertEquals(PhoneContext.HAND_WALKING, c.classify(validCadence5Hz))
    }

    @Test fun deskNeedsLowVarianceAndStableOrientation() {
        assertEquals(PhoneContext.DESK, c.classify(f(v = 0.0001f, stab = 0.001f, freq = 0f, per = 0f, peaks = 0)))
    }
}
