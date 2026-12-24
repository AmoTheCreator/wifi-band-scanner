package com.amothecreator.wifibandscanner.ui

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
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
import com.amothecreator.wifibandscanner.ui.theme.SignalExcellent
import com.amothecreator.wifibandscanner.ui.theme.SignalFair
import com.amothecreator.wifibandscanner.ui.theme.SignalGood
import com.amothecreator.wifibandscanner.ui.theme.SignalWeak
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EmfScreen(
    state: EmfUiState,
    onModeSelected: (EmfMode) -> Unit,
    onTogglePaused: () -> Unit,
    onZeroBaseline: () -> Unit,
    onResetStats: () -> Unit,
    bottomPadding: Dp = 0.dp,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("EMF Meter") },
                actions = {
                    if (state.sensorAvailable) {
                        TextButton(onClick = onTogglePaused) {
                            if (state.paused) {
                                Icon(Icons.Filled.PlayArrow, contentDescription = null)
                                Spacer(Modifier.width(4.dp))
                                Text("Resume")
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

            item {
                when (state.mode) {
                    EmfMode.ABSOLUTE -> AbsoluteReadoutCard(state)
                    EmfMode.VARIATIONS -> VariationsReadoutCard(state, onZeroBaseline)
                }
            }

            item {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(vertical = 8.dp)) {
                        EmfGraph(
                            samples = state.history,
                            mode = state.mode,
                            windowMs = EmfViewModel.HISTORY_WINDOW_MS,
                            modifier = Modifier.padding(end = 8.dp),
                        )
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                if (state.mode == EmfMode.ABSOLUTE) {
                                    "Absolute |B| (µT) · 15s window"
                                } else {
                                    "Variation Δ|B| from baseline (µT) · 15s window"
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
                        value1 = state.minAbsoluteUt?.formatUt() ?: "—",
                        label2 = "Avg",
                        value2 = state.avgAbsoluteUt?.formatUt() ?: "—",
                        label3 = "Peak",
                        value3 = state.maxAbsoluteUt?.formatUt() ?: "—",
                    )
                    EmfMode.VARIATIONS -> StatsRow(
                        label1 = "Vector |B−B₀|",
                        value1 = state.vectorDeltaUt.formatUt(),
                        label2 = "1.5s Ripple",
                        value2 = state.currentFluctuationUt.formatUt(),
                        label3 = "Peak |Δ|",
                        value3 = state.peakVariationUt.formatUt(),
                    )
                }
            }

            item { AxesCard(state) }
        }
    }
}

@Composable
private fun AbsoluteReadoutCard(state: EmfUiState) {
    val value = state.absoluteUt
    val severity = EmfAnalyzer.absoluteSeverity(value)
    val accent = severity.color()
    val progress = (value / 250f).coerceIn(0f, 1f)

    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                Text(
                    String.format(Locale.US, "%.1f", value),
                    style = MaterialTheme.typography.displaySmall,
                    fontWeight = FontWeight.Bold,
                    color = accent,
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    "µT",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 4.dp),
                )
                Spacer(Modifier.weight(1f))
                Text(
                    EmfAnalyzer.absoluteLabel(value),
                    style = MaterialTheme.typography.labelLarge,
                    color = accent,
                    modifier = Modifier.padding(bottom = 6.dp),
                )
            }
            LevelMeterBar(progress = progress, color = accent)
            Text(
                "Earth's natural ambient field is roughly 25–65 µT.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun VariationsReadoutCard(state: EmfUiState, onZeroBaseline: () -> Unit) {
    val delta = state.deltaMagnitudeUt
    val severity = EmfAnalyzer.variationSeverity(delta)
    val accent = severity.color()
    val progress = (abs(delta) / 50f).coerceIn(0f, 1f)
    val baselineText = state.baseline?.magnitude?.let {
        String.format(Locale.US, "Baseline: %.1f µT", it)
    } ?: "Capturing baseline…"

    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.weight(1f)) {
                    Text(
                        String.format(Locale.US, "%+.1f", delta),
                        style = MaterialTheme.typography.displaySmall,
                        fontWeight = FontWeight.Bold,
                        color = accent,
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "µT",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 4.dp),
                    )
                }
                Button(onClick = onZeroBaseline, enabled = state.current != null) {
                    Text("Zero")
                }
            }
            LevelMeterBar(progress = progress, color = accent)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    baselineText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    EmfAnalyzer.variationLabel(delta),
                    style = MaterialTheme.typography.labelMedium,
                    color = accent,
                )
            }
        }
    }
}

