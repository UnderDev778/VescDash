# Reproduction and actual build record

The initial Debian 12 workspace contained Vite and no JDK, Gradle, Android SDK or emulator. Installed OpenJDK 17 and Android command-line tools, SDK Platform 35, Build Tools 34.0.0/35.0.0, platform-tools. Gradle wrapper 8.9, AGP 8.7.3, Kotlin and Compose plugin 2.0.21, Compose Material 1.7.6. See README for local setup. In this run `ANDROID_HOME=/tmp/sdk` was exported; no host paths are required in the project.

|Command|Result|
|---|---|
|`./gradlew test assembleDebug`|Exit 0, BUILD SUCCESSFUL, final run 59 s. 9 JVM tests in debug and the same 9 in release; each 0 failed, 0 skipped, 0 errors.|
|`./gradlew :app:compileDebugAndroidTestKotlin`|Exit 0. Three native UI test methods compiled; not executed.|
|`./gradlew lintDebug`|Exit 0, 0 errors. Incremental text report retained 9 warnings: 8 newer dependency advisories, 1 previous backup advisory. The report task was UP-TO-DATE and still showed the previous manifest. `aapt dump xmltree` on the final binary confirms allowBackup and fullBackupContent false and dataExtractionRules present.|
|`adb devices`|No connected devices. No emulator installed; /dev/kvm absent. Did not run connectedDebugAndroidTest or native screenshot tests.|
|`apksigner verify --verbose app/build/outputs/apk/debug/app-debug.apk`|Verifies, v2 signature. aapt: io.m365.telemetry, min 26, target 35.|
|`npx tsc --noEmit` and `npm run build`|Exit 0. Chromium smoke tests: gauge settings, diagnostics, dashboard, pause, positive and regenerative phases, trip reset, unit persistence. Browser-only layout evidence in VISUAL_PARITY.md.|

Generated debug artifact: `app/build/outputs/apk/debug/app-debug.apk`. SHA-256 `e795aee5af63781feb63bbb76fc17cdf879f2fcbd86c2d50705ecd19fecff283`. A local rebuild will use your own debug signing key. Use debug builds only on trusted test devices.

Resolved during implementation: the first Gradle daemon disappeared under memory pressure, so the repository limits workers and compiles Kotlin in-process. A stray file terminator and Android lint errors about Bluetooth constants and permission declarations were fixed. No user action necessary for those issues. First build requires dependency downloads. If the SDK location is missing, configure it in Android Studio or set ANDROID_HOME. Clean rerun with `./gradlew clean test assembleDebug lintDebug` if cached diagnostics appear. Test XML under `app/build/test-results`, lint report under `app/build/reports`. Physical compatibility is intentionally unclaimed.
