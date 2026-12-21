package io.m365

import android.graphics.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.dp
import java.util.Locale
import kotlin.math.*

fun num(n: Double?, places: Int = 0): String {
    if (n == null || !n.isFinite()) return "--"
    return String.format(Locale.US, "%.${places}f", n).removeSuffix(".0")
}

private const val SKY = 0xff50b5eb.toInt()
private const val TEXT = 0xffd0d0d0.toInt()

private data class Dial(
    val x: Int,
    val y: Int,
    val r: Int,
    val title: String,
    val unit: String,
    val min: Int = 0,
    val max: Int = 100,
    val step: Int = 10,
    val sub: Int = 5,
    val start: Int = 75,
    val sweep: Int = 225,
    val color: Int = SKY,
    val precision: Int = 0,
) {
    val ticks = (max - min) * sub / step

    fun at(v: Double) =
        angle(v, min.toDouble(), max.toDouble(), start.toDouble(), sweep.toDouble()).toFloat()
}

private fun layout(miles: Boolean, sensor: String) =
    listOf(
        Dial(161, 175, 126, "CURRENT", "A", -60, 60, 10, 6, 61, 224, 0xffffcf44.toInt(), 1),
        Dial(509, 175, 126, "DUTY", "%", -100, 100, 25, 6, 119, -224, 0xffb78af6.toInt()),
        Dial(335, 150, 133, "POWER", "W", 0, 3000, 1000, 4, 127, 286),
        Dial(
            265,
            548,
            231,
            "SPEED",
            if (miles) "MPH" else "KM/H",
            0,
            if (miles) 50 else 80,
            10,
            if (miles) 8 else 5,
            45,
            270,
            precision = 1,
        ),
        Dial(
            512,
            550,
            127,
            "BATTERY",
            if (miles) "MI" else "KM",
            start = 45,
            sweep = 270,
            color = 0xff24bb29.toInt(),
        ),
        Dial(161, 922, 126, "TEMP", "ESC"),
        Dial(
            509,
            922,
            126,
            "TEMP",
            if (sensor == "BMS") "BMS" else "MOTOR",
            start = 105,
            sweep = -225,
        ),
        Dial(
            335,
            949,
            133,
            "CONSUMP.",
            if (miles) "WH/MI" else "WH/KM",
            -50,
            50,
            10,
            4,
            142,
            256,
            precision = 1,
        ),
    )

private class Renderer(val dials: List<Dial>, val word: String) {
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    val needle =
        Path().apply {
            moveTo(72f, -1f)
            lineTo(95f, -5f)
            lineTo(95f, 5f)
            lineTo(72f, 1f)
            close()
        }
    val edge =
        Path().apply {
            moveTo(72f, -1f)
            lineTo(95f, -5f)
            lineTo(95f, 0f)
            close()
        }

    fun Canvas.label(s: String, y: Float, size: Float, x: Float = 0f, c: Int = TEXT) {
        paint.color = c
        paint.textSize = size
        drawText(s, x, y - (paint.ascent() + paint.descent()) / 2, paint)
    }

    fun Canvas.dial(d: Dial, action: Canvas.() -> Unit) {
        save()
        translate(d.x.toFloat(), d.y.toFloat())
        scale(d.r / 100f, d.r / 100f)
        action()
        restore()
    }

    val background =
        Bitmap.createBitmap(1340, 2192, Bitmap.Config.ARGB_8888).also { bmp ->
            with(Canvas(bmp)) {
                scale(2f, 2f)
                for (d in dials) dial(d) {
                    for ((r, c) in
                        listOf(103f to 0xff252525, 100f to 0xff494949, 97f to 0xff303030)) {
                        paint.color = c.toInt()
                        drawCircle(0f, 0f, r, paint)
                    }
                    paint.color = 0xff3c3c3c.toInt()
                    drawPath(
                        Path().apply {
                            arcTo(-96f, -96f, 96f, 96f, 212f, 137f, true)
                            quadTo(0f, -83f, -81f, -51f)
                            close()
                        },
                        paint,
                    )
                    for (i in 0..d.ticks) {
                        val a = d.start + d.sweep * i.toFloat() / d.ticks
                        val major = i % d.sub == 0
                        save()
                        rotate(a)
                        paint.color = 0xff888888.toInt()
                        paint.strokeWidth = if (major) 1.95f else 1.4f
                        drawLine(if (major) 84f else 87f, 0f, 94f, 0f, paint)
                        restore()
                        if (major) {
                            val v = d.min + d.step * i / d.sub
                            val rad = Math.toRadians(a.toDouble())
                            label(
                                if (d.title == "POWER") "${v/1000}k" else "$v",
                                66.5f * sin(rad).toFloat(),
                                if (d.title == "CURRENT") 10.7f else 11.8f,
                                66.5f * cos(rad).toFloat(),
                                0xff999999.toInt(),
                            )
                        }
                    }
                    when (d.title) {
                        "TEMP" -> {
                            label("TEMP", -40f, 11.8f)
                            label(d.unit, -25f, 11.8f)
                            label("°C", 28f, 11.8f)
                        }
                        "BATTERY" -> {
                            label(d.title, -23f, 11.8f)
                            label(d.unit, -5f, 10f, 53f)
                            label("RANGE", 9f, 10f, 60f)
                        }
                        else -> {
                            label(d.title, -25f, 11.8f)
                            label(d.unit, 28f, 11.8f)
                            if (d.title == "CONSUMP.") label("AVG", 80f, 11f)
                        }
                    }
                }
                paint.typeface = Typeface.DEFAULT_BOLD
                paint.textSkewX = -.22f
                label(if (word == "VESC") "ϟ VESC" else word, 362f, 22f, 539f, 0xff828282.toInt())
                paint.textSkewX = 0f
                paint.typeface = Typeface.DEFAULT
                paint.color = 0xff858585.toInt()
                paint.strokeWidth = 4f
                drawLine(454f, 743f, 500f, 743f, paint)
                drawLine(576f, 743f, 622f, 743f, paint)
                paint.color = 0xff494949.toInt()
                drawCircle(88f, 726f, 34f, paint)
                paint.color = 0xff292929.toInt()
                drawCircle(88f, 726f, 30f, paint)
            }
        }
    val filtered = DoubleArray(dials.size) { Double.NaN }

