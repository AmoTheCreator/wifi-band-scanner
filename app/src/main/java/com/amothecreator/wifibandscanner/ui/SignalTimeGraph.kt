package com.amothecreator.wifibandscanner.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.amothecreator.wifibandscanner.ui.theme.colorForBssid
import com.amothecreator.wifibandscanner.wifi.SignalSeries
import com.amothecreator.wifibandscanner.wifi.WifiBand
import kotlin.math.hypot

private const val TIME_MIN_DBM = -100
private const val TIME_MAX_DBM = -20
private val TIME_TOP_PAD = 24.dp
private val TIME_BOTTOM_PAD = 22.dp
private val TIME_SIDE_PAD = 10.dp

/** Gap threshold after which a router's line breaks instead of bridging across missing scans. */
private const val GAP_BREAK_MS = 90_000L

/**
 * Plots each router's signal strength (dBm) as a function of time over a rolling window.
 */
@Composable
fun SignalTimeGraph(
    seriesList: List<SignalSeries>,
    band: WifiBand,
    windowMs: Long,
    referenceNowMillis: Long,
    selectedBssid: String?,
    onSelect: (String?) -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 320.dp,
) {
    val textMeasurer = rememberTextMeasurer()
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val labelStyle = MaterialTheme.typography.labelSmall.copy(
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    val emptyStyle = MaterialTheme.typography.bodyMedium.copy(
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    val currentSeries by rememberUpdatedState(seriesList)
    val currentNow by rememberUpdatedState(referenceNowMillis)
    val currentOnSelect by rememberUpdatedState(onSelect)

    Row(modifier.height(height)) {
        // Fixed Y-axis (dBm)
        Canvas(Modifier.width(44.dp).fillMaxHeight()) {
            val top = TIME_TOP_PAD.toPx()
            val bottom = size.height - TIME_BOTTOM_PAD.toPx()
            val unit = textMeasurer.measure("dBm", labelStyle.copy(fontWeight = FontWeight.Bold))
            drawText(unit, topLeft = Offset(size.width - unit.size.width - 6.dp.toPx(), 0f))
            for (dbm in TIME_MIN_DBM..TIME_MAX_DBM step 10) {
                val y = timeYForDbm(dbm.toFloat(), top, bottom)
                val layout = textMeasurer.measure("$dbm", labelStyle)
                drawText(
                    layout,
                    topLeft = Offset(
                        size.width - layout.size.width - 6.dp.toPx(),
                        y - layout.size.height / 2f,
                    ),
                )
            }
        }

        // Time-series plot area
        Canvas(
            Modifier
                .weight(1f)
                .fillMaxHeight()
                .pointerInput(band, windowMs) {
                    detectTapGestures { tap ->
                        val top = TIME_TOP_PAD.toPx()
                        val bottom = size.height - TIME_BOTTOM_PAD.toPx()
                        val side = TIME_SIDE_PAD.toPx()
                        val plotW = (size.width - 2 * side).coerceAtLeast(1f)
                        val startTime = currentNow - windowMs
                        val hit = currentSeries
                            .mapNotNull { s ->
                                val minDist = s.samples
                                    .filter { it.timestampMillis >= startTime }
                                    .minOfOrNull { pt ->
                                        val px = side + ((pt.timestampMillis - startTime).toFloat() / windowMs) * plotW
                                        val py = timeYForDbm(pt.rssiDbm.toFloat(), top, bottom)
                                        hypot(tap.x - px, tap.y - py)
                                    }
                                if (minDist != null && minDist <= 48f) s.bssid to minDist else null
                            }
                            .minByOrNull { it.second }
                            ?.first
                        currentOnSelect(hit)
                    }
                },
        ) {
            val top = TIME_TOP_PAD.toPx()
            val bottom = size.height - TIME_BOTTOM_PAD.toPx()
            val side = TIME_SIDE_PAD.toPx()
            val plotW = (size.width - 2 * side).coerceAtLeast(1f)
            val startTime = referenceNowMillis - windowMs
            val thin = 1.dp.toPx()

            // Horizontal dBm grid lines
            for (dbm in TIME_MIN_DBM..TIME_MAX_DBM step 10) {
                val y = timeYForDbm(dbm.toFloat(), top, bottom)
                drawLine(gridColor.copy(alpha = 0.6f), Offset(0f, y), Offset(size.width, y), thin)
            }

            // Vertical time ticks (4 intervals across the window)
            val tickCount = 4
            for (i in 0..tickCount) {
                val frac = i.toFloat() / tickCount
                val x = side + frac * plotW
                drawLine(gridColor.copy(alpha = 0.35f), Offset(x, top), Offset(x, bottom), thin)
                val secondsAgo = ((1f - frac) * (windowMs / 1000f)).toInt()
                val label = formatRelativeTime(secondsAgo)
                val layout = textMeasurer.measure(label, labelStyle)
                val labelX = (x - layout.size.width / 2f).coerceIn(0f, size.width - layout.size.width)
                drawText(layout, topLeft = Offset(labelX, bottom + 4.dp.toPx()))
            }

            if (seriesList.isEmpty()) {
                val layout = textMeasurer.measure("Waiting for scans on ${band.label}…", emptyStyle)
                drawText(
                    layout,
                    topLeft = Offset(
                        (size.width - layout.size.width) / 2f,
                        (size.height - layout.size.height) / 2f,
                    ),
                )
                return@Canvas
            }

            val anySelected = selectedBssid != null && seriesList.any { it.bssid == selectedBssid }
            // Draw weakest first, selected last so it sits on top.
            val ordered = seriesList.sortedWith(
                compareBy<SignalSeries> { it.bssid == selectedBssid }
                    .thenBy { it.samples.lastOrNull()?.rssiDbm ?: TIME_MIN_DBM },
            )

            for (series in ordered) {
                val inWindow = series.samples.filter { it.timestampMillis >= startTime }
                if (inWindow.isEmpty()) continue
                val isSelected = series.bssid == selectedBssid
                val dimmed = anySelected && !isSelected
                val color = colorForBssid(series.bssid).copy(alpha = if (dimmed) 0.22f else 1f)
                val strokeWidth = if (isSelected) 3.5.dp.toPx() else 2.dp.toPx()

                val path = Path()
                var prevTime: Long? = null
                for (pt in inWindow) {
                    val x = side + ((pt.timestampMillis - startTime).toFloat() / windowMs) * plotW
                    val y = timeYForDbm(pt.rssiDbm.toFloat(), top, bottom)
                    if (prevTime == null || pt.timestampMillis - prevTime > GAP_BREAK_MS) {
                        path.moveTo(x, y)
                    } else {
                        path.lineTo(x, y)
                    }
                    prevTime = pt.timestampMillis
                }
                if (inWindow.size >= 2) {
                    drawPath(
                        path = path,
                        color = color,
                        style = Stroke(
                            width = strokeWidth,
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round,
                        ),
                    )
                }

                // Draw dots for samples (helps when only 1-2 scans have arrived so far).
                val dotRadius = if (isSelected) 4.dp.toPx() else 2.5.dp.toPx()
                for (pt in inWindow) {
                    val x = side + ((pt.timestampMillis - startTime).toFloat() / windowMs) * plotW
                    val y = timeYForDbm(pt.rssiDbm.toFloat(), top, bottom)
                    drawCircle(color, radius = dotRadius, center = Offset(x, y))
                }
            }

            // Labels on the most recent point of each visible router
            for (series in ordered) {
                val isSelected = series.bssid == selectedBssid
                if (anySelected && !isSelected) continue
                val latest = series.samples.lastOrNull { it.timestampMillis >= startTime } ?: continue
                val color = colorForBssid(series.bssid)
                val x = side + ((latest.timestampMillis - startTime).toFloat() / windowMs) * plotW
                val y = timeYForDbm(latest.rssiDbm.toFloat(), top, bottom)
                val layout = textMeasurer.measure(
                    "${series.ssid.take(14)} ${latest.rssiDbm}",
                    labelStyle.copy(
                        color = color,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    ),
                )
                val textX = (x - layout.size.width - 4.dp.toPx()).coerceIn(0f, size.width - layout.size.width)
                val textY = (y - layout.size.height - 2.dp.toPx()).coerceAtLeast(0f)
                drawText(layout, topLeft = Offset(textX, textY))
            }
        }
    }
}

private fun timeYForDbm(dbm: Float, top: Float, bottom: Float): Float {
    val clamped = dbm.coerceIn(TIME_MIN_DBM.toFloat(), TIME_MAX_DBM.toFloat())
    return top + (TIME_MAX_DBM - clamped) / (TIME_MAX_DBM - TIME_MIN_DBM) * (bottom - top)
}

internal fun formatRelativeTime(secondsAgo: Int): String = when {
    secondsAgo <= 0 -> "Now"
    secondsAgo < 60 -> "-${secondsAgo}s"
    secondsAgo % 60 == 0 -> "-${secondsAgo / 60}m"
    else -> "-${secondsAgo / 60}m${secondsAgo % 60}s"
}
