package com.amothecreator.wifibandscanner

import com.amothecreator.wifibandscanner.ui.FrequencyAxis
import com.amothecreator.wifibandscanner.wifi.AccessPoint
import com.amothecreator.wifibandscanner.wifi.SignalQuality
import com.amothecreator.wifibandscanner.wifi.WifiBand
import com.amothecreator.wifibandscanner.wifi.WifiChannels
import com.amothecreator.wifibandscanner.wifi.recommendChannel
import com.amothecreator.wifibandscanner.wifi.securityLabel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WifiChannelsTest {

    @Test
    fun `2_4 GHz frequencies map to channels`() {
        assertEquals(1, WifiChannels.frequencyToChannel(2412))
        assertEquals(6, WifiChannels.frequencyToChannel(2437))
        assertEquals(11, WifiChannels.frequencyToChannel(2462))
        assertEquals(13, WifiChannels.frequencyToChannel(2472))
        assertEquals(14, WifiChannels.frequencyToChannel(2484))
    }

    @Test
    fun `5 GHz frequencies map to channels`() {
        assertEquals(36, WifiChannels.frequencyToChannel(5180))
        assertEquals(64, WifiChannels.frequencyToChannel(5320))
        assertEquals(100, WifiChannels.frequencyToChannel(5500))
        assertEquals(149, WifiChannels.frequencyToChannel(5745))
        assertEquals(165, WifiChannels.frequencyToChannel(5825))
    }

    @Test
    fun `channel to frequency round trips`() {
        for (band in WifiBand.entries) {
            for (channel in WifiChannels.axisChannels(band)) {
                val freq = WifiChannels.channelToFrequency(channel, band)
                assertEquals(channel, WifiChannels.frequencyToChannel(freq))
                assertEquals(band, WifiChannels.bandOf(freq))
            }
        }
    }

    @Test
    fun `6 GHz frequencies map to channels and out-of-band returns null`() {
        assertEquals(WifiBand.GHZ_6, WifiChannels.bandOf(5955))
        assertEquals(1, WifiChannels.frequencyToChannel(5955))
        assertEquals(5, WifiChannels.frequencyToChannel(5975))
        assertEquals(37, WifiChannels.frequencyToChannel(6135))
        assertEquals(233, WifiChannels.frequencyToChannel(7115))
        assertEquals(2, WifiChannels.frequencyToChannel(5935))
        assertNull(WifiChannels.bandOf(900))
        assertNull(WifiChannels.bandOf(7500))
    }

    @Test
    fun `signal quality buckets`() {
        assertEquals(SignalQuality.EXCELLENT, SignalQuality.from(-45))
        assertEquals(SignalQuality.GOOD, SignalQuality.from(-58))
        assertEquals(SignalQuality.FAIR, SignalQuality.from(-70))
        assertEquals(SignalQuality.WEAK, SignalQuality.from(-85))
    }

    @Test
    fun `security labels`() {
        assertEquals("WPA3", securityLabel("[RSN-SAE-CCMP][ESS]"))
        assertEquals("WPA2", securityLabel("[WPA2-PSK-CCMP][ESS]"))
        assertEquals("Open", securityLabel("[ESS]"))
    }

    @Test
    fun `recommends the emptiest non-overlapping 2_4 GHz channel`() {
        val aps = listOf(
            ap("a", 2412, rssi = -40),
            ap("b", 2437, rssi = -50),
            ap("c", 2462, rssi = -85),
        )
        assertEquals(11, recommendChannel(aps, WifiBand.GHZ_2_4))
    }

    @Test
    fun `channel ratings score clear channels 5 stars and crowded channels lower`() {
        val aps = listOf(
            ap("a", 2412, rssi = -38),
            ap("b", 2412, rssi = -45),
        )
        val ratings = com.amothecreator.wifibandscanner.wifi.rateChannels(aps, WifiBand.GHZ_2_4)
        val ch1 = ratings.first { it.channel == 1 }
        val ch11 = ratings.first { it.channel == 11 }
        assertEquals(2, ch1.coChannelCount)
        assertTrue(ch1.stars <= 2)
        assertEquals(0, ch11.overlappingCount)
        assertEquals(5, ch11.stars)
    }

    @Test
    fun `FSPL distance increases monotonically as signal weakens`() {
        val near = com.amothecreator.wifibandscanner.wifi.estimateDistanceMeters(-45, 2437)
        val mid = com.amothecreator.wifibandscanner.wifi.estimateDistanceMeters(-65, 2437)
        val far = com.amothecreator.wifibandscanner.wifi.estimateDistanceMeters(-85, 2437)
        assertTrue(near < mid)
        assertTrue(mid < far)
    }

    @Test
    fun `OUI lookup resolves known vendors and randomized MACs`() {
        assertEquals("Google", com.amothecreator.wifibandscanner.wifi.OuiLookup.vendorOf("f4:f5:d8:11:22:33"))
        assertEquals("Ubiquiti", com.amothecreator.wifibandscanner.wifi.OuiLookup.vendorOf("78:8A:20:AA:BB:CC"))
        assertEquals(
            "Virtual / Randomized MAC",
            com.amothecreator.wifibandscanner.wifi.OuiLookup.vendorOf("02:11:22:33:44:55"),
        )
    }

    @Test
    fun `bonded 80 MHz channel spans its full width`() {
        val wide = ap("w", 5180, rssi = -60, center = 5210, width = 80, band = WifiBand.GHZ_5)
        assertEquals(5170, wide.lowFrequencyMhz)
        assertEquals(5250, wide.highFrequencyMhz)
        assertEquals(36, wide.channel)
    }

    @Test
    fun `frequency axis collapses the 5 GHz gap and spans 6 GHz`() {
        val axis5 = FrequencyAxis.forBand(WifiBand.GHZ_5)
        val ch64 = axis5.fractionOf(5320f)
        val ch100 = axis5.fractionOf(5500f)
        assertTrue(ch64 < ch100)
        // Without collapsing, the 180 MHz between ch 64 and ch 100 would be ~30% of the axis.
        assertTrue(ch100 - ch64 < 0.1f)
        assertEquals(0f, axis5.fractionOf(5000f))
        assertEquals(1f, axis5.fractionOf(6000f))

        val axis6 = FrequencyAxis.forBand(WifiBand.GHZ_6)
        assertTrue(axis6.fractionOf(5975f) < axis6.fractionOf(6535f))
        assertTrue(axis6.fractionOf(6535f) < axis6.fractionOf(7095f))
    }

    private fun ap(
        bssid: String,
        freq: Int,
        rssi: Int,
        center: Int = freq,
        width: Int = 20,
        band: WifiBand = WifiBand.GHZ_2_4,
    ) = AccessPoint(
        ssid = bssid,
        bssid = bssid,
        frequencyMhz = freq,
        centerFrequencyMhz = center,
        channelWidthMhz = width,
        rssiDbm = rssi,
        band = band,
        wifiStandard = null,
        security = "WPA2",
    )
}
