# VescDash

Based on UnderDev778/VescDash main d2212b8. Use this archive as a replacement project, not an overlay on the older app/src directory. The web and Android versions now share the original React SVG cluster, navigation, settings and telemetry decoder. Android uses a local bundled WebView and native GATT. The existing Android application ID is retained. No network permission is needed on Android.

## Build

- Web: Node 22, `npm ci`, `node tests/protocol.mjs`, `npx tsc --noEmit`, `python3 package-source.py`, `npm run build`. Serve dist over HTTPS in Chrome with Bluetooth permitted. An embedded preview may block device access. The web Settings dialog links to the archive produced by the Python script.
- APK: run the included **Build VescDash APK** GitHub Actions workflow on a clean checkout and download its debug artifact. Locally use JDK 17, Android SDK 35 and installed Gradle 8.9 (the upstream wrapper JAR is absent). After building the web version, copy dist/index.html to app/src/main/assets/index.html and run `gradle :app:assembleDebug`. Use an up-to-date Android System WebView. Debug signing keys can differ across builds.

## Use

Close other scooter apps. With the scooter stationary, tap the connection bar, grant Bluetooth permissions and choose only your own device. Android 8–11 may require location enabled. Connection is not marked live until a valid drive response arrives. Stop from Start. Android disconnects when the app goes into the background. Use the four RT Data dots for BMS, ESC, gauges and trip. Tap a dial or the gauge gear to edit a position. The lower gear controls settings. Gauge presets persist; trip and graphs are session only.

## Compatibility

Read-only Nordic UART 55 AA Xiaomi-compatible firmware only. No model-name filter. No authentication handshake, vendor-specific SHFW extensions, CAN, duty or throttle sensing. SHFW requires compatibility with these standard reads. This is not universal Xiaomi support. Device discovery alone does not prove support. The status may show no telemetry if a device requires authentication or a different protocol.

Drive B0 (32 bytes), battery 31 (10 bytes) with fallback 30 (12 bytes), range 25, frame 3E and first ten cell groups 40. Body (3E) and ESC frame (BB) may be aliases, not distinct sensors. Pack current is signed, power = pack voltage × pack current. Consumption uses pack power and speed above 1 km/h. Trip is integrated from reported speed. Refresh rate is a target; late replies and retries lower it. Do not use as a safety instrument.

Sources: [register definitions](https://github.com/CamiAlfa/M365-BLE-PROTOCOL/blob/master/m365_register_map.h), [frame captures](https://github.com/CamiAlfa/M365-BLE-PROTOCOL/blob/master/protocolo), [BMS layout](https://github.com/BotoX/xiaomi-m365-compatible-bms/blob/master/src/main.h). Captured packet tests are not hardware validation.
