# WiFi Band Scanner

An Android app (built for the **Google Pixel 9 Pro**) that scans nearby Wi-Fi networks on the
**2.4 GHz** and **5 GHz** bands, plots every router on a channel graph, and shows signal strength
in **dBm**.

## Features

- **Channel graph**: each router is drawn as a curve that covers its full channel width
  (20/40/80/160 MHz) and peaks at its signal strength (−100 to −20 dBm).
- **Band toggle**: switch between 2.4 GHz (ch 1–14) and 5 GHz (ch 36–177). The unused
  5 GHz range between ch 64 and ch 100 is collapsed. The 5 GHz graph scrolls sideways, or you can
  turn on "Fit to screen".
- **Router list** sorted by signal: SSID, BSSID, channel, width, frequency, security (WPA2/WPA3…),
  Wi-Fi standard (Wi-Fi 4/5/6/7), dBm, and a signal-quality rating.
- **Tap to highlight**: tap a curve or a list entry to highlight that router.
- **Least crowded channel** suggestion for the selected band.
- **Auto-scan** every 30 s while the app is open, plus a manual refresh button.
- Material You dynamic colours and light/dark theme.

## Requirements

- Android 11+ (minSdk 30). Targets Android 15 (API 35).
- Wi-Fi and **Location** turned on. Android only returns Wi-Fi scan results when location is on.
- Permissions: precise location and Nearby Wi-Fi devices.

> **Scan throttling:** Android limits apps to 4 Wi-Fi scans every 2 minutes. For faster updates,
> enable Developer options and turn off **Wi-Fi scan throttling**.

## Build & install

```bash
./gradlew assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Or open the project in Android Studio and run it on your Pixel.

## Project layout

```
app/src/main/java/com/amothecreator/wifibandscanner/
├── MainActivity.kt          # Entry point + permission flow
├── ScannerViewModel.kt      # Scan loop and UI state
├── wifi/
│   ├── WifiScanner.kt       # WifiManager wrapper, ScanResult → AccessPoint
│   ├── WifiChannels.kt      # Frequency ↔ channel maths
│   └── AccessPoint.kt       # Model, signal quality, channel recommendation
└── ui/
    ├── ChannelGraph.kt      # Canvas-drawn channel graph
    ├── FrequencyAxis.kt     # Piecewise x-axis (collapses the 5 GHz gap)
    ├── ScannerScreen.kt     # Main screen
    └── theme/Theme.kt
```

Run unit tests with `./gradlew testDebugUnitTest`.
