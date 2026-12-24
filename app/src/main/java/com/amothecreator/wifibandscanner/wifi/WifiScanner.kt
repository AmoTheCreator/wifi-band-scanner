package com.amothecreator.wifibandscanner.wifi

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.location.LocationManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.ScanResult
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.SystemClock
import androidx.core.content.ContextCompat
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import java.net.Inet4Address

/** Live link telemetry for the Wi-Fi network the phone is currently connected to. */
data class ConnectedWifi(
    val ssid: String,
    val bssid: String,
    val rssiDbm: Int,
    val frequencyMhz: Int,
    val linkSpeedMbps: Int,
    val txLinkSpeedMbps: Int?,
    val rxLinkSpeedMbps: Int?,
    val ipv4Address: String?,
    val gatewayIp: String? = null,
) {
    val band: WifiBand? get() = WifiChannels.bandOf(frequencyMhz)
    val channel: Int get() = WifiChannels.frequencyToChannel(frequencyMhz)
}

/** Thin wrapper around [WifiManager] that turns scan results into [AccessPoint]s. */
class WifiScanner(context: Context) {

    private val appContext = context.applicationContext
    private val wifiManager = appContext.getSystemService(WifiManager::class.java)
    private val locationManager = appContext.getSystemService(LocationManager::class.java)
    private val connectivityManager = appContext.getSystemService(ConnectivityManager::class.java)

    val isWifiEnabled: Boolean get() = wifiManager.isWifiEnabled

    /** Android only returns scan results while system location is switched on. */
    val isLocationEnabled: Boolean get() = locationManager.isLocationEnabled

    /**
     * Requests a fresh scan. Returns false if Android rejected it — usually because of
     * scan throttling (4 scans per 2 minutes for foreground apps).
     */
    @Suppress("DEPRECATION")
    fun startScan(): Boolean = try {
        wifiManager.startScan()
    } catch (e: SecurityException) {
        false
    }

    /** Emits the current results immediately, then again every time a scan completes. */
    fun results(): Flow<List<AccessPoint>> = callbackFlow {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                trySend(currentResults())
            }
        }
        ContextCompat.registerReceiver(
            appContext,
            receiver,
            IntentFilter(WifiManager.SCAN_RESULTS_AVAILABLE_ACTION),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        trySend(currentResults())
        awaitClose { appContext.unregisterReceiver(receiver) }
    }

    @SuppressLint("MissingPermission")
    fun currentResults(): List<AccessPoint> {
        val raw = try {
            wifiManager.scanResults.orEmpty()
        } catch (e: SecurityException) {
            emptyList()
        }
        val nowMicros = SystemClock.elapsedRealtime() * 1000
        return raw
            .filter { nowMicros - it.timestamp < MAX_RESULT_AGE_MICROS }
            .mapNotNull { it.toAccessPoint() }
            .sortedByDescending { it.rssiDbm }
    }

    /** Returns live telemetry for the active Wi-Fi connection, or null if disconnected. */
    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION")
    fun currentConnection(): ConnectedWifi? = try {
        val activeNetwork = connectivityManager.activeNetwork
        val activeCaps = activeNetwork?.let { connectivityManager.getNetworkCapabilities(it) }

        // Prefer the underlying non-VPN Wi-Fi network so Pixel VPN / WireGuard doesn't hide LAN routes.
        val wifiNetwork = when {
            activeCaps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true &&
                !activeCaps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> activeNetwork
            else -> connectivityManager.allNetworks.firstOrNull { net ->
                val c = connectivityManager.getNetworkCapabilities(net)
                c?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true &&
                    !c.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
            } ?: activeNetwork?.takeIf { activeCaps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true }
        }

        if (wifiNetwork == null) {
            null
        } else {
            val wifiCaps = connectivityManager.getNetworkCapabilities(wifiNetwork)
            val info: WifiInfo? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (wifiCaps?.transportInfo as? WifiInfo) ?: wifiManager.connectionInfo
            } else {
                wifiManager.connectionInfo
            }
            if (info == null || (info.networkId == -1 && info.frequency <= 0)) {
                null
            } else {
                val rawSsid = info.ssid?.removeSurrounding("\"")
                val ssid = when {
                    rawSsid.isNullOrBlank() || rawSsid == "<unknown ssid>" -> "(connected Wi-Fi)"
                    else -> rawSsid
                }
                val linkProps = connectivityManager.getLinkProperties(wifiNetwork)
                val ipv4 = linkProps
                    ?.linkAddresses
                    ?.map { it.address }
                    ?.firstOrNull { it is Inet4Address && !it.isLoopbackAddress }
                    ?.hostAddress
                val gatewayIp = detectGatewayIp(linkProps, ipv4)
                ConnectedWifi(
                    ssid = ssid,
                    bssid = info.bssid.orEmpty(),
                    rssiDbm = info.rssi,
                    frequencyMhz = info.frequency,
                    linkSpeedMbps = info.linkSpeed,
                    txLinkSpeedMbps = info.txLinkSpeedMbps.takeIf { it > 0 },
                    rxLinkSpeedMbps = info.rxLinkSpeedMbps.takeIf { it > 0 },
                    ipv4Address = ipv4,
                    gatewayIp = gatewayIp,
                )
            }
        }
    } catch (e: SecurityException) {
        null
    }

    @Suppress("DEPRECATION")
    private fun detectGatewayIp(linkProps: android.net.LinkProperties?, localIpv4: String?): String? {
        // 1. Default IPv4 route gateway
        linkProps?.routes
            ?.firstOrNull { it.isDefaultRoute && it.hasGateway() && it.gateway is Inet4Address }
            ?.gateway
            ?.hostAddress
            ?.takeIf(::isValidLanIpv4)
            ?.let { return it }

        // 2. Any IPv4 route with a non-zero gateway
        linkProps?.routes
            ?.firstOrNull { it.hasGateway() && it.gateway is Inet4Address }
            ?.gateway
            ?.hostAddress
            ?.takeIf(::isValidLanIpv4)
            ?.let { return it }

        // 3. DHCP server address from LinkProperties (API 30+)
        linkProps?.dhcpServerAddress
            ?.hostAddress
            ?.takeIf(::isValidLanIpv4)
            ?.let { return it }

        // 4. Legacy WifiManager.dhcpInfo gateway / serverAddress
        val dhcp = try {
            wifiManager.dhcpInfo
        } catch (_: SecurityException) {
            null
        }
        if (dhcp != null) {
            intToIpv4(dhcp.gateway)?.takeIf(::isValidLanIpv4)?.let { return it }
            intToIpv4(dhcp.serverAddress)?.takeIf(::isValidLanIpv4)?.let { return it }
        }

        // 5. LAN DNS server in the same /24 subnet as the phone's IPv4
        val localPrefix = localIpv4?.substringBeforeLast('.', missingDelimiterValue = "")
        if (!localPrefix.isNullOrEmpty()) {
            linkProps?.dnsServers
                ?.filterIsInstance<Inet4Address>()
                ?.mapNotNull { it.hostAddress }
                ?.firstOrNull { ip -> isValidLanIpv4(ip) && ip.startsWith("$localPrefix.") && ip != localIpv4 }
                ?.let { return it }
        }

        return null
    }

    private companion object {
        /** Drop cached results older than this so routers that went away disappear. */
        const val MAX_RESULT_AGE_MICROS = 3L * 60 * 1_000_000
    }
}

