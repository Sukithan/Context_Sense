package com.contextsense.app.ui

import android.app.Application
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.contextsense.app.classifier.RuleClassifier
import com.contextsense.app.classifier.WindowAggregator
import com.contextsense.app.data.model.PhoneContext
import com.contextsense.app.data.model.RawSensorRecord
import com.contextsense.app.data.model.TrialSummary
import com.contextsense.app.data.model.WindowFeatures
import com.contextsense.app.data.model.WindowResult
import com.contextsense.app.data.storage.CsvStorageManager
import com.contextsense.app.sensor.LiveSensorSnapshot
import com.contextsense.app.sensor.SensorCollector
import com.contextsense.app.sensor.SensorStatus
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

enum class TrialPhase {
    IDLE,
    COUNTDOWN,
    RECORDING,
    COMPLETED
}

class ContextSenseViewModel(application: Application) : AndroidViewModel(application) {

    private val storageManager = CsvStorageManager(application)
    val classifier = RuleClassifier()

    // Sensor Collector
    private var sensorCollector: SensorCollector? = null
    val sensorStatus: SensorStatus

    // Live Snapshot Flow
    private val _liveSnapshot = MutableStateFlow(LiveSensorSnapshot())
    val liveSnapshot: StateFlow<LiveSensorSnapshot> = _liveSnapshot.asStateFlow()

    // Real-time live prediction for dashboard
    private val _livePrediction = MutableStateFlow(PhoneContext.UNKNOWN)
    val livePrediction: StateFlow<PhoneContext> = _livePrediction.asStateFlow()

    private val _liveVariance = MutableStateFlow(0f)
    val liveVariance: StateFlow<Float> = _liveVariance.asStateFlow()

    private val _liveFeatures = MutableStateFlow<WindowFeatures?>(null)
    val liveFeatures: StateFlow<WindowFeatures?> = _liveFeatures.asStateFlow()

    private val liveAggregator = WindowAggregator(windowDurationNs = 2_000_000_000L) { features ->
        _liveVariance.value = features.motionVariance
        _liveFeatures.value = features
        _livePrediction.value = classifier.classify(features)
    }

    // Trial Configuration State
    var selectedContext = MutableStateFlow(PhoneContext.DESK)
    var selectedRateHz = MutableStateFlow(50)
    var selectedRepetition = MutableStateFlow(1)

    // Active Trial Execution State
    private val _trialPhase = MutableStateFlow(TrialPhase.IDLE)
    val trialPhase: StateFlow<TrialPhase> = _trialPhase.asStateFlow()

    private val _countdownSec = MutableStateFlow(5)
    val countdownSec: StateFlow<Int> = _countdownSec.asStateFlow()

    private val _recordedWindows = MutableStateFlow<List<WindowResult>>(emptyList())
    val recordedWindows: StateFlow<List<WindowResult>> = _recordedWindows.asStateFlow()

    private val _trialSummaries = MutableStateFlow<List<TrialSummary>>(emptyList())
    val trialSummaries: StateFlow<List<TrialSummary>> = _trialSummaries.asStateFlow()

    private val _lastCompletedTrial = MutableStateFlow<TrialSummary?>(null)
    val lastCompletedTrial: StateFlow<TrialSummary?> = _lastCompletedTrial.asStateFlow()

    // Internal trial tracking
    private var trialJob: Job? = null
    private var currentTrialId: String = ""
    private val rawRecordBuffer = mutableListOf<RawSensorRecord>()
    private val windowResultBuffer = mutableListOf<WindowResult>()
    private var trialWindowAggregator: WindowAggregator? = null

    init {
        sensorCollector = SensorCollector(application) { timestampNs, x, y, z, lux, used ->
            handleSensorSample(timestampNs, x, y, z, lux, used)
        }
        sensorStatus = sensorCollector?.getSensorStatus() ?: SensorStatus(false, false, "", "")

        // Connect sensor snapshot flow
        viewModelScope.launch {
            sensorCollector?.snapshot?.collect {
                _liveSnapshot.value = it
            }
        }

        refreshTrialSummaries()
    }

    fun startContinuousMonitoring() {
        if (_trialPhase.value == TrialPhase.IDLE) {
            sensorCollector?.start(requestedRateHz = 50)
        }
    }

    fun stopContinuousMonitoring() {
        if (_trialPhase.value == TrialPhase.IDLE) {
            sensorCollector?.stop()
        }
    }

