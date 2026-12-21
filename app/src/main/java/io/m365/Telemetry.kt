package io.m365

import java.util.Locale
import kotlin.math.*

enum class Quality {
    MEASURED,
    DERIVED,
    ESTIMATED,
    DEMO,
    UNAVAILABLE,
    STALE,
}

data class Sensors(
    val speed: Double? = null,
    val soc: Double? = null,
    val voltage: Double? = null,
    val current: Double? = null,
    val frame: Double? = null,
    val motor: Double? = null,
    val bms: Double? = null,
    val odo: Double? = null,
    val duty: Double? = null,
    val throttle: Double? = null,
    val brake: Double? = null,
)

data class ScooterTelemetry(
    val stamp: Long? = null,
    val sensors: Sensors = Sensors(),
    val power: Double? = null,
    val consumption: Double? = null,
    val trip: Double = 0.0,
    val average: Double? = null,
    val range: Double? = null,
    val uptime: Long = 0,
    val demo: Boolean = false,
    val stale: Boolean = false,
) {
    fun quality(value: Double?, derived: Boolean = false) =
        when {
            stale -> Quality.STALE
            value == null -> Quality.UNAVAILABLE
            demo -> Quality.DEMO
            derived -> Quality.DERIVED
            else -> Quality.MEASURED
        }
}

fun clock(seconds: Long) =
    String.format(Locale.US, "%02d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60)

fun factor(miles: Boolean) = if (miles) .621371192 else 1.0

fun angle(value: Double, min: Double, max: Double, start: Double, sweep: Double) =
    start + sweep * ((value - min) / (max - min)).coerceIn(0.0, 1.0)

fun Double?.valid() = this?.takeIf { it.isFinite() }

class Processor(var trip: Double = 0.0, var energy: Double = 0.0, var complete: Boolean = true) {
    private var previous: Long? = null

    fun gap() {
        previous = null
    }

    fun reset() {
        trip = 0.0
        energy = 0.0
        complete = true
        gap()
    }

    fun sample(
        now: Long,
        raw: Sensors,
        uptime: Long = 0,
        demo: Boolean = false,
        stale: Boolean = false,
    ): ScooterTelemetry {
        val speed = raw.speed.valid()?.takeIf { it in 0.0..150.0 }
        val s =
            if (stale) Sensors()
            else
                raw.copy(
                    speed = speed,
                    voltage = raw.voltage.valid(),
                    current = raw.current.valid(),
                )
        val p =
            s.voltage?.let { v ->
                s.current?.let { (v * it).valid()?.takeIf { w -> abs(w) < 100000 } }
            }
        val dt = now - (previous ?: now)
        if (s.speed != null && dt in 1..1200) {
            trip += s.speed * dt / 3600000
            if (p != null) energy += p * dt / 3600000 else if (s.speed > 0) complete = false
        }
        previous = if (s.speed == null) null else now
        val consumption =
            if (s.speed == null || p == null) null else if (s.speed < 1) 0.0 else p / s.speed
        return ScooterTelemetry(
            now,
            s,
            p,
            consumption,
            trip,
            if (complete && trip > 0) (energy / trip).valid() else null,
            null,
            uptime,
            demo,
            stale,
        )
    }
}

object Ride {
    fun sensors(seconds: Double): Sensors {
        val t = seconds % 60
        val v =
            when {
                t < 8 -> 0.0
                t < 17 -> (t - 8) * 2.5
                t < 28 -> 22.5
                t < 43 -> 22.5 + 2 * sin((t - 28) * PI * 2 / 15)
                else -> max(0.0, 22.5 - (t - 43) * 2.5)
            }
        val i =
            when {
                v == 0.0 -> 0.0
                t < 17 -> 12.0
                t < 43 -> 5.4 + sin(t * 1.8)
                else -> -4.2
            }
        val heat = 6 * (1 - cos(t * PI / 30))
        val cycles = floor(seconds / 60)
        val distance =
            (cycles * 787.5 +
                when {
                    t < 8 -> 0.0
                    t < 17 -> 1.25 * (t - 8).pow(2)
                    t < 43 ->
                        101.25 +
                            22.5 * (t - 17) +
                            (if (t > 28) 15 / PI * (1 - cos((t - 28) * PI * 2 / 15)) else 0.0)
                    else -> 787.5 - 1.25 * max(0.0, 52 - t).pow(2)
                }) / 3600
        val charge = max(0.0, 89 - distance * 10 / 2.8)
        return Sensors(
            v,
            charge,
            32.7 + charge * .08 - i * .13,
            i,
            17 + heat,
            18 + heat * 1.4,
            19 + heat * .25,
            11.7 + distance,
            v * 3.5,
            max(i * 7, 0.0),
            max(-i * 9, 0.0),
        )
    }
}