internal fun ScanResult.toAccessPoint(): AccessPoint? {
    val band = WifiChannels.bandOf(frequency) ?: return null
    val widthMhz = when (channelWidth) {
        ScanResult.CHANNEL_WIDTH_40MHZ -> 40
        ScanResult.CHANNEL_WIDTH_80MHZ -> 80
        ScanResult.CHANNEL_WIDTH_160MHZ -> 160
        ScanResult.CHANNEL_WIDTH_80MHZ_PLUS_MHZ -> 80
        ScanResult.CHANNEL_WIDTH_320MHZ -> 320
        else -> 20
    }
    // centerFreq0 is only meaningful for bonded channels; fall back to the primary frequency.
    val center = if (widthMhz > 20 && centerFreq0 > 0) centerFreq0 else frequency

    @Suppress("DEPRECATION")
    val name = SSID?.removeSurrounding("\"")?.takeIf { it.isNotBlank() } ?: "(hidden network)"

    return AccessPoint(
        ssid = name,
        bssid = BSSID.orEmpty(),
        frequencyMhz = frequency,
        centerFrequencyMhz = center,
        channelWidthMhz = widthMhz,
        rssiDbm = level,
        band = band,
        wifiStandard = wifiStandardLabel(wifiStandard),
        security = securityLabel(capabilities.orEmpty()),
    )
}

private fun wifiStandardLabel(standard: Int): String? = when (standard) {
    ScanResult.WIFI_STANDARD_LEGACY -> "802.11a/b/g"
    ScanResult.WIFI_STANDARD_11N -> "Wi-Fi 4"
    ScanResult.WIFI_STANDARD_11AC -> "Wi-Fi 5"
    ScanResult.WIFI_STANDARD_11AX -> "Wi-Fi 6"
    ScanResult.WIFI_STANDARD_11BE -> "Wi-Fi 7"
    else -> null
}

internal fun securityLabel(capabilities: String): String = when {
    "SAE" in capabilities -> "WPA3"
    "EAP" in capabilities -> "Enterprise"
    "PSK" in capabilities -> "WPA2"
    "WEP" in capabilities -> "WEP"
    "OWE" in capabilities -> "Enhanced Open"
    else -> "Open"
}

/** Converts Android's little-endian DhcpInfo int IPv4 to dotted-quad form, or null if 0. */
internal fun intToIpv4(ip: Int): String? {
    if (ip == 0) return null
    val a = ip and 0xFF
    val b = (ip ushr 8) and 0xFF
    val c = (ip ushr 16) and 0xFF
    val d = (ip ushr 24) and 0xFF
    return "$a.$b.$c.$d"
}

internal fun isValidLanIpv4(ip: String): Boolean =
    ip.isNotBlank() && ip != "0.0.0.0" && !ip.startsWith("127.") && !ip.startsWith("169.254.")
