package com.amothecreator.wifibandscanner.wifi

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
