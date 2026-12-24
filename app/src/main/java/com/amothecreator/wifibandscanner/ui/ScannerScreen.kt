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
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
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
import com.amothecreator.wifibandscanner.WifiSortOrder
import com.amothecreator.wifibandscanner.export.ScanExporter
import com.amothecreator.wifibandscanner.ui.theme.SignalExcellent
import com.amothecreator.wifibandscanner.ui.theme.SignalFair
import com.amothecreator.wifibandscanner.ui.theme.SignalGood
import com.amothecreator.wifibandscanner.ui.theme.SignalWeak
import com.amothecreator.wifibandscanner.ui.theme.colorForBssid
import com.amothecreator.wifibandscanner.wifi.AccessPoint
import com.amothecreator.wifibandscanner.wifi.ConnectedWifi
import com.amothecreator.wifibandscanner.wifi.OptimizationVerification
import com.amothecreator.wifibandscanner.wifi.RouterOptimizer
import com.amothecreator.wifibandscanner.wifi.SignalQuality
import com.amothecreator.wifibandscanner.wifi.WifiBand
import com.amothecreator.wifibandscanner.wifi.rateChannels
import com.amothecreator.wifibandscanner.wifi.recommendChannel
import java.text.DateFormat
import java.util.Date
import java.util.Locale

