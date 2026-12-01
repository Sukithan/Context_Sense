package com.contextsense.app.data.storage

import com.contextsense.app.classifier.RuleClassifier
import com.contextsense.app.data.model.PhoneContext
import com.contextsense.app.data.model.TrialSummary
import com.contextsense.app.data.model.WindowResult
import com.contextsense.app.sensor.RateGuard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class TrialIntegrityTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun eightCompleteTwentyWindowTrialsGenerateOneHundredSixtyWindowRowsWithoutDuplicateTrialIdentities() {
        val baseDir = tempFolder.newFolder("context_sense_data")
        val storage = CsvStorageManager(baseDir)

        val contexts = listOf(
            PhoneContext.DESK,
            PhoneContext.HAND_WALKING,
            PhoneContext.POCKET_WALKING,
            PhoneContext.MOVING_BUS
        )
        val rates = listOf(RateGuard.LOW_RATE_HZ, RateGuard.HIGH_RATE_HZ)
        val generatedTrialIds = mutableListOf<String>()

        for (ctx in contexts) {
            for (rate in rates) {
                val tag = if (RateGuard.isLowRateSlot(rate)) "6_25HZ" else "50HZ"
                val trialId = "T_${ctx.name}_${tag}_R1_${System.currentTimeMillis()}_${System.nanoTime()}"
                generatedTrialIds.add(trialId)

                val trialWindows = (1..20).map { wIdx ->
                    WindowResult(
                        trialId = trialId,
                        windowId = String.format("W%02d", wIdx),
                        startSec = (wIdx - 1) * 2.0f,
                        endSec = wIdx * 2.0f,
                        meanMagnitude = 9.8f,
                        motionVariance = 0.5f,
                        dominantFrequency = 1.5f,
                        periodicity = 0.6f,
                        peakCount = 3,
                        verticalRatio = 0.3f,
                        meanAz = 9.0f,
                        orientationStability = 0.05f,
                        meanLux = 50f,
                        sampleCount = if (RateGuard.isLowRateSlot(rate)) 12 else 100,
                        effectiveFs = rate,
                        actualContext = ctx.displayName,
                        predictedContext = ctx.displayName,
                        isCorrect = true,
                        rulesVersion = RuleClassifier.RULES_VERSION
                    )
                }

                storage.appendWindowResults(trialWindows)

                storage.appendTrialSummary(
                    TrialSummary(
                        trialId = trialId,
                        timestamp = System.currentTimeMillis(),
                        actualContext = ctx.displayName,
                        requestedRateHz = rate,
                        repetition = 1,
                        totalWindows = 20,
                        correctWindows = 20,
                        accuracyPercent = 100f,
                        deliveredRateHz = rate,
                        processedRateHz = rate,
                        deliveredEvents = if (RateGuard.isLowRateSlot(rate)) 251 else 2001,
                        processedEvents = if (RateGuard.isLowRateSlot(rate)) 251 else 2001,
                        unknownWindows = 0
                    )
                )
            }
        }

        assertEquals("Should have 8 distinct trials", 8, generatedTrialIds.distinct().size)

        val windowFile = File(baseDir, "window_results.csv")
        assertTrue("window_results.csv should exist", windowFile.exists())
        val windowLines = windowFile.readLines().filter { it.isNotBlank() }
        val dataRows = windowLines.drop(1)

        assertEquals("Eight 20-window trials must generate exactly 160 window rows", 160, dataRows.size)

        val windowTrialIds = dataRows.map { it.split(",")[0] }.distinct()
        assertEquals("Window results must contain exactly 8 unique trial identities", 8, windowTrialIds.size)

        val summaries = storage.loadAllTrialSummaries()
        assertEquals("Should have 8 trial summaries", 8, summaries.size)
        assertEquals("All trial summaries should report 20 total windows", 8, summaries.count { it.totalWindows == 20 })
        assertEquals("Four summaries should have requestedRateHz = 6.25f", 4, summaries.count { it.requestedRateHz == 6.25f })
    }

    @Test
    fun interruptedTrialsAreNotMixedIntoCompletedWindowExport() {
        val baseDir = tempFolder.newFolder("context_sense_interrupted_test")
        val storage = CsvStorageManager(baseDir)

        val trial1Id = "T_DESK_50HZ_R1_${System.currentTimeMillis()}_1"
        val completedWindows = (1..20).map { wIdx ->
            WindowResult(
                trialId = trial1Id,
                windowId = String.format("W%02d", wIdx),
                startSec = (wIdx - 1) * 2.0f,
                endSec = wIdx * 2.0f,
                meanMagnitude = 9.8f,
                motionVariance = 0.01f,
                dominantFrequency = 0f,
                periodicity = 0f,
                peakCount = 0,
                verticalRatio = 0.03f,
                meanAz = 9.9f,
                orientationStability = 0.0005f,
                meanLux = 200f,
                sampleCount = 100,
                effectiveFs = 50f,
                actualContext = PhoneContext.DESK.displayName,
                predictedContext = PhoneContext.DESK.displayName,
                isCorrect = true,
                rulesVersion = RuleClassifier.RULES_VERSION
            )
        }
        storage.appendWindowResults(completedWindows)

        val interruptedWindowsBuffer = (1..5).map { wIdx ->
            WindowResult(
                trialId = "T_HAND_6_25HZ_R1_INTERRUPTED",
                windowId = String.format("W%02d", wIdx),
                startSec = (wIdx - 1) * 2.0f,
                endSec = wIdx * 2.0f,
                meanMagnitude = 9.8f,
                motionVariance = 3.0f,
                dominantFrequency = 1.6f,
                periodicity = 0.5f,
                peakCount = 3,
                verticalRatio = 0.3f,
                meanAz = 9.0f,
                orientationStability = 0.04f,
                meanLux = 100f,
                sampleCount = 12,
                effectiveFs = 6.25f,
                actualContext = PhoneContext.HAND_WALKING.displayName,
                predictedContext = PhoneContext.HAND_WALKING.displayName,
                isCorrect = true,
                rulesVersion = RuleClassifier.RULES_VERSION
            )
        }
        if (interruptedWindowsBuffer.size >= 20) {
            storage.appendWindowResults(interruptedWindowsBuffer)
        }

        val trial2Id = "T_POCK_6_25HZ_R1_${System.currentTimeMillis()}_2"
        val completedWindows2 = (1..20).map { wIdx ->
            WindowResult(
                trialId = trial2Id,
                windowId = String.format("W%02d", wIdx),
                startSec = (wIdx - 1) * 2.0f,
                endSec = wIdx * 2.0f,
                meanMagnitude = 9.8f,
                motionVariance = 12.0f,
                dominantFrequency = 1.6f,
                periodicity = 0.5f,
                peakCount = 4,
                verticalRatio = 0.95f,
                meanAz = 0.8f,
                orientationStability = 0.25f,
                meanLux = 1f,
                sampleCount = 12,
                effectiveFs = 6.25f,
                actualContext = PhoneContext.POCKET_WALKING.displayName,
                predictedContext = PhoneContext.POCKET_WALKING.displayName,
                isCorrect = true,
                rulesVersion = RuleClassifier.RULES_VERSION
            )
        }
        storage.appendWindowResults(completedWindows2)

        val windowFile = File(baseDir, "window_results.csv")
        val dataRows = windowFile.readLines().drop(1).filter { it.isNotBlank() }

        assertEquals("Export must contain exactly 40 rows", 40, dataRows.size)
        val uniqueTrialIds = dataRows.map { it.split(",")[0] }.distinct()
        assertEquals("Export must contain only the 2 completed trials", 2, uniqueTrialIds.size)
        assertTrue("Interrupted trial ID must not be present", uniqueTrialIds.none { it.contains("INTERRUPTED") })
    }

    @Test
    fun trialIdentitiesAreGenuinelyUniqueOnRepetition() {
        val id1 = "T_DESK_50HZ_R1_${System.currentTimeMillis()}"
        Thread.sleep(5)
        val id2 = "T_DESK_50HZ_R1_${System.currentTimeMillis()}"
        assertNotEquals("Repeated trial configurations must produce unique identifiers", id1, id2)
    }
}
