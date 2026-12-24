package com.amothecreator.wifibandscanner.wifi

import kotlin.math.log10
import kotlin.math.pow

/** Actionable channel optimization plan for one Wi-Fi band. */
data class ChannelOptimizationPlan(
    val band: WifiBand,
    /** Currently active primary channel for the connected router on this band, if any. */
    val currentChannel: Int?,
    val currentWidthMhz: Int?,
    /** Interference rating of [currentChannel], excluding the connected router itself. */
    val currentRating: ChannelRating?,
    val recommendedChannel: Int,
    val recommendedWidthMhz: Int,
    /** Interference rating of [recommendedChannel], excluding the connected router itself. */
    val recommendedRating: ChannelRating,
    val excludedOwnBssid: Boolean,
    val neighborCount: Int,
    val alreadyOptimal: Boolean,
    val congestionReductionPoints: Int,
    val summary: String,
)

/** Snapshot saved before the user changes their router channel so we can verify after rescan. */
data class OptimizationVerification(
    val snapshotTimestampMillis: Long,
    val band: WifiBand,
    val previousChannel: Int,
    val previousWidthMhz: Int?,
    val previousCongestionPercent: Int,
    val targetChannel: Int,
    val targetCongestionPercent: Int,
)

enum class VerificationStatus {
    SWITCHED_TO_TARGET,
    SWITCHED_OTHER,
    UNCHANGED,
    DISCONNECTED,
}

data class VerificationResult(
    val status: VerificationStatus,
    val currentChannel: Int?,
    val currentCongestionPercent: Int?,
    val headline: String,
    val detail: String,
)

/** Brand-specific instructions for changing a router's Wi-Fi channel. */
data class RouterGuide(
    val vendorName: String,
    val defaultAdminUrl: String?,
    val allowsManualChannel: Boolean,
    val steps: List<String>,
    val note: String? = null,
)

/**
 * Pure helper that builds least-interference router channel plans, smart channel width
 * recommendations, before/after verification checks, and vendor-specific admin guides.
 */
object RouterOptimizer {

    val GUIDE_BRANDS: List<String> = listOf(
        "Auto",
        "TP-Link",
        "ASUS",
        "Netgear",
        "Linksys",
        "Ubiquiti",
        "Google",
        "eero",
        "ARRIS",
        "D-Link",
        "MikroTik",
        "Huawei",
        "ZTE",
        "Xiaomi",
        "Generic",
    )

