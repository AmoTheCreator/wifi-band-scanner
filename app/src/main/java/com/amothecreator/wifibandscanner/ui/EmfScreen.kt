package com.amothecreator.wifibandscanner.ui

import android.content.Intent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.amothecreator.wifibandscanner.EmfUiState
import com.amothecreator.wifibandscanner.EmfViewModel
import com.amothecreator.wifibandscanner.emf.EmfAnalyzer
import com.amothecreator.wifibandscanner.emf.EmfMode
import com.amothecreator.wifibandscanner.emf.EmfSample
import com.amothecreator.wifibandscanner.emf.EmfSeverity
import com.amothecreator.wifibandscanner.emf.EmfSpikeEvent
import com.amothecreator.wifibandscanner.emf.EmfUnit
import com.amothecreator.wifibandscanner.export.ScanExporter
import com.amothecreator.wifibandscanner.ui.theme.SignalExcellent
import com.amothecreator.wifibandscanner.ui.theme.SignalFair
import com.amothecreator.wifibandscanner.ui.theme.SignalGood
import com.amothecreator.wifibandscanner.ui.theme.SignalWeak
import java.text.DateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EmfScreen(
    state: EmfUiState,
    onModeSelected: (EmfMode) -> Unit,
    onToggleUnit: () -> Unit,
    onToggleSound: () -> Unit,
    onToggleHaptic: () -> Unit,
    onThresholdChanged: (Float) -> Unit,
    onTogglePaused: () -> Unit,
    onZeroBaseline: () -> Unit,
    onClearSpikes: () -> Unit,
    onResetStats: () -> Unit,
    bottomPadding: Dp = 0.dp,
) {
    val context = LocalContext.current

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("EMF Meter") },
                actions = {
                    if (state.sensorAvailable) {
                        TextButton(onClick = onToggleUnit) {
                            Text(state.unit.symbol, fontWeight = FontWeight.Bold)
                        }
                        if (state.history.isNotEmpty()) {
                            IconButton(
                                onClick = {
                                    val csv = ScanExporter.emfToCsv(state.history)
                                    val send = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/csv"
                                        putExtra(Intent.EXTRA_SUBJECT, "EMF Session Export")
                                        putExtra(Intent.EXTRA_TEXT, csv)
                                    }
                                    context.startActivity(Intent.createChooser(send, "Export EMF CSV"))
                                },
                            ) {
                                Icon(Icons.Filled.Share, contentDescription = "Export CSV")
                            }
                        }
                        TextButton(onClick = onTogglePaused) {
                            if (state.paused) {
                                Icon(Icons.Filled.PlayArrow, contentDescription = null)
                                Spacer(Modifier.width(2.dp))
                                Text("Go")
                            } else {
                                Text("Pause")
                            }
                        }
                        IconButton(onClick = onResetStats) {
                            Icon(Icons.Filled.Refresh, contentDescription = "Reset stats")
                        }
                    }
                },
            )
        },
    ) { padding ->
        if (!state.sensorAvailable) {
            Box(
                Modifier.fillMaxSize().padding(32.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "No magnetometer sensor detected on this device.",
                    style = MaterialTheme.typography.bodyLarge,
                    textAlign = TextAlign.Center,
                )
            }
            return@Scaffold
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = padding.calculateTopPadding(),
                bottom = padding.calculateBottomPadding() + bottomPadding + 16.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    EmfMode.entries.forEachIndexed { index, mode ->
                        SegmentedButton(
                            selected = state.mode == mode,
                            onClick = { onModeSelected(mode) },
                            shape = SegmentedButtonDefaults.itemShape(index, EmfMode.entries.size),
                        ) { Text(mode.label) }
                    }
                }
            }

            item { EmfGaugeReadoutCard(state, onZeroBaseline) }

            item {
                GeigerControlsCard(
                    state = state,
                    onToggleSound = onToggleSound,
                    onToggleHaptic = onToggleHaptic,
                    onThresholdChanged = onThresholdChanged,
                )
            }

            item {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(vertical = 8.dp)) {
                        EmfGraph(
                            samples = state.history,
                            mode = state.mode,
                            unit = state.unit,
                            thresholdUt = state.activeThresholdUt,
                            windowMs = EmfViewModel.HISTORY_WINDOW_MS,
                            modifier = Modifier.padding(end = 8.dp),
                        )
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            val unitSym = state.unit.symbol
                            Text(
                                if (state.mode == EmfMode.ABSOLUTE) {
                                    "Absolute |B| ($unitSym) · 15s window"
                                } else {
                                    "Variation Δ|B| ($unitSym) · 15s window"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (state.paused) {
                                Text(
                                    "PAUSED",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.error,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }
                }
            }

            item {
                when (state.mode) {
                    EmfMode.ABSOLUTE -> StatsRow(
                        label1 = "Min",
                        value1 = state.minAbsoluteUt?.formatUnit(state.unit) ?: "—",
                        label2 = "Avg",
                        value2 = state.avgAbsoluteUt?.formatUnit(state.unit) ?: "—",
                        label3 = "Peak",
                        value3 = state.maxAbsoluteUt?.formatUnit(state.unit) ?: "—",
                    )
                    EmfMode.VARIATIONS -> StatsRow(
                        label1 = "Vector |B−B₀|",
                        value1 = state.vectorDeltaUt.formatUnit(state.unit),
                        label2 = "RMS Ripple",
                        value2 = state.rmsRippleUt.formatUnit(state.unit),
                        label3 = "Peak |Δ|",
                        value3 = state.peakVariationUt.formatUnit(state.unit),
                    )
                }
            }

            item { VectorRadarCard(state) }

            item { SpikeLogCard(state.spikeLog, state.unit, onClearSpikes) }
        }
    }
}

