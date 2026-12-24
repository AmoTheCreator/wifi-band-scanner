package com.amothecreator.wifibandscanner.emf

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.sqrt

enum class EmfMode(val label: String) {
    ABSOLUTE("Absolute"),
    VARIATIONS("Variations"),
}

enum class EmfUnit(val symbol: String, val scaleFromUt: Float) {
    MICROTESLA("µT", 1f),
    MILLIGAUSS("mG", 10f);

    fun fromUt(valueUt: Float): Float = valueUt * scaleFromUt
}

/** Single 3-axis magnetometer sample in microteslas (µT). */
data class EmfReading(
    val timestampMillis: Long,
    val x: Float,
    val y: Float,
    val z: Float,
) {
    /** Total magnetic flux density |B| in µT. */
    val magnitude: Float get() = sqrt(x * x + y * y + z * z)

    /** Horizontal (XY) component magnitude in µT. */
    val horizontalMagnitude: Float get() = sqrt(x * x + y * y)

    /** Direction angle in the phone's XY plane (radians). */
    val xyAngleRad: Float get() = atan2(y, x)
}

/** One processed point stored in the EMF rolling history. */
data class EmfSample(
    val timestampMillis: Long,
    val absoluteUt: Float,
    /** Signed change in total magnitude relative to baseline: |B| - |B₀|. */
    val deltaMagnitudeUt: Float,
    /** 3D vector distance from baseline: |B - B₀|. */
    val vectorDeltaUt: Float,
    /** Short-window peak-to-peak fluctuation in µT. */
    val fluctuationUt: Float,
)

/** A recorded EMF spike when the reading exceeds the active alert threshold. */
data class EmfSpikeEvent(
    val id: Long,
    val timestampMillis: Long,
    val mode: EmfMode,
    val valueUt: Float,
    val absoluteUt: Float,
)

enum class EmfSeverity {
    NORMAL,
    ELEVATED,
    HIGH,
    VERY_HIGH,
}

/** Pure EMF math helpers, separated from Android SensorManager for unit testing. */
object EmfAnalyzer {

    /** Earth's typical ambient magnetic field is ~25–65 µT. */
    const val AMBIENT_REFERENCE_UT = 45f

    fun deltaMagnitude(reading: EmfReading, baseline: EmfReading): Float =
        reading.magnitude - baseline.magnitude

    fun vectorDelta(reading: EmfReading, baseline: EmfReading): Float {
        val dx = reading.x - baseline.x
        val dy = reading.y - baseline.y
        val dz = reading.z - baseline.z
        return sqrt(dx * dx + dy * dy + dz * dz)
    }

    /** Peak-to-peak spread of |B| over the last [windowMs] milliseconds. */
    fun peakToPeak(samples: List<EmfSample>, nowMillis: Long, windowMs: Long = 1_500L): Float {
        val cutoff = nowMillis - windowMs
        var min = Float.POSITIVE_INFINITY
        var max = Float.NEGATIVE_INFINITY
        var count = 0
        for (s in samples) {
            if (s.timestampMillis >= cutoff) {
                if (s.absoluteUt < min) min = s.absoluteUt
                if (s.absoluteUt > max) max = s.absoluteUt
                count++
            }
        }
        return if (count >= 2) max - min else 0f
    }

    /** Standard deviation (RMS AC ripple) of |B| over the last [windowMs] milliseconds. */
    fun rmsRipple(samples: List<EmfSample>, nowMillis: Long, windowMs: Long = 1_500L): Float {
        val cutoff = nowMillis - windowMs
        var sum = 0.0
        var count = 0
        for (s in samples) {
            if (s.timestampMillis >= cutoff) {
                sum += s.absoluteUt
                count++
            }
        }
        if (count < 2) return 0f
        val mean = sum / count
        var sumSq = 0.0
        for (s in samples) {
            if (s.timestampMillis >= cutoff) {
                val diff = s.absoluteUt - mean
                sumSq += diff * diff
            }
        }
        return sqrt(sumSq / count).toFloat()
    }

    /**
     * Normalized Geiger intensity in [0f, 1f] above [thresholdUt], or null if below threshold.
     */
    fun geigerIntensity(metricUt: Float, thresholdUt: Float, spanUt: Float): Float? {
        val mag = abs(metricUt)
        if (mag < thresholdUt) return null
        return ((mag - thresholdUt) / spanUt.coerceAtLeast(1f)).coerceIn(0f, 1f)
    }

    /** Delay in ms between Geiger ticks given intensity in [0f, 1f]. */
    fun geigerIntervalMs(intensity: Float): Long {
        val clamped = intensity.coerceIn(0f, 1f)
        return (750L - (clamped * 630L)).toLong().coerceIn(110L, 750L)
    }

    fun absoluteSeverity(magnitudeUt: Float): EmfSeverity = when {
        magnitudeUt < 65f -> EmfSeverity.NORMAL
        magnitudeUt < 100f -> EmfSeverity.ELEVATED
        magnitudeUt < 200f -> EmfSeverity.HIGH
        else -> EmfSeverity.VERY_HIGH
    }

    fun absoluteLabel(magnitudeUt: Float): String = when (absoluteSeverity(magnitudeUt)) {
        EmfSeverity.NORMAL -> "Normal (Earth ambient)"
        EmfSeverity.ELEVATED -> "Elevated field"
        EmfSeverity.HIGH -> "Strong field"
        EmfSeverity.VERY_HIGH -> "Very strong field"
    }

    fun variationSeverity(deltaUt: Float): EmfSeverity {
        val mag = abs(deltaUt)
        return when {
            mag < 2f -> EmfSeverity.NORMAL
            mag < 10f -> EmfSeverity.ELEVATED
            mag < 30f -> EmfSeverity.HIGH
            else -> EmfSeverity.VERY_HIGH
        }
    }

    fun variationLabel(deltaUt: Float): String = when (variationSeverity(deltaUt)) {
        EmfSeverity.NORMAL -> "Stable"
        EmfSeverity.ELEVATED -> "Mild variation"
        EmfSeverity.HIGH -> "Strong variation"
        EmfSeverity.VERY_HIGH -> "Large spike"
    }
}
