package com.contextsense.app.data.storage

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import com.contextsense.app.data.model.RawSensorRecord
import com.contextsense.app.data.model.TrialSummary
import com.contextsense.app.data.model.WindowResult
import com.contextsense.app.sensor.RateGuard
import java.io.File
import java.io.FileWriter
import java.io.PrintWriter

class CsvStorageManager(
    private val context: Context? = null,
    private val customBaseDir: File? = null
) {

    constructor(context: Context) : this(context, null)
    constructor(baseDir: File) : this(null, baseDir)

    private val baseDir: File
        get() = customBaseDir ?: context?.getExternalFilesDir(null) ?: context?.filesDir ?: File(".")

    val rawSensorFile: File
        get() = File(baseDir, "sensor_raw.csv")

    val windowResultsFile: File
        get() = File(baseDir, "window_results.csv")

    val trialsSummaryFile: File
        get() = File(baseDir, "trials_summary.csv")

    private val storageGenerationMarker: File
        get() = File(baseDir, ".storage_pilot_v7_clean")

    private companion object {
        const val RAW_HEADER =
            "timestamp_ns,trial_id,actual_context,accel_x,accel_y,accel_z,light_lux,requested_rate_hz,used_for_window,sample_type"
        const val WINDOW_HEADER =
            "trial_id,window_id,start_sec,end_sec,mean_magnitude,motion_variance,dominant_frequency," +
            "periodicity,peak_count,vertical_ratio,mean_az,orientation_stability,mean_lux,sample_count," +
            "effective_fs,actual_context,predicted_context,is_correct,rules_version"
        const val SUMMARY_HEADER =
            "trial_id,timestamp_epoch,actual_context,requested_rate_hz,repetition,total_windows,correct_windows," +
            "accuracy_percent,delivered_rate_hz,processed_rate_hz,delivered_events,processed_events,unknown_windows"
    }

    init {
        resetLegacyPilotDataOnce()
        ensureHeaders()
    }

    /**
     * When installing the updated APK over an older build on the phone, Android keeps the old
     * external files directory. This one-time marker clears any leftover pilot/legacy CSVs so the
     * app starts completely fresh with empty CSVs (headers only).
     */
    private fun resetLegacyPilotDataOnce() {
        baseDir.mkdirs()
        if (!storageGenerationMarker.exists()) {
            baseDir.listFiles()?.forEach { f ->
                if (f.isFile && f.name.endsWith(".csv", ignoreCase = true)) {
                    f.delete()
                }
            }
            try {
                storageGenerationMarker.writeText("pilot-v5-clean")
            } catch (_: Exception) {}
        }
    }

    /** Creates the file with [header]; a file with an older/different header is renamed, never mixed. */
    private fun ensureFile(file: File, header: String) {
        file.parentFile?.mkdirs()
        if (file.exists() && file.length() > 0L) {
            val first = file.bufferedReader().use { it.readLine() }
            if (first == header) return
            file.renameTo(File(file.parentFile, file.nameWithoutExtension + ".legacy_" + System.currentTimeMillis() + ".csv"))
        }
        PrintWriter(FileWriter(file, true)).use { it.println(header) }
    }

    private fun ensureHeaders() {
        ensureFile(rawSensorFile, RAW_HEADER)
        ensureFile(windowResultsFile, WINDOW_HEADER)
        ensureFile(trialsSummaryFile, SUMMARY_HEADER)
    }

    @Synchronized
    fun appendRawRecords(records: List<RawSensorRecord>) {
        if (records.isEmpty()) return
        ensureHeaders()
        PrintWriter(FileWriter(rawSensorFile, true)).use { out ->
            for (r in records) {
                val used = if (r.usedForWindow) 1 else 0
                val rateStr = RateGuard.formatRate(r.requestedRateHz)
                out.println("${r.timestampNs},${r.trialId},\"${r.actualContext}\",${r.accelX},${r.accelY},${r.accelZ},${r.lightLux},$rateStr,$used,${r.sampleType}")
            }
        }
    }

    @Synchronized
    fun appendWindowResult(result: WindowResult) {
        appendWindowResults(listOf(result))
    }

    @Synchronized
    fun appendWindowResults(results: List<WindowResult>) {
        if (results.isEmpty()) return
        ensureHeaders()
        PrintWriter(FileWriter(windowResultsFile, true)).use { out ->
            for (result in results) {
                val correctInt = if (result.isCorrect) 1 else 0
                out.println(
                    "${result.trialId},${result.windowId},${result.startSec},${result.endSec},${result.meanMagnitude}," +
                    "${result.motionVariance},${result.dominantFrequency},${result.periodicity},${result.peakCount}," +
                    "${result.verticalRatio},${result.meanAz},${result.orientationStability},${result.meanLux ?: ""}," +
                    "${result.sampleCount},${result.effectiveFs},\"${result.actualContext}\",\"${result.predictedContext}\"," +
                    "$correctInt,${result.rulesVersion}"
                )
            }
        }
    }

    @Synchronized
    fun appendTrialSummary(s: TrialSummary) {
        ensureHeaders()
        PrintWriter(FileWriter(trialsSummaryFile, true)).use { out ->
            val rateStr = RateGuard.formatRate(s.requestedRateHz)
            out.println(
                "${s.trialId},${s.timestamp},\"${s.actualContext}\",$rateStr,${s.repetition}," +
                "${s.totalWindows},${s.correctWindows},${s.accuracyPercent},${s.deliveredRateHz}," +
                "${s.processedRateHz},${s.deliveredEvents},${s.processedEvents},${s.unknownWindows}"
            )
        }
    }

    fun loadAllTrialSummaries(): List<TrialSummary> {
        val list = mutableListOf<TrialSummary>()
        if (!trialsSummaryFile.exists()) return list

        trialsSummaryFile.bufferedReader().useLines { lines ->
            lines.drop(1).forEach { line ->
                val t = line.split(",")
                if (t.size >= 13) {
                    try {
                        list.add(
                            TrialSummary(
                                trialId = t[0].trim(),
                                timestamp = t[1].trim().toLong(),
                                actualContext = t[2].trim().replace("\"", ""),
                                requestedRateHz = t[3].trim().toFloat(),
                                repetition = t[4].trim().toInt(),
                                totalWindows = t[5].trim().toInt(),
                                correctWindows = t[6].trim().toInt(),
                                accuracyPercent = t[7].trim().toFloat(),
                                deliveredRateHz = t[8].trim().toFloat(),
                                processedRateHz = t[9].trim().toFloat(),
                                deliveredEvents = t[10].trim().toInt(),
                                processedEvents = t[11].trim().toInt(),
                                unknownWindows = t[12].trim().toInt()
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
        val ctx = context ?: return null
        // Only share if at least one trial has been recorded (more than just the 1-line CSV header)
        val filesToShare = listOf(rawSensorFile, windowResultsFile, trialsSummaryFile)
            .filter { f -> f.exists() && f.bufferedReader().useLines { it.take(2).count() > 1 } }

        if (filesToShare.isEmpty()) return null

        val uris = ArrayList<Uri>()
        for (f in filesToShare) {
            val uri = FileProvider.getUriForFile(
                ctx,
                "${ctx.packageName}.fileprovider",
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
