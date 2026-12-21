# Read-only legacy M365 profile

Evidence is source-level, not an assertion about a scooter in hand. No Xiaomi/SHFW vendor specification or verified SHFW extension map was available. SHFW is [described as closed source](https://joeybabcock.me/wiki/SHFW). A SHFW controller must independently retain the legacy profile. No firmware detection, PIN exchange or encrypted mode. User confirmation is a prerequisite, not proof of the mode. ATT insufficient authentication/encryption produces Authentication required; silent or incompatible application-layer protocols can only be reported as telemetry unavailable. Never retry with unknown operations.

## Sources

* [CamiAlfa/M365-BLE-PROTOCOL, ade00c311a29bd70342a5f8325c59e67f8457e73](https://github.com/CamiAlfa/M365-BLE-PROTOCOL/tree/ade00c311a29bd70342a5f8325c59e67f8457e73), README (firmware 1.3.4), `protocolo` advertisement, Nordic serial, B0 and 31 captures, `ninebot.h`, `ninebot.c` request, answer and checksum definitions, `m365_register_map.h` units and word addresses. Community evidence, not an official specification.
* [Nordic NUS definitions](https://github.com/nrfconnect/sdk-nrf/blob/main/include/bluetooth/services/nus.h) service 6e400001-b5a3-f393-e0a9-e50e24dcca9e, peripheral RX 6e400002-b5a3-f393-e0a9-e50e24dcca9e (write), TX 6e400003-b5a3-f393-e0a9-e50e24dcca9e (notify). Subscribe with standard CCCD 00002902-0000-1000-8000-00805f9b34fb. No larger MTU needed: requests are nine bytes and replies can fragment. NUS alone does **not** identify an M365.
* [BotoX/xiaomi-m365-compatible-bms 90cac0a23f2b86faf17975fcdb8ace3a44f31b28, src/main.h](https://github.com/BotoX/xiaomi-m365-compatible-bms/blob/90cac0a23f2b86faf17975fcdb8ace3a44f31b28/src/main.h) M365BMS byte offsets 66–69 hex confirm signed hundredths of A and unsigned hundredths of V. This resolves the conflicting ×10 voltage comment in CamiAlfa's header: sample 09 10 = 4105 = 41.05 V, consistent with ten ~4.1 V groups in the adjacent capture, not 410.5 V. Cell temperature offset follows CamiAlfa; check on device.

## Wire contract

Only `Block.DRIVE` and `Block.BATTERY` can be serialized. Fixed requests in hex: **55 AA 03 20 01 B0 20 0B FF**, **55 AA 03 22 01 31 0A 9E FF**. Only other write is CCCD enable notifications. Packet: 55 AA, length (= payload length + 2), direction, 01 read, first word address, payload, little-endian 16-bit one's complement of sum from length through payload. Request payload is byte count. Drive reply direction 23, length 22 hex, payload 32 bytes. Battery reply direction 25, length 0C, payload 10 bytes. Decoder matches outstanding block including command and size, bounded 40-byte candidate, rejects chunks over 512 bytes, resynchronizes on invalid prefix/checksum. No transaction ID exists; consume first matching response only. Timed-out optional BMS disabled until next connection. No polling of new registers on timeout.

`app/src/main/java/io/m365/protocol/ScooterRegisterMap.kt` is the entire active map. Word index offset = 2 × (address − block start). All multibyte values little-endian. VERIFIED_STANDARD here means supported by the cited legacy sources. Bounds are local validation policy, not device limits.

|Block|Word|Encoding and display|Local bounds|
|---|---|---|---|
|B0|B4|u16 SOC %|0–100|
|B0|B5|u16 m/h ÷1000 km/h (forward magnitude only)|0–65.535|
|B0|B7|u32 m ÷1000 odometer km|0–4294967.295|
|B0|BB|u16 ÷10 °C dashboard/frame, ESC proxy not a motor sensor|0–130|
|31|33|i16 ÷100 A pack, negative charging|−100–100|
|31|34|u16 ÷100 V|20–45|
|31|35|first u8 −20 °C cell|−20–100|

Other bytes ignored. Pack current is not phase current. No VERIFIED_SHFW fields. Duty, throttle/brake, thermistors and pack energy are unavailable, no guessed addresses. No live range estimate. Logs are transient RX only; 20 chunks, no transmit control. No CAN operations. Disabling logging clears the log.
