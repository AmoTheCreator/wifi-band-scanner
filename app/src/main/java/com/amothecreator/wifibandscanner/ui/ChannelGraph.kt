package com.amothecreator.wifibandscanner.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import com.amothecreator.wifibandscanner.ui.theme.colorForBssid
import com.amothecreator.wifibandscanner.wifi.AccessPoint
import com.amothecreator.wifibandscanner.wifi.WifiBand
import com.amothecreator.wifibandscanner.wifi.WifiChannels
import kotlin.math.abs

private const val MIN_DBM = -100
private const val MAX_DBM = -20
private val TOP_PADDING = 30.dp
private val BOTTOM_PADDING = 22.dp
private val SIDE_PADDING = 10.dp

/** Horizontal density used when the 5 GHz graph is zoomed in (scrollable). */
private const val ZOOMED_DP_PER_MHZ = 1.6f

/**
 * Classic Wi-Fi analyser graph: each router is a hump spanning its full channel width,
 * centred on its (bonded) channel, with the peak height at its signal strength in dBm.
 */
@Composable
fun ChannelGraph(
    accessPoints: List<AccessPoint>,
    band: WifiBand,
    selectedBssid: String?,
    fitToScreen: Boolean,
    onSelect: (String?) -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 320.dp,
) {
    val axis = remember(band) { FrequencyAxis.forBand(band) }
    val textMeasurer = rememberTextMeasurer()
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val labelStyle = MaterialTheme.typography.labelSmall.copy(
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    val emptyStyle = MaterialTheme.typography.bodyMedium.copy(
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    val currentAps by rememberUpdatedState(accessPoints)
    val currentOnSelect by rememberUpdatedState(onSelect)

    Row(modifier.height(height)) {
        // Fixed y-axis so dBm labels stay visible while the graph scrolls.
        Canvas(Modifier.width(44.dp).fillMaxHeight()) {
            val top = TOP_PADDING.toPx()
            val bottom = size.height - BOTTOM_PADDING.toPx()
            val unit = textMeasurer.measure("dBm", labelStyle.copy(fontWeight = FontWeight.Bold))
            drawText(unit, topLeft = Offset(size.width - unit.size.width - 6.dp.toPx(), 0f))
            for (dbm in MIN_DBM..MAX_DBM step 10) {
                val y = yForDbm(dbm.toFloat(), top, bottom)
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

        BoxWithConstraints(Modifier.weight(1f).fillMaxHeight()) {
            val zoomed = band != WifiBand.GHZ_2_4 && !fitToScreen
            val dpPerMhz = if (band == WifiBand.GHZ_6) 0.85f else ZOOMED_DP_PER_MHZ
            val chartWidth = if (zoomed) max(maxWidth, (axis.span * dpPerMhz).dp) else maxWidth
            val scrollState = rememberScrollState()
            LaunchedEffect(band, fitToScreen) { scrollState.scrollTo(0) }

            Box(Modifier.fillMaxSize().horizontalScroll(scrollState, enabled = zoomed)) {
                Canvas(
                    Modifier
                        .width(chartWidth)
                        .fillMaxHeight()
                        .pointerInput(band, fitToScreen) {
                            detectTapGestures { tap ->
                                val geometry = GraphGeometry(
                                    axis = axis,
                                    width = size.width.toFloat(),
                                    height = size.height.toFloat(),
                                    top = TOP_PADDING.toPx(),
                                    bottomPad = BOTTOM_PADDING.toPx(),
                                    side = SIDE_PADDING.toPx(),
                                )
                                currentOnSelect(geometry.hitTest(currentAps, tap)?.bssid)
                            }
                        },
                ) {
                    val geometry = GraphGeometry(
                        axis = axis,
                        width = size.width,
                        height = size.height,
                        top = TOP_PADDING.toPx(),
                        bottomPad = BOTTOM_PADDING.toPx(),
                        side = SIDE_PADDING.toPx(),
                    )
                    drawGrid(geometry, band, gridColor, textMeasurer, labelStyle)
                    if (accessPoints.isEmpty()) {
                        val layout = textMeasurer.measure("No networks found on ${band.label}", emptyStyle)
                        drawText(
                            layout,
                            topLeft = Offset(
                                (size.width - layout.size.width) / 2f,
                                (size.height - layout.size.height) / 2f,
                            ),
                        )
                    } else {
                        drawAccessPoints(geometry, accessPoints, selectedBssid, textMeasurer, labelStyle)
                    }
                }
            }
        }
    }
}

private fun yForDbm(dbm: Float, top: Float, bottom: Float): Float {
    val clamped = dbm.coerceIn(MIN_DBM.toFloat(), MAX_DBM.toFloat())
    return top + (MAX_DBM - clamped) / (MAX_DBM - MIN_DBM) * (bottom - top)
}

private class GraphGeometry(
    private val axis: FrequencyAxis,
    val width: Float,
    height: Float,
    val top: Float,
    bottomPad: Float,
    private val side: Float,
) {
    val bottom = height - bottomPad

    fun x(frequencyMhz: Float): Float = side + axis.fractionOf(frequencyMhz) * (width - 2 * side)
    fun x(frequencyMhz: Int): Float = x(frequencyMhz.toFloat())
    fun y(dbm: Int): Float = yForDbm(dbm.toFloat(), top, bottom)
    fun gapXs(): List<Float> = axis.gapFractions().map { side + it * (width - 2 * side) }

    /** Picks the router whose hump contains the tap and whose peak is closest to it. */
    fun hitTest(accessPoints: List<AccessPoint>, tap: Offset): AccessPoint? =
        accessPoints
            .filter { tap.x in x(it.lowFrequencyMhz)..x(it.highFrequencyMhz) && tap.y >= y(it.rssiDbm) - 40f }
            .minByOrNull { abs(tap.y - y(it.rssiDbm)) }
}

private fun DrawScope.drawGrid(
    g: GraphGeometry,
    band: WifiBand,
    gridColor: Color,
    textMeasurer: TextMeasurer,
    labelStyle: TextStyle,
) {
    val thin = 1.dp.toPx()
    for (dbm in MIN_DBM..MAX_DBM step 10) {
        val y = g.y(dbm)
        drawLine(gridColor.copy(alpha = 0.6f), Offset(0f, y), Offset(size.width, y), thin)
    }
    val chLabelStyle = if (band == WifiBand.GHZ_2_4) {
        labelStyle.copy(fontSize = androidx.compose.ui.unit.TextUnit(9f, androidx.compose.ui.unit.TextUnitType.Sp))
    } else {
        labelStyle
    }
    for (channel in WifiChannels.axisChannels(band)) {
        val x = g.x(WifiChannels.channelToFrequency(channel, band))
        drawLine(gridColor.copy(alpha = 0.35f), Offset(x, g.top), Offset(x, g.bottom), thin)
        val layout = textMeasurer.measure("$channel", chLabelStyle)
        drawText(layout, topLeft = Offset(x - layout.size.width / 2f, g.bottom + 4.dp.toPx()))
    }
    val dash = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()))
    for (x in g.gapXs()) {
        drawLine(gridColor, Offset(x, g.top), Offset(x, g.bottom), 2.dp.toPx(), pathEffect = dash)
    }
}

private fun DrawScope.drawAccessPoints(
    g: GraphGeometry,
    accessPoints: List<AccessPoint>,
    selectedBssid: String?,
    textMeasurer: TextMeasurer,
    labelStyle: TextStyle,
) {
    // Weakest first so strong routers draw on top; the selected one always last.
    val ordered = accessPoints.sortedWith(
        compareBy<AccessPoint> { it.bssid == selectedBssid }.thenBy { it.rssiDbm },
    )
    val anySelected = selectedBssid != null && accessPoints.any { it.bssid == selectedBssid }

    for (ap in ordered) {
        val isSelected = ap.bssid == selectedBssid
        val dimmed = anySelected && !isSelected
        val color = colorForBssid(ap.bssid)
        val left = g.x(ap.lowFrequencyMhz)
        val right = g.x(ap.highFrequencyMhz)
        val peak = g.y(ap.rssiDbm)
        val floor = g.bottom
        // A symmetric cubic Bézier peaks at 0.75 × control height, so scale the
        // control points to make the curve's apex land exactly on the RSSI value.
        val control = floor + (peak - floor) / 0.75f
        val inset = (right - left) * 0.12f
        val path = Path().apply {
            moveTo(left, floor)
            cubicTo(left + inset, control, right - inset, control, right, floor)
            close()
        }
        drawPath(path, color.copy(alpha = if (isSelected) 0.35f else if (dimmed) 0.04f else 0.14f))
        drawPath(
            path,
            color.copy(alpha = if (dimmed) 0.25f else 1f),
            style = Stroke(width = if (isSelected) 3.5.dp.toPx() else 2.dp.toPx()),
        )
    }

    // Labels go on top of every curve so they stay readable.
    for (ap in ordered) {
        val isSelected = ap.bssid == selectedBssid
        if (anySelected && !isSelected) continue
        val color = colorForBssid(ap.bssid)
        val text = "${ap.ssid.take(16)} ${ap.rssiDbm}"
        val layout = textMeasurer.measure(
            text,
            labelStyle.copy(color = color, fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium),
        )
        val centerX = g.x(ap.centerFrequencyMhz)
        val x = (centerX - layout.size.width / 2f).coerceIn(0f, size.width - layout.size.width)
        val y = (g.y(ap.rssiDbm) - layout.size.height - 2.dp.toPx()).coerceAtLeast(0f)
        drawText(layout, topLeft = Offset(x, y))
    }
}