enum class WifiPage(val label: String) {
    CHANNELS("Channels"),
    OVER_TIME("Over Time"),
    RATINGS("Ratings"),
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
    onInspect: (String?) -> Unit,
    onSearchChanged: (String) -> Unit,
    onSortChanged: (WifiSortOrder) -> Unit,
    onAutoScanChanged: (Boolean) -> Unit,
    onClearHistory: () -> Unit,
    bottomPadding: Dp = 0.dp,
    initialPage: WifiPage = WifiPage.CHANNELS,
    onOpenOptimizer: () -> Unit = {},
    onCloseOptimizer: () -> Unit = {},
    onToggleDfs: (Boolean) -> Unit = {},
    onStartVerify: (OptimizationVerification) -> Unit = {},
    onClearVerify: () -> Unit = {},
) {
    val context = LocalContext.current
    var page by rememberSaveable { mutableStateOf(initialPage) }
    var fitToScreen by rememberSaveable { mutableStateOf(false) }
    var timeWindowMs by rememberSaveable { mutableLongStateOf(5L * 60_000L) }
    val bandAps = state.bandAccessPoints
    val visible = state.visibleAccessPoints
    val ratings = remember(bandAps, state.band) { rateChannels(bandAps, state.band) }

    state.inspectedAccessPoint?.let { inspected ->
        RouterInspectorSheet(
            ap = inspected,
            isConnected = state.connectedWifi?.bssid?.equals(inspected.bssid, ignoreCase = true) == true,
            onRescan = onScan,
            onDismiss = { onInspect(null) },
        )
    }

    if (state.showOptimizer) {
        ChannelOptimizerSheet(
            accessPoints = state.accessPoints,
            connectedWifi = state.connectedWifi,
            initialBand = state.band,
            includeDfs = state.includeDfsInOptimizer,
            verificationSnapshot = state.optimizationSnapshot,
            onToggleDfs = onToggleDfs,
            onStartVerify = onStartVerify,
            onClearVerify = onClearVerify,
            onRescan = onScan,
            onDismiss = onCloseOptimizer,
        )
    }

    Scaffold(
        topBar = {
            Column {
                TopAppBar(
                    title = {
                        Text(
                            "WiFi Scanner",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    actions = {
                        if (state.accessPoints.isNotEmpty()) {
                            IconButton(
                                onClick = {
                                    val csv = ScanExporter.wifiToCsv(state.accessPoints)
                                    val send = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/csv"
                                        putExtra(Intent.EXTRA_SUBJECT, "Wi-Fi Scan Export")
                                        putExtra(Intent.EXTRA_TEXT, csv)
                                    }
                                    context.startActivity(Intent.createChooser(send, "Export Wi-Fi CSV"))
                                },
                            ) {
                                Icon(Icons.Filled.Share, contentDescription = "Export CSV")
                            }
                        }
                        Text("Auto", style = MaterialTheme.typography.labelMedium)
                        Spacer(Modifier.width(4.dp))
                        Switch(checked = state.autoScan, onCheckedChange = onAutoScanChanged)
                        Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
                            if (state.isScanning) {
                                CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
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

            state.connectedWifi?.let { conn ->
                item {
                    ConnectedWifiCard(
                        conn = conn,
                        onFind = {
                            conn.band?.let(onBandSelected)
                            if (conn.bssid.isNotBlank()) {
                                onSelect(conn.bssid)
                                onInspect(conn.bssid)
                            }
                        },
                        onOptimize = onOpenOptimizer,
                    )
                }
            }

            item {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    WifiBand.entries.forEachIndexed { index, band ->
                        val count = state.accessPoints.count { it.band == band }
                        SegmentedButton(
                            selected = state.band == band,
                            onClick = { onBandSelected(band) },
                            shape = SegmentedButtonDefaults.itemShape(index, WifiBand.entries.size),
                        ) {
                            Text(
                                "${band.label} ($count)",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            when (page) {
                WifiPage.CHANNELS, WifiPage.OVER_TIME -> {
                    item {
                        Card(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(vertical = 8.dp)) {
                                if (page == WifiPage.CHANNELS) {
                                    ChannelGraph(
                                        accessPoints = bandAps,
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
                                            if (state.band == WifiBand.GHZ_6) "Channel (PSC · 6 GHz)" else "Channel",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.weight(1f),
                                        )
                                        if (state.band != WifiBand.GHZ_2_4) {
                                            FilterChip(
                                                selected = fitToScreen,
                                                onClick = { fitToScreen = !fitToScreen },
                                                label = { Text("Fit to screen") },
                                            )
                                        }
                                    }
                                } else {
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
                                        TextButton(onClick = onClearHistory) { Text("Clear") }
                                    }
                                }
                            }
                        }
                    }

                    item { SummaryRow(state, bandAps) }

                    if (bandAps.isNotEmpty()) {
                        item {
                            SearchAndSortBar(
                                query = state.searchQuery,
                                sortOrder = state.sortOrder,
                                onQueryChange = onSearchChanged,
                                onSortChange = onSortChanged,
                            )
                        }
                    }

                    items(visible, key = { it.bssid }) { ap ->
                        AccessPointRow(
                            ap = ap,
                            selected = ap.bssid == state.selectedBssid,
                            isConnected = state.connectedWifi?.bssid?.equals(ap.bssid, ignoreCase = true) == true,
                            onClick = { onSelect(ap.bssid) },
                            onInspect = { onInspect(ap.bssid) },
                        )
                    }
                }

                WifiPage.RATINGS -> {
                    item {
                        val quickPlan = remember(state.accessPoints, state.band, state.connectedWifi, state.includeDfsInOptimizer) {
                            RouterOptimizer.buildPlan(
                                accessPoints = state.accessPoints,
                                band = state.band,
                                connectedWifi = state.connectedWifi,
                                includeDfs = state.includeDfsInOptimizer,
                            )
                        }
                        if (quickPlan != null) {
                            OutlinedCard(
                                onClick = onOpenOptimizer,
                                modifier = Modifier.fillMaxWidth(),
                                border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)),
                            ) {
                                Row(
                                    Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            "Router Channel Optimizer",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                        )
                                        Text(
                                            quickPlan.summary,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    TextButton(onClick = onOpenOptimizer) { Text("Optimize") }
                                }
                            }
                        }
                    }
                    item {
                        Text(
                            "Channel congestion on ${state.band.label} (5★ = clearest)",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    items(ratings, key = { "${it.band}_${it.channel}" }) { rating ->
                        ChannelRatingRow(rating)
                    }
                }
            }
        }
    }
}

@Composable
private fun ConnectedWifiCard(
    conn: ConnectedWifi,
    onFind: () -> Unit,
    onOptimize: () -> Unit,
) {
    val speedText = when {
        conn.txLinkSpeedMbps != null && conn.rxLinkSpeedMbps != null ->
            "↑${conn.txLinkSpeedMbps} / ↓${conn.rxLinkSpeedMbps} Mbps"
        conn.linkSpeedMbps > 0 -> "${conn.linkSpeedMbps} Mbps"
        else -> null
    }
    val quality = SignalQuality.from(conn.rssiDbm)
    Card(
        onClick = onFind,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "Connected: ${conn.ssid}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val details = listOfNotNull(
                        conn.band?.label,
                        if (conn.channel > 0) "Ch ${conn.channel}" else null,
                        speedText,
                        conn.ipv4Address,
                    ).joinToString(" · ")
                    Text(
                        details,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                    )
                }
                Spacer(Modifier.width(8.dp))
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        "${conn.rssiDbm} dBm",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = quality.color(),
                    )
                    Text(
                        quality.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f),
                    )
                }
            }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(
                    onClick = onFind,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                ) {
                    Text("Find Router", style = MaterialTheme.typography.labelMedium)
                }
                Surface(
                    onClick = onOptimize,
                    color = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    shape = MaterialTheme.shapes.small,
                ) {
                    Text(
                        "Optimize Channel",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun SearchAndSortBar(
    query: String,
    sortOrder: WifiSortOrder,
    onQueryChange: (String) -> Unit,
    onSortChange: (WifiSortOrder) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            placeholder = { Text("Filter SSID, BSSID, vendor, or ch…") },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { onQueryChange("") }) {
                        Icon(Icons.Filled.Clear, contentDescription = "Clear search")
                    }
                }
            },
        )
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "Sort:",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            WifiSortOrder.entries.forEach { order ->
                FilterChip(
                    selected = sortOrder == order,
                    onClick = { onSortChange(order) },
                    label = { Text(order.label) },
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
private fun AccessPointRow(
    ap: AccessPoint,
    selected: Boolean,
    isConnected: Boolean,
    onClick: () -> Unit,
    onInspect: () -> Unit,
) {
    val routerColor = colorForBssid(ap.bssid)
    val distText = "~${String.format(Locale.US, "%.1f", ap.estimatedDistanceMeters)} m"
    OutlinedCard(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        border = if (selected) BorderStroke(2.dp, routerColor) else CardDefaults.outlinedCardBorder(),
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(14.dp).background(routerColor, CircleShape))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        ap.ssid,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (isConnected) {
                        Spacer(Modifier.width(6.dp))
                        Surface(
                            color = SignalExcellent.copy(alpha = 0.16f),
                            shape = MaterialTheme.shapes.extraSmall,
                        ) {
                            Text(
                                "Connected",
                                style = MaterialTheme.typography.labelSmall,
                                color = SignalExcellent,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                            )
                        }
                    }
                }
                Text(
                    "Ch ${ap.channel} · ${ap.channelWidthMhz} MHz · ${ap.frequencyMhz} MHz · $distText",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    listOfNotNull(ap.vendor, ap.bssid, ap.security, ap.wifiStandard).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(4.dp))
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
            IconButton(onClick = onInspect) {
                Icon(Icons.Filled.Info, contentDescription = "Inspect & find router")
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
