package io.m365

import android.bluetooth.BluetoothAdapter
import android.content.*
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.util.Locale
import kotlin.math.*

private val orange = Color(0xffe67322)
private val gray = Color(0xffd0d0d0)
private val matte = Color(0xff303030)
private val bar = Brush.verticalGradient(listOf(Color(0xff393939), Color(0xff494949)))

class MainActivity : ComponentActivity() {
    private val vm: TelemetryViewModel by viewModels()
    private val radio =
        object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                if (
                    !vm.prefs.value.demo &&
                        i.getIntExtra(BluetoothAdapter.EXTRA_STATE, -1) ==
                            BluetoothAdapter.STATE_OFF
                ) {
                    vm.ble.stop()
                    vm.status.value = "Turn on Bluetooth"
                }
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(
                colors =
                    darkColors(
                        primary = orange,
                        secondary = orange,
                        surface = matte,
                        onSurface = gray,
                    )
            ) {
                Surface(Modifier.fillMaxSize(), color = matte, contentColor = gray) { Panel(vm) }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        ContextCompat.registerReceiver(
            this,
            radio,
            IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED),
            ContextCompat.RECEIVER_EXPORTED,
        )
        vm.resume()
    }

    override fun onStop() {
        unregisterReceiver(radio)
        if (!isChangingConfigurations) vm.background()
        super.onStop()
    }
}