@Composable
private fun LevelMeterBar(progress: Float, color: Color) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(8.dp)
            .background(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.shapes.small),
    ) {
        Box(
            Modifier
                .fillMaxWidth(progress)
                .fillMaxHeight()
                .background(color, MaterialTheme.shapes.small),
        )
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
private fun AxesCard(state: EmfUiState) {
    val cur = state.current
    val base = state.baseline
    val isVar = state.mode == EmfMode.VARIATIONS
    val x = if (cur == null) null else if (isVar && base != null) cur.x - base.x else cur.x
    val y = if (cur == null) null else if (isVar && base != null) cur.y - base.y else cur.y
    val z = if (cur == null) null else if (isVar && base != null) cur.z - base.z else cur.z

    OutlinedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                if (isVar) "3-Axis Delta (µT)" else "3-Axis Field (µT)",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                AxisValue("X", x, signed = isVar)
                AxisValue("Y", y, signed = isVar)
                AxisValue("Z", z, signed = isVar)
            }
        }
    }
}

@Composable
private fun AxisValue(axis: String, value: Float?, signed: Boolean) {
    val formatted = when {
        value == null -> "—"
        signed -> String.format(Locale.US, "%+.1f", value)
        else -> String.format(Locale.US, "%.1f", value)
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            "$axis: ",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            formatted,
            style = MaterialTheme.typography.bodyLarge,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Medium,
        )
    }
}

@Composable
private fun EmfGraph(
    samples: List<EmfSample>,
    mode: EmfMode,
    windowMs: Long,
    modifier: Modifier = Modifier,
    height: Dp = 240.dp,
) {
    val textMeasurer = rememberTextMeasurer()
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val lineColor = MaterialTheme.colorScheme.primary
    val labelStyle = MaterialTheme.typography.labelSmall.copy(
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    val (minVal, maxVal) = if (mode == EmfMode.ABSOLUTE) {
        val peak = samples.maxOfOrNull { it.absoluteUt } ?: 100f
        val top = (ceil(maxOf(100f, peak * 1.15f) / 20f) * 20f)
        0f to top
    } else {
        val maxAbs = samples.maxOfOrNull { abs(it.deltaMagnitudeUt) } ?: 15f
        val bound = (ceil(maxOf(20f, maxAbs * 1.2f) / 10f) * 10f)
        -bound to bound
    }

    Row(modifier.height(height)) {
        // Y-axis labels
        Canvas(Modifier.width(46.dp).fillMaxHeight()) {
            val top = 18.dp.toPx()
            val bottom = size.height - 20.dp.toPx()
            val unit = textMeasurer.measure("µT", labelStyle.copy(fontWeight = FontWeight.Bold))
            drawText(unit, topLeft = Offset(size.width - unit.size.width - 6.dp.toPx(), 0f))
            val steps = 4
            for (i in 0..steps) {
                val frac = i.toFloat() / steps
                val v = maxVal - frac * (maxVal - minVal)
                val y = top + frac * (bottom - top)
                val text = if (mode == EmfMode.VARIATIONS && v > 0f) "+${v.toInt()}" else "${v.toInt()}"
                val layout = textMeasurer.measure(text, labelStyle)
                drawText(
                    layout,
                    topLeft = Offset(size.width - layout.size.width - 6.dp.toPx(), y - layout.size.height / 2f),
                )
            }
        }

        // Waveform plot
        Canvas(Modifier.weight(1f).fillMaxHeight()) {
            val top = 18.dp.toPx()
            val bottom = size.height - 20.dp.toPx()
            val side = 8.dp.toPx()
            val plotW = (size.width - 2 * side).coerceAtLeast(1f)
            val thin = 1.dp.toPx()

            fun yOf(v: Float): Float {
                val clamped = v.coerceIn(minVal, maxVal)
                return top + (maxVal - clamped) / (maxVal - minVal) * (bottom - top)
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

            // Ambient 45 µT reference line in Absolute mode
            if (mode == EmfMode.ABSOLUTE && EmfAnalyzer.AMBIENT_REFERENCE_UT in minVal..maxVal) {
                val yRef = yOf(EmfAnalyzer.AMBIENT_REFERENCE_UT)
                val dash = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()))
                drawLine(
                    SignalGood.copy(alpha = 0.65f),
                    Offset(0f, yRef),
                    Offset(size.width, yRef),
                    1.2.dp.toPx(),
                    pathEffect = dash,
                )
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

private fun Float.formatUt(): String = String.format(Locale.US, "%.1f µT", this)

private fun EmfSeverity.color(): Color = when (this) {
    EmfSeverity.NORMAL -> SignalExcellent
    EmfSeverity.ELEVATED -> SignalGood
    EmfSeverity.HIGH -> SignalFair
    EmfSeverity.VERY_HIGH -> SignalWeak
}
