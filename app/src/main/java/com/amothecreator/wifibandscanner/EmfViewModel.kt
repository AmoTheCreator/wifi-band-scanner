package com.amothecreator.wifibandscanner

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.amothecreator.wifibandscanner.emf.EmfAnalyzer
import com.amothecreator.wifibandscanner.emf.EmfMode
import com.amothecreator.wifibandscanner.emf.EmfReading
import com.amothecreator.wifibandscanner.emf.EmfSample
import com.amothecreator.wifibandscanner.emf.EmfSensor
import com.amothecreator.wifibandscanner.emf.EmfSpikeEvent
import com.amothecreator.wifibandscanner.emf.EmfUnit
import com.amothecreator.wifibandscanner.feedback.FeedbackEngine
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.math.abs

data class EmfUiState(
    val sensorAvailable: Boolean = true,
    val mode: EmfMode = EmfMode.ABSOLUTE,
    val unit: EmfUnit = EmfUnit.MICROTESLA,
    val paused: Boolean = false,
    val soundAlert: Boolean = false,
    val hapticAlert: Boolean = false,
    /** Alert threshold in µT for Absolute mode. */
    val absoluteThresholdUt: Float = 90f,
    /** Alert threshold in µT for Variations mode (|Δ|). */
    val variationThresholdUt: Float = 10f,
    val current: EmfReading? = null,
    val baseline: EmfReading? = null,
    val history: List<EmfSample> = emptyList(),
    val spikeLog: List<EmfSpikeEvent> = emptyList(),
    val minAbsoluteUt: Float? = null,
    val maxAbsoluteUt: Float? = null,
    val avgAbsoluteUt: Float? = null,
    val peakVariationUt: Float = 0f,
    val currentFluctuationUt: Float = 0f,
    val rmsRippleUt: Float = 0f,
) {
    val absoluteUt: Float get() = current?.magnitude ?: 0f

    val deltaMagnitudeUt: Float
        get() = if (current != null && baseline != null) {
            EmfAnalyzer.deltaMagnitude(current, baseline)
        } else {
            0f
        }

    val vectorDeltaUt: Float
        get() = if (current != null && baseline != null) {
            EmfAnalyzer.vectorDelta(current, baseline)
        } else {
            0f
        }

    val activeThresholdUt: Float
        get() = if (mode == EmfMode.ABSOLUTE) absoluteThresholdUt else variationThresholdUt

    val isAlerting: Boolean
        get() {
            val metric = if (mode == EmfMode.ABSOLUTE) absoluteUt else abs(deltaMagnitudeUt)
            return metric >= activeThresholdUt
        }
}

class EmfViewModel(app: Application) : AndroidViewModel(app) {

    private val sensor = EmfSensor(app)
    private val feedback = FeedbackEngine(app)
    private val _state = MutableStateFlow(EmfUiState(sensorAvailable = sensor.isAvailable))
    val state: StateFlow<EmfUiState> = _state.asStateFlow()

    private var sensorJob: Job? = null
    private var geigerJob: Job? = null
    private var sumAbsolute = 0.0
    private var sampleCount = 0L
    private var lastSpikeLoggedMillis = 0L
    private var nextSpikeId = 1L

