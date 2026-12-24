package com.amothecreator.wifibandscanner.export

import com.amothecreator.wifibandscanner.emf.EmfSample
import com.amothecreator.wifibandscanner.wifi.AccessPoint
import java.util.Locale

/** Formats Wi-Fi scan results and EMF logs into RFC-4180 CSV for sharing. */
object ScanExporter {

    fun wifiToCsv(accessPoints: List<AccessPoint>): String = buildString {
        appendLine("SSID,BSSID,Vendor,Band,Channel,WidthMHz,FreqMHz,RSSIdBm,EstDistM,Security,Standard")
        for (ap in accessPoints) {
            append(csvEscape(ap.ssid)).append(',')
            append(csvEscape(ap.bssid)).append(',')
            append(csvEscape(ap.vendor.orEmpty())).append(',')
            append(csvEscape(ap.band.label)).append(',')
            append(ap.channel).append(',')
            append(ap.channelWidthMhz).append(',')
            append(ap.frequencyMhz).append(',')
            append(ap.rssiDbm).append(',')
            append(String.format(Locale.US, "%.1f", ap.estimatedDistanceMeters)).append(',')
            append(csvEscape(ap.security)).append(',')
            appendLine(csvEscape(ap.wifiStandard.orEmpty()))
        }
    }

    fun emfToCsv(samples: List<EmfSample>): String = buildString {
        appendLine("TimestampMs,AbsoluteUt,AbsoluteMg,DeltaMagUt,VectorDeltaUt,FluctuationUt")
        for (s in samples) {
            append(s.timestampMillis).append(',')
            append(String.format(Locale.US, "%.2f", s.absoluteUt)).append(',')
            append(String.format(Locale.US, "%.2f", s.absoluteUt * 10f)).append(',')
            append(String.format(Locale.US, "%.2f", s.deltaMagnitudeUt)).append(',')
            append(String.format(Locale.US, "%.2f", s.vectorDeltaUt)).append(',')
            appendLine(String.format(Locale.US, "%.2f", s.fluctuationUt))
        }
    }

    private fun csvEscape(value: String): String {
        val needsQuotes = value.any { it == ',' || it == '"' || it == '\n' || it == '\r' }
        return if (needsQuotes) "\"${value.replace("\"", "\"\"")}\"" else value
    }
}
