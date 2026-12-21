# Xiaomi M365 · RT Data

Independent read-only instrument viewer for Android 8.0+ (API 26 through target 35). Native Kotlin, Compose Canvas, bounded graphs, scanner, settings, four swipe pages, persistent trips and deterministic demo. Not affiliated with Xiaomi, VESC or ScooterHacking. No control, configuration, firmware or authentication functions. No hardware is certified by this project.

## Run

Open the directory containing `settings.gradle.kts` in Android Studio Ladybug or a compatible newer version. Select JDK 17 for Gradle, install Android SDK Platform 35, Build Tools 34.0.0 and 35.0.0 and platform-tools. Let Studio create local.properties or export ANDROID_HOME to the SDK. Sync and run `app` on an API 26+ device. Network needed for first dependency resolution. With a shell:

```sh
chmod +x gradlew
./gradlew test assembleDebug
./gradlew lintDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
# Only with an authorized test device or emulator:
./gradlew connectedDebugAndroidTest
```

Windows: use gradlew.bat. The APK at `app/build/outputs/apk/debug/app-debug.apk` is debug-signed, not a release. The full repository also includes a separate Vite browser simulation (`npm ci`, `npm run dev`, `npm run build`) with Android downloads under Start. The Android source archive does not need Node or the browser code.

## Use

* Fresh start opens RT Data page 3 with DEMO visible. Start → Pause / Start or Restart demo. The repeatable minute contains 8 s idle, acceleration to 22.5 km/h, cruising and variation, regenerative deceleration at 43 s, stop at 52 s, temperature rise/cooldown. Charge decreases with simulated distance. Initial 11.7 km odometer, 4.2 km trip, 2.1 Wh and 00:41:35 are screenshot fixtures. Restart restores these; reset trip clears distance and net energy, not odometer. Demo clock excludes pauses and background time.
* Tap the gauge gear to cycle settings, footer gear or status for Start. Tap a setting row to cycle units, source, duty visibility, sample rate or wordmark. Swipe or use four dots; CAN cycles local pages only. Dashboard has 120-sample graphs. A disabled or unsupported channel is `--`. No BMS value is represented as a motor reading.
* To scan: read [hardware checklist](docs/HARDWARE_COMPATIBILITY.md) first. Disable demo on Start. Android 12+ requests Bluetooth scan/connect; Android 8–11 uses legacy Bluetooth and location for discovery. No Internet, storage or background location permission. Grant just on scan. Confirm known plaintext profile, select your device by name and address. Raw RX log is optional and local. Stop / Disconnect cancels scan or reconnection. Backgrounding closes live GATT; manually reconnect. No automatic fallback to demo.
* Only legacy 1.3.4-compatible M365 UART telemetry is implemented, **not verified on a real scooter or SHFW release**. Never connect to unknown UART products. Encrypted firmware is unsupported. If no results: check Bluetooth, legacy location services, Nearby Devices permissions in Android settings, other clients and the 15-second scan timeout. If authentication required, unsupported or no validated replies: stop, verify compatibility, do not alter the scooter.

## Data and code

`app/src/main/java/io/m365/`: `MainActivity.kt` navigation, controls, permissions and graphs; `Gauges.kt` static bitmap and frame-synced needles; `TelemetryViewModel.kt` lifecycle, StateFlow, SharedPreferences; `Telemetry.kt` nullable snapshots, demo, geometry and processing; `Ble.kt` foreground GATT transport; `protocol/ScooterRegisterMap.kt` allowlist and evidence; `protocol/FrameDecoder.kt` reassembly. Tests under `app/src/test` and `app/src/androidTest`.

SI-based storage. Power = pack volts × signed amps; instantaneous Wh/km = W ÷ km/h, zero below 1 km/h with valid power. Trip km and net Wh use rectangular integration of speed and power × monotonic milliseconds / 3,600,000. Odometer is independently displayed; its increment reliability is untested so integration uses speed. No integration for nonpositive or >1.2 s gaps. Stale readings clear at the next watchdog tick. Average = net Wh / trip km, missing if no distance or incomplete power coverage during travel. Live uptime begins on first accepted sample, resets on disconnect and does not wrap at 24 hours. Demo and live trip checkpoints are separate, every ~5 s, settings changes and background. km/h × 0.621371192 gives mph; divide Wh/km by the same factor for Wh/mi. Stationary infinity is a display convention; no range estimate while moving. No capacity inferred from SOC.

See [protocol evidence](docs/PROTOCOL.md), [hardware](docs/HARDWARE_COMPATIBILITY.md), [visual report](docs/VISUAL_PARITY.md), [build record](docs/BUILD_AND_TEST.md), [limitations](docs/KNOWN_LIMITATIONS.md).
