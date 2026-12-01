package com.contextsense.app.ui

import android.app.Application
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PowerManager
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
import com.contextsense.app.sensor.RateGuard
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

    private var sensorCollector: SensorCollector? = null
    val sensorStatus: SensorStatus

    private var trialWakeLock: PowerManager.WakeLock? = null

    private val _liveSnapshot = MutableStateFlow(LiveSensorSnapshot())
    val liveSnapshot: StateFlow<LiveSensorSnapshot> = _liveSnapshot.asStateFlow()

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

    var selectedContext = MutableStateFlow(PhoneContext.DESK)
    var selectedRateHz = MutableStateFlow(RateGuard.HIGH_RATE_HZ)
    var selectedRepetition = MutableStateFlow(1)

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

        viewModelScope.launch {
            sensorCollector?.snapshot?.collect {
                _liveSnapshot.value = it
            }
        }

        refreshTrialSummaries()
    }

    fun startContinuousMonitoring() {
        if (_trialPhase.value == TrialPhase.IDLE) {
            sensorCollector?.start(requestedRateHz = RateGuard.HIGH_RATE_HZ)
        }
    }

    fun stopContinuousMonitoring() {
        if (_trialPhase.value == TrialPhase.IDLE) {
            sensorCollector?.stop()
        }
    }

    fun prepareForSetup() {
        stopContinuousMonitoring()
    }

    private fun acquireTrialWakeLock() {
        releaseTrialWakeLock()
        val pm = getApplication<Application>().getSystemService(Context.POWER_SERVICE) as? PowerManager
        trialWakeLock = pm?.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "ContextSense::TrialRecordingWakeLock"
        )?.apply {
            setReferenceCounted(false)
            acquire(60_000L)
        }
    }

    private fun releaseTrialWakeLock() {
        try {
            if (trialWakeLock?.isHeld == true) {
                trialWakeLock?.release()
            }
        } catch (_: Exception) {
        } finally {
            trialWakeLock = null
        }
    }

    private fun handleSensorSample(timestampNs: Long, x: Float, y: Float, z: Float, lux: Float, used: Boolean) {
        when (_trialPhase.value) {
            TrialPhase.IDLE -> {
                if (used) liveAggregator.addSample(timestampNs, x, y, z, lux)
            }
            TrialPhase.COUNTDOWN -> {}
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
                synchronized(rawRecordBuffer) {
                    rawRecordBuffer.add(record)
                }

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

        synchronized(windowResultBuffer) {
            windowResultBuffer.add(result)
            _recordedWindows.value = windowResultBuffer.toList()
        }

        if (windowResultBuffer.size >= 20) {
            finishTrial()
        }
    }

    fun startTrial() {
        if (_trialPhase.value != TrialPhase.IDLE) return

        val ctxCode = when (selectedContext.value) {
            PhoneContext.DESK -> "DESK"
            PhoneContext.HAND_WALKING -> "HAND"
            PhoneContext.POCKET_WALKING -> "POCK"
            PhoneContext.MOVING_BUS -> "BUS"
            PhoneContext.UNKNOWN -> "UNKN"
        }
        val rateHz = selectedRateHz.value
        val rateTag = if (RateGuard.isLowRateSlot(rateHz)) "6_25HZ" else "50HZ"
        val epochMs = System.currentTimeMillis()
        currentTrialId = "T_${ctxCode}_${rateTag}_R${selectedRepetition.value}_$epochMs"

        synchronized(rawRecordBuffer) { rawRecordBuffer.clear() }
        synchronized(windowResultBuffer) { windowResultBuffer.clear() }
        _recordedWindows.value = emptyList()

        trialWindowAggregator = WindowAggregator(windowDurationNs = 2_000_000_000L) { feat ->
            onTrialWindowCompleted(feat)
        }

        sensorCollector?.stop()
        acquireTrialWakeLock()

        _trialPhase.value = TrialPhase.COUNTDOWN
        _countdownSec.value = 5

        trialJob = viewModelScope.launch {
            vibrate(100)
            delay(250L)
            sensorCollector?.start(requestedRateHz = rateHz)

            for (sec in 5 downTo 1) {
                _countdownSec.value = sec
                delay(1000L)
            }

            vibrate(300)
            sensorCollector?.resetRateGuard()
            synchronized(rawRecordBuffer) { rawRecordBuffer.clear() }
            _trialPhase.value = TrialPhase.RECORDING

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
        releaseTrialWakeLock()
        vibrate(500)

        val total = windowResultBuffer.size
        if (total < 20) {
            synchronized(rawRecordBuffer) { rawRecordBuffer.clear() }
            synchronized(windowResultBuffer) { windowResultBuffer.clear() }
            return
        }

        synchronized(rawRecordBuffer) {
            val trialRecords = rawRecordBuffer.filter { it.trialId == currentTrialId }
            storageManager.appendRawRecords(trialRecords)
        }

        synchronized(windowResultBuffer) {
            storageManager.appendWindowResults(windowResultBuffer)
        }

        val correct = windowResultBuffer.count { it.isCorrect }
        val accuracy = if (total > 0) (correct.toFloat() / total) * 100f else 0f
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

    private fun rateHz(timestampsNs: List<Long>): Float {
        if (timestampsNs.size < 2) return 0f
        val span = timestampsNs.last() - timestampsNs.first()
        return if (span > 0L) ((timestampsNs.size - 1) * 1_000_000_000.0 / span).toFloat() else 0f
    }

    fun cancelTrial() {
        trialJob?.cancel()
        _trialPhase.value = TrialPhase.IDLE
        sensorCollector?.stop()
        releaseTrialWakeLock()
        synchronized(rawRecordBuffer) { rawRecordBuffer.clear() }
        synchronized(windowResultBuffer) { windowResultBuffer.clear() }
        _recordedWindows.value = emptyList()
    }

    fun resetTrialToIdle() {
        _trialPhase.value = TrialPhase.IDLE
        releaseTrialWakeLock()
        synchronized(rawRecordBuffer) { rawRecordBuffer.clear() }
        synchronized(windowResultBuffer) { windowResultBuffer.clear() }
        _recordedWindows.value = emptyList()
        liveAggregator.reset()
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
        releaseTrialWakeLock()
    }
}
