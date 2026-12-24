package com.amothecreator.wifibandscanner

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.amothecreator.wifibandscanner.wifi.AccessPoint
import com.amothecreator.wifibandscanner.wifi.ConnectedWifi
import com.amothecreator.wifibandscanner.wifi.OptimizationVerification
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

enum class WifiSortOrder(val label: String) {
    SIGNAL("Signal"),
    CHANNEL("Channel"),
    NAME("Name"),
}

data class ScanUiState(
    val accessPoints: List<AccessPoint> = emptyList(),
    val connectedWifi: ConnectedWifi? = null,
    val signalHistory: Map<String, SignalSeries> = emptyMap(),
    val band: WifiBand = WifiBand.GHZ_2_4,
    val selectedBssid: String? = null,
    val inspectedBssid: String? = null,
    val showOptimizer: Boolean = false,
    val includeDfsInOptimizer: Boolean = false,
    val optimizationSnapshot: OptimizationVerification? = null,
    val searchQuery: String = "",
    val sortOrder: WifiSortOrder = WifiSortOrder.SIGNAL,
    val autoScan: Boolean = true,
    val isScanning: Boolean = false,
    val lastUpdatedMillis: Long? = null,
    val throttled: Boolean = false,
    val wifiEnabled: Boolean = true,
    val locationEnabled: Boolean = true,
) {
    val bandAccessPoints: List<AccessPoint> get() = accessPoints.filter { it.band == band }

    val visibleAccessPoints: List<AccessPoint>
        get() {
            val q = searchQuery.trim().lowercase()
            val filtered = if (q.isEmpty()) {
                bandAccessPoints
            } else {
                bandAccessPoints.filter { ap ->
                    ap.ssid.lowercase().contains(q) ||
                        ap.bssid.lowercase().contains(q) ||
                        (ap.vendor?.lowercase()?.contains(q) == true) ||
                        "ch ${ap.channel}".contains(q)
                }
            }
            return when (sortOrder) {
                WifiSortOrder.SIGNAL -> filtered.sortedByDescending { it.rssiDbm }
                WifiSortOrder.CHANNEL -> filtered.sortedWith(compareBy<AccessPoint> { it.channel }.thenByDescending { it.rssiDbm })
                WifiSortOrder.NAME -> filtered.sortedBy { it.ssid.lowercase() }
            }
        }

    val visibleHistory: List<SignalSeries>
        get() = signalHistory.values
            .filter { it.band == band }
            .sortedByDescending { it.samples.lastOrNull()?.rssiDbm ?: Int.MIN_VALUE }

    val inspectedAccessPoint: AccessPoint?
        get() = inspectedBssid?.let { id -> accessPoints.firstOrNull { it.bssid.equals(id, ignoreCase = true) } }
}

class ScannerViewModel(app: Application) : AndroidViewModel(app) {

    private val scanner = WifiScanner(app)
    private val _state = MutableStateFlow(ScanUiState())
    val state: StateFlow<ScanUiState> = _state.asStateFlow()

    private var scanJob: Job? = null

    /** Starts listening for results, auto-scanning, and live connected-link polling. */
    fun start() {
        if (scanJob?.isActive == true) return
        scanJob = viewModelScope.launch {
            launch {
                scanner.results().collect { results ->
                    val now = System.currentTimeMillis()
                    val conn = scanner.currentConnection()
                    val merged = mergeLiveConnectedRssi(results, conn)
                    _state.update {
                        it.copy(
                            accessPoints = merged,
                            connectedWifi = conn,
                            signalHistory = SignalHistory.record(it.signalHistory, merged, now),
                            isScanning = false,
                            lastUpdatedMillis = now,
                        )
                    }
                }
            }
            // Poll live connected Wi-Fi telemetry (unthrottled!) every 2 seconds.
            launch {
                while (true) {
                    val conn = scanner.currentConnection()
                    val wifiOn = scanner.isWifiEnabled
                    val now = System.currentTimeMillis()
                    _state.update { prev ->
                        val updatedAps = mergeLiveConnectedRssi(prev.accessPoints, conn)
                        val connectedAp = conn?.let { c ->
                            updatedAps.firstOrNull { it.bssid.equals(c.bssid, ignoreCase = true) }
                        }
                        val nextHistory = if (connectedAp != null) {
                            SignalHistory.record(prev.signalHistory, listOf(connectedAp), now)
                        } else {
                            prev.signalHistory
                        }
                        prev.copy(
                            wifiEnabled = wifiOn,
                            connectedWifi = conn,
                            accessPoints = updatedAps,
                            signalHistory = nextHistory,
                            lastUpdatedMillis = if (connectedAp != null) now else prev.lastUpdatedMillis,
                        )
                    }
                    delay(CONNECTION_POLL_MS)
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
        val conn = scanner.currentConnection()
        val accepted = wifiOn && locationOn && scanner.startScan()
        _state.update {
            it.copy(
                wifiEnabled = wifiOn,
                locationEnabled = locationOn,
                connectedWifi = conn,
                isScanning = accepted,
                throttled = wifiOn && locationOn && !accepted,
            )
        }
        if (!accepted) {
            val cached = mergeLiveConnectedRssi(scanner.currentResults(), conn)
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

    fun inspectRouter(bssid: String?) = _state.update { it.copy(inspectedBssid = bssid) }

    fun openOptimizer() = _state.update { it.copy(showOptimizer = true) }

    fun closeOptimizer() = _state.update { it.copy(showOptimizer = false) }

    fun setIncludeDfs(enabled: Boolean) = _state.update { it.copy(includeDfsInOptimizer = enabled) }

    fun startOptimizationVerification(snapshot: OptimizationVerification) {
        _state.update { it.copy(optimizationSnapshot = snapshot) }
        scanNow()
    }

    fun clearOptimizationVerification() = _state.update { it.copy(optimizationSnapshot = null) }

    fun updateSearch(query: String) = _state.update { it.copy(searchQuery = query) }

    fun selectSortOrder(order: WifiSortOrder) = _state.update { it.copy(sortOrder = order) }

    fun setAutoScan(enabled: Boolean) {
        _state.update { it.copy(autoScan = enabled) }
        if (enabled) scanNow()
    }

    private fun mergeLiveConnectedRssi(
        accessPoints: List<AccessPoint>,
        connected: ConnectedWifi?,
    ): List<AccessPoint> {
        if (connected == null || connected.bssid.isBlank() || connected.rssiDbm <= -120) {
            return accessPoints
        }
        return accessPoints.map { ap ->
            if (ap.bssid.equals(connected.bssid, ignoreCase = true)) {
                ap.copy(rssiDbm = connected.rssiDbm)
            } else {
                ap
            }
        }
    }

    private companion object {
        /** Android allows 4 foreground scans per 2 minutes, so 30 s never gets throttled. */
        const val AUTO_SCAN_INTERVAL_MS = 30_000L
        const val CONNECTION_POLL_MS = 2_000L
    }
}
