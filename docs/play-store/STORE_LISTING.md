# Google Play Store Publishing Kit

Everything you need to submit **WiFi Band Scanner** (`com.amothecreator.wifibandscanner`) to the Google Play Console.

---

## 1. Store Listing Copy

- **App Name** *(28 / 30 chars)*:
  `WiFi Band Scanner & EMF`
- **Short Description** *(78 / 80 chars)*:
  `Tri-band 2.4/5/6 GHz Wi-Fi channel graph, signal timeline & 3-axis EMF meter.`
- **Category**: `Tools`
- **Tags**: `Wi-Fi`, `Network Tools`, `Utilities`, `Sensors`
- **Privacy Policy URL** *(after enabling GitHub Pages from `main` → `/docs`)*:
  `https://amothecreator.github.io/wifi-band-scanner/privacy-policy.html`

### Full Description

```text
WiFi Band Scanner & EMF Meter turns your Android phone into a fast, private, zero-ad RF and magnetic field analyzer.

Inspect every nearby 2.4 GHz, 5 GHz, and 6 GHz (Wi-Fi 6E / Wi-Fi 7) router on an interactive channel spectrum graph, track signal strength over time in dBm, find the least crowded channel for your router, and measure ambient or fluctuating magnetic fields with your phone's built-in 3-axis magnetometer.

WI-FI ANALYZER
• Tri-Band Channel Graph (2.4 / 5 / 6 GHz): Plots every access point across its true channel width (20, 40, 80, 160, and 320 MHz) peaking at its signal strength (-100 to -20 dBm).
• Signal Strength Over Time: Watch how routers fluctuate over rolling 2m, 5m, or 10m timelines and tap any line to isolate it.
• Channel Congestion Ratings: 1–5★ scores, load percentage, co-channel vs overlapping router counts, DFS radar channel tags, and Best Channel recommendations.
• Live Connected Link Telemetry: Real-time RSSI, Tx/Rx Mbps link speed, channel, and local IPv4 address for your active Wi-Fi network.
• Router Inspector & Geiger Signal Finder: Tap any router for an animated proximity gauge, optional Sound/Vibrate Geiger pulses, approximate free-space distance, and OUI vendor lookup.
• Search, Sort & CSV Export: Filter by SSID, BSSID, manufacturer, or channel, sort by signal/channel/name, and share CSV snapshots.

EMF METER (3-AXIS MAGNETOMETER)
• Absolute Mode: Live total magnetic field |B| in µT or mG with an animated analog needle gauge, Earth ambient reference (~25–65 µT), and Min/Avg/Peak statistics.
• Variations Mode: Tap Zero to lock the ambient baseline and measure signed Δ|B| anomalies, 3D vector shift |B − B₀|, and RMS AC ripple.
• Geiger Alert & Spike Log: Customizable threshold slider with optional audio/haptic clicks that speed up as field strength climbs, plus a timestamped spike log.
• 3D Magnetic Vector Radar: Live XY directional arrow and ±Z axis bar to help locate magnets, speakers, power supplies, or wiring.
• CSV Export: Share your 15-second EMF session log via Android's share sheet.

PRIVACY FIRST
• 100% on-device processing — no ads, no analytics, no account required, and no INTERNET permission.
• Location and Nearby Wi-Fi Devices permissions are required by Android solely to read local Wi-Fi scan results; nothing leaves your device.
```

---

## 2. Graphic Assets Ready to Upload

| Play Console Field | File in Repo | Dimensions |
| --- | --- | --- |
| App icon | `docs/play-store/ic_launcher-playstore.png` | 512 × 512 PNG |
| Feature graphic | `docs/play-store/feature-graphic.png` | 1024 × 500 PNG |
| Phone screenshots (5) | `docs/screenshots/wifi-channels.png`, `wifi-over-time.png`, `wifi-ratings.png`, `emf-absolute.png`, `emf-variations.png` | 1080 × 2400 PNG |

---

## 3. Data Safety & App Content Answers

- **Does your app collect or share any of the required user data types?** → **No**
  *(All Wi-Fi scans and magnetometer data stay in volatile memory on-device; the app does not even request the `INTERNET` permission.)*
- **Ads**: **No, my app does not contain ads.**
- **App access**: **All functionality is available without special access** (no login required).
- **Content rating (IARC)**: Utility / Tool, no violence, no user-generated content, no sharing of user location → **Everyone / PEGI 3**.
- **Target audience**: `13–15`, `16–17`, `18 and over` *(keeps you out of Google's Families Policy extra review)*.
- **Why does the app use Location (`ACCESS_FINE_LOCATION`)?**
  > Android requires `ACCESS_FINE_LOCATION` and `NEARBY_WIFI_DEVICES` to return results from `WifiManager.getScanResults()`. The app does not read GPS coordinates and never transmits or stores location data.

---

## 4. Enable GitHub Pages (for the Privacy Policy URL)

1. Open **Settings → Pages** in `https://github.com/AmoTheCreator/wifi-band-scanner/settings/pages`.
2. Under **Build and deployment**, set **Source** to **Deploy from a branch**.
3. Pick Branch **`main`**, Folder **`/docs`**, and click **Save**.
4. Within ~1 minute, your Privacy Policy is live at:
   `https://amothecreator.github.io/wifi-band-scanner/privacy-policy.html`

---

## 5. Generate Your Play Store Upload Keystore & Build a Signed `.aab`

> **Important:** Keep your `.jks` keystore file and passwords backed up securely (e.g., password manager). Never commit them to Git.

### Step A — Create the upload keystore (run once on your computer)
```bash
keytool -genkey -v \
  -keystore wifi-band-scanner-upload.jks \
  -keyalg RSA -keysize 2048 -validity 10000 \
  -alias upload
```

### Step B — Option 1: Build the `.aab` via GitHub Actions (no local Android SDK needed)
1. Base64-encode the keystore:
   ```bash
   base64 -w 0 wifi-band-scanner-upload.jks   # Linux
   # or on macOS:
   base64 -i wifi-band-scanner-upload.jks | tr -d '\n'
   ```
2. In your GitHub repo go to **Settings → Secrets and variables → Actions** and add 4 repository secrets:
   - `PLAY_KEYSTORE_BASE64` — base64 output from above
   - `PLAY_KEYSTORE_PASSWORD` — your keystore password
   - `PLAY_KEY_ALIAS` — `upload`
   - `PLAY_KEY_PASSWORD` — your key password
3. Go to **Actions → Build Signed Play Store AAB → Run workflow** (or push a tag like `v0.2.0`).
4. Download the **`wifi-band-scanner-release-aab`** artifact (`app-release.aab`) and upload it to Play Console!

### Step B — Option 2: Build the `.aab` locally
Create a gitignored `keystore.properties` file in the repo root:
```properties
storeFile=/absolute/path/to/wifi-band-scanner-upload.jks
storePassword=YOUR_STORE_PASSWORD
keyAlias=upload
keyPassword=YOUR_KEY_PASSWORD
```
Then run:
```bash
./gradlew bundleRelease
```
Upload `app/build/outputs/bundle/release/app-release.aab` to Play Console (**Testing → Closed testing** first if you have a personal Play Console account).
