# WiFi Band Scanner & EMF Meter

An Android RF & magnetic field analyzer built for the **Google Pixel 9 Pro** with tri-band
**2.4 GHz / 5 GHz / 6 GHz (Wi-Fi 6E & Wi-Fi 7)** scanning, live signal-over-time graphing,
channel congestion ratings, a Geiger router finder, and a 3-axis **EMF Meter**.

## Screenshots

*Rendered directly from the app's Jetpack Compose screens using sample Wi-Fi & EMF data.*

### Wi-Fi Analyzer

| Channels | Over Time | Ratings |
| :---: | :---: | :---: |
| <img src="docs/screenshots/wifi-channels.png" width="250" alt="Wi-Fi Channels Graph" /> | <img src="docs/screenshots/wifi-over-time.png" width="250" alt="Wi-Fi Signal Over Time" /> | <img src="docs/screenshots/wifi-ratings.png" width="250" alt="Wi-Fi Channel Ratings" /> |

### EMF Meter

| Absolute | Variations |
| :---: | :---: |
| <img src="docs/screenshots/emf-absolute.png" width="250" alt="EMF Meter Absolute Mode" /> | <img src="docs/screenshots/emf-variations.png" width="250" alt="EMF Meter Variations Mode" /> |

## Features

### Wi-Fi Analyzer
- **Tri-band support (2.4 GHz / 5 GHz / 6 GHz)**: plots 20/40/80/160/320 MHz channel curves peaking at signal strength (−100 to −20 dBm), collapses the unused 5 GHz gap (ch 64–100), and displays 6 GHz PSC channels.
- **Over Time graph**: tracks every router's dBm over a rolling 2m / 5m / 10m window with tap-to-highlight.
- **Channel Ratings**: 1–5★ quality scores, congestion load %, co-channel vs overlapping router counts, DFS tags, and "Best" channel recommendations.
- **Router Channel Optimizer**: detects your connected router's gateway IP and vendor, compares current vs least-interfered channel (excluding your own AP's signal), suggests channel width & optional 5 GHz DFS channels, opens your router's admin page directly with brand-specific steps, and verifies the switch afterward.
- **Connected Wi-Fi telemetry**: live 2-second unthrottled RSSI, Tx/Rx Mbps link speed, band/channel, and IPv4 address.
- **Router Inspector & Signal Finder**: tap the info icon on any router (or the Connected banner) for an animated proximity radar gauge, optional **Sound / Vibrate Geiger ticks**, FSPL distance estimate, OUI vendor lookup, and full RF specs.
- **Search, Sort & CSV Export**: filter by SSID/BSSID/vendor/channel, sort by Signal/Channel/Name, and export scans as CSV via Android's share sheet.

### EMF Meter (3-Axis Magnetometer)
- **Absolute & Variations modes**: measure total field `|B|` or lock ambient baseline with **Zero** to measure signed `Δ|B|` anomalies.
- **Animated analog needle gauge + live 15s waveform** with **µT / mG** unit switching.
- **Geiger Alert**: customizable alert threshold slider with **Sound** & **Vibrate** pulses that speed up as field strength spikes.
- **3D Magnetic Vector Radar**: live XY directional compass arrow + vertical Z-axis bar to locate hidden magnets, speakers, power supplies, or wiring.
- **Stats, RMS AC Ripple, Spike Event Log & CSV Export**.

## Download & Install

Grab the latest built APK directly from **GitHub Releases**:
`https://github.com/AmoTheCreator/wifi-band-scanner/releases/tag/latest`

Or build from source:
```bash
./gradlew testDebugUnitTest assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```