@Composable
private fun EmfGaugeReadoutCard(state: EmfUiState, onZeroBaseline: () -> Unit) {
    val isAbs = state.mode == EmfMode.ABSOLUTE
    val rawUt = if (isAbs) state.absoluteUt else state.deltaMagnitudeUt
    val displayVal = state.unit.fromUt(rawUt)
    val severity = if (isAbs) EmfAnalyzer.absoluteSeverity(rawUt) else EmfAnalyzer.variationSeverity(rawUt)
    val accent = severity.color()

    // Normalized needle position in [0f, 1f]:
    // Absolute: 0..250 µT; Variations: -50..+50 µT (0.5 = center zero).
    val targetNeedle = if (isAbs) {
        (rawUt / 250f).coerceIn(0f, 1f)
    } else {
        ((rawUt + 50f) / 100f).coerceIn(0f, 1f)
    }
    val needlePos by animateFloatAsState(
        targetValue = targetNeedle,
        animationSpec = tween(durationMillis = 120),
        label = "emfNeedle",
    )

    Card(Modifier.fillMaxWidth()) {
        Column(
            Modifier.padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Analog Needle Arc Gauge
            Box(
                modifier = Modifier.fillMaxWidth().height(145.dp),
                contentAlignment = Alignment.BottomCenter,
            ) {
                val trackColor = MaterialTheme.colorScheme.surfaceVariant
                val needleColor = MaterialTheme.colorScheme.onSurface
                Canvas(Modifier.size(width = 240.dp, height = 145.dp)) {
                    val stroke = 14.dp.toPx()
                    val diameter = size.width - stroke * 2
                    val topLeft = Offset(stroke, 10.dp.toPx())
                    val arcSize = Size(diameter, diameter)
                    val startAngle = 180f
                    val sweepTotal = 180f

                    // Track background
                    drawArc(
                        color = trackColor,
                        startAngle = startAngle,
                        sweepAngle = sweepTotal,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = stroke, cap = StrokeCap.Round),
                    )

                    // Colored severity zones along the arc
                    if (isAbs) {
                        val zones = listOf(
                            0f to 0.26f to SignalExcellent,
                            0.26f to 0.40f to SignalGood,
                            0.40f to 0.80f to SignalFair,
                            0.80f to 1.00f to SignalWeak,
                        )
                        for ((range, color) in zones) {
                            drawArc(
                                color = color.copy(alpha = 0.75f),
                                startAngle = startAngle + range.first * sweepTotal,
                                sweepAngle = (range.second - range.first) * sweepTotal,
                                useCenter = false,
                                topLeft = topLeft,
                                size = arcSize,
                                style = Stroke(width = stroke * 0.55f),
                            )
                        }
                    } else {
                        // Centered symmetric zones around 0.5 (0 µT)
                        val zones = listOf(
                            0.00f to 0.20f to SignalWeak,
                            0.20f to 0.40f to SignalFair,
                            0.40f to 0.60f to SignalExcellent,
                            0.60f to 0.80f to SignalFair,
                            0.80f to 1.00f to SignalWeak,
                        )
                        for ((range, color) in zones) {
                            drawArc(
                                color = color.copy(alpha = 0.75f),
                                startAngle = startAngle + range.first * sweepTotal,
                                sweepAngle = (range.second - range.first) * sweepTotal,
                                useCenter = false,
                                topLeft = topLeft,
                                size = arcSize,
                                style = Stroke(width = stroke * 0.55f),
                            )
                        }
                    }

                    // Pivot + animated needle
                    val pivot = Offset(topLeft.x + diameter / 2f, topLeft.y + diameter / 2f)
                    val radius = diameter / 2f - stroke * 0.6f
                    val angleRad = (PI + needlePos * PI).toFloat()
                    val tip = Offset(
                        pivot.x + cos(angleRad) * radius,
                        pivot.y + sin(angleRad) * radius,
                    )
                    drawLine(
                        color = accent,
                        start = pivot,
                        end = tip,
                        strokeWidth = 3.5.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                    drawCircle(needleColor, radius = 7.dp.toPx(), center = pivot)
                    drawCircle(accent, radius = 3.5.dp.toPx(), center = pivot)
                }

                // Scale endpoints
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    val leftLabel = if (isAbs) "0" else "-${state.unit.fromUt(50f).toInt()}"
                    val midLabel = if (isAbs) "${state.unit.fromUt(125f).toInt()}" else "0"
                    val rightLabel = if (isAbs) "${state.unit.fromUt(250f).toInt()}" else "+${state.unit.fromUt(50f).toInt()}"
                    Text(leftLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(midLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(rightLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            // Digital Value + Zero button (in Variations mode)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.weight(1f)) {
                    val formatted = if (isAbs) {
                        String.format(Locale.US, "%.1f", displayVal)
                    } else {
                        String.format(Locale.US, "%+.1f", displayVal)
                    }
                    Text(
                        formatted,
                        style = MaterialTheme.typography.displaySmall,
                        fontWeight = FontWeight.Bold,
                        color = accent,
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        state.unit.symbol,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 4.dp),
                    )
                    if (state.isAlerting) {
                        Spacer(Modifier.width(10.dp))
                        Surface(
                            color = SignalWeak.copy(alpha = 0.18f),
                            shape = MaterialTheme.shapes.extraSmall,
                            modifier = Modifier.padding(bottom = 6.dp),
                        ) {
                            Text(
                                "ALERT",
                                style = MaterialTheme.typography.labelSmall,
                                color = SignalWeak,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
                if (!isAbs) {
                    Button(onClick = onZeroBaseline, enabled = state.current != null) {
                        Text("Zero")
                    }
                }
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                val subtext = if (isAbs) {
                    "Earth ambient ~${state.unit.fromUt(25f).toInt()}–${state.unit.fromUt(65f).toInt()} ${state.unit.symbol}"
                } else {
                    state.baseline?.magnitude?.let {
                        "Baseline: ${it.formatUnit(state.unit)}"
                    } ?: "Capturing baseline…"
                }
                Text(
                    subtext,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    if (isAbs) EmfAnalyzer.absoluteLabel(rawUt) else EmfAnalyzer.variationLabel(rawUt),
                    style = MaterialTheme.typography.labelMedium,
                    color = accent,
                )
            }
        }
    }
}

@Composable
private fun GeigerControlsCard(
    state: EmfUiState,
    onToggleSound: () -> Unit,
    onToggleHaptic: () -> Unit,
    onThresholdChanged: (Float) -> Unit,
) {
    val isAbs = state.mode == EmfMode.ABSOLUTE
    val range = if (isAbs) 50f..220f else 2f..50f
    OutlinedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    "Geiger Alert",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                FilterChip(
                    selected = state.soundAlert,
                    onClick = onToggleSound,
                    label = { Text("Sound") },
                )
                FilterChip(
                    selected = state.hapticAlert,
                    onClick = onToggleHaptic,
                    label = { Text("Vibrate") },
                )
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    "Alert & Spike Threshold",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    state.activeThresholdUt.formatUnit(state.unit),
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    fontWeight = FontWeight.Bold,
                )
            }
            Slider(
                value = state.activeThresholdUt.coerceIn(range.start, range.endInclusive),
                onValueChange = onThresholdChanged,
                valueRange = range,
            )
        }
    }
}

@Composable
private fun VectorRadarCard(state: EmfUiState) {
    val cur = state.current
    val base = state.baseline
    val isVar = state.mode == EmfMode.VARIATIONS
    val x = if (cur == null) 0f else if (isVar && base != null) cur.x - base.x else cur.x
    val y = if (cur == null) 0f else if (isVar && base != null) cur.y - base.y else cur.y
    val z = if (cur == null) 0f else if (isVar && base != null) cur.z - base.z else cur.z
    val xyMag = sqrt(x * x + y * y)
    val scaleMax = if (isVar) 50f else 120f

    OutlinedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                if (isVar) "3D Anomaly Vector Radar (ΔX, ΔY, ΔZ)" else "3D Magnetic Vector Radar (X, Y, Z)",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                val ringColor = MaterialTheme.colorScheme.outlineVariant
                val arrowColor = MaterialTheme.colorScheme.primary
                val zPosColor = SignalGood
                val zNegColor = SignalFair

                // XY Compass Radar
                Canvas(Modifier.size(116.dp)) {
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val maxR = size.minDimension / 2f - 4.dp.toPx()
                    val thin = 1.dp.toPx()
                    drawCircle(ringColor.copy(alpha = 0.55f), radius = maxR, center = center, style = Stroke(thin))
                    drawCircle(ringColor.copy(alpha = 0.35f), radius = maxR * 0.5f, center = center, style = Stroke(thin))
                    drawLine(ringColor.copy(alpha = 0.35f), Offset(center.x - maxR, center.y), Offset(center.x + maxR, center.y), thin)
                    drawLine(ringColor.copy(alpha = 0.35f), Offset(center.x, center.y - maxR), Offset(center.x, center.y + maxR), thin)

                    if (cur != null && xyMag > 0.2f) {
                        val frac = (xyMag / scaleMax).coerceIn(0.12f, 1f)
                        val r = frac * maxR
                        // Screen Y points downward, Android sensor +Y points toward top of phone.
                        val end = Offset(center.x + (x / xyMag) * r, center.y - (y / xyMag) * r)
                        drawLine(arrowColor, center, end, strokeWidth = 3.dp.toPx(), cap = StrokeCap.Round)
                        drawCircle(arrowColor, radius = 4.5.dp.toPx(), center = end)
                    }
                    drawCircle(ringColor, radius = 3.dp.toPx(), center = center)
                }

                // Vertical Z-axis bar + numeric 3-axis readout
                Row(
                    Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("+Z", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Canvas(Modifier.width(14.dp).height(84.dp)) {
                            val midY = size.height / 2f
                            drawLine(
                                ringColor.copy(alpha = 0.5f),
                                Offset(size.width / 2f, 0f),
                                Offset(size.width / 2f, size.height),
                                strokeWidth = 6.dp.toPx(),
                                cap = StrokeCap.Round,
                            )
                            val zFrac = (z / scaleMax).coerceIn(-1f, 1f)
                            val endY = midY - zFrac * midY
                            drawLine(
                                if (z >= 0f) zPosColor else zNegColor,
                                Offset(size.width / 2f, midY),
                                Offset(size.width / 2f, endY),
                                strokeWidth = 6.dp.toPx(),
                                cap = StrokeCap.Round,
                            )
                        }
                        Text("-Z", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        AxisValue("X", if (cur == null) null else x, state.unit, signed = true)
                        AxisValue("Y", if (cur == null) null else y, state.unit, signed = true)
                        AxisValue("Z", if (cur == null) null else z, state.unit, signed = true)
                        Text(
                            "XY: ${xyMag.formatUnit(state.unit)}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SpikeLogCard(
    spikes: List<EmfSpikeEvent>,
    unit: EmfUnit,
    onClearSpikes: () -> Unit,
) {
    OutlinedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Spike Event Log (${spikes.size})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                if (spikes.isNotEmpty()) {
                    TextButton(onClick = onClearSpikes) { Text("Clear") }
                }
            }
            if (spikes.isEmpty()) {
                Text(
                    "No spikes logged yet. Move near electronics, speakers, or magnets above the threshold.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                spikes.take(8).forEach { ev ->
                    val time = DateFormat.getTimeInstance(DateFormat.MEDIUM).format(Date(ev.timestampMillis))
                    val display = if (ev.mode == EmfMode.ABSOLUTE) {
                        ev.valueUt.formatUnit(unit)
                    } else {
                        String.format(Locale.US, "%+.1f %s", unit.fromUt(ev.valueUt), unit.symbol)
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(
                            "$time · ${ev.mode.label}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            display,
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            fontWeight = FontWeight.Bold,
                            color = SignalWeak,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StatsRow(
    label1: String,
    value1: String,
    label2: String,
    value2: String,
    label3: String,
    value3: String,
) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        StatTile(label1, value1, Modifier.weight(1f))
        StatTile(label2, value2, Modifier.weight(1f))
        StatTile(label3, value3, Modifier.weight(1f))
    }
}

@Composable
private fun StatTile(label: String, value: String, modifier: Modifier = Modifier) {
    OutlinedCard(modifier) {
        Column(Modifier.padding(12.dp)) {
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                fontFamily = FontFamily.Monospace,
            )
        }
    }
}

@Composable
private fun AxisValue(axis: String, valueUt: Float?, unit: EmfUnit, signed: Boolean) {
    val formatted = when {
        valueUt == null -> "—"
        signed -> String.format(Locale.US, "%+.1f %s", unit.fromUt(valueUt), unit.symbol)
        else -> String.format(Locale.US, "%.1f %s", unit.fromUt(valueUt), unit.symbol)
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            "$axis: ",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            formatted,
            style = MaterialTheme.typography.bodyMedium,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Medium,
        )
    }
}

@Composable
private fun EmfGraph(
    samples: List<EmfSample>,
    mode: EmfMode,
    unit: EmfUnit,
    thresholdUt: Float,
    windowMs: Long,
    modifier: Modifier = Modifier,
    height: Dp = 220.dp,
) {
    val textMeasurer = rememberTextMeasurer()
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val lineColor = MaterialTheme.colorScheme.primary
    val labelStyle = MaterialTheme.typography.labelSmall.copy(
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    val (minUt, maxUt) = if (mode == EmfMode.ABSOLUTE) {
        val peak = maxOf(samples.maxOfOrNull { it.absoluteUt } ?: 100f, thresholdUt)
        val top = (ceil(maxOf(100f, peak * 1.15f) / 20f) * 20f)
        0f to top
    } else {
        val maxAbs = maxOf(samples.maxOfOrNull { abs(it.deltaMagnitudeUt) } ?: 15f, thresholdUt)
        val bound = (ceil(maxOf(20f, maxAbs * 1.2f) / 10f) * 10f)
        -bound to bound
    }

    Row(modifier.height(height)) {
        // Y-axis labels
        Canvas(Modifier.width(50.dp).fillMaxHeight()) {
            val top = 28.dp.toPx()
            val bottom = size.height - 20.dp.toPx()
            val unitLayout = textMeasurer.measure(unit.symbol, labelStyle.copy(fontWeight = FontWeight.Bold))
            drawText(unitLayout, topLeft = Offset(size.width - unitLayout.size.width - 6.dp.toPx(), 0f))
            val steps = 4
            for (i in 0..steps) {
                val frac = i.toFloat() / steps
                val vUt = maxUt - frac * (maxUt - minUt)
                val vDisp = unit.fromUt(vUt)
                val y = top + frac * (bottom - top)
                val text = if (mode == EmfMode.VARIATIONS && vDisp > 0f) "+${vDisp.toInt()}" else "${vDisp.toInt()}"
                val layout = textMeasurer.measure(text, labelStyle)
                drawText(
                    layout,
                    topLeft = Offset(size.width - layout.size.width - 6.dp.toPx(), y - layout.size.height / 2f),
                )
            }
        }

        // Waveform plot
        Canvas(Modifier.weight(1f).fillMaxHeight()) {
            val top = 28.dp.toPx()
            val bottom = size.height - 20.dp.toPx()
            val side = 8.dp.toPx()
            val plotW = (size.width - 2 * side).coerceAtLeast(1f)
            val thin = 1.dp.toPx()

            fun yOf(vUt: Float): Float {
                val clamped = vUt.coerceIn(minUt, maxUt)
                return top + (maxUt - clamped) / (maxUt - minUt) * (bottom - top)
            }

            // Horizontal grid lines
            val steps = 4
            for (i in 0..steps) {
                val frac = i.toFloat() / steps
                val y = top + frac * (bottom - top)
                val isZero = mode == EmfMode.VARIATIONS && i == steps / 2
                drawLine(
                    gridColor.copy(alpha = if (isZero) 0.9f else 0.45f),
                    Offset(0f, y),
                    Offset(size.width, y),
                    if (isZero) 1.5.dp.toPx() else thin,
                )
            }

            val dash = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()))

            // Alert threshold line(s)
            if (mode == EmfMode.ABSOLUTE) {
                if (EmfAnalyzer.AMBIENT_REFERENCE_UT in minUt..maxUt) {
                    val yRef = yOf(EmfAnalyzer.AMBIENT_REFERENCE_UT)
                    drawLine(SignalGood.copy(alpha = 0.55f), Offset(0f, yRef), Offset(size.width, yRef), 1.2.dp.toPx(), pathEffect = dash)
                }
                if (thresholdUt in minUt..maxUt) {
                    val yTh = yOf(thresholdUt)
                    drawLine(SignalWeak.copy(alpha = 0.65f), Offset(0f, yTh), Offset(size.width, yTh), 1.2.dp.toPx(), pathEffect = dash)
                }
            } else {
                if (thresholdUt in minUt..maxUt) {
                    val yPos = yOf(thresholdUt)
                    val yNeg = yOf(-thresholdUt)
                    drawLine(SignalWeak.copy(alpha = 0.55f), Offset(0f, yPos), Offset(size.width, yPos), 1.2.dp.toPx(), pathEffect = dash)
                    drawLine(SignalWeak.copy(alpha = 0.55f), Offset(0f, yNeg), Offset(size.width, yNeg), 1.2.dp.toPx(), pathEffect = dash)
                }
            }

            // X-axis time ticks (-15s, -10s, -5s, Now)
            for (i in 0..3) {
                val frac = i / 3f
                val x = side + frac * plotW
                drawLine(gridColor.copy(alpha = 0.3f), Offset(x, top), Offset(x, bottom), thin)
                val secsAgo = ((1f - frac) * (windowMs / 1000f)).toInt()
                val label = if (secsAgo == 0) "Now" else "-${secsAgo}s"
                val layout = textMeasurer.measure(label, labelStyle)
                val lx = (x - layout.size.width / 2f).coerceIn(0f, size.width - layout.size.width)
                drawText(layout, topLeft = Offset(lx, bottom + 4.dp.toPx()))
            }

            if (samples.size < 2) return@Canvas
            val endTime = samples.last().timestampMillis
            val startTime = endTime - windowMs
            val baselineY = if (mode == EmfMode.ABSOLUTE) bottom else yOf(0f)

            val strokePath = Path()
            val fillPath = Path()
            var firstX = side
            var lastX = side

            samples.forEachIndexed { idx, s ->
                val v = if (mode == EmfMode.ABSOLUTE) s.absoluteUt else s.deltaMagnitudeUt
                val x = side + ((s.timestampMillis - startTime).toFloat() / windowMs).coerceIn(0f, 1f) * plotW
                val y = yOf(v)
                if (idx == 0) {
                    firstX = x
                    strokePath.moveTo(x, y)
                    fillPath.moveTo(x, baselineY)
                    fillPath.lineTo(x, y)
                } else {
                    strokePath.lineTo(x, y)
                    fillPath.lineTo(x, y)
                }
                lastX = x
            }
            fillPath.lineTo(lastX, baselineY)
            fillPath.lineTo(firstX, baselineY)
            fillPath.close()

            drawPath(fillPath, lineColor.copy(alpha = 0.16f))
            drawPath(
                strokePath,
                lineColor,
                style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
        }
    }
}

private fun Float.formatUnit(unit: EmfUnit): String =
    String.format(Locale.US, "%.1f %s", unit.fromUt(this), unit.symbol)

private fun EmfSeverity.color(): Color = when (this) {
    EmfSeverity.NORMAL -> SignalExcellent
    EmfSeverity.ELEVATED -> SignalGood
    EmfSeverity.HIGH -> SignalFair
    EmfSeverity.VERY_HIGH -> SignalWeak
}
