package com.amothecreator.wifibandscanner.wifi

/** Wi-Fi bands supported by the scanner. */
enum class WifiBand(val label: String) {
    GHZ_2_4("2.4 GHz"),
    GHZ_5("5 GHz"),
}

/** Pure helpers for converting between Wi-Fi frequencies and channel numbers. */
object WifiChannels {

    fun bandOf(frequencyMhz: Int): WifiBand? = when (frequencyMhz) {
        in 2400..2500 -> WifiBand.GHZ_2_4
        in 4900..5900 -> WifiBand.GHZ_5
        else -> null // 6 GHz and others are ignored for now.
    }

    /** Converts a primary frequency (MHz) to its IEEE channel number, or -1 if unknown. */
    fun frequencyToChannel(frequencyMhz: Int): Int = when {
        frequencyMhz == 2484 -> 14
        frequencyMhz in 2412..2472 -> (frequencyMhz - 2407) / 5
        frequencyMhz in 4910..4980 -> (frequencyMhz - 4000) / 5
        frequencyMhz in 5000..5900 -> (frequencyMhz - 5000) / 5
        else -> -1
    }

    /** Converts a channel number back to its centre frequency in MHz. */
    fun channelToFrequency(channel: Int, band: WifiBand): Int = when (band) {
        WifiBand.GHZ_2_4 -> if (channel == 14) 2484 else 2407 + channel * 5
        WifiBand.GHZ_5 -> 5000 + channel * 5
    }

    /** Channel numbers that are labelled on the graph's x-axis. */
    fun axisChannels(band: WifiBand): List<Int> = when (band) {
        WifiBand.GHZ_2_4 -> (1..14).toList()
        WifiBand.GHZ_5 -> (36..64 step 4) + (100..144 step 4) + (149..177 step 4)
    }

    /** Candidate primary channels used when recommending the least crowded channel. */
    fun candidateChannels(band: WifiBand): List<Int> = when (band) {
        // Only 1, 6 and 11 are non-overlapping in North America.
        WifiBand.GHZ_2_4 -> listOf(1, 6, 11)
        WifiBand.GHZ_5 -> (36..48 step 4) + (149..165 step 4)
    }
}