    fun render(c: Canvas, values: List<Double?>, s: ScooterTelemetry) =
        with(c) {
            drawBitmap(background, null, RectF(0f, 0f, 670f, 1096f), null)
            dials.forEachIndexed { index, d ->
                dial(d) {
                    val v = values[index]
                    val battery = d.title == "BATTERY"
                    if (v != null) {
                        if (battery || d.title == "TEMP")
                            for (i in 0..(v.coerceIn(0.0, 100.0) * d.ticks / 100).toInt()) {
                                val f = i.toFloat() / d.ticks
                                save()
                                rotate(d.start + d.sweep * f)
                                paint.color =
                                    when {
                                        battery -> d.color
                                        f > .85f -> 0xffef5436.toInt()
                                        f > .7f -> 0xffecac42.toInt()
                                        else -> SKY
                                    }
                                paint.alpha = 170
                                paint.strokeWidth = abs(d.sweep) * 1.72f / d.ticks
                                drawLine(90f, 0f, 95f, 0f, paint)
                                restore()
                            }
                        save()
                        rotate(d.at(filtered[index].takeIf { it.isFinite() } ?: v))
                        paint.color = d.color
                        drawPath(needle, paint)
                        paint.color = if (battery) 0xff81eb6a.toInt() else 0xffd5eeff.toInt()
                        drawPath(edge, paint)
                        restore()
                    }
                    if (battery) {
                        label(if (v != null && s.sensors.speed == 0.0) "∞" else "--", 2f, 36f)
                        label(if (v != null) "${num(v)}%" else "--", 32f, 17f)
                    } else {
                        val value = num(v, d.precision)
                        label(value, 2f, min(30f, 156f / value.length))
                    }
                    if (d.title == "CONSUMP.")
                        label(num(s.average?.div(factor(d.unit == "WH/MI")), 1), 54f, 27f)
                }
            }
            label(s.sensors.throttle?.let { "${num(it)}%" } ?: "--", 743f, 21f, 538f)
        }
}

@Composable
fun Cluster(s: ScooterTelemetry, p: Options, quick: () -> Unit) {
    val renderer =
        remember(p.miles, p.sensor, p.word) { Renderer(layout(p.miles, p.sensor), p.word) }
    val values =
        with(s.sensors) {
            listOf(
                current,
                if (p.duty) duty else null,
                s.power,
                speed?.times(factor(p.miles)),
                soc,
                frame,
                when (p.sensor) {
                    "BMS" -> bms
                    "Motor" -> motor
                    else -> null
                },
                s.consumption?.div(factor(p.miles)),
            )
        }
    var frame by remember { mutableIntStateOf(0) }
    LaunchedEffect(renderer, values) {
        val from = renderer.filtered.clone()
        val first = withFrameNanos { it }
        do {
            val progress = withFrameNanos { ((it - first) / 100000000.0).coerceAtMost(1.0) }
            values.forEachIndexed { i, v ->
                renderer.filtered[i] =
                    when {
                        v == null -> Double.NaN
                        !from[i].isFinite() -> v
                        else -> from[i] + (v - from[i]) * progress
                    }
            }
            frame++
        } while (progress < 1.0)
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val u = minOf(maxWidth / 670, maxHeight / 1096)
        val x = (maxWidth - u * 670) / 2
        val y = (maxHeight - u * 1096) / 2
        Canvas(Modifier.fillMaxSize()) {
            frame
            val f = minOf(size.width / 670, size.height / 1096)
            with(drawContext.canvas.nativeCanvas) {
                save()
                translate((size.width - 670 * f) / 2, (size.height - 1096 * f) / 2)
                scale(f, f)
                renderer.render(this, values, s)
                restore()
            }
        }
        IconButton(quick, Modifier.offset(x + u * 88 - 24.dp, y + u * 726 - 24.dp).size(48.dp)) {
            Icon(Icons.Default.Settings, "Gauge settings", Modifier.size(u * 40))
        }
    }
}