    private fun handleSensorSample(timestampNs: Long, x: Float, y: Float, z: Float, lux: Float, used: Boolean) {
        when (_trialPhase.value) {
            TrialPhase.IDLE -> {
                if (used) liveAggregator.addSample(timestampNs, x, y, z, lux)
            }
            TrialPhase.COUNTDOWN -> {
                // Transition phase: readings discarded as specified in experiment plan
            }
            TrialPhase.RECORDING -> {
                val record = RawSensorRecord(
                    timestampNs = timestampNs,
                    trialId = currentTrialId,
                    actualContext = selectedContext.value.displayName,
                    accelX = x,
                    accelY = y,
                    accelZ = z,
                    lightLux = lux,
                    requestedRateHz = selectedRateHz.value,
                    usedForWindow = used
                )
                // Every hardware-delivered event is preserved in the raw log
                synchronized(rawRecordBuffer) {
                    rawRecordBuffer.add(record)
                }

                // Only events accepted by the rate guard feed the 2 s windows
                if (used) trialWindowAggregator?.addSample(timestampNs, x, y, z, lux)
            }
            TrialPhase.COMPLETED -> {}
        }
    }

    private fun onTrialWindowCompleted(features: WindowFeatures) {
        if (_trialPhase.value != TrialPhase.RECORDING) return

        val predicted = classifier.classify(features)
        val actual = selectedContext.value
        val isCorrect = (predicted == actual)

        val windowId = String.format("W%02d", features.windowIndex)
        val result = WindowResult(
            trialId = currentTrialId,
            windowId = windowId,
            startSec = features.startSec,
            endSec = features.endSec,
            meanMagnitude = features.meanMagnitude,
            motionVariance = features.motionVariance,
            dominantFrequency = features.dominantFrequency,
            periodicity = features.periodicity,
            peakCount = features.peakCount,
            verticalRatio = features.verticalRatio,
            meanAz = features.meanAz,
            orientationStability = features.orientationStability,
            meanLux = features.meanLux,
            sampleCount = features.sampleCount,
            effectiveFs = features.effectiveFs,
            actualContext = actual.displayName,
            predictedContext = predicted.displayName,
            isCorrect = isCorrect,
            rulesVersion = RuleClassifier.RULES_VERSION
        )

        // Buffer result in memory; written to CSV only on successful trial completion
        synchronized(windowResultBuffer) {
            windowResultBuffer.add(result)
            _recordedWindows.value = windowResultBuffer.toList()
        }

        // Check if 20 windows (40 seconds of usable data) are finished
        if (windowResultBuffer.size >= 20) {
            finishTrial()
        }
    }

    fun startTrial() {
        if (_trialPhase.value != TrialPhase.IDLE) return

        // Compute genuinely unique Trial ID with millisecond timestamp suffix
        val ctxCode = when (selectedContext.value) {
            PhoneContext.DESK -> "DESK"
            PhoneContext.HAND_WALKING -> "HAND"
            PhoneContext.POCKET_WALKING -> "POCK"
            PhoneContext.MOVING_BUS -> "BUS"
            PhoneContext.UNKNOWN -> "UNKN"
        }
        val epochMs = System.currentTimeMillis()
        currentTrialId = "T_${ctxCode}_${selectedRateHz.value}HZ_R${selectedRepetition.value}_$epochMs"

        synchronized(rawRecordBuffer) { rawRecordBuffer.clear() }
        synchronized(windowResultBuffer) { windowResultBuffer.clear() }
        _recordedWindows.value = emptyList()

        trialWindowAggregator = WindowAggregator(windowDurationNs = 2_000_000_000L) { feat ->
            onTrialWindowCompleted(feat)
        }

        // Start 5-second countdown
        _trialPhase.value = TrialPhase.COUNTDOWN
        _countdownSec.value = 5

        // Start sensor at requested rate
        sensorCollector?.stop()
        sensorCollector?.start(requestedRateHz = selectedRateHz.value)

        trialJob = viewModelScope.launch {
            vibrate(100)
            for (sec in 5 downTo 1) {
                _countdownSec.value = sec
                delay(1000L)
            }

            // Begin 40s recording: reset rate guard timeline and clear any countdown residue
            vibrate(300)
            sensorCollector?.resetRateGuard()
            synchronized(rawRecordBuffer) { rawRecordBuffer.clear() }
            _trialPhase.value = TrialPhase.RECORDING

            // Safety timeout: 45 seconds max in case windows take slightly longer
            delay(45_000L)
            if (_trialPhase.value == TrialPhase.RECORDING) {
                finishTrial()
            }
        }
    }

