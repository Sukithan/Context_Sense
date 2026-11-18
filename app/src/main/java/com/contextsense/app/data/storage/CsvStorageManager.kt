package com.contextsense.app.data.storage

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import com.contextsense.app.data.model.RawSensorRecord
import com.contextsense.app.data.model.TrialSummary
import com.contextsense.app.data.model.WindowResult
import java.io.File
import java.io.FileWriter
import java.io.PrintWriter

class CsvStorageManager(private val context: Context) {

    private val baseDir: File
        get() = context.getExternalFilesDir(null) ?: context.filesDir

    val rawSensorFile: File
        get() = File(baseDir, "sensor_raw.csv")

    val windowResultsFile: File
        get() = File(baseDir, "window_results.csv")

    val trialsSummaryFile: File
        get() = File(baseDir, "trials_summary.csv")

    init {
        ensureHeaders()
    }

    private fun ensureHeaders() {
        if (!rawSensorFile.exists() || rawSensorFile.length() == 0L) {
            rawSensorFile.parentFile?.mkdirs()
            PrintWriter(FileWriter(rawSensorFile, true)).use { out ->
                out.println("timestamp_ns,trial_id,actual_context,accel_x,accel_y,accel_z,light_lux,requested_rate_hz")
            }
        }
        if (!windowResultsFile.exists() || windowResultsFile.length() == 0L) {
            windowResultsFile.parentFile?.mkdirs()
            PrintWriter(FileWriter(windowResultsFile, true)).use { out ->
                out.println("trial_id,window_id,start_sec,end_sec,mean_magnitude,motion_variance,mean_lux,actual_context,predicted_context,is_correct")
            }
        }
        if (!trialsSummaryFile.exists() || trialsSummaryFile.length() == 0L) {
            trialsSummaryFile.parentFile?.mkdirs()
            PrintWriter(FileWriter(trialsSummaryFile, true)).use { out ->
                out.println("trial_id,timestamp_epoch,actual_context,requested_rate_hz,repetition,total_windows,correct_windows,accuracy_percent,average_actual_hz")
            }
        }
    }

    @Synchronized
    fun appendRawRecords(records: List<RawSensorRecord>) {
        if (records.isEmpty()) return
        ensureHeaders()
        PrintWriter(FileWriter(rawSensorFile, true)).use { out ->
            for (r in records) {
                out.println("${r.timestampNs},${r.trialId},\"${r.actualContext}\",${r.accelX},${r.accelY},${r.accelZ},${r.lightLux},${r.requestedRateHz}")
            }
        }
    }

    @Synchronized
    fun appendWindowResult(result: WindowResult) {
        ensureHeaders()
        PrintWriter(FileWriter(windowResultsFile, true)).use { out ->
            val correctInt = if (result.isCorrect) 1 else 0
            out.println("${result.trialId},${result.windowId},${result.startSec},${result.endSec},${result.meanMagnitude},${result.motionVariance},${result.meanLux},\"${result.actualContext}\",\"${result.predictedContext}\",$correctInt")
        }
    }

    @Synchronized
    fun appendTrialSummary(summary: TrialSummary) {
        ensureHeaders()
        PrintWriter(FileWriter(trialsSummaryFile, true)).use { out ->
            out.println("${summary.trialId},${summary.timestamp},\"${summary.actualContext}\",${summary.requestedRateHz},${summary.repetition},${summary.totalWindows},${summary.correctWindows},${summary.accuracyPercent},${summary.averageActualHz}")
        }
    }

    fun loadAllTrialSummaries(): List<TrialSummary> {
        val list = mutableListOf<TrialSummary>()
        if (!trialsSummaryFile.exists()) return list

        trialsSummaryFile.bufferedReader().useLines { lines ->
            lines.drop(1).forEach { line ->
                val tokens = line.split(",")
                if (tokens.size >= 9) {
                    try {
                        val trialId = tokens[0].trim()
                        val timestamp = tokens[1].trim().toLong()
                        val actualContext = tokens[2].trim().replace("\"", "")
                        val requestedRate = tokens[3].trim().toInt()
                        val repetition = tokens[4].trim().toInt()
                        val totalWindows = tokens[5].trim().toInt()
                        val correctWindows = tokens[6].trim().toInt()
                        val accuracy = tokens[7].trim().toFloat()
                        val avgActualHz = tokens[8].trim().toFloat()
                        list.add(
                            TrialSummary(
                                trialId = trialId,
                                timestamp = timestamp,
                                actualContext = actualContext,
                                requestedRateHz = requestedRate,
                                repetition = repetition,
                                totalWindows = totalWindows,
                                correctWindows = correctWindows,
                                accuracyPercent = accuracy,
                                averageActualHz = avgActualHz
                            )
                        )
                    } catch (_: Exception) {}
                }
            }
        }
        return list
    }

    fun clearAllData() {
        if (rawSensorFile.exists()) rawSensorFile.delete()
        if (windowResultsFile.exists()) windowResultsFile.delete()
        if (trialsSummaryFile.exists()) trialsSummaryFile.delete()
        ensureHeaders()
    }

    fun createShareIntent(): Intent? {
        val filesToShare = listOf(rawSensorFile, windowResultsFile, trialsSummaryFile)
            .filter { it.exists() && it.length() > 0 }

        if (filesToShare.isEmpty()) return null

        val uris = ArrayList<Uri>()
        for (f in filesToShare) {
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                f
            )
            uris.add(uri)
        }

        return Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            type = "text/csv"
            putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            putExtra(Intent.EXTRA_SUBJECT, "ContextSense Dataset CSVs")
            putExtra(Intent.EXTRA_TEXT, "Attached are the ContextSense experiment CSV files (sensor_raw.csv, window_results.csv, trials_summary.csv).")
        }
    }
}
