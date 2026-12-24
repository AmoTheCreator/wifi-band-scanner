package com.amothecreator.wifibandscanner.wifi

/** Wi-Fi bands supported by the scanner (Pixel 9 Pro supports tri-band 2.4 / 5 / 6 GHz). */
enum class WifiBand(val label: String) {
    GHZ_2_4("2.4 GHz"),
    GHZ_5("5 GHz"),
    GHZ_6("6 GHz"),
}

/** Pure helpers for converting between Wi-Fi frequencies and channel numbers. */
object WifiChannels {

    fun bandOf(frequencyMhz: Int): WifiBand? = when (frequencyMhz) {
        in 2400..2500 -> WifiBand.GHZ_2_4
        in 4900..5900 -> WifiBand.GHZ_5
        in 5925..7125 -> WifiBand.GHZ_6
        else -> null
    }

    /** Converts a primary frequency (MHz) to its IEEE channel number, or -1 if unknown. */
    fun frequencyToChannel(frequencyMhz: Int): Int = when {
        frequencyMhz == 2484 -> 14
        frequencyMhz in 2412..2472 -> (frequencyMhz - 2407) / 5
        frequencyMhz in 4910..4980 -> (frequencyMhz - 4000) / 5
        frequencyMhz in 5000..5900 -> (frequencyMhz - 5000) / 5
        frequencyMhz == 5935 -> 2
        frequencyMhz in 5955..7115 -> (frequencyMhz - 5950) / 5
        else -> -1
    }

    /** Converts a channel number back to its centre frequency in MHz. */
    fun channelToFrequency(channel: Int, band: WifiBand): Int = when (band) {
        WifiBand.GHZ_2_4 -> if (channel == 14) 2484 else 2407 + channel * 5
        WifiBand.GHZ_5 -> 5000 + channel * 5
        WifiBand.GHZ_6 -> if (channel == 2) 5935 else 5950 + channel * 5
    }

    /** Channel numbers that are labelled on the graph's x-axis. */
    fun axisChannels(band: WifiBand): List<Int> = when (band) {
        WifiBand.GHZ_2_4 -> (1..14).toList()
        WifiBand.GHZ_5 -> (36..64 step 4) + (100..144 step 4) + (149..177 step 4)
        // 6 GHz Preferred Scanning Channels (PSC), spaced 80 MHz apart.
        WifiBand.GHZ_6 -> (5..229 step 16).toList()
    }

    /** Candidate primary channels used when recommending the least crowded channel. */
    fun candidateChannels(band: WifiBand): List<Int> = candidateChannels(band, includeDfs = false)

    /** Candidate primary channels, optionally including 5 GHz DFS channels (52–144). */
    fun candidateChannels(band: WifiBand, includeDfs: Boolean): List<Int> = when (band) {
        // Only 1, 6 and 11 are non-overlapping in North America.
        WifiBand.GHZ_2_4 -> listOf(1, 6, 11)
        WifiBand.GHZ_5 -> if (includeDfs) {
            (36..64 step 4) + (100..144 step 4) + (149..165 step 4)
        } else {
            (36..48 step 4) + (149..165 step 4)
        }
        WifiBand.GHZ_6 -> (5..229 step 16).toList()
    }

    /** Channels evaluated on the Channel Ratings page. */
    fun ratingChannels(band: WifiBand): List<Int> = when (band) {
        WifiBand.GHZ_2_4 -> (1..13).toList()
        WifiBand.GHZ_5 -> (36..64 step 4) + (100..144 step 4) + (149..165 step 4)
        WifiBand.GHZ_6 -> (5..229 step 16).toList()
    }

    /** Whether a channel is a DFS radar-shared channel on 5 GHz. */
    fun isDfsChannel(channel: Int, band: WifiBand): Boolean =
        band == WifiBand.GHZ_5 && channel in 52..144
}
