package com.amothecreator.wifibandscanner.ui

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.amothecreator.wifibandscanner.ScanUiState
import com.amothecreator.wifibandscanner.ui.theme.SignalExcellent
import com.amothecreator.wifibandscanner.ui.theme.SignalFair
import com.amothecreator.wifibandscanner.ui.theme.SignalGood
import com.amothecreator.wifibandscanner.ui.theme.SignalWeak
import com.amothecreator.wifibandscanner.ui.theme.colorForBssid
import com.amothecreator.wifibandscanner.wifi.AccessPoint
import com.amothecreator.wifibandscanner.wifi.SignalQuality
import com.amothecreator.wifibandscanner.wifi.WifiBand
import com.amothecreator.wifibandscanner.wifi.recommendChannel
import java.text.DateFormat
import java.util.Date

private enum class WifiPage(val label: String) {
    CHANNELS("Channels"),
    OVER_TIME("Over Time"),
}

private val TIME_WINDOWS = listOf(
    "2m" to 2L * 60_000L,
    "5m" to 5L * 60_000L,
    "10m" to 10L * 60_000L,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScannerScreen(
    state: ScanUiState,
    onScan: () -> Unit,
    onBandSelected: (WifiBand) -> Unit,
    onSelect: (String?) -> Unit,
    onAutoScanChanged: (Boolean) -> Unit,
    onClearHistory: () -> Unit,
    bottomPadding: Dp = 0.dp,
) {
    var page by rememberSaveable { mutableStateOf(WifiPage.CHANNELS) }
    var fitToScreen by rememberSaveable { mutableStateOf(false) }
    var timeWindowMs by rememberSaveable { mutableLongStateOf(5L * 60_000L) }
    val visible = state.visibleAccessPoints

    Scaffold(
        topBar = {
            Column {
                TopAppBar(
                    title = { Text("WiFi Band Scanner") },
                    actions = {
                        Text("Auto", style = MaterialTheme.typography.labelLarge)
                        Spacer(Modifier.width(6.dp))
                        Switch(checked = state.autoScan, onCheckedChange = onAutoScanChanged)
                        Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                            if (state.isScanning) {
                                CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                            } else {
                                IconButton(onClick = onScan) {
                                    Icon(Icons.Filled.Refresh, contentDescription = "Scan now")
                                }
                            }
                        }
                    },
                )
                PrimaryTabRow(selectedTabIndex = page.ordinal) {
                    WifiPage.entries.forEach { tab ->
                        Tab(
                            selected = page == tab,
                            onClick = { page = tab },
                            text = { Text(tab.label) },
                        )
                    }
                }
            }
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = padding.calculateTopPadding() + 8.dp,
                bottom = padding.calculateBottomPadding() + bottomPadding + 16.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item { StatusBanners(state) }

            item {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    WifiBand.entries.forEachIndexed { index, band ->
                        val count = state.accessPoints.count { it.band == band }
                        SegmentedButton(
                            selected = state.band == band,
                            onClick = { onBandSelected(band) },
                            shape = SegmentedButtonDefaults.itemShape(index, WifiBand.entries.size),
                        ) { Text("${band.label} ($count)") }
                    }
                }
            }

            item {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(vertical = 8.dp)) {
                        when (page) {
                            WifiPage.CHANNELS -> {
                                ChannelGraph(
                                    accessPoints = visible,
                                    band = state.band,
                                    selectedBssid = state.selectedBssid,
                                    fitToScreen = fitToScreen,
                                    onSelect = onSelect,
                                    modifier = Modifier.padding(end = 8.dp),
                                )
                                Row(
                                    Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        "Channel",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.weight(1f),
                                    )
                                    if (state.band == WifiBand.GHZ_5) {
                                        FilterChip(
                                            selected = fitToScreen,
                                            onClick = { fitToScreen = !fitToScreen },
                                            label = { Text("Fit to screen") },
                                        )
                                    }
                                }
                            }

                            WifiPage.OVER_TIME -> {
                                SignalTimeGraph(
                                    seriesList = state.visibleHistory,
                                    band = state.band,
                                    windowMs = timeWindowMs,
                                    referenceNowMillis = state.lastUpdatedMillis ?: System.currentTimeMillis(),
                                    selectedBssid = state.selectedBssid,
                                    onSelect = onSelect,
                                    modifier = Modifier.padding(end = 8.dp),
                                )
                                Row(
                                    Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    TIME_WINDOWS.forEach { (label, ms) ->
                                        FilterChip(
                                            selected = timeWindowMs == ms,
                                            onClick = { timeWindowMs = ms },
                                            label = { Text(label) },
                                        )
                                    }
                                    Spacer(Modifier.weight(1f))
                                    TextButton(onClick = onClearHistory) {
                                        Text("Clear")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item { SummaryRow(state, visible) }

            items(visible, key = { it.bssid }) { ap ->
                AccessPointRow(
                    ap = ap,
                    selected = ap.bssid == state.selectedBssid,
                    onClick = { onSelect(ap.bssid) },
                )
            }
        }
    }
}

@Composable
private fun StatusBanners(state: ScanUiState) {
    val context = LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (!state.wifiEnabled) {
            Banner(
                text = "Wi-Fi is turned off. Turn it on to scan for routers.",
                action = "Turn on",
                onAction = { context.startActivity(Intent(Settings.Panel.ACTION_WIFI)) },
            )
        }
        if (!state.locationEnabled) {
            Banner(
                text = "Location is off. Android only returns Wi-Fi scan results when location is on.",
                action = "Settings",
                onAction = { context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)) },
            )
        }
        if (state.throttled) {
            Banner(
                text = "Android throttled this scan, so cached results are shown. " +
                    "For faster scans, turn off \"Wi-Fi scan throttling\" in Developer options.",
                action = null,
                onAction = {},
            )
        }
    }
}