    fun buildPlan(
        accessPoints: List<AccessPoint>,
        band: WifiBand,
        connectedWifi: ConnectedWifi? = null,
        includeDfs: Boolean = false,
    ): ChannelOptimizationPlan? {
        val candidates = WifiChannels.candidateChannels(band, includeDfs)
        if (candidates.isEmpty()) return null

        val connectedOnBand = connectedWifi?.takeIf { it.band == band }
        val ownBssid = connectedOnBand?.bssid?.takeIf { it.isNotBlank() }

        // Exclude the user's connected AP so we measure external interference, not self-signal.
        val neighbors = accessPoints.filter { ap ->
            ap.band == band && (ownBssid == null || !ap.bssid.equals(ownBssid, ignoreCase = true))
        }
        val ownAp = ownBssid?.let { id ->
            accessPoints.firstOrNull { it.bssid.equals(id, ignoreCase = true) }
        }
        val excludedOwn = ownAp != null

        val ratingsByChannel = rateChannels(neighbors, band).associateBy { it.channel }

        // Rank candidate channels by total overlapping power in mW (prefer non-DFS on ties).
        val bestChannel = candidates.minWithOrNull(
            compareBy<Int> { ch -> interferencePowerMw(neighbors, band, ch) }
                .thenBy { ch -> WifiChannels.isDfsChannel(ch, band) }
                .thenBy { ch -> ch },
        ) ?: return null

        val bestRating = (ratingsByChannel[bestChannel] ?: scoreSingleChannel(neighbors, band, bestChannel))
            .copy(isRecommended = true)
        val bestWidth = recommendWidthMhz(neighbors, band, bestChannel)

        val currentCh = connectedOnBand?.channel?.takeIf { it > 0 }
        val currentWidth = ownAp?.channelWidthMhz
        val currentRating = currentCh?.let { ch ->
            (ratingsByChannel[ch] ?: scoreSingleChannel(neighbors, band, ch))
                .copy(isRecommended = ch == bestChannel)
        }

        val reduction = if (currentRating != null) {
            (currentRating.congestionPercent - bestRating.congestionPercent).coerceAtLeast(0)
        } else {
            0
        }

        // Consider current channel already optimal if it's the best pick or within 3% congestion
        // and not using an overly wide 2.4 GHz channel in a crowded area.
        val widthNeedsTightening = band == WifiBand.GHZ_2_4 &&
            currentWidth != null &&
            currentWidth > 20 &&
            neighbors.isNotEmpty()
        val alreadyOptimal = currentCh != null &&
            currentRating != null &&
            !widthNeedsTightening &&
            (currentCh == bestChannel ||
                (currentRating.congestionPercent <= bestRating.congestionPercent + 3 &&
                    currentRating.stars >= bestRating.stars &&
                    (band != WifiBand.GHZ_2_4 || currentCh in WifiChannels.candidateChannels(band))))

        val summary = when {
            alreadyOptimal ->
                "Already optimal on Ch $currentCh (${currentRating!!.congestionPercent}% interference)."
            currentCh != null && currentCh == bestChannel && widthNeedsTightening ->
                "Stay on Ch $currentCh, narrow width $currentWidth → $bestWidth MHz to cut overlap."
            currentCh != null && reduction > 0 ->
                "Switch Ch $currentCh → Ch $bestChannel ($bestWidth MHz) · drops interference ${currentRating!!.congestionPercent}% → ${bestRating.congestionPercent}%."
            currentCh != null ->
                "Switch Ch $currentCh → Ch $bestChannel ($bestWidth MHz) for cleaner non-overlapping spacing."
            else ->
                "Best channel on ${band.label}: Ch $bestChannel ($bestWidth MHz · ${bestRating.congestionPercent}% interference)."
        }

        return ChannelOptimizationPlan(
            band = band,
            currentChannel = currentCh,
            currentWidthMhz = currentWidth,
            currentRating = currentRating,
            recommendedChannel = bestChannel,
            recommendedWidthMhz = bestWidth,
            recommendedRating = bestRating,
            excludedOwnBssid = excludedOwn,
            neighborCount = neighbors.size,
            alreadyOptimal = alreadyOptimal,
            congestionReductionPoints = reduction,
            summary = summary,
        )
    }

    /** Recommends an optimal channel width based on surrounding interference. */
    fun recommendWidthMhz(neighbors: List<AccessPoint>, band: WifiBand, channel: Int): Int {
        val center = WifiChannels.channelToFrequency(channel, band)
        return when (band) {
            // 20 MHz is best practice on 2.4 GHz so channels 1, 6, and 11 don't collide.
            WifiBand.GHZ_2_4 -> 20
            WifiBand.GHZ_5 -> {
                // Drop from 80 MHz to 40 MHz if strong neighbors sit anywhere in the 80 MHz span.
                val hasStrong80Overlap = neighbors.any { ap ->
                    ap.overlaps(center - 40, center + 40) && ap.rssiDbm >= -70
                }
                if (hasStrong80Overlap) 40 else 80
            }
            WifiBand.GHZ_6 -> {
                val hasStrong160Overlap = neighbors.any { ap ->
                    ap.overlaps(center - 80, center + 80) && ap.rssiDbm >= -70
                }
                if (hasStrong160Overlap) 80 else 160
            }
        }
    }