    fun start() {
        if (!sensor.isAvailable) return
        if (sensorJob?.isActive != true) {
            sensorJob = viewModelScope.launch {
                sensor.readings().collect { reading ->
                    if (_state.value.paused) return@collect
                    _state.update { prev ->
                        val base = prev.baseline ?: reading
                        val mag = reading.magnitude
                        val deltaMag = EmfAnalyzer.deltaMagnitude(reading, base)
                        val vecDelta = EmfAnalyzer.vectorDelta(reading, base)

                        val cutoff = reading.timestampMillis - HISTORY_WINDOW_MS
                        val trimmed = prev.history.filter { it.timestampMillis >= cutoff }
                        val provisional = EmfSample(
                            timestampMillis = reading.timestampMillis,
                            absoluteUt = mag,
                            deltaMagnitudeUt = deltaMag,
                            vectorDeltaUt = vecDelta,
                            fluctuationUt = 0f,
                        )
                        val withNew = (trimmed + provisional).takeLast(MAX_HISTORY_SAMPLES)
                        val fluctuation = EmfAnalyzer.peakToPeak(withNew, reading.timestampMillis)
                        val rms = EmfAnalyzer.rmsRipple(withNew, reading.timestampMillis)
                        val finalSample = provisional.copy(fluctuationUt = fluctuation)
                        val updatedHistory = withNew.dropLast(1) + finalSample

                        sumAbsolute += mag
                        sampleCount += 1

                        // Record debounced spikes when reading crosses the active alert threshold.
                        val metric = if (prev.mode == EmfMode.ABSOLUTE) mag else deltaMag
                        val threshold = prev.activeThresholdUt
                        val nextSpikes = if (
                            abs(metric) >= threshold &&
                            reading.timestampMillis - lastSpikeLoggedMillis >= SPIKE_DEBOUNCE_MS
                        ) {
                            lastSpikeLoggedMillis = reading.timestampMillis
                            val event = EmfSpikeEvent(
                                id = nextSpikeId++,
                                timestampMillis = reading.timestampMillis,
                                mode = prev.mode,
                                valueUt = metric,
                                absoluteUt = mag,
                            )
                            (listOf(event) + prev.spikeLog).take(MAX_SPIKE_LOG)
                        } else {
                            prev.spikeLog
                        }

                        prev.copy(
                            current = reading,
                            baseline = base,
                            history = updatedHistory,
                            spikeLog = nextSpikes,
                            minAbsoluteUt = minOf(prev.minAbsoluteUt ?: mag, mag),
                            maxAbsoluteUt = maxOf(prev.maxAbsoluteUt ?: mag, mag),
                            avgAbsoluteUt = (sumAbsolute / sampleCount).toFloat(),
                            peakVariationUt = maxOf(prev.peakVariationUt, abs(deltaMag)),
                            currentFluctuationUt = fluctuation,
                            rmsRippleUt = rms,
                        )
                    }
                }
            }
        }
        if (geigerJob?.isActive != true) {
            geigerJob = viewModelScope.launch {
                while (true) {
                    val s = _state.value
                    if (!s.paused && (s.soundAlert || s.hapticAlert) && s.current != null) {
                        val metric = if (s.mode == EmfMode.ABSOLUTE) s.absoluteUt else s.deltaMagnitudeUt
                        val span = if (s.mode == EmfMode.ABSOLUTE) 120f else 40f
                        val intensity = EmfAnalyzer.geigerIntensity(metric, s.activeThresholdUt, span)
                        if (intensity != null) {
                            feedback.pulse(intensity, sound = s.soundAlert, haptic = s.hapticAlert)
                            delay(EmfAnalyzer.geigerIntervalMs(intensity))
                            continue
                        }
                    }
                    delay(120L)
                }
            }
        }
    }

    fun stop() {
        sensorJob?.cancel()
        sensorJob = null
        geigerJob?.cancel()
        geigerJob = null
    }

    override fun onCleared() {
        super.onCleared()
        feedback.release()
    }

    fun selectMode(mode: EmfMode) = _state.update { it.copy(mode = mode) }

    fun toggleUnit() = _state.update {
        val next = if (it.unit == EmfUnit.MICROTESLA) EmfUnit.MILLIGAUSS else EmfUnit.MICROTESLA
        it.copy(unit = next)
    }

    fun toggleSoundAlert() = _state.update { it.copy(soundAlert = !it.soundAlert) }

    fun toggleHapticAlert() = _state.update { it.copy(hapticAlert = !it.hapticAlert) }

    fun updateThresholdUt(newThresholdUt: Float) = _state.update {
        if (it.mode == EmfMode.ABSOLUTE) {
            it.copy(absoluteThresholdUt = newThresholdUt.coerceIn(50f, 220f))
        } else {
            it.copy(variationThresholdUt = newThresholdUt.coerceIn(2f, 50f))
        }
    }

    fun togglePaused() = _state.update { it.copy(paused = !it.paused) }

    /** Locks the current reading as the new 0 µT reference for Variations mode. */
    fun zeroBaseline() = _state.update { prev ->
        val nowReading = prev.current ?: return@update prev
        prev.copy(
            baseline = nowReading,
            peakVariationUt = 0f,
            history = prev.history.map { sample ->
                sample.copy(deltaMagnitudeUt = sample.absoluteUt - nowReading.magnitude)
            },
        )
    }

    fun clearSpikes() = _state.update { it.copy(spikeLog = emptyList()) }

    fun resetStats() {
        sumAbsolute = 0.0
        sampleCount = 0L
        lastSpikeLoggedMillis = 0L
        _state.update {
            it.copy(
                history = emptyList(),
                spikeLog = emptyList(),
                minAbsoluteUt = null,
                maxAbsoluteUt = null,
                avgAbsoluteUt = null,
                peakVariationUt = 0f,
                currentFluctuationUt = 0f,
                rmsRippleUt = 0f,
            )
        }
    }

    companion object {
        const val HISTORY_WINDOW_MS = 15_000L
        private const val MAX_HISTORY_SAMPLES = 450
        private const val SPIKE_DEBOUNCE_MS = 2_000L
        private const val MAX_SPIKE_LOG = 25
    }
}
