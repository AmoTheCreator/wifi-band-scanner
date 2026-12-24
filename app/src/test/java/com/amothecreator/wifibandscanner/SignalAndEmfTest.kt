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

    @Test
    fun `emf unit conversion, rms ripple, and geiger math`() {
        assertEquals(450f, com.amothecreator.wifibandscanner.emf.EmfUnit.MILLIGAUSS.fromUt(45f), 0.001f)
        assertEquals(45f, com.amothecreator.wifibandscanner.emf.EmfUnit.MICROTESLA.fromUt(45f), 0.001f)

        val oscillating = listOf(
            EmfSample(3_000L, absoluteUt = 40f, deltaMagnitudeUt = 0f, vectorDeltaUt = 0f, fluctuationUt = 0f),
            EmfSample(3_500L, absoluteUt = 60f, deltaMagnitudeUt = 0f, vectorDeltaUt = 0f, fluctuationUt = 0f),
        )
        assertEquals(10f, EmfAnalyzer.rmsRipple(oscillating, nowMillis = 4_000L), 0.001f)

        org.junit.Assert.assertNull(EmfAnalyzer.geigerIntensity(70f, thresholdUt = 90f, spanUt = 100f))
        val mid = EmfAnalyzer.geigerIntensity(140f, thresholdUt = 90f, spanUt = 100f)!!
        assertEquals(0.5f, mid, 0.001f)
        assertTrue(EmfAnalyzer.geigerIntervalMs(1f) < EmfAnalyzer.geigerIntervalMs(0f))
    }

    @Test
    fun `csv exporter formats wifi and emf snapshots safely`() {
        val ap = sampleAp("f4:f5:d8:00:00:01", -52).copy(ssid = "Home, \"5G\"")
        val wifiCsv = com.amothecreator.wifibandscanner.export.ScanExporter.wifiToCsv(listOf(ap))
        assertTrue(wifiCsv.startsWith("SSID,BSSID,Vendor"))
        assertTrue("\"Home, \"\"5G\"\"\"" in wifiCsv)
        assertTrue("Google" in wifiCsv)

        val emfCsv = com.amothecreator.wifibandscanner.export.ScanExporter.emfToCsv(
            listOf(EmfSample(1234L, 48.5f, 3.5f, 4.0f, 1.2f)),
        )
        assertTrue(emfCsv.startsWith("TimestampMs,AbsoluteUt,AbsoluteMg"))
        assertTrue("485.00" in emfCsv)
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
