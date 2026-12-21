# Compatibility and commissioning

**Physical hardware verified: none.** Source target: original Xiaomi M365 with legacy unencrypted Nordic UART bridge and 1.3.4-compatible read replies. SHFW retaining those replies is a candidate only. Neither a matching name nor UART proves compatibility. Encrypted dashboards, authentication-requiring versions, other services, nonstandard battery packs and custom extensions are unsupported. No motor or aftermarket sensor mapping. BMS selection displays a cell reading, never relabelled as motor. ESC indicates the legacy dashboard frame channel only.

## Stationary checklist (owner-authorized hardware only)

1. Secure the scooter stationary and powered, clear of moving parts. Record exact model and existing BLE, controller, BMS and SHFW versions from trusted owner information. Do not change firmware, pairing state, settings or protections.
2. Confirm documented plaintext Nordic UART compatibility **before** connecting. If unknown/encrypted, stop. Record baseline dashboard SOC and trusted readings with timestamp. Close other BLE clients.
3. Disable demo. Grant nearby devices or legacy location on scan. Match the known device and address; do not select unrelated UART devices. Confirm plaintext and connect. Observe discovery, subscription, then valid telemetry. Check UUIDs against PROTOCOL.md using a passive local Bluetooth trace if available.
4. Review outgoing application traffic in that trace. Only the subscription and two exact reads in PROTOCOL.md are expected; no configuration, authentication or control payload. Stop if anything differs. Compare received frames with the read-only RX view; validate checksum, directions, lengths and word offsets.
5. Verify stationary speed 0, stable odometer and no trip growth. Compare SOC to dashboard resolution, voltage and signed pack current to trusted contemporaneous readings, frame and cell temperatures to trusted sensors. Record discrepancies; do not rely on unvalidated values. Confirm missing channels show --. Check Dashboard and CAN navigation do not change requests.
6. Test natural signal loss or switch phone Bluetooth off. Verify stale values clear and distance/energy freeze. For unexpected GATT drop with Bluetooth on check bounded retries (1, 2, 4 seconds); manual disconnect cancels. Adapter off/background deliberately ends the session. Manually reconnect, check no distance jump.
7. Only if readings can be recorded safely during normal permitted use, review naturally occurring regenerative intervals afterward: signed pack current and power should turn negative and Wh/km below zero above 1 km/h. Do not operate a phone while riding or induce braking for the test.
8. After stopping, background and relaunch, verify separate persistent live trip and reset confirmation. Record handset OS, firmware combination, timings, failures and comparison results before marking hardware compatible.

Demo verifies presentation, sign changes, timing and persistence independently of radio operation. It cannot validate a sensor, bridge, airtime, firmware support or physical safety.