@Composable
private fun Panel(vm: TelemetryViewModel) {
    val p by vm.prefs.collectAsStateWithLifecycle()
    val s by vm.data.collectAsStateWithLifecycle()
    val state by vm.status.collectAsStateWithLifecycle()
    val pause by vm.paused.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableIntStateOf(2) }
    var page by rememberSaveable { mutableIntStateOf(2) }
    var quick by rememberSaveable { mutableStateOf(false) }
    val status =
        when {
            p.demo -> if (pause) "DEMO paused" else "DEMO mode"
            s.stale -> "Telemetry unavailable · stale"
            else -> state
        }
    BoxWithConstraints(Modifier.safeDrawingPadding()) {
        val w = minOf(maxWidth, maxHeight * .68f)
        val u = w.value / 670
        val nav = (maxHeight * .068f).coerceIn(42.dp, 64.dp)
        val bottom = (maxHeight * .05f).coerceIn(40.dp, 56.dp)
        Column(Modifier.align(Alignment.Center).width(w).fillMaxHeight()) {
            Row(Modifier.fillMaxWidth().height(nav).background(bar)) {
                listOf("Start", "Dashboard", "RT Data").forEachIndexed { i, name ->
                    Box(
                        Modifier.weight(1f).fillMaxHeight().clickable {
                            tab = i
                            if (tab == 2) page = 2
                        },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(name, color = if (i == tab) orange else gray, fontSize = (u * 23).sp)
                        if (i == tab)
                            Spacer(
                                Modifier.align(Alignment.BottomCenter)
                                    .height(3.dp)
                                    .fillMaxWidth()
                                    .background(orange)
                            )
                    }
                }
            }
            Box(
                Modifier.weight(1f).fillMaxWidth().pointerInput(tab) {
                    if (tab == 2) {
                        var drag = 0f
                        detectHorizontalDragGestures(
                            onDragStart = { drag = 0f },
                            onDragEnd = {
                                if (abs(drag) > 40.dp.toPx())
                                    page = (page - if (drag > 0) 1 else -1).coerceIn(0, 3)
                            },
                        ) { _, dx ->
                            drag += dx
                        }
                    }
                }
            ) {
                when {
                    tab == 0 -> Start(vm, p, status)
                    tab == 1 -> Metrics(vm, p, s, 4, status)
                    page == 2 -> Cluster(s, p) { quick = true }
                    else -> Metrics(vm, p, s, page, status)
                }
                if (tab == 2)
                    Column(Modifier.align(Alignment.BottomEnd)) {
                        repeat(4) { i ->
                            Box(
                                Modifier.width(32.dp)
                                    .height(maxOf(24.dp, (u * 28).dp))
                                    .semantics {
                                        contentDescription = "Page ${i+1}"
                                        selected = page == i
                                    }
                                    .clickable { page = i },
                                contentAlignment = Alignment.Center,
                            ) {
                                Spacer(
                                    Modifier.size((15 * u).dp)
                                        .background(
                                            if (i == page) Color.White else Color.Gray,
                                            CircleShape,
                                        )
                                )
                            }
                        }
                    }
            }
            val k = factor(p.miles)
            fun dist(d: Double?) = d?.let { String.format(Locale.US, "%.1f", it * k) } ?: "--"
            Column(
                Modifier.align(Alignment.CenterHorizontally)
                    .fillMaxWidth(.77f)
                    .padding(bottom = (10 * u).dp)
            ) {
                Row {
                    listOf("ODOMETER", "TRIP", "UP-TIME").forEach {
                        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                            Text(it, fontSize = (15 * u).sp)
                        }
                    }
                }
                Row(
                    Modifier.border(
                            1.dp,
                            Color.DarkGray,
                            androidx.compose.foundation.shape.RoundedCornerShape(5.dp),
                        )
                        .background(Color(0xff2c2c2c))
                ) {
                    listOf(dist(s.sensors.odo), dist(s.trip), clock(s.uptime)).forEach {
                        Box(
                            Modifier.weight(1f).height((41 * u).dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                it,
                                fontFamily = FontFamily.Monospace,
                                fontSize = (minOf(27f, 258f / max(1, it.length)) * u).sp,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
            Row(
                Modifier.height(bottom).fillMaxWidth().background(bar),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton({ tab = 0 }, Modifier.weight(1f)) {
                    Icon(Icons.Default.Settings, "Settings", Modifier.size((42 * u).dp))
                }
                Box(
                    Modifier.weight(3.2f).fillMaxHeight().border(1.dp, Color.DarkGray).clickable {
                        tab = 0
                    },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        status,
                        fontSize = (21 * u).sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Column(
                    Modifier.weight(1f).clickable {
                        page = (page + 1) % 4
                        tab = 2
                    },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text("CAN", fontSize = (24 * u).sp)
                    Text("⟶", fontSize = (20 * u).sp)
                }
            }
        }
    }
    if (quick)
        AlertDialog(
            onDismissRequest = { quick = false },
            title = { Text("Gauge settings") },
            text = { Column(Modifier.verticalScroll(rememberScrollState())) { Settings(vm, p) } },
            confirmButton = { TextButton({ quick = false }) { Text("Done") } },
        )
}

@Composable
private fun Option(label: String, value: String, action: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = action).padding(vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.weight(1f))
        Text(value, color = orange)
    }
    Divider()
}

@Composable
private fun Settings(vm: TelemetryViewModel, p: Options) {
    Option("Units", if (p.miles) "mph" else "km/h") { vm.update(p.copy(miles = !p.miles)) }
    val sources = listOf("Motor", "BMS", "Disabled", "Aftermarket")
    Option("Temperature", p.sensor) {
        vm.update(p.copy(sensor = sources[(sources.indexOf(p.sensor) + 1) % sources.size]))
    }
    Option("Duty", if (p.duty) "Sensor" else "Disabled") { vm.update(p.copy(duty = !p.duty)) }
    Option("Update target", "${p.hz} Hz") { vm.update(p.copy(hz = 15 - p.hz)) }
    Option(
        "Wordmark",
        when (p.word) {
            "VESC" -> "VESC"
            "" -> "Hidden"
            else -> "Custom"
        },
    ) {
        vm.update(
            p.copy(
                word =
                    when (p.word) {
                        "VESC" -> "M365"
                        "" -> "VESC"
                        else -> ""
                    }
            )
        )
    }
    if (p.word != "VESC" && p.word != "")
        OutlinedTextField(
            p.word,
            { vm.update(p.copy(word = it.take(10))) },
            label = { Text("Custom wordmark") },
            singleLine = true,
        )
}

@Composable
private fun Start(vm: TelemetryViewModel, p: Options, status: String) {
    val devices by vm.devices.collectAsStateWithLifecycle()
    val logs by vm.logs.collectAsStateWithLifecycle()
    val paused by vm.paused.collectAsStateWithLifecycle()
    var confirmed by remember(p.demo) { mutableStateOf(false) }
    var reset by remember { mutableStateOf(false) }
    val launcher =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            grants ->
            if (permissions.all { grants[it] == true }) vm.ble.scan()
            else vm.status.value = "Grant Bluetooth access in Settings"
        }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp)) {
        Text("Xiaomi M365", color = orange, fontSize = 21.sp)
        Text(status)
        Option("Demo mode", if (p.demo) "On" else "Off") { vm.update(p.copy(demo = !p.demo)) }
        if (p.demo)
            Row {
                TextButton({ vm.paused.value = !paused }) { Text(if (paused) "Start" else "Pause") }
                TextButton(vm::restart) { Text("Restart demo") }
            }
        else {
            Row {
                TextButton({ launcher.launch(permissions) }) { Text("Scan") }
                TextButton(vm.ble::stop) { Text("Stop / Disconnect") }
            }
            Text(
                "Only connect to your known plaintext M365. Encrypted firmware requires authentication. Android 8–11: enable Location.",
                fontSize = 13.sp,
            )
            Option("Plaintext confirmed", if (confirmed) "Yes" else "No") { confirmed = !confirmed }
            devices.forEach { d ->
                Option("${d.name} · ${d.signal} dBm\n${d.address}", "Connect") {
                    vm.ble.connect(d, confirmed)
                }
            }
        }
        Settings(vm, p)
        Text(
            "-- means unavailable. Motor, aftermarket, duty and throttle have no verified M365 source. ESC shows controller frame temperature. BMS is a cell sensor.",
            fontSize = 13.sp,
        )
        Option("Trip", if (reset) "Confirm reset" else "Reset") {
            if (reset) vm.reset()
            reset = !reset
        }
        Option("RX hex log", if (p.logging) "On" else "Off") {
            vm.update(p.copy(logging = !p.logging))
        }
        if (p.logging)
            logs.forEach { Text(it, fontFamily = FontFamily.Monospace, fontSize = 11.sp) }
    }
}