    /** Evaluates live scan state after the user applied a change in their router UI. */
    fun evaluateVerification(
        snapshot: OptimizationVerification,
        connectedWifi: ConnectedWifi?,
        accessPoints: List<AccessPoint>,
    ): VerificationResult {
        val connectedOnBand = connectedWifi?.takeIf { it.band == snapshot.band }
            ?: return VerificationResult(
                status = VerificationStatus.DISCONNECTED,
                currentChannel = null,
                currentCongestionPercent = null,
                headline = "Not connected to ${snapshot.band.label}",
                detail = "Wait a few seconds for your router radio to finish restarting, then tap Rescan.",
            )

        val ownBssid = connectedOnBand.bssid.takeIf { it.isNotBlank() }
        val neighbors = accessPoints.filter { ap ->
            ap.band == snapshot.band && (ownBssid == null || !ap.bssid.equals(ownBssid, ignoreCase = true))
        }
        val currentCh = connectedOnBand.channel
        val currentCongestion = scoreSingleChannel(neighbors, snapshot.band, currentCh).congestionPercent

        return when (currentCh) {
            snapshot.targetChannel -> {
                val drop = snapshot.previousCongestionPercent - currentCongestion
                val changeText = when {
                    drop > 0 -> "Interference dropped by $drop points (${snapshot.previousCongestionPercent}% → $currentCongestion%)."
                    drop < 0 -> "Current interference is $currentCongestion% (was ${snapshot.previousCongestionPercent}%)."
                    else -> "Interference is $currentCongestion%."
                }
                VerificationResult(
                    status = VerificationStatus.SWITCHED_TO_TARGET,
                    currentChannel = currentCh,
                    currentCongestionPercent = currentCongestion,
                    headline = "Switched to Ch $currentCh!",
                    detail = "Confirmed ${snapshot.previousChannel} → $currentCh. $changeText",
                )
            }
            snapshot.previousChannel -> VerificationResult(
                status = VerificationStatus.UNCHANGED,
                currentChannel = currentCh,
                currentCongestionPercent = currentCongestion,
                headline = "Still on Ch $currentCh",
                detail = "Save/Apply the change in your router admin page (some routers take 30–60s to switch), then tap Rescan.",
            )
            else -> VerificationResult(
                status = VerificationStatus.SWITCHED_OTHER,
                currentChannel = currentCh,
                currentCongestionPercent = currentCongestion,
                headline = "Changed to Ch $currentCh",
                detail = "Moved from Ch ${snapshot.previousChannel} to Ch $currentCh (target was Ch ${snapshot.targetChannel}). Current interference: $currentCongestion%.",
            )
        }
    }