    private fun finishTrial() {
        trialJob?.cancel()
        _trialPhase.value = TrialPhase.COMPLETED
        sensorCollector?.stop()
        vibrate(500)

        val total = windowResultBuffer.size
        // Prevent exports from mixing older interrupted trials with completed experiments
        if (total < 20) {
            synchronized(rawRecordBuffer) { rawRecordBuffer.clear() }
            synchronized(windowResultBuffer) { windowResultBuffer.clear() }
            return
        }

        // Flush raw records strictly belonging to currentTrialId to disk
        synchronized(rawRecordBuffer) {
            val trialRecords = rawRecordBuffer.filter { it.trialId == currentTrialId }
            storageManager.appendRawRecords(trialRecords)
        }

        // Flush all completed window results to disk in one batch
        synchronized(windowResultBuffer) {
            storageManager.appendWindowResults(windowResultBuffer)
        }

        val correct = windowResultBuffer.count { it.isCorrect }
        val accuracy = if (total > 0) (correct.toFloat() / total) * 100f else 0f
        // Rates calculated independently from their respective hardware timestamps
        val (deliveredEvents, processedEvents, deliveredHz, processedHz) = synchronized(rawRecordBuffer) {
            val trialRecords = rawRecordBuffer.filter { it.trialId == currentTrialId }
            val all = trialRecords.map { it.timestampNs }
            val used = trialRecords.filter { it.usedForWindow }.map { it.timestampNs }
            RateSummary(all.size, used.size, rateHz(all), rateHz(used))
        }
        val unknownWindows = windowResultBuffer.count { it.predictedContext == PhoneContext.UNKNOWN.displayName }

        val summary = TrialSummary(
            trialId = currentTrialId,
            timestamp = System.currentTimeMillis(),
            actualContext = selectedContext.value.displayName,
            requestedRateHz = selectedRateHz.value,
            repetition = selectedRepetition.value,
            totalWindows = total,
            correctWindows = correct,
            accuracyPercent = accuracy,
            deliveredRateHz = deliveredHz,
            processedRateHz = processedHz,
            deliveredEvents = deliveredEvents,
            processedEvents = processedEvents,
            unknownWindows = unknownWindows
        )

        storageManager.appendTrialSummary(summary)
        _lastCompletedTrial.value = summary
        refreshTrialSummaries()
    }

    private data class RateSummary(val delivered: Int, val processed: Int, val deliveredHz: Float, val processedHz: Float)

    /** (n-1) intervals over the timestamp span; 0 if fewer than 2 events. */
    private fun rateHz(timestampsNs: List<Long>): Float {
        if (timestampsNs.size < 2) return 0f
        val span = timestampsNs.last() - timestampsNs.first()
        return if (span > 0L) ((timestampsNs.size - 1) * 1_000_000_000.0 / span).toFloat() else 0f
    }

    fun cancelTrial() {
        trialJob?.cancel()
        _trialPhase.value = TrialPhase.IDLE
        sensorCollector?.stop()
        synchronized(rawRecordBuffer) { rawRecordBuffer.clear() }
        synchronized(windowResultBuffer) { windowResultBuffer.clear() }
        _recordedWindows.value = emptyList()
    }

    fun resetTrialToIdle() {
        _trialPhase.value = TrialPhase.IDLE
        synchronized(rawRecordBuffer) { rawRecordBuffer.clear() }
        synchronized(windowResultBuffer) { windowResultBuffer.clear() }
        _recordedWindows.value = emptyList()
        liveAggregator.reset()
        // Resume continuous sensor monitoring for dashboard
        startContinuousMonitoring()
    }

    fun refreshTrialSummaries() {
        _trialSummaries.value = storageManager.loadAllTrialSummaries()
    }

    fun clearAllData() {
        storageManager.clearAllData()
        refreshTrialSummaries()
        _recordedWindows.value = emptyList()
        _lastCompletedTrial.value = null
    }

    fun getShareIntent(): Intent? {
        return storageManager.createShareIntent()
    }

    private fun vibrate(durationMs: Long) {
        val app = getApplication<Application>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vibratorManager = app.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            vibratorManager?.defaultVibrator?.vibrate(
                VibrationEffect.createOneShot(durationMs, VibrationEffect.DEFAULT_AMPLITUDE)
            )
        } else {
            @Suppress("DEPRECATION")
            val vibrator = app.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            vibrator?.vibrate(durationMs)
        }
    }

    override fun onCleared() {
        super.onCleared()
        sensorCollector?.stop()
    }
}
