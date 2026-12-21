@file:Suppress("DEPRECATION")

package io.m365

import android.annotation.SuppressLint
import android.bluetooth.*
import android.bluetooth.le.*
import android.content.Context
import android.os.*
import io.m365.protocol.*
import io.m365.protocol.ScooterRegisterMap as R
import java.util.UUID

val permissions
    get() =
        if (Build.VERSION.SDK_INT >= 31)
            arrayOf("android.permission.BLUETOOTH_SCAN", "android.permission.BLUETOOTH_CONNECT")
        else
            arrayOf(
                "android.permission.ACCESS_FINE_LOCATION",
                "android.permission.ACCESS_COARSE_LOCATION",
            )

data class Device(val address: String, val name: String, val signal: Int)

const val IDLE = "Disconnected — Tap to scan"

interface Transport {
    fun scan()

    fun connect(d: Device, plaintext: Boolean)

    fun stop()
}

@SuppressLint("MissingPermission")
class Ble(
    private val context: Context,
    private val status: (String) -> Unit,
    private val found: (List<Device>) -> Unit,
    private val receive: (Sensors?) -> Unit,
    private val log: (ByteArray) -> Unit,
    private val rate: () -> Int,
) : Transport {
    private val adapter
        get() = context.getSystemService(BluetoothManager::class.java)?.adapter

    private val h = Handler(Looper.getMainLooper())
    private val deadline = Handler(Looper.getMainLooper())
    private val decoder = FrameDecoder()
    private var scanCallback: ScanCallback? = null
    private var link: BluetoothGatt? = null
    private var device: Device? = null
    private var tries = 0
    private var rx: BluetoothGattCharacteristic? = null
    private var waiting: Block? = null
    private var sent = false
    private var response: Map<R, Double?>? = null
    private var drive = Sensors()
    private var battery = true
    private var ready = false
    private var stable = 0

    private fun uuid(n: Int) = UUID.fromString("6e40000$n-b5a3-f393-e0a9-e50e24dcca9e")

    private fun safe(action: () -> Unit) {
        try {
            action()
        } catch (_: SecurityException) {
            fail("Bluetooth permission required")
        } catch (_: IllegalStateException) {
            fail("Bluetooth unavailable")
        }
    }

    private fun clear() {
        deadline.removeCallbacksAndMessages(null)
        h.removeCallbacksAndMessages(null)
        val old = link
        link = null
        val scan = scanCallback
        scanCallback = null
        runCatching { if (scan != null) adapter?.bluetoothLeScanner?.stopScan(scan) }
        runCatching { old?.disconnect() }
        runCatching { old?.close() }
        waiting = null
        rx = null
        ready = false
        stable = 0
        decoder.clear()
        receive(null)
    }

    private fun fail(text: String) {
        clear()
        device = null
        status(text)
    }

    override fun stop() = fail(IDLE)

    private fun lost() {
        val d = device ?: return
        clear()
        if (tries >= 3) {
            fail("Connection lost")
            return
        }
        status("Connection lost — Reconnecting")
        h.postDelayed({ begin(d) }, 1000L shl tries++)
    }

    private fun timeout() {
        deadline.removeCallbacksAndMessages(null)
        deadline.postDelayed({ lost() }, 10000)
    }

    override fun scan() = safe {
        stop()
        found(emptyList())
        if (adapter == null) return@safe fail("BLE unavailable")
        val scanner = adapter?.bluetoothLeScanner ?: return@safe fail("Turn on Bluetooth")
        val devices = mutableMapOf<String, Device>()
        val cb =
            object : ScanCallback() {
                override fun onScanFailed(errorCode: Int) {
                    if (scanCallback === this) fail("Scan failed: $errorCode")
                }

                override fun onScanResult(type: Int, r: ScanResult) {
                    if (scanCallback !== this) return
                    val name = r.scanRecord?.deviceName ?: "Unnamed"
                    devices[r.device.address] = Device(r.device.address, name, r.rssi)
                    found(devices.values.sortedByDescending { it.signal }.take(40))
                }
            }
        scanCallback = cb
        status("Scanning for devices…")
        scanner.startScan(cb)
        h.postDelayed({ stop() }, 15000)
    }

    override fun connect(d: Device, plaintext: Boolean) {
        stop()
        if (!LegacyOnly.accepts(plaintext)) return fail("Authentication required")
        device = d
        tries = 0
        begin(d)
    }

    private fun begin(d: Device) = safe {
        if (adapter?.isEnabled != true) return@safe fail("Turn on Bluetooth")
        battery = true
        status("Connecting to ${d.name}")
        timeout()
        link =
            adapter
                ?.getRemoteDevice(d.address)
                ?.connectGatt(context, false, callback, BluetoothDevice.TRANSPORT_LE)
        if (link == null) lost()
    }

    private fun event(g: BluetoothGatt, action: () -> Unit) {
        h.post { if (g === link) safe(action) }
    }

    private fun auth(code: Int) = code == 5 || code == 15

    private val callback =
        object : BluetoothGattCallback() {
            override fun onConnectionStateChange(g: BluetoothGatt, code: Int, state: Int) =
                event(g) {
                    if (auth(code)) fail("Authentication required")
                    else if (code != 0 || state != BluetoothProfile.STATE_CONNECTED) lost()
                    else {
                        status("Discovering services…")
                        timeout()
                        if (!g.discoverServices()) lost()
                    }
                }

            override fun onServicesDiscovered(g: BluetoothGatt, code: Int) =
                event(g) {
                    if (code != 0) return@event lost()
                    val service = g.getService(uuid(1))
                    val tx = service?.getCharacteristic(uuid(3))
                    val input = service?.getCharacteristic(uuid(2))
                    val desc =
                        tx?.getDescriptor(UUID.fromString("00002902-0000-1000-8000-00805f9b34fb"))
                    if (
                        tx == null ||
                            input == null ||
                            desc == null ||
                            tx.properties and 16 == 0 ||
                            input.properties and 12 == 0
                    )
                        return@event fail("Unsupported BLE protocol")
                    rx = input
                    status("Subscribing…")
                    timeout()
                    if (!g.setCharacteristicNotification(tx, true))
                        return@event fail("Notification failure")
                    val v = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                    val ok =
                        if (Build.VERSION.SDK_INT >= 33)
                            g.writeDescriptor(desc, v) == BluetoothStatusCodes.SUCCESS
                        else {
                            desc.value = v
                            g.writeDescriptor(desc)
                        }
                    if (!ok) fail("Subscription failed")
                }

            override fun onDescriptorWrite(
                g: BluetoothGatt,
                d: BluetoothGattDescriptor,
                code: Int,
            ) =
                event(g) {
                    if (code != 0)
                        fail(if (auth(code)) "Authentication required" else "Subscription failed")
                    else {
                        status("Checking telemetry…")
                        poll(Block.DRIVE)
                    }
                }

            override fun onCharacteristicWrite(
                g: BluetoothGatt,
                c: BluetoothGattCharacteristic,
                code: Int,
            ) =
                event(g) {
                    if (auth(code)) fail("Authentication required")
                    else if (code != 0) lost()
                    else {
                        sent = true
                        finish()
                    }
                }

            override fun onCharacteristicChanged(
                g: BluetoothGatt,
                c: BluetoothGattCharacteristic,
                v: ByteArray,
            ) {
                if (c.uuid == uuid(3)) notification(g, v)
            }

            @Deprecated("Legacy callback")
            override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic) {
                if (c.uuid == uuid(3)) notification(g, c.value.clone())
            }
        }

    private fun notification(g: BluetoothGatt, v: ByteArray) =
        event(g) {
            val b = waiting ?: return@event
            log(v)
            decoder.push(v, b).firstOrNull()?.let {
                response = it
                finish()
            }
        }

    private var cycleStarted = 0L

    private fun poll(b: Block) = safe {
        if (b == Block.DRIVE) cycleStarted = SystemClock.elapsedRealtime()
        val g = link ?: return@safe
        val c = rx ?: return@safe
        waiting = b
        sent = false
        response = null
        decoder.clear()
        val v = b.request()
        val mode =
            if (c.properties and BluetoothGattCharacteristic.PROPERTY_WRITE != 0)
                BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
            else BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
        val ok =
            if (Build.VERSION.SDK_INT >= 33)
                g.writeCharacteristic(c, v, mode) == BluetoothStatusCodes.SUCCESS
            else {
                c.writeType = mode
                c.value = v
                g.writeCharacteristic(c)
            }
        if (!ok) return@safe lost()
        deadline.removeCallbacksAndMessages(null)
        deadline.postDelayed(
            {
                if (b == Block.BATTERY && sent) {
                    battery = false
                    waiting = null
                    receive(drive)
                    schedule()
                } else if (!ready) fail("Telemetry unavailable") else lost()
            },
            if (b == Block.DRIVE) 1600L else 600L,
        )
    }

    private fun schedule() {
        // Only one outstanding read. Missed periods never create catch-up bursts.
        val elapsed = SystemClock.elapsedRealtime() - cycleStarted
        h.postDelayed({ poll(Block.DRIVE) }, (1000L / rate() - elapsed).coerceAtLeast(10L))
    }

    private fun finish() {
        val m = response ?: return
        val b = waiting ?: return
        if (!sent) return
        deadline.removeCallbacksAndMessages(null)
        waiting = null
        if (b == Block.DRIVE) {
            if (m[R.SPEED] == null || m[R.SOC] == null) return fail("Telemetry unavailable")
            if (!ready) {
                ready = true
                status("Connected (BLE) to ${device?.name}")
            }
            if (++stable >= 30) tries = 0
            drive = Sensors(speed = m[R.SPEED], soc = m[R.SOC], frame = m[R.FRAME], odo = m[R.ODO])
            if (battery) {
                poll(Block.BATTERY)
                return
            }
            receive(drive)
        } else receive(drive.copy(voltage = m[R.VOLTAGE], current = m[R.CURRENT], bms = m[R.CELL]))
        schedule()
    }
}