@Composable
private fun Metrics(
    vm: TelemetryViewModel,
    p: Options,
    s: ScooterTelemetry,
    page: Int,
    status: String,
) {
    val history by vm.history.collectAsStateWithLifecycle()
    val k = factor(p.miles)
    val unit = if (p.miles) "mi" else "km"
    Column(
        Modifier.fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 18.dp, end = 32.dp, top = 16.dp, bottom = 80.dp)
    ) {
        Text(
            listOf("Overview", "Telemetry", "RT Data", "ESC / BMS", "Dashboard")[page],
            color = orange,
            fontSize = 22.sp,
        )
        Text(status)
        @Composable
        fun metric(
            name: String,
            unit: String,
            graph: Boolean = false,
            value: (ScooterTelemetry) -> Double?,
        ) {
            Row(Modifier.fillMaxWidth().padding(vertical = 9.dp)) {
                Text(name, Modifier.weight(1f))
                Text("${num(value(s),2)} $unit")
            }
            Divider()
            if (graph && page == 4 && value(s) != null) {
                val points = history.map(value)
                Canvas(Modifier.fillMaxWidth().height(46.dp).background(Color(0xff292929))) {
                    val lo = min(0.0, points.filterNotNull().minOrNull() ?: 0.0)
                    val hi = max(1.0, points.filterNotNull().maxOrNull() ?: 1.0)
                    fun point(i: Int, v: Double) =
                        Offset(
                            size.width * (120 - points.size + i) / 119,
                            size.height * (.95f - .9f * ((v - lo) / (hi - lo)).toFloat()),
                        )
                    for (i in 1 until points.size) {
                        val a = points[i - 1] ?: continue
                        val b = points[i] ?: continue
                        drawLine(Color(0xff52b9eb), point(i - 1, a), point(i, b), 2f)
                    }
                }
            }
        }
        if (page != 3)
            metric("Speed", if (p.miles) "mph" else "km/h", true) { it.sensors.speed?.times(k) }
        metric("Battery", "%") { it.sensors.soc }
        metric("Voltage", "V") { it.sensors.voltage }
        metric("Current", "A", true) { it.sensors.current }
        metric("Power", "W", true) { it.power }
        if (page != 0) {
            metric("ESC frame", "°C", true) { it.sensors.frame }
            metric("BMS", "°C") { it.sensors.bms }
            if (page != 3) {
                metric("Motor", "°C") { if (p.sensor == "Motor") it.sensors.motor else null }
                metric("Consumption", "Wh/$unit") { it.consumption?.div(k) }
                metric("Trip", unit) { it.trip * k }
            }
            if (page != 4) {
                metric("Duty", "%") { if (p.duty) it.sensors.duty else null }
                metric("Throttle", "%") { it.sensors.throttle }
                metric("Brake", "%") { it.sensors.brake }
            }
        }
    }
}
