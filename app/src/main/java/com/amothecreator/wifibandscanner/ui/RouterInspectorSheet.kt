package com.amothecreator.wifibandscanner.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.amothecreator.wifibandscanner.feedback.FeedbackEngine
import com.amothecreator.wifibandscanner.ui.theme.SignalExcellent
import com.amothecreator.wifibandscanner.ui.theme.SignalFair
import com.amothecreator.wifibandscanner.ui.theme.SignalGood
import com.amothecreator.wifibandscanner.ui.theme.SignalWeak
import com.amothecreator.wifibandscanner.wifi.AccessPoint
import com.amothecreator.wifibandscanner.wifi.SignalQuality
import kotlinx.coroutines.delay
import java.util.Locale

/**
 * Router Inspector & Signal Finder modal sheet:
 * shows live proximity arc gauge, optional Geiger audio/haptic ticks, estimated distance,
 * OUI vendor name, and full RF channel details.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RouterInspectorSheet(
    ap: AccessPoint,
    isConnected: Boolean,
    onRescan: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val context = LocalContext.current
    val feedback = remember(context) { FeedbackEngine(context) }
    DisposableEffect(feedback) { onDispose { feedback.release() } }

    var soundOn by remember { mutableStateOf(false) }
    var hapticOn by remember { mutableStateOf(false) }

    val proximity = ((ap.rssiDbm + 100f) / 70f).coerceIn(0f, 1f)
    val animatedProximity by animateFloatAsState(
        targetValue = proximity,
        animationSpec = tween(durationMillis = 350),
        label = "wifiProximity",
    )
    val latestProximity by rememberUpdatedState(proximity)

    // Geiger pulse loop: faster & stronger ticks as you walk closer to the router.
    LaunchedEffect(soundOn, hapticOn) {
        if (!soundOn && !hapticOn) return@LaunchedEffect
        while (true) {
            val p = latestProximity
            feedback.pulse(intensity = p, sound = soundOn, haptic = hapticOn)
            val intervalMs = (1100L - (p * 920L)).toLong().coerceIn(160L, 1200L)
            delay(intervalMs)
        }
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        ap.ssid,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        listOfNotNull(ap.vendor, if (isConnected) "Connected (live 2s RSSI)" else null)
                            .joinToString(" · ")
                            .ifEmpty { "Signal Finder & RF Inspector" },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                OutlinedButton(onClick = onRescan) { Text("Rescan") }
            }

            // Proximity Radar Gauge
            val gaugeColor = when (ap.signalQuality) {
                SignalQuality.EXCELLENT -> SignalExcellent
                SignalQuality.GOOD -> SignalGood
                SignalQuality.FAIR -> SignalFair
                SignalQuality.WEAK -> SignalWeak
            }
            Box(
                modifier = Modifier.fillMaxWidth().height(175.dp),
                contentAlignment = Alignment.Center,
            ) {
                val trackColor = MaterialTheme.colorScheme.surfaceVariant
                Canvas(Modifier.size(190.dp)) {
                    val stroke = 16.dp.toPx()
                    val pad = stroke / 2f
                    val arcSize = Size(size.width - stroke, size.height - stroke)
                    drawArc(
                        color = trackColor,
                        startAngle = 145f,
                        sweepAngle = 250f,
                        useCenter = false,
                        topLeft = Offset(pad, pad),
                        size = arcSize,
                        style = Stroke(width = stroke, cap = StrokeCap.Round),
                    )
                    drawArc(
                        color = gaugeColor,
                        startAngle = 145f,
                        sweepAngle = 250f * animatedProximity,
                        useCenter = false,
                        topLeft = Offset(pad, pad),
                        size = arcSize,
                        style = Stroke(width = stroke, cap = StrokeCap.Round),
                    )
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        "${ap.rssiDbm} dBm",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = gaugeColor,
                    )
                    Text(
                        "~${String.format(Locale.US, "%.1f", ap.estimatedDistanceMeters)} m est.",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                    )
                    Text(
                        "${(proximity * 100).toInt()}% · ${ap.signalQuality.label}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Geiger Finder Toggles
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "Finder radar:",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FilterChip(
                    selected = soundOn,
                    onClick = { soundOn = !soundOn },
                    label = { Text("Sound") },
                )
                FilterChip(
                    selected = hapticOn,
                    onClick = { hapticOn = !hapticOn },
                    label = { Text("Vibrate") },
                )
            }

            HorizontalDivider()

            // RF Specs
            SpecRow("BSSID", ap.bssid, mono = true)
            SpecRow("Band & Channel", "${ap.band.label} · Ch ${ap.channel} (${ap.channelWidthMhz} MHz)")
            SpecRow(
                "Spectrum",
                "${ap.lowFrequencyMhz}–${ap.highFrequencyMhz} MHz (primary ${ap.frequencyMhz} MHz)",
                mono = true,
            )
            SpecRow("Standard & Security", listOfNotNull(ap.wifiStandard, ap.security).joinToString(" · "))
            ap.vendor?.let { SpecRow("Manufacturer (OUI)", it) }

            Text(
                "Distance is a free-space estimate; walls and furniture lower dBm and make routers appear farther.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Spacer(Modifier.height(4.dp))
            Button(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) {
                Text("Done")
            }
        }
    }
}

@Composable
private fun SpecRow(label: String, value: String, mono: Boolean = false) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.width(12.dp))
        Text(
            value,
            style = if (mono) {
                MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace)
            } else {
                MaterialTheme.typography.bodyMedium
            },
            fontWeight = FontWeight.Medium,
        )
    }
}