    /** Normalizes a user-typed router IP, host, or URL (e.g. "10.0.0.3" -> "http://10.0.0.3"). */
    fun normalizeAdminUrl(raw: String?): String? {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty()) return null
        return when {
            trimmed.startsWith("http://", ignoreCase = true) ||
                trimmed.startsWith("https://", ignoreCase = true) -> trimmed
            else -> "http://$trimmed"
        }
    }

    /** Formats recommended settings across bands as plain text for copying/notes. */
    fun formatCopyableSettings(
        plans: List<ChannelOptimizationPlan>,
        ssid: String?,
        gatewayIp: String?,
        adminUrl: String? = gatewayIp?.let { "http://$it" },
    ): String = buildString {
        appendLine("WiFi Band Scanner — Recommended Router Settings")
        if (!ssid.isNullOrBlank()) appendLine("Network: $ssid")
        val resolvedAdmin = normalizeAdminUrl(adminUrl) ?: normalizeAdminUrl(gatewayIp)
        if (!resolvedAdmin.isNullOrBlank()) appendLine("Router Admin: $resolvedAdmin")
        for (plan in plans) {
            val dfsTag = if (WifiChannels.isDfsChannel(plan.recommendedChannel, plan.band)) " (DFS)" else ""
            appendLine(
                "${plan.band.label}: Channel ${plan.recommendedChannel}$dfsTag · ${plan.recommendedWidthMhz} MHz " +
                    "(${plan.recommendedRating.congestionPercent}% interference)",
            )
        }
    }.trim()

    /** Returns vendor-specific instructions for setting a router's Wi-Fi channel. */
    fun guideForVendor(vendor: String?, gatewayIp: String?): RouterGuide {
        val detectedUrl = normalizeAdminUrl(gatewayIp)
        val key = vendor.orEmpty().lowercase()

        return when {
            "tp-link" in key || "tplink" in key -> RouterGuide(
                vendorName = "TP-Link",
                defaultAdminUrl = detectedUrl ?: "http://192.168.0.1",
                allowsManualChannel = true,
                steps = listOf(
                    "Open the router admin page (or the Tether app) and sign in.",
                    "Go to Advanced → Wireless → Wireless Settings.",
                    "Select the band (2.4 GHz, 5 GHz, or 6 GHz).",
                    "Switch Channel from Auto to the recommended channel and set Channel Width.",
                    "Click Save and wait ~30 seconds for Wi-Fi to reconnect.",
                ),
                note = "TP-Link Deco mesh units usually auto-select channels under More → Network Optimization.",
            )
            "asus" in key -> RouterGuide(
                vendorName = "ASUS",
                defaultAdminUrl = detectedUrl ?: "http://192.168.50.1",
                allowsManualChannel = true,
                steps = listOf(
                    "Open the router admin page (or router.asus.com) and sign in.",
                    "Open Wireless → General.",
                    "Pick the Band (2.4 GHz / 5 GHz / 6 GHz).",
                    "Set Control Channel to the recommended channel and choose Channel Bandwidth.",
                    "Click Apply at the bottom of the page.",
                ),
            )
            "netgear" in key -> RouterGuide(
                vendorName = "Netgear",
                defaultAdminUrl = detectedUrl ?: "http://192.168.1.1",
                allowsManualChannel = true,
                steps = listOf(
                    "Open the router admin page (or routerlogin.net) and sign in.",
                    "Go to Basic → Wireless (or Advanced → Wireless Settings).",
                    "Change Channel from Auto to the recommended channel for each band.",
                    "Click Apply and allow the radio to restart.",
                ),
            )
            "linksys" in key -> RouterGuide(
                vendorName = "Linksys",
                defaultAdminUrl = detectedUrl ?: "http://192.168.1.1",
                allowsManualChannel = true,
                steps = listOf(
                    "Open the router admin page and sign in.",
                    "Navigate to Wi-Fi Settings → Edit (or Wireless → Basic Wireless Settings).",
                    "Set Channel and Channel Width to the recommended values.",
                    "Click Save / Apply and wait for reconnection.",
                ),
            )
            "ubiquiti" in key || "unifi" in key -> RouterGuide(
                vendorName = "Ubiquiti UniFi",
                defaultAdminUrl = detectedUrl ?: "https://unifi.ui.com",
                allowsManualChannel = true,
                steps = listOf(
                    "Open the UniFi Network app or web console.",
                    "Go to UniFi Devices → select your Access Point → Settings → Radios.",
                    "Set Channel and Channel Width for each radio band.",
                    "Click Apply Changes.",
                ),
                note = "You can also run WiFi AI / Channel Optimization inside UniFi Settings.",
            )
            "google" in key || "nest" in key -> RouterGuide(
                vendorName = "Google / Nest WiFi",
                defaultAdminUrl = detectedUrl ?: "http://192.168.86.1",
                allowsManualChannel = false,
                steps = listOf(
                    "Google / Nest WiFi automatically picks channels and does not expose manual channel selection.",
                    "Open the Google Home app → Wi-Fi → Settings → Restart network to trigger a fresh channel re-scan.",
                    "If 2.4 GHz is crowded, place devices closer to a point so they prefer 5 GHz / 6 GHz.",
                ),
                note = "Manual channel override isn't supported by Google's firmware.",
            )
            "eero" in key -> RouterGuide(
                vendorName = "eero",
                defaultAdminUrl = detectedUrl,
                allowsManualChannel = false,
                steps = listOf(
                    "eero mesh networks manage channels automatically and do not allow manual channel changes.",
                    "Open the eero app → Settings → Troubleshooting → Restart eero network to force a fresh ACS scan.",
                    "Make sure Client Steering is enabled so devices move onto cleaner 5 / 6 GHz channels.",
                ),
                note = "Manual channel override isn't supported by eero firmware.",
            )
            "arris" in key -> RouterGuide(
                vendorName = "ARRIS",
                defaultAdminUrl = detectedUrl ?: "http://192.168.0.1",
                allowsManualChannel = true,
                steps = listOf(
                    "Open the gateway admin page and log in (default credentials are often on the router sticker).",
                    "Go to Wireless → 2.4 GHz or 5 GHz.",
                    "Disable Auto Channel Selection, select the recommended Channel & Bandwidth.",
                    "Click Apply and wait for the Wi-Fi light to stabilize.",
                ),
            )
            "d-link" in key || "dlink" in key -> RouterGuide(
                vendorName = "D-Link",
                defaultAdminUrl = detectedUrl ?: "http://192.168.0.1",
                allowsManualChannel = true,
                steps = listOf(
                    "Open the router admin page and sign in.",
                    "Navigate to Settings → Wireless → Advanced Settings.",
                    "Uncheck Auto Channel Selection, pick the recommended channel and width.",
                    "Click Save and reconnect.",
                ),
            )
            "mikrotik" in key -> RouterGuide(
                vendorName = "MikroTik",
                defaultAdminUrl = detectedUrl ?: "http://192.168.88.1",
                allowsManualChannel = true,
                steps = listOf(
                    "Open WebFig (or WinBox) and sign in.",
                    "Go to WiFi (or Wireless) → select the radio interface.",
                    "Set Frequency / Channel Width to the recommended channel's MHz value.",
                    "Click Apply / OK.",
                ),
            )
            "huawei" in key -> RouterGuide(
                vendorName = "Huawei",
                defaultAdminUrl = detectedUrl ?: "http://192.168.3.1",
                allowsManualChannel = true,
                steps = listOf(
                    "Open the router admin page (or AI Life app) and sign in.",
                    "Go to More Functions → Wi-Fi Settings → Wi-Fi Advanced.",
                    "Switch Channel from Auto to the recommended channel.",
                    "Click Save.",
                ),
            )
            "zte" in key -> RouterGuide(
                vendorName = "ZTE",
                defaultAdminUrl = detectedUrl ?: "http://192.168.1.1",
                allowsManualChannel = true,
                steps = listOf(
                    "Open the router admin page and sign in.",
                    "Go to Local Network → WLAN → WLAN Basic / Advanced.",
                    "Change Channel from Auto to the recommended channel and set Bandwidth.",
                    "Click Apply.",
                ),
            )
            "xiaomi" in key -> RouterGuide(
                vendorName = "Xiaomi",
                defaultAdminUrl = detectedUrl ?: "http://192.168.31.1",
                allowsManualChannel = true,
                steps = listOf(
                    "Open the router admin page (or Mi Home app) and sign in.",
                    "Go to Settings → Wi-Fi Settings.",
                    "Pick the recommended Channel and Channel Bandwidth for each band.",
                    "Click Save and allow the radio to restart.",
                ),
            )
            else -> RouterGuide(
                vendorName = "Generic Router",
                defaultAdminUrl = detectedUrl ?: "http://192.168.1.1",
                allowsManualChannel = true,
                steps = listOf(
                    "Open your router's admin page and sign in (check the sticker on the router for login details).",
                    "Look for Wireless, Wi-Fi Settings, or Radio Settings.",
                    "Switch Channel from Auto to the recommended channel and set the suggested width.",
                    "Click Save / Apply and wait 30–60 seconds, then tap Verify below.",
                ),
                note = "If your ISP locks channel controls, check the ISP's mobile app or select your router brand above.",
            )
        }
    }

    private fun interferencePowerMw(
        neighbors: List<AccessPoint>,
        band: WifiBand,
        channel: Int,
    ): Double {
        val center = WifiChannels.channelToFrequency(channel, band)
        return neighbors
            .filter { it.overlaps(center - 10, center + 10) }
            .sumOf { 10.0.pow(it.rssiDbm / 10.0) }
    }

    private fun scoreSingleChannel(
        neighbors: List<AccessPoint>,
        band: WifiBand,
        channel: Int,
    ): ChannelRating {
        val center = WifiChannels.channelToFrequency(channel, band)
        val preferred = WifiChannels.candidateChannels(band).toSet()
        val overlapping = neighbors.filter { it.overlaps(center - 10, center + 10) }
        val coChannel = overlapping.count { it.channel == channel }
        val strongest = overlapping.maxOfOrNull { it.rssiDbm }
        val totalPowerMw = overlapping.sumOf { 10.0.pow(it.rssiDbm / 10.0) }
        val congestion = if (totalPowerMw <= 0.0) {
            0
        } else {
            val totalDbm = 10.0 * log10(totalPowerMw)
            (((totalDbm + 95.0) / 60.0) * 100.0).toInt().coerceIn(5, 100)
        }
        val nonPreferredPenalty = if (band == WifiBand.GHZ_2_4 && channel !in preferred && overlapping.isNotEmpty()) 1 else 0
        val baseStars = when {
            congestion <= 10 -> 5
            congestion <= 30 -> 4
            congestion <= 55 -> 3
            congestion <= 78 -> 2
            else -> 1
        }
        return ChannelRating(
            channel = channel,
            frequencyMhz = center,
            band = band,
            coChannelCount = coChannel,
            overlappingCount = overlapping.size,
            strongestInterfererDbm = strongest,
            congestionPercent = congestion,
            stars = (baseStars - nonPreferredPenalty).coerceIn(1, 5),
            isPreferred = channel in preferred,
            isDfs = WifiChannels.isDfsChannel(channel, band),
            isRecommended = false,
        )
    }
}
