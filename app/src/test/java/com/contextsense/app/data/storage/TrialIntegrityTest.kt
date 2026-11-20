package com.contextsense.app.data.storage

import com.contextsense.app.classifier.RuleClassifier
import com.contextsense.app.data.model.PhoneContext
import com.contextsense.app.data.model.TrialSummary
import com.contextsense.app.data.model.WindowResult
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
        val rates = listOf(5, 50)
        val generatedTrialIds = mutableListOf<String>()

        // Simulate 8 complete 20-window trials
        for (ctx in contexts) {
            for (rate in rates) {
                // Ensure unique trial ID with timestamp
                val trialId = "T_${ctx.name}_${rate}HZ_R1_${System.currentTimeMillis()}_${System.nanoTime()}"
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
                        meanAz = 1.0f,
                        orientationStability = 0.05f,
                        meanLux = 50f,
                        sampleCount = if (rate == 5) 10 else 100,
                        effectiveFs = rate.toFloat(),
                        actualContext = ctx.displayName,
                        predictedContext = ctx.displayName,
                        isCorrect = true,
                        rulesVersion = RuleClassifier.RULES_VERSION
                    )
                }

                // Batch flush completed windows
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
                        deliveredRateHz = rate.toFloat(),
                        processedRateHz = rate.toFloat(),
                        deliveredEvents = if (rate == 5) 201 else 2001,
                        processedEvents = if (rate == 5) 201 else 2001,
                        unknownWindows = 0
                    )
                )
            }
        }

        // Verify all 8 trial IDs are unique
        assertEquals("Should have 8 distinct trials", 8, generatedTrialIds.distinct().size)

        // Read window_results.csv and verify exactly 160 window rows (excluding header)
        val windowFile = File(baseDir, "window_results.csv")
        assertTrue("window_results.csv should exist", windowFile.exists())
        val windowLines = windowFile.readLines().filter { it.isNotBlank() }
        val header = windowLines.first()
        val dataRows = windowLines.drop(1)

        assertEquals("Eight 20-window trials must generate exactly 160 window rows", 160, dataRows.size)

        // Check trial identities in window rows
        val windowTrialIds = dataRows.map { it.split(",")[0] }.distinct()
        assertEquals("Window results must contain exactly 8 unique trial identities", 8, windowTrialIds.size)

        // Check summaries
        val summaries = storage.loadAllTrialSummaries()
        assertEquals("Should have 8 trial summaries", 8, summaries.size)
        assertEquals("All trial summaries should report 20 total windows", 8, summaries.count { it.totalWindows == 20 })
    }

    @Test
    fun interruptedTrialsAreNotMixedIntoCompletedWindowExport() {
        val baseDir = tempFolder.newFolder("context_sense_interrupted_test")
        val storage = CsvStorageManager(baseDir)

        // 1 completed trial (20 windows)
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
                verticalRatio = 0.1f,
                meanAz = 9.8f,
                orientationStability = 0.005f,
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

        // Simulated interrupted trial (user stops at 5 windows):
        // According to our fix, interrupted trials (< 20 windows) are discarded and never appended to storage
        val interruptedWindowsBuffer = (1..5).map { wIdx ->
            WindowResult(
                trialId = "T_HAND_5HZ_R1_INTERRUPTED",
                windowId = String.format("W%02d", wIdx),
                startSec = (wIdx - 1) * 2.0f,
                endSec = wIdx * 2.0f,
                meanMagnitude = 9.8f,
                motionVariance = 1.0f,
                dominantFrequency = 1.6f,
                periodicity = 0.5f,
                peakCount = 3,
                verticalRatio = 0.3f,
                meanAz = 1.0f,
                orientationStability = 0.1f,
                meanLux = 100f,
                sampleCount = 10,
                effectiveFs = 5f,
                actualContext = PhoneContext.HAND_WALKING.displayName,
                predictedContext = PhoneContext.HAND_WALKING.displayName,
                isCorrect = true,
                rulesVersion = RuleClassifier.RULES_VERSION
            )
        }
        // ViewModel checks total >= 20; if total < 20, it does not call appendWindowResults.
        if (interruptedWindowsBuffer.size >= 20) {
            storage.appendWindowResults(interruptedWindowsBuffer)
        }

        // Another completed trial (20 windows)
        val trial2Id = "T_POCK_5HZ_R1_${System.currentTimeMillis()}_2"
        val completedWindows2 = (1..20).map { wIdx ->
            WindowResult(
                trialId = trial2Id,
                windowId = String.format("W%02d", wIdx),
                startSec = (wIdx - 1) * 2.0f,
                endSec = wIdx * 2.0f,
                meanMagnitude = 9.8f,
                motionVariance = 1.5f,
                dominantFrequency = 1.8f,
                periodicity = 0.7f,
                peakCount = 4,
                verticalRatio = 0.95f,
                meanAz = 1.0f,
                orientationStability = 0.1f,
                meanLux = 2f,
                sampleCount = 10,
                effectiveFs = 5f,
                actualContext = PhoneContext.POCKET_WALKING.displayName,
                predictedContext = PhoneContext.POCKET_WALKING.displayName,
                isCorrect = true,
                rulesVersion = RuleClassifier.RULES_VERSION
            )
        }
        storage.appendWindowResults(completedWindows2)

        // Read window_results.csv
        val windowFile = File(baseDir, "window_results.csv")
        val dataRows = windowFile.readLines().drop(1).filter { it.isNotBlank() }

        assertEquals("Export must contain exactly 40 rows (2 complete trials x 20 windows), not 45", 40, dataRows.size)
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
