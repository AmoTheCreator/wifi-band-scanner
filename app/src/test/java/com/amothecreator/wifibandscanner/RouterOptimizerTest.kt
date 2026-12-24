package com.amothecreator.wifibandscanner

import com.amothecreator.wifibandscanner.wifi.AccessPoint
import com.amothecreator.wifibandscanner.wifi.ConnectedWifi
import com.amothecreator.wifibandscanner.wifi.OptimizationVerification
import com.amothecreator.wifibandscanner.wifi.RouterOptimizer
import com.amothecreator.wifibandscanner.wifi.VerificationStatus
import com.amothecreator.wifibandscanner.wifi.WifiBand
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RouterOptimizerTest {

    @Test
    fun `excludes own connected BSSID from interference calculation`() {
        val own = ap("AA:BB:CC:11:22:33", 2412, rssi = -35)
        val neighborOn6 = ap("11:22:33:44:55:66", 2437, rssi = -50)
        val neighborOn11 = ap("22:33:44:55:66:77", 2462, rssi = -55)
        val conn = connected("AA:BB:CC:11:22:33", 2412, rssi = -35)

        val plan = RouterOptimizer.buildPlan(
            accessPoints = listOf(own, neighborOn6, neighborOn11),
            band = WifiBand.GHZ_2_4,
            connectedWifi = conn,
        )!!

        assertTrue(plan.excludedOwnBssid)
        assertEquals(2, plan.neighborCount)
        assertEquals(1, plan.recommendedChannel)
        assertEquals(0, plan.recommendedRating.congestionPercent)
        assertTrue(plan.alreadyOptimal)
    }

    @Test
    fun `recommends cleaner channel and reports congestion drop`() {
        val own = ap("AA:BB:CC:11:22:33", 2412, rssi = -45)
        val loudNeighbor1 = ap("11:11:11:11:11:11", 2412, rssi = -42)
        val loudNeighbor2 = ap("22:22:22:22:22:22", 2437, rssi = -50)
        val conn = connected("AA:BB:CC:11:22:33", 2412, rssi = -45)

        val plan = RouterOptimizer.buildPlan(
            accessPoints = listOf(own, loudNeighbor1, loudNeighbor2),
            band = WifiBand.GHZ_2_4,
            connectedWifi = conn,
        )!!

        assertEquals(1, plan.currentChannel)
        assertEquals(11, plan.recommendedChannel)
        assertEquals(20, plan.recommendedWidthMhz)
        assertFalse(plan.alreadyOptimal)
        assertTrue(plan.congestionReductionPoints > 50)
        assertTrue(plan.summary.contains("Ch 1 → Ch 11"))
    }

    @Test
    fun `5 GHz DFS toggle unlocks empty DFS channels when non-DFS are crowded`() {
        val crowdedNonDfs = listOf(
            // Fill UNII-1 (36-48) and UNII-3 (149-165) with strong 80 MHz routers
            ap("01:00:00:00:00:01", 5180, rssi = -45, center = 5210, width = 80, band = WifiBand.GHZ_5),
            ap("02:00:00:00:00:02", 5745, rssi = -45, center = 5775, width = 80, band = WifiBand.GHZ_5),
            ap("03:00:00:00:00:03", 5825, rssi = -48, center = 5825, width = 20, band = WifiBand.GHZ_5),
        )

        val noDfs = RouterOptimizer.buildPlan(crowdedNonDfs, WifiBand.GHZ_5, includeDfs = false)!!
        assertFalse(noDfs.recommendedChannel in 52..144)

        val withDfs = RouterOptimizer.buildPlan(crowdedNonDfs, WifiBand.GHZ_5, includeDfs = true)!!
        assertTrue(withDfs.recommendedChannel in 52..144)
        assertEquals(0, withDfs.recommendedRating.congestionPercent)
    }

    @Test
    fun `recommends narrower 5 GHz width when strong adjacent neighbor overlaps 80 MHz block`() {
        val neighbor = ap("01:00:00:00:00:01", 5220, rssi = -55, center = 5220, width = 20, band = WifiBand.GHZ_5)
        // Ch 36 center = 5180; 80 MHz span covers 5140..5220 (wait: 5220 has low=5210 < 5220 -> overlaps!)
        assertEquals(40, RouterOptimizer.recommendWidthMhz(listOf(neighbor), WifiBand.GHZ_5, channel = 36))
        assertEquals(80, RouterOptimizer.recommendWidthMhz(emptyList(), WifiBand.GHZ_5, channel = 36))
        assertEquals(20, RouterOptimizer.recommendWidthMhz(emptyList(), WifiBand.GHZ_2_4, channel = 1))
    }

    @Test
    fun `vendor guides detect auto-managed routers and use detected gateway IP`() {
        val tpLink = RouterOptimizer.guideForVendor("TP-Link", "192.168.100.1")
        assertTrue(tpLink.allowsManualChannel)
        assertEquals("http://192.168.100.1", tpLink.defaultAdminUrl)
        assertEquals("TP-Link", tpLink.vendorName)

        val google = RouterOptimizer.guideForVendor("Google", "192.168.86.1")
        assertFalse(google.allowsManualChannel)
        assertNotNull(google.note)

        val eero = RouterOptimizer.guideForVendor("eero", null)
        assertFalse(eero.allowsManualChannel)

        val generic = RouterOptimizer.guideForVendor(null, null)
        assertEquals("Generic Router", generic.vendorName)
        assertEquals("http://192.168.1.1", generic.defaultAdminUrl)
    }

    @Test
    fun `verification accurately detects switched, unchanged, and other channel outcomes`() {
        val snap = OptimizationVerification(
            snapshotTimestampMillis = 1000L,
            band = WifiBand.GHZ_2_4,
            previousChannel = 1,
            previousWidthMhz = 20,
            previousCongestionPercent = 70,
            targetChannel = 11,
            targetCongestionPercent = 0,
        )

        val switched = RouterOptimizer.evaluateVerification(
            snapshot = snap,
            connectedWifi = connected("AA:BB", 2462, -45),
            accessPoints = listOf(ap("AA:BB", 2462, -45)),
        )
        assertEquals(VerificationStatus.SWITCHED_TO_TARGET, switched.status)
        assertTrue(switched.detail.contains("70% → 0%"))

        val unchanged = RouterOptimizer.evaluateVerification(
            snapshot = snap,
            connectedWifi = connected("AA:BB", 2412, -45),
            accessPoints = listOf(ap("AA:BB", 2412, -45)),
        )
        assertEquals(VerificationStatus.UNCHANGED, unchanged.status)

        val other = RouterOptimizer.evaluateVerification(
            snapshot = snap,
            connectedWifi = connected("AA:BB", 2437, -45),
            accessPoints = listOf(ap("AA:BB", 2437, -45)),
        )
        assertEquals(VerificationStatus.SWITCHED_OTHER, other.status)

        val disconnected = RouterOptimizer.evaluateVerification(
            snapshot = snap,
            connectedWifi = null,
            accessPoints = emptyList(),
        )
        assertEquals(VerificationStatus.DISCONNECTED, disconnected.status)
    }

    @Test
    fun `formats copyable settings cleanly`() {
        val plan = RouterOptimizer.buildPlan(emptyList(), WifiBand.GHZ_2_4)!!
        val text = RouterOptimizer.formatCopyableSettings(listOf(plan), "HomeNet", "192.168.1.1")
        assertTrue("HomeNet" in text)
        assertTrue("http://192.168.1.1" in text)
        assertTrue("2.4 GHz: Channel" in text)

        val custom = RouterOptimizer.formatCopyableSettings(listOf(plan), "HomeNet", "10.0.0.1", adminUrl = "10.0.0.3")
        assertTrue("http://10.0.0.3" in custom)
    }

    @Test
    fun `normalizes bare router IPs and preserves explicit schemes`() {
        assertEquals("http://10.0.0.3", RouterOptimizer.normalizeAdminUrl("10.0.0.3"))
        assertEquals("http://10.0.0.3:8080", RouterOptimizer.normalizeAdminUrl(" 10.0.0.3:8080 "))
        assertEquals("https://10.0.0.3", RouterOptimizer.normalizeAdminUrl("https://10.0.0.3"))
        assertEquals("http://router.asus.com", RouterOptimizer.normalizeAdminUrl("http://router.asus.com"))
        assertEquals(null, RouterOptimizer.normalizeAdminUrl("   "))
    }

    @Test
    fun `converts little-endian Android DhcpInfo gateway int to dotted IPv4`() {
        // 10.0.0.3 in Android little-endian int: 10 | (0 << 8) | (0 << 16) | (3 << 24)
        val packed = 10 or (0 shl 8) or (0 shl 16) or (3 shl 24)
        assertEquals("10.0.0.3", com.amothecreator.wifibandscanner.wifi.intToIpv4(packed))
        assertEquals(null, com.amothecreator.wifibandscanner.wifi.intToIpv4(0))
        assertTrue(com.amothecreator.wifibandscanner.wifi.isValidLanIpv4("10.0.0.3"))
        assertFalse(com.amothecreator.wifibandscanner.wifi.isValidLanIpv4("0.0.0.0"))
        assertFalse(com.amothecreator.wifibandscanner.wifi.isValidLanIpv4("127.0.0.1"))
    }

    private fun ap(
        bssid: String,
        freq: Int,
        rssi: Int,
        center: Int = freq,
        width: Int = 20,
        band: WifiBand = WifiBand.GHZ_2_4,
    ) = AccessPoint(
        ssid = "Net-$bssid",
        bssid = bssid,
        frequencyMhz = freq,
        centerFrequencyMhz = center,
        channelWidthMhz = width,
        rssiDbm = rssi,
        band = band,
        wifiStandard = "Wi-Fi 6",
        security = "WPA3",
    )

    private fun connected(bssid: String, freq: Int, rssi: Int) = ConnectedWifi(
        ssid = "MyRouter",
        bssid = bssid,
        rssiDbm = rssi,
        frequencyMhz = freq,
        linkSpeedMbps = 300,
        txLinkSpeedMbps = 300,
        rxLinkSpeedMbps = 300,
        ipv4Address = "192.168.1.42",
        gatewayIp = "192.168.1.1",
    )
}
