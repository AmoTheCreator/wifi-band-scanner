package com.amothecreator.wifibandscanner

import com.amothecreator.wifibandscanner.emf.EmfAnalyzer
import com.amothecreator.wifibandscanner.emf.EmfReading
import com.amothecreator.wifibandscanner.emf.EmfSample
import com.amothecreator.wifibandscanner.emf.EmfSeverity
import com.amothecreator.wifibandscanner.ui.formatRelativeTime
import com.amothecreator.wifibandscanner.wifi.AccessPoint
import com.amothecreator.wifibandscanner.wifi.SignalHistory
import com.amothecreator.wifibandscanner.wifi.WifiBand
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SignalAndEmfTest {

    @Test
    fun `signal history appends points and prunes outside window`() {
        val ap1 = sampleAp("aa:bb", -50)
        val ap2 = sampleAp("cc:dd", -70)

        var history = SignalHistory.record(emptyMap(), listOf(ap1, ap2), nowMillis = 10_000L, windowMs = 60_000L)
        assertEquals(2, history.size)
        assertEquals(1, history["aa:bb"]!!.samples.size)

        history = SignalHistory.record(history, listOf(ap1.copy(rssiDbm = -55)), nowMillis = 40_000L, windowMs = 60_000L)
        assertEquals(2, history["aa:bb"]!!.samples.size)
        assertEquals(-55, history["aa:bb"]!!.samples.last().rssiDbm)
        // ap2 is still within the 60s window
        assertEquals(1, history["cc:dd"]!!.samples.size)

        // Advance past ap2's window; ap2 should be pruned, ap1 keeps its recent point
        history = SignalHistory.record(history, listOf(ap1.copy(rssiDbm = -60)), nowMillis = 80_000L, windowMs = 60_000L)
        assertTrue("cc:dd" !in history)
        assertEquals(2, history["aa:bb"]!!.samples.size)
        assertEquals(listOf(-55, -60), history["aa:bb"]!!.samples.map { it.rssiDbm })
    }

    @Test
    fun `relative time labels format cleanly`() {
        assertEquals("Now", formatRelativeTime(0))
        assertEquals("-30s", formatRelativeTime(30))
        assertEquals("-2m", formatRelativeTime(120))
        assertEquals("-2m30s", formatRelativeTime(150))
    }

    @Test
    fun `emf magnitude and deltas compute accurately`() {
        val base = EmfReading(1000L, x = 3f, y = 4f, z = 0f)
        assertEquals(5f, base.magnitude, 0.001f)

        val shifted = EmfReading(2000L, x = 6f, y = 8f, z = 0f)
        assertEquals(10f, shifted.magnitude, 0.001f)
        assertEquals(5f, EmfAnalyzer.deltaMagnitude(shifted, base), 0.001f)
        assertEquals(5f, EmfAnalyzer.vectorDelta(shifted, base), 0.001f)

        // Pure rotation: magnitude delta is 0, but vector delta is non-zero
        val rotated = EmfReading(3000L, x = -3f, y = -4f, z = 0f)
        assertEquals(0f, EmfAnalyzer.deltaMagnitude(rotated, base), 0.001f)
        assertEquals(10f, EmfAnalyzer.vectorDelta(rotated, base), 0.001f)
    }

    @Test
    fun `emf peak to peak measures recent fluctuation`() {
        val samples = listOf(
            EmfSample(1_000L, absoluteUt = 100f, deltaMagnitudeUt = 0f, vectorDeltaUt = 0f, fluctuationUt = 0f),
            EmfSample(3_000L, absoluteUt = 40f, deltaMagnitudeUt = 0f, vectorDeltaUt = 0f, fluctuationUt = 0f),
            EmfSample(3_500L, absoluteUt = 52f, deltaMagnitudeUt = 0f, vectorDeltaUt = 0f, fluctuationUt = 0f),
            EmfSample(4_000L, absoluteUt = 44f, deltaMagnitudeUt = 0f, vectorDeltaUt = 0f, fluctuationUt = 0f),
        )
        // Window of 1500ms at t=4000ms covers t=2500..4000 -> min=40, max=52 -> 12 µT
        assertEquals(12f, EmfAnalyzer.peakToPeak(samples, nowMillis = 4_000L, windowMs = 1_500L), 0.001f)
    }

    @Test
    fun `emf severity buckets classify absolute and variation readings`() {
        assertEquals(EmfSeverity.NORMAL, EmfAnalyzer.absoluteSeverity(45f))
        assertEquals(EmfSeverity.ELEVATED, EmfAnalyzer.absoluteSeverity(80f))
        assertEquals(EmfSeverity.HIGH, EmfAnalyzer.absoluteSeverity(150f))
        assertEquals(EmfSeverity.VERY_HIGH, EmfAnalyzer.absoluteSeverity(250f))

        assertEquals(EmfSeverity.NORMAL, EmfAnalyzer.variationSeverity(-1.2f))
        assertEquals(EmfSeverity.ELEVATED, EmfAnalyzer.variationSeverity(5.5f))
        assertEquals(EmfSeverity.HIGH, EmfAnalyzer.variationSeverity(-18f))
        assertEquals(EmfSeverity.VERY_HIGH, EmfAnalyzer.variationSeverity(40f))
    }

    private fun sampleAp(bssid: String, rssi: Int) = AccessPoint(
        ssid = "TestNet",
        bssid = bssid,
        frequencyMhz = 2437,
        centerFrequencyMhz = 2437,
        channelWidthMhz = 20,
        rssiDbm = rssi,
        band = WifiBand.GHZ_2_4,
        wifiStandard = "Wi-Fi 6",
        security = "WPA3",
    )
}
