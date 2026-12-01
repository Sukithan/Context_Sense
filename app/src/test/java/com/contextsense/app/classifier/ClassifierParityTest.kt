package com.contextsense.app.classifier

import com.contextsense.app.data.model.PhoneContext
import com.contextsense.app.data.model.WindowFeatures
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Kotlin RuleClassifier vs the Python mirror (rule_classifier.py) on saved WindowFeatures. */
class ClassifierParityTest {

    @Test
    fun kotlinMatchesPythonOnFixture() {
        val stream = javaClass.classLoader!!.getResourceAsStream("parity_fixture.csv")
            ?: error("parity_fixture.csv missing; run scripts/make_parity_fixture.py")
        val rows = stream.bufferedReader().readLines().drop(1).filter { it.isNotBlank() }
        val classifier = RuleClassifier()
        var mismatches = 0
        val counts = mutableMapOf<PhoneContext, Int>()
        rows.forEachIndexed { i, line ->
            val t = line.split(",")
            val f = WindowFeatures(
                windowIndex = i,
                startSec = 0f,
                endSec = 2f,
                meanMagnitude = 9.8f,
                motionVariance = t[0].toFloat(),
                orientationStability = t[1].toFloat(),
                dominantFrequency = t[2].toFloat(),
                periodicity = t[3].toFloat(),
                peakCount = t[4].toInt(),
                verticalRatio = t[5].toFloat(),
                meanAz = t[6].toFloat(),
                meanLux = t[7].ifBlank { null }?.toFloat(),
                effectiveFs = t[8].toFloat(),
                sampleCount = t[9].toInt()
            )
            val got = classifier.classify(f)
            counts[got] = (counts[got] ?: 0) + 1
            if (got.name != t[10]) {
                mismatches++
                if (mismatches <= 5) println("MISMATCH row ${i + 2}: kotlin=${got.name} python=${t[10]} :: $line")
            }
        }
        println("PARITY rows=${rows.size} mismatches=$mismatches kotlin_counts=$counts")
        assertTrue("fixture too small", rows.size >= 5000)
        assertEquals("Kotlin/Python predictions differ", 0, mismatches)
    }
}
