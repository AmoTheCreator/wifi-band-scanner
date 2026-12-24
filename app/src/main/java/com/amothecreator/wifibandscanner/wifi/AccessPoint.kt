package com.amothecreator.wifibandscanner.wifi

import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.pow

/** A single router / access point seen in a scan. */
data class AccessPoint(
    val ssid: String,
    val bssid: String,
    /** Primary 20 MHz channel frequency. */
    val frequencyMhz: Int,
    /** Centre of the full (possibly bonded) channel, e.g. the middle of an 80 MHz block. */
    val centerFrequencyMhz: Int,
    val channelWidthMhz: Int,
    val rssiDbm: Int,
    val band: WifiBand,
    val wifiStandard: String?,
    val security: String,
) {
    val channel: Int get() = WifiChannels.frequencyToChannel(frequencyMhz)
    val lowFrequencyMhz: Int get() = centerFrequencyMhz - channelWidthMhz / 2
    val highFrequencyMhz: Int get() = centerFrequencyMhz + channelWidthMhz / 2

    val signalQuality: SignalQuality get() = SignalQuality.from(rssiDbm)
    val vendor: String? get() = OuiLookup.vendorOf(bssid)
    val estimatedDistanceMeters: Double get() = estimateDistanceMeters(rssiDbm, frequencyMhz)

    fun overlaps(lowMhz: Int, highMhz: Int): Boolean =
        lowFrequencyMhz < highMhz && highFrequencyMhz > lowMhz
}

enum class SignalQuality(val label: String) {
    EXCELLENT("Excellent"),
    GOOD("Good"),
    FAIR("Fair"),
    WEAK("Weak");

    companion object {
        fun from(rssiDbm: Int): SignalQuality = when {
            rssiDbm >= -50 -> EXCELLENT
            rssiDbm >= -60 -> GOOD
            rssiDbm >= -70 -> FAIR
            else -> WEAK
        }
    }
}

/**
 * Rough line-of-sight distance estimate in metres using Free-Space Path Loss (FSPL),
 * assuming a typical ~0 dBm effective reference offset at 1 m.
 * Walls and furniture attenuate signal significantly, so treat this as approximate.
 */
fun estimateDistanceMeters(rssiDbm: Int, frequencyMhz: Int): Double {
    if (frequencyMhz <= 0) return 0.0
    val exp = (27.55 - (20.0 * log10(frequencyMhz.toDouble())) + abs(rssiDbm.toDouble())) / 20.0
    return 10.0.pow(exp).coerceIn(0.2, 200.0)
}

/**
 * Picks the candidate channel with the least interference, weighting each overlapping
 * access point by its received power (in milliwatts) so strong neighbours count more.
 */
fun recommendChannel(accessPoints: List<AccessPoint>, band: WifiBand): Int? {
    val candidates = WifiChannels.candidateChannels(band)
    if (candidates.isEmpty()) return null
    return candidates.minByOrNull { channel ->
        val center = WifiChannels.channelToFrequency(channel, band)
        accessPoints
            .filter { it.band == band && it.overlaps(center - 10, center + 10) }
            .sumOf { 10.0.pow(it.rssiDbm / 10.0) }
    }
}

/** Congestion / quality rating for a single Wi-Fi channel. */
data class ChannelRating(
    val channel: Int,
    val frequencyMhz: Int,
    val band: WifiBand,
    val coChannelCount: Int,
    val overlappingCount: Int,
    val strongestInterfererDbm: Int?,
    /** 0 (completely free) to 100 (heavily congested). */
    val congestionPercent: Int,
    /** 1 (worst) to 5 (best) star rating. */
    val stars: Int,
    val isPreferred: Boolean,
    val isDfs: Boolean,
    val isRecommended: Boolean,
)

/** Evaluates every channel on [band] for congestion and star rating. */
fun rateChannels(accessPoints: List<AccessPoint>, band: WifiBand): List<ChannelRating> {
    val channels = WifiChannels.ratingChannels(band)
    val preferred = WifiChannels.candidateChannels(band).toSet()
    val recommended = recommendChannel(accessPoints, band)
    val bandAps = accessPoints.filter { it.band == band }

    return channels.map { ch ->
        val center = WifiChannels.channelToFrequency(ch, band)
        val overlapping = bandAps.filter { it.overlaps(center - 10, center + 10) }
        val coChannel = overlapping.count { it.channel == ch }
        val strongest = overlapping.maxOfOrNull { it.rssiDbm }

        // Sum received power in mW across overlapping routers and map to a 0..100% congestion score.
        val totalPowerMw = overlapping.sumOf { 10.0.pow(it.rssiDbm / 10.0) }
        val congestion = if (totalPowerMw <= 0.0) {
            0
        } else {
            val totalDbm = 10.0 * log10(totalPowerMw)
            // -95 dBm -> ~0%, -35 dBm -> 100%
            (((totalDbm + 95.0) / 60.0) * 100.0).toInt().coerceIn(5, 100)
        }

        // Non-preferred 2.4 GHz channels (not 1/6/11) get a small penalty if overlapping exists.
        val nonPreferredPenalty = if (band == WifiBand.GHZ_2_4 && ch !in preferred && overlapping.isNotEmpty()) 1 else 0
        val baseStars = when {
            congestion <= 10 -> 5
            congestion <= 30 -> 4
            congestion <= 55 -> 3
            congestion <= 78 -> 2
            else -> 1
        }
        val stars = (baseStars - nonPreferredPenalty).coerceIn(1, 5)

        ChannelRating(
            channel = ch,
            frequencyMhz = center,
            band = band,
            coChannelCount = coChannel,
            overlappingCount = overlapping.size,
            strongestInterfererDbm = strongest,
            congestionPercent = congestion,
            stars = stars,
            isPreferred = ch in preferred,
            isDfs = WifiChannels.isDfsChannel(ch, band),
            isRecommended = ch == recommended,
        )
    }
}