@Composable
private fun Banner(text: String, action: String?, onAction: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            if (action != null) TextButton(onClick = onAction) { Text(action) }
        }
    }
}

@Composable
private fun SummaryRow(state: ScanUiState, visible: List<AccessPoint>) {
    val recommended = remember(visible, state.band) { recommendChannel(visible, state.band) }
    val updated = state.lastUpdatedMillis?.let {
        DateFormat.getTimeInstance(DateFormat.MEDIUM).format(Date(it))
    } ?: "—"
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(
                "${visible.size} network${if (visible.size == 1) "" else "s"} on ${state.band.label}",
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                "Updated $updated",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (recommended != null && visible.isNotEmpty()) {
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    "Least crowded",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text("Ch $recommended", style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

@Composable
private fun AccessPointRow(ap: AccessPoint, selected: Boolean, onClick: () -> Unit) {
    val routerColor = colorForBssid(ap.bssid)
    OutlinedCard(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        border = if (selected) BorderStroke(2.dp, routerColor) else CardDefaults.outlinedCardBorder(),
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(14.dp).background(routerColor, CircleShape))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    ap.ssid,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "Ch ${ap.channel} · ${ap.channelWidthMhz} MHz · ${ap.frequencyMhz} MHz",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    listOfNotNull(ap.bssid, ap.security, ap.wifiStandard).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                val qualityColor = ap.signalQuality.color()
                Text(
                    "${ap.rssiDbm} dBm",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = qualityColor,
                )
                SignalBars(ap.signalQuality, qualityColor)
                Text(ap.signalQuality.label, style = MaterialTheme.typography.labelSmall, color = qualityColor)
            }
        }
    }
}

@Composable
private fun SignalBars(quality: SignalQuality, color: Color) {
    val filled = when (quality) {
        SignalQuality.EXCELLENT -> 4
        SignalQuality.GOOD -> 3
        SignalQuality.FAIR -> 2
        SignalQuality.WEAK -> 1
    }
    Row(
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.Bottom,
        modifier = Modifier.padding(vertical = 2.dp),
    ) {
        for (i in 1..4) {
            Box(
                Modifier
                    .width(5.dp)
                    .size(width = 5.dp, height = (4 + i * 3).dp)
                    .background(
                        if (i <= filled) color else MaterialTheme.colorScheme.outlineVariant,
                        MaterialTheme.shapes.extraSmall,
                    ),
            )
        }
    }
}

private fun SignalQuality.color(): Color = when (this) {
    SignalQuality.EXCELLENT -> SignalExcellent
    SignalQuality.GOOD -> SignalGood
    SignalQuality.FAIR -> SignalFair
    SignalQuality.WEAK -> SignalWeak
}
