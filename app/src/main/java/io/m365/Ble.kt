@file:Suppress("DEPRECATION")

package io.m365

import android.annotation.SuppressLint
import android.bluetooth.*
import android.bluetooth.le.*
import android.content.Context
import android.os.*
import android.util.Base64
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

@SuppressLint("MissingPermission")
class Ble(
    private val context: Context,
    private val emit: (String,String) -> Unit,
    private val found: (List<Device>) -> Unit,
) {
    private fun status(text:String) = emit("status",text)
    private val adapter
        get() = context.getSystemService(BluetoothManager::class.java)?.adapter

    private val h = Handler(Looper.getMainLooper())
    private val deadline = Handler(Looper.getMainLooper())

    private var scanCallback: ScanCallback? = null
    private var link: BluetoothGatt? = null
    private var device: Device? = null
    private var tries = 0
    private var rx: BluetoothGattCharacteristic? = null
    private var writing = false
    private var subscribed = false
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
        rx = null
        writing = false
        subscribed = false
    }

    private fun fail(text: String) {
        clear()
        device = null
        emit("error",text)
    }

    fun stop() { clear(); device=null }

    private fun lost() {
        val d = device ?: return
        if (subscribed) return fail("Connection lost — Tap to scan")
        clear()
        if (tries >= 2) {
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

    fun scan() = safe {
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
        val settings = ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build()
        scanner.startScan(null, settings, cb)
        h.postDelayed({ fail("Scan ended — Tap to scan") }, 20000)
    }

    fun connect(d: Device) {
        stop()

        device = d
        tries = 0
        begin(d)
    }

    private fun begin(d: Device) = safe {
        if (adapter?.isEnabled != true) return@safe fail("Turn on Bluetooth")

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
                        deadline.removeCallbacksAndMessages(null)
                        subscribed = true
                        emit("ready", "")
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
                        writing = false
                        emit("sent", "")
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

    private fun notification(g:BluetoothGatt, v:ByteArray) = event(g) {
        if (subscribed) emit("data", Base64.encodeToString(v, Base64.NO_WRAP))
    }

    fun read(id:String) = safe {
        val g = link ?: return@safe
        val c = rx ?: return@safe
        if (writing || !subscribed) return@safe
        val block = when(id) {
            "drive" -> listOf(32,176,32)
            "pack" -> listOf(34,49,10)
            "alternate" -> listOf(34,48,12)
            "body" -> listOf(32,62,2)
            "range" -> listOf(32,37,2)
            "cells" -> listOf(34,64,20)
            else -> return@safe
        }
        val body = listOf(3,block[0],1,block[1],block[2])
        val check = body.sum() xor 65535
        val v = (listOf(85,170)+body+listOf(check,check shr 8)).map { it.toByte() }.toByteArray()
        val mode = if (c.properties and 4 != 0) BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
            else BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
        writing = true
        val ok = if (Build.VERSION.SDK_INT >= 33)
            g.writeCharacteristic(c,v,mode) == BluetoothStatusCodes.SUCCESS
        else {
            c.writeType = mode
            c.value = v
            g.writeCharacteristic(c)
        }
        if (!ok) fail("Bluetooth write failed")
    }
}
