package com.amothecreator.wifibandscanner

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.amothecreator.wifibandscanner.wifi.AccessPoint
import com.amothecreator.wifibandscanner.wifi.SignalHistory
import com.amothecreator.wifibandscanner.wifi.SignalSeries
import com.amothecreator.wifibandscanner.wifi.WifiBand
import com.amothecreator.wifibandscanner.wifi.WifiScanner
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ScanUiState(
    val accessPoints: List<AccessPoint> = emptyList(),
    val signalHistory: Map<String, SignalSeries> = emptyMap(),
    val band: WifiBand = WifiBand.GHZ_2_4,
    val selectedBssid: String? = null,
    val autoScan: Boolean = true,
    val isScanning: Boolean = false,
    val lastUpdatedMillis: Long? = null,
    val throttled: Boolean = false,
    val wifiEnabled: Boolean = true,
    val locationEnabled: Boolean = true,
) {
    val visibleAccessPoints: List<AccessPoint> get() = accessPoints.filter { it.band == band }
    val visibleHistory: List<SignalSeries>
        get() = signalHistory.values
            .filter { it.band == band }
            .sortedByDescending { it.samples.lastOrNull()?.rssiDbm ?: Int.MIN_VALUE }
}

class ScannerViewModel(app: Application) : AndroidViewModel(app) {

    private val scanner = WifiScanner(app)
    private val _state = MutableStateFlow(ScanUiState())
    val state: StateFlow<ScanUiState> = _state.asStateFlow()

    private var scanJob: Job? = null

    /** Starts listening for results and auto-scanning. Call while the screen is visible. */
    fun start() {
        if (scanJob?.isActive == true) return
        scanJob = viewModelScope.launch {
            launch {
                scanner.results().collect { results ->
                    val now = System.currentTimeMillis()
                    _state.update {
                        it.copy(
                            accessPoints = results,
                            signalHistory = SignalHistory.record(it.signalHistory, results, now),
                            isScanning = false,
                            lastUpdatedMillis = now,
                        )
                    }
                }
            }
            launch {
                while (true) {
                    if (_state.value.autoScan) scanNow()
                    delay(AUTO_SCAN_INTERVAL_MS)
                }
            }
        }
    }

    fun stop() {
        scanJob?.cancel()
        scanJob = null
        _state.update { it.copy(isScanning = false) }
    }

    fun scanNow() {
        val wifiOn = scanner.isWifiEnabled
        val locationOn = scanner.isLocationEnabled
        val accepted = wifiOn && locationOn && scanner.startScan()
        _state.update {
            it.copy(
                wifiEnabled = wifiOn,
                locationEnabled = locationOn,
                isScanning = accepted,
                throttled = wifiOn && locationOn && !accepted,
            )
        }
        if (!accepted) {
            // Still show whatever Android has cached and record a point on the timeline.
            val cached = scanner.currentResults()
            val now = System.currentTimeMillis()
            _state.update {
                it.copy(
                    accessPoints = cached,
                    signalHistory = SignalHistory.record(it.signalHistory, cached, now),
                    lastUpdatedMillis = now,
                )
            }
        }
    }

    fun clearHistory() = _state.update { it.copy(signalHistory = emptyMap()) }

    fun selectBand(band: WifiBand) = _state.update { it.copy(band = band, selectedBssid = null) }

    fun toggleSelection(bssid: String?) = _state.update {
        it.copy(selectedBssid = if (bssid == null || it.selectedBssid == bssid) null else bssid)
    }

    fun setAutoScan(enabled: Boolean) {
        _state.update { it.copy(autoScan = enabled) }
        if (enabled) scanNow()
    }

    private companion object {
        /** Android allows 4 foreground scans per 2 minutes, so 30 s never gets throttled. */
        const val AUTO_SCAN_INTERVAL_MS = 30_000L
    }
}
