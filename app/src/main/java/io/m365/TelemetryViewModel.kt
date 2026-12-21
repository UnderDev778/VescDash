package io.m365

import android.app.Application
import android.os.SystemClock.elapsedRealtime
import androidx.lifecycle.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow

data class Options(
    val demo: Boolean = true,
    val miles: Boolean = false,
    val sensor: String = "Motor",
    val word: String = "VESC",
    val duty: Boolean = true,
    val hz: Int = 10,
    val logging: Boolean = false,
)

class TelemetryViewModel(app: Application) : AndroidViewModel(app) {
    private val store = app.getSharedPreferences("telemetry", 0)
    val prefs =
        MutableStateFlow(
            with(store) {
                Options(
                    getBoolean("demo", true),
                    getBoolean("miles", false),
                    getString("source", "Motor")!!,
                    getString("word", "VESC")!!,
                    getBoolean("duty", true),
                    getInt("hz", 10),
                    getBoolean("log", false),
                )
            }
        )
    val status = MutableStateFlow(IDLE)
    val devices = MutableStateFlow(emptyList<Device>())
    val logs = MutableStateFlow(emptyList<String>())
    val history = MutableStateFlow(emptyList<ScooterTelemetry>())
    val paused = MutableStateFlow(false)
    val data = MutableStateFlow(ScooterTelemetry())
    private var demoMs = store.getLong("demoMs", 0)
    private var lastTick = 0L
    private var started: Long? = null
    private var job: Job? = null
    private var lastSave = 0L
    private val key
        get() = if (prefs.value.demo) "demo" else "live"

    private fun load() =
        Processor(
            store.getString(key + "km", null)?.toDoubleOrNull()
                ?: if (prefs.value.demo) 4.2 else 0.0,
            store.getString(key + "wh", null)?.toDoubleOrNull()
                ?: if (prefs.value.demo) 2.1 else 0.0,
            store.getBoolean(key + "ok", true),
        )

    private var processor = load()

    private fun checkpoint() {
        val p = prefs.value
        store
            .edit()
            .putBoolean("demo", p.demo)
            .putBoolean("miles", p.miles)
            .putString("source", p.sensor)
            .putString("word", p.word)
            .putBoolean("duty", p.duty)
            .putInt("hz", p.hz)
            .putBoolean("log", p.logging)
            .putLong("demoMs", demoMs)
            .putString(key + "km", processor.trip.toString())
            .putString(key + "wh", processor.energy.toString())
            .putBoolean(key + "ok", processor.complete)
            .apply()
        lastSave = elapsedRealtime()
    }

    private fun publish(s: ScooterTelemetry) {
        data.value = s
        history.value = history.value.takeLast(119) + s
    }

    private fun live(raw: Sensors?) {
        if (prefs.value.demo) return
        val now = elapsedRealtime()
        if (raw == null) {
            processor.gap()
            started = null
            data.value = ScooterTelemetry(trip = processor.trip)
            history.value = emptyList()
            return
        }
        if (started == null) started = now
        publish(processor.sample(now, raw, (now - started!!) / 1000))
    }

    val ble =
        Ble(
            app,
            { status.value = it },
            { devices.value = it },
            ::live,
            { chunk ->
                if (prefs.value.logging)
                    logs.value =
                        logs.value.takeLast(19) + chunk.joinToString(" ") { "%02X".format(it) }
            },
        ) {
            prefs.value.hz
        }

    private fun demo() {
        publish(processor.sample(demoMs, Ride.sensors(demoMs / 1000.0), 2495 + demoMs / 1000, true))
    }

    fun resume() {
        if (job?.isActive == true) return
        lastTick = elapsedRealtime()
        if (prefs.value.demo) demo() else live(null)
        job =
            viewModelScope.launch {
                while (isActive) {
                    delay(1000L / prefs.value.hz)
                    val now = elapsedRealtime()
                    val dt = now - lastTick
                    lastTick = now
                    if (prefs.value.demo) {
                        if (!paused.value && dt in 1..1200) {
                            demoMs += dt
                            demo()
                        }
                    } else if (
                        data.value.stamp?.let { now - it > 1200 } == true && !data.value.stale
                    ) {
                        data.value =
                            processor.sample(now, Sensors(), data.value.uptime, stale = true)
                        history.value = emptyList()
                    }
                    if (now - lastSave > 5000) checkpoint()
                }
            }
    }

    fun background() {
        job?.cancel()
        job = null
        processor.gap()
        ble.stop()
        checkpoint()
    }

    override fun onCleared() {
        background()
    }

    fun update(p: Options) {
        val switch = p.demo != prefs.value.demo
        if (switch) {
            checkpoint()
            ble.stop()
            history.value = emptyList()
            devices.value = emptyList()
        }
        prefs.value = p
        if (switch) {
            processor = load()
            lastTick = elapsedRealtime()
            if (p.demo) demo() else live(null)
        }
        if (!p.logging) logs.value = emptyList()
        checkpoint()
    }

    fun restart() {
        demoMs = 0
        lastTick = elapsedRealtime()
        processor = Processor(4.2, 2.1)
        paused.value = false
        history.value = emptyList()
        demo()
        checkpoint()
    }

    fun reset() {
        processor.reset()
        data.value = data.value.copy(trip = 0.0, average = null)
        checkpoint()
    }
}
