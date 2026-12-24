package com.amothecreator.wifibandscanner.wifi

/** A single signal strength reading for an access point at a point in time. */
data class SignalSample(
    val timestampMillis: Long,
    val rssiDbm: Int,
)

/** Rolling signal-over-time series for one router (identified by BSSID). */
data class SignalSeries(
    val bssid: String,
    val ssid: String,
    val band: WifiBand,
    val samples: List<SignalSample>,
)

/**
 * Pure helper that records new scan snapshots into a rolling time window
 * (default 10 minutes) and drops stale entries.
 */
object SignalHistory {

    const val DEFAULT_WINDOW_MS = 10L * 60_000L
    private const val MAX_SAMPLES_PER_AP = 180

    fun record(
        current: Map<String, SignalSeries>,
        accessPoints: List<AccessPoint>,
        nowMillis: Long,
        windowMs: Long = DEFAULT_WINDOW_MS,
    ): Map<String, SignalSeries> {
        val cutoff = nowMillis - windowMs
        val updated = LinkedHashMap<String, SignalSeries>(current.size + accessPoints.size)

        // Prune existing series first so routers that disappeared still fade out smoothly.
        for ((bssid, series) in current) {
            val fresh = series.samples.filter { it.timestampMillis >= cutoff }
            if (fresh.isNotEmpty()) {
                updated[bssid] = series.copy(samples = fresh)
            }
        }

        // Append the new readings.
        for (ap in accessPoints) {
            val existing = updated[ap.bssid]
            val baseSamples = existing?.samples.orEmpty()
            val last = baseSamples.lastOrNull()
            val nextSamples = if (last != null && nowMillis - last.timestampMillis < 1_000L) {
                // Avoid duplicate points stacked at the same timestamp.
                baseSamples.dropLast(1) + SignalSample(nowMillis, ap.rssiDbm)
            } else {
                (baseSamples + SignalSample(nowMillis, ap.rssiDbm)).takeLast(MAX_SAMPLES_PER_AP)
            }
            updated[ap.bssid] = SignalSeries(
                bssid = ap.bssid,
                ssid = ap.ssid,
                band = ap.band,
                samples = nextSamples,
            )
        }

        return updated
    }
}
