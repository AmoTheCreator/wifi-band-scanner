package com.amothecreator.wifibandscanner.ui

import com.amothecreator.wifibandscanner.wifi.WifiBand

/**
 * Maps frequencies (MHz) onto a horizontal axis made of one or more segments.
 * The 5 GHz band has a large unused gap (5350–5470 MHz) which we collapse so the
 * graph isn't mostly empty space.
 */
class FrequencyAxis(
    val segments: List<IntRange>,
    /** Visual gap between segments, expressed in "MHz-equivalent" units. */
    private val gapMhz: Float = 8f,
) {
    /** Total axis length in MHz-equivalent units. */
    val span: Float =
        segments.sumOf { it.last - it.first }.toFloat() + gapMhz * (segments.size - 1)

    /** Position of [frequencyMhz] along the axis, as a fraction in [0, 1]. */
    fun fractionOf(frequencyMhz: Float): Float {
        var offset = 0f
        segments.forEachIndexed { index, segment ->
            val start = segment.first.toFloat()
            val end = segment.last.toFloat()
            when {
                frequencyMhz < start && index == 0 -> return 0f
                frequencyMhz < start -> return (offset - gapMhz / 2) / span
                frequencyMhz <= end -> return (offset + frequencyMhz - start) / span
            }
            offset += (end - start) + gapMhz
        }
        return 1f
    }

    /** Fractions (0..1) where each gap between segments sits, for drawing break markers. */
    fun gapFractions(): List<Float> {
        var offset = 0f
        return segments.dropLast(1).map { segment ->
            offset += segment.last - segment.first
            val center = offset + gapMhz / 2
            offset += gapMhz
            center / span
        }
    }

    companion object {
        fun forBand(band: WifiBand): FrequencyAxis = when (band) {
            // Ch 1 (2412) − 20 MHz through ch 14 (2484) + 15 MHz.
            WifiBand.GHZ_2_4 -> FrequencyAxis(listOf(2392..2499))
            // UNII-1/2A (ch 36–64) and UNII-2C/3 (ch 100–177).
            WifiBand.GHZ_5 -> FrequencyAxis(listOf(5160..5340, 5480..5905))
            // 6 GHz spectrum (UNII-5 through UNII-8, ch 1..233).
            WifiBand.GHZ_6 -> FrequencyAxis(listOf(5935..7135))
        }
    }
}
