package com.amothecreator.wifibandscanner

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.amothecreator.wifibandscanner.emf.EmfAnalyzer
import com.amothecreator.wifibandscanner.emf.EmfMode
import com.amothecreator.wifibandscanner.emf.EmfReading
import com.amothecreator.wifibandscanner.emf.EmfSample
import com.amothecreator.wifibandscanner.emf.EmfSensor
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.math.abs

data class EmfUiState(
    val sensorAvailable: Boolean = true,
    val mode: EmfMode = EmfMode.ABSOLUTE,
    val paused: Boolean = false,
    val current: EmfReading? = null,
    val baseline: EmfReading? = null,
    val history: List<EmfSample> = emptyList(),
    val minAbsoluteUt: Float? = null,
    val maxAbsoluteUt: Float? = null,
    val avgAbsoluteUt: Float? = null,
    val peakVariationUt: Float = 0f,
    val currentFluctuationUt: Float = 0f,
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
}

class EmfViewModel(app: Application) : AndroidViewModel(app) {

    private val sensor = EmfSensor(app)
    private val _state = MutableStateFlow(EmfUiState(sensorAvailable = sensor.isAvailable))
    val state: StateFlow<EmfUiState> = _state.asStateFlow()

    private var sensorJob: Job? = null
    private var sumAbsolute = 0.0
    private var sampleCount = 0L

    fun start() {
        if (!sensor.isAvailable || sensorJob?.isActive == true) return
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
                    val finalSample = provisional.copy(fluctuationUt = fluctuation)
                    val updatedHistory = withNew.dropLast(1) + finalSample

                    sumAbsolute += mag
                    sampleCount += 1

                    prev.copy(
                        current = reading,
                        baseline = base,
                        history = updatedHistory,
                        minAbsoluteUt = minOf(prev.minAbsoluteUt ?: mag, mag),
                        maxAbsoluteUt = maxOf(prev.maxAbsoluteUt ?: mag, mag),
                        avgAbsoluteUt = (sumAbsolute / sampleCount).toFloat(),
                        peakVariationUt = maxOf(prev.peakVariationUt, abs(deltaMag)),
                        currentFluctuationUt = fluctuation,
                    )
                }
            }
        }
    }

    fun stop() {
        sensorJob?.cancel()
        sensorJob = null
    }

    fun selectMode(mode: EmfMode) = _state.update { it.copy(mode = mode) }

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

    fun resetStats() {
        sumAbsolute = 0.0
        sampleCount = 0L
        _state.update {
            it.copy(
                history = emptyList(),
                minAbsoluteUt = null,
                maxAbsoluteUt = null,
                avgAbsoluteUt = null,
                peakVariationUt = 0f,
                currentFluctuationUt = 0f,
            )
        }
    }

    companion object {
        const val HISTORY_WINDOW_MS = 15_000L
        private const val MAX_HISTORY_SAMPLES = 300
    }
}
