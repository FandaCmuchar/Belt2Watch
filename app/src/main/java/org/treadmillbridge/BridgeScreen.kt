package org.treadmillbridge

import android.bluetooth.BluetoothDevice
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale
import kotlin.math.roundToInt

private val bridgeColors = darkColorScheme(
    background = Color(0xff11161f),
    surface = Color(0xff1b2432),
    surfaceContainerHighest = Color(0xff1b2432),
    primary = Color(0xff98c7ff),
    onPrimary = Color(0xff00214a)
)
private val connectedColor = Color(0xff59dd91)

private enum class BridgeDestination(val label: String) {
    TREADMILL("Treadmill"),
    SIMULATION("Simulation")
}

@Composable
internal fun BridgeScreen(
    treadmillName: String?,
    treadmillStatus: String,
    scanStatus: String,
    onStopScan: () -> Unit,
    watchStatus: String,
    watchSubscribed: Boolean,
    watches: List<WatchPeer>,
    preferredWatch: BluetoothDevice?,
    activeWatch: BluetoothDevice?,
    onChooseWatch: (BluetoothDevice?) -> Unit,
    outputStatus: String,
    error: String?,
    reading: TreadmillReading?,
    running: Boolean,
    pairing: Boolean,
    onPairWatch: () -> Unit,
    onStopPairing: () -> Unit,
    diagnostics: Boolean,
    preset: Double,
    candidates: List<Map.Entry<BluetoothDevice, NearbyTreadmill>>,
    remembered: BluetoothDevice?,
    onScan: () -> Unit,
    onSelect: (BluetoothDevice, String) -> Unit,
    onToggleBridge: () -> Unit,
    onUseTreadmill: () -> Unit,
    onConfirmSimulation: (Double) -> Unit
) {
    var destination by rememberSaveable { mutableStateOf(BridgeDestination.TREADMILL) }
    val screenState = rememberSaveableStateHolder()
    var treadmillPickerOpen by rememberSaveable { mutableStateOf(false) }
    var watchPickerOpen by rememberSaveable { mutableStateOf(false) }
    val openWatchPicker = {
        watchPickerOpen = true
        onPairWatch()
    }
    val watchDevice = activeWatch ?: preferredWatch
    val watchName = if (watchDevice != null) {
        watches.firstOrNull { it.device == watchDevice }?.label
    } else {
        watches.singleOrNull()?.label
    }
    var simulationUnit by rememberSaveable { mutableStateOf(SimulatedUnit.SPEED) }
    var simulationDraft by rememberSaveable { mutableIntStateOf(simulationUnit.valueFor(preset)) }
    LaunchedEffect(treadmillPickerOpen) {
        if (treadmillPickerOpen) onScan() else onStopScan()
    }
    BackHandler(destination != BridgeDestination.TREADMILL) {
        destination = BridgeDestination.TREADMILL
    }

    MaterialTheme(colorScheme = bridgeColors) {
        if (treadmillPickerOpen) {
            AlertDialog(
                onDismissRequest = { treadmillPickerOpen = false },
                title = { Text("Choose treadmill") },
                text = {
                    Column(
                        Modifier.fillMaxWidth().heightIn(max = 350.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (error != null) Text(error, color = MaterialTheme.colorScheme.error)
                        BluetoothDevices(treadmillName, scanStatus, candidates, remembered, onScan) { device, name ->
                            onSelect(device, name)
                            treadmillPickerOpen = false
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { treadmillPickerOpen = false }) { Text("Done") } }
            )
        }
        if (watchPickerOpen) {
            WatchPicker(
                running = running,
                pairing = pairing,
                watchStatus = watchStatus,
                error = error,
                watches = watches,
                preferred = preferredWatch,
                active = activeWatch,
                onChooseWatch = onChooseWatch,
                onStopPairing = {
                    onStopPairing()
                    watchPickerOpen = false
                },
                onDismiss = { watchPickerOpen = false }
            )
        }
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val wide = maxWidth >= 600.dp
            Scaffold(bottomBar = {
                if (!wide) {
                    NavigationBar {
                        for (item in BridgeDestination.entries) {
                            NavigationBarItem(
                                selected = destination == item,
                                onClick = { destination = item },
                                icon = { NavigationIcon(item) },
                                label = { Text(item.label) }
                            )
                        }
                    }
                }
            }) { insets ->
                Row(Modifier.fillMaxSize().padding(insets)) {
                    if (wide) {
                        NavigationRail(Modifier.fillMaxHeight().width(96.dp)) {
                            for (item in BridgeDestination.entries) {
                                NavigationRailItem(
                                    modifier = Modifier.weight(1f).width(80.dp),
                                    selected = destination == item,
                                    onClick = { destination = item },
                                    icon = { NavigationIcon(item) },
                                    label = { Text(item.label) }
                                )
                            }
                        }
                    }
                    screenState.SaveableStateProvider(destination.name) {
                        Box(Modifier.weight(1f).fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                            Column(
                                Modifier.widthIn(max = if (wide) 900.dp else 560.dp).fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                                    val contentHeight = maxHeight
                                    val fontScale = LocalDensity.current.fontScale
                                    val compact = maxHeight < (if (wide) 345.dp else 490.dp) * fontScale
                                    val roomy = maxHeight >= 560.dp * fontScale
                                    val gap = if (roomy) 16.dp else 8.dp
                                    val devicePadding = if (roomy) 18.dp else 10.dp
                                    val metrics: @Composable () -> Unit = {
                                        val measurement = when (destination) {
                                            BridgeDestination.TREADMILL -> reading
                                            BridgeDestination.SIMULATION ->
                                                if (diagnostics) TreadmillReading(preset, null, null) else null
                                        }
                                        LiveMetrics(measurement, compact, singleRow = compact && !wide, roomy = roomy)
                                        if (running) Text(outputStatus, color = MaterialTheme.colorScheme.primary)
                                    }
                                    val watchCard: @Composable () -> Unit = {
                                        WatchConnection(watchName, watchStatus, watchSubscribed, devicePadding, openWatchPicker)
                                    }
                                    val treadmillCard: @Composable () -> Unit = {
                                        DeviceCard(
                                            role = "Treadmill",
                                            name = treadmillName,
                                            status = if (reading != null) "Receiving live data" else treadmillStatus,
                                            active = reading != null,
                                            verticalPadding = devicePadding,
                                            onClick = { treadmillPickerOpen = true },
                                            icon = { TreadmillIcon() }
                                        )
                                    }
                                    val dial: @Composable () -> Unit = {
                                        SimulatedSpeedControls(
                                            unit = simulationUnit,
                                            roomy = roomy,
                                            draft = simulationDraft,
                                            speed = preset,
                                            activeSource = diagnostics,
                                            transmitting = diagnostics && running && watchSubscribed,
                                            onUnit = { unit ->
                                                if (unit != simulationUnit) {
                                                    simulationUnit = unit
                                                    simulationDraft = unit.valueFor(preset)
                                                }
                                            },
                                            onDraft = { update -> simulationDraft = update(simulationDraft) }
                                        )
                                    }
                                    Column(
                                        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = maxHeight),
                                        verticalArrangement = Arrangement.spacedBy(gap)
                                    ) {
                                        if (error != null) Text(error, color = MaterialTheme.colorScheme.error)
                                        if (wide) {
                                            Row(
                                                Modifier.fillMaxWidth().heightIn(min = if (error == null && !compact) contentHeight else 0.dp),
                                                horizontalArrangement = Arrangement.spacedBy(if (roomy) 24.dp else 12.dp),
                                                verticalAlignment = if (compact) Alignment.Top else Alignment.CenterVertically
                                            ) {
                                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(gap)) {
                                                    metrics()
                                                    watchCard()
                                                }
                                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(gap)) {
                                                    if (destination == BridgeDestination.TREADMILL) treadmillCard()
                                                    else dial()
                                                }
                                            }
                                        } else {
                                            metrics()
                                            watchCard()
                                            if (destination == BridgeDestination.TREADMILL) {
                                                treadmillCard()
                                            } else {
                                                if (!compact) Spacer(Modifier.weight(1f))
                                                dial()
                                            }
                                        }
                                    }
                                }
                                if (destination == BridgeDestination.TREADMILL) {
                                    val primaryLabel = when {
                                        running -> "Stop bridge"
                                        treadmillName == null -> "Choose treadmill"
                                        else -> "Start bridge"
                                    }
                                    if (running && diagnostics && treadmillName != null) {
                                        TextButton(
                                            onClick = onUseTreadmill,
                                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                        ) { Text("Use treadmill speed") }
                                    }
                                    Button(
                                        onClick = {
                                            when {
                                                running -> onToggleBridge()
                                                treadmillName == null -> treadmillPickerOpen = true
                                                else -> {
                                                    if (diagnostics) onUseTreadmill()
                                                    onToggleBridge()
                                                }
                                            }
                                        },
                                        modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp)
                                    ) { Text(primaryLabel) }
                                } else {
                                    SimulationActions(
                                        running = running,
                                        liveSource = !diagnostics,
                                        onStop = onToggleBridge,
                                        onApply = { onConfirmSimulation(simulationUnit.speedAt(simulationDraft)) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SimulationActions(running: Boolean, liveSource: Boolean, onStop: () -> Unit, onApply: () -> Unit) {
    val label = when {
        !running -> "Start simulation"
        liveSource -> "Use simulated speed"
        else -> "Apply speed"
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val stack = running && maxWidth < 285.dp * LocalDensity.current.fontScale
        if (stack) {
            Column(Modifier.fillMaxWidth()) {
                TextButton(onClick = onStop, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Text("Stop bridge")
                }
                Button(onClick = onApply, modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp)) {
                    Text(label)
                }
            }
        } else {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (running) {
                    TextButton(onClick = onStop, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text("Stop bridge")
                    }
                }
                Button(onClick = onApply, modifier = Modifier.weight(1f).heightIn(min = 54.dp)) {
                    Text(label)
                }
            }
        }
    }
}

@Composable
private fun NavigationIcon(destination: BridgeDestination) {
    if (destination == BridgeDestination.TREADMILL) {
        TreadmillIcon()
        return
    }
    val color = MaterialTheme.colorScheme.onSurface
    Canvas(Modifier.size(22.dp)) {
        val stroke = 2.dp.toPx()
        drawArc(color, 180f, 180f, false, style = androidx.compose.ui.graphics.drawscope.Stroke(stroke))
        drawLine(
            color, Offset(size.width * 0.5f, size.height * 0.5f),
            Offset(size.width * 0.72f, size.height * 0.22f), stroke, StrokeCap.Round
        )
    }
}

@Composable
private fun WatchPicker(
    running: Boolean,
    pairing: Boolean,
    watchStatus: String,
    error: String?,
    watches: List<WatchPeer>,
    preferred: BluetoothDevice?,
    active: BluetoothDevice?,
    onChooseWatch: (BluetoothDevice?) -> Unit,
    onStopPairing: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Receiving watch") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("Add the bridge from your watch’s sensor menu.")
                Text(error ?: watchStatus, style = MaterialTheme.typography.bodySmall)
                if (running || pairing) {
                    TextButton(onClick = { onChooseWatch(null); onDismiss() }) {
                        Text(if (preferred == null) "Automatic · selected" else "Automatic")
                    }
                }
                for (watch in watches) {
                    val status = when {
                        watch.device == active -> if (running) "Selected for pace" else "Ready for workout"
                        watch.device == preferred -> "Selected · waiting for watch to request speed"
                        watch.subscribed -> "Ready"
                        else -> "Waiting for watch to request speed"
                    }
                    TextButton(
                        onClick = { onChooseWatch(watch.device); onDismiss() },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.fillMaxWidth()) {
                            Text(watch.label)
                            Text(status, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                if (preferred != null && watches.none { it.device == preferred }) {
                    Text("Selected watch disconnected.")
                }
            }
        },
        dismissButton = {
            if (pairing) TextButton(onClick = onStopPairing) { Text("Stop pairing") }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } }
    )
}

@Composable
private fun WatchConnection(name: String?, status: String, subscribed: Boolean, verticalPadding: Dp, onClick: () -> Unit) {
    DeviceCard(
        role = "Running watch",
        name = name,
        status = if (subscribed) "Ready to receive speed" else status,
        active = subscribed,
        verticalPadding = verticalPadding,
        onClick = onClick,
        icon = { WatchIcon() }
    )
}

@Composable
private fun DeviceCard(
    role: String,
    name: String?,
    status: String,
    active: Boolean,
    verticalPadding: Dp,
    onClick: () -> Unit,
    icon: @Composable () -> Unit
) {
    Card(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = verticalPadding),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.size(36.dp), contentAlignment = Alignment.Center) { icon() }
            Column(Modifier.weight(1f)) {
                Text(role, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                if (name != null) {
                    Text(name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                }
                Text(
                    if (active) "●  $status" else status,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (active) connectedColor else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text("›", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleLarge)
        }
    }
}

@Composable
private fun WatchIcon() {
    val color = MaterialTheme.colorScheme.primary
    Canvas(Modifier.size(22.dp)) {
        val stroke = 2.dp.toPx()
        val center = Offset(size.width / 2, size.height / 2)
        drawCircle(color, size.minDimension * 0.29f, center,
            style = androidx.compose.ui.graphics.drawscope.Stroke(stroke))
        drawLine(color, Offset(center.x, size.height * 0.08f), Offset(center.x, size.height * 0.19f), stroke, StrokeCap.Round)
        drawLine(color, Offset(center.x, size.height * 0.81f), Offset(center.x, size.height * 0.92f), stroke, StrokeCap.Round)
        drawLine(color, Offset(center.x, size.height * 0.37f), center, stroke, StrokeCap.Round)
        drawLine(color, center, Offset(size.width * 0.61f, size.height * 0.56f), stroke, StrokeCap.Round)
    }
}

@Composable
private fun LiveMetrics(reading: TreadmillReading?, compact: Boolean, singleRow: Boolean, roomy: Boolean) {
    val speed = reading?.speedKmh
    val distance = reading?.distanceMeters?.let { "${decimal(it / 1000.0, 2)} km" }
    val incline = reading?.inclinePercent?.let { "${decimal(it, 1)}%" }
    if (singleRow) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            SpeedMetric(speed, compact, roomy, Modifier.weight(1.5f))
            Metric("Distance", distance, Modifier.weight(1f), compact = true)
            Metric("Incline", incline, Modifier.weight(1f), compact = true)
        }
    } else {
        SpeedMetric(speed, compact, roomy, Modifier.fillMaxWidth())
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Metric("Distance", distance, Modifier.weight(1f))
            Metric("Incline", incline, Modifier.weight(1f))
        }
    }
}

@Composable
private fun SpeedMetric(speed: Double?, compact: Boolean, roomy: Boolean, modifier: Modifier) {
    Card(modifier) {
        Column(
            Modifier.fillMaxWidth().padding(if (compact) 6.dp else if (roomy) 24.dp else 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            FitMetricText("Current speed", if (compact) MaterialTheme.typography.labelMedium else MaterialTheme.typography.bodyLarge)
            val numberStyle = when {
                compact -> MaterialTheme.typography.headlineMedium
                roomy -> MaterialTheme.typography.displayLarge
                else -> MaterialTheme.typography.displayMedium
            }
            FitMetricText(speed?.let { decimal(it, 1) } ?: "—", numberStyle.copy(fontWeight = FontWeight.Bold))
            Text("km/h", style = MaterialTheme.typography.labelMedium)
            FitMetricText(
                pace(speed),
                if (compact) MaterialTheme.typography.labelMedium else MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
private fun ColumnScope.BluetoothDevices(
    treadmillName: String?,
    status: String,
    candidates: List<Map.Entry<BluetoothDevice, NearbyTreadmill>>,
    remembered: BluetoothDevice?,
    onScan: () -> Unit,
    onSelect: (BluetoothDevice, String) -> Unit
) {
    Connection(treadmillName ?: "No treadmill selected", status, false)
    var showAll by rememberSaveable { mutableStateOf(false) }
    val likely = candidates.filter { it.key == remembered || it.value.likelyTreadmill }
    if (candidates.isNotEmpty()) {
        if (showAll || likely.isNotEmpty()) {
            Text("Estimated distance from Bluetooth signal", style = MaterialTheme.typography.bodySmall)
        } else {
            Text("No likely treadmills detected yet.", style = MaterialTheme.typography.bodySmall)
        }
    }
    val visibleDevices = if (showAll) candidates else likely
    LazyColumn(
        modifier = Modifier.weight(1f).fillMaxWidth(),
        reverseLayout = true,
        verticalArrangement = Arrangement.Bottom
    ) {
        items(visibleDevices, key = { it.key.address }) { (device, candidate) ->
            TextButton(
                onClick = { onSelect(device, candidate.name) },
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (device == remembered || candidate.likelyTreadmill) TreadmillIcon()
                    Column(Modifier.weight(1f)) {
                        Text(candidate.name, fontWeight = FontWeight.SemiBold)
                        val hint = when {
                            device == remembered -> "Last used treadmill"
                            candidate.advertisesFtms -> "Advertises fitness data"
                            candidate.likelyTreadmill -> "Likely treadmill"
                            else -> null
                        }
                        val signal = "${candidate.rssiDbm} dBm · ${estimatedDistance(candidate.approximateMeters)}"
                        Text(listOfNotNull(hint, signal).joinToString(" · "), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
    if (likely.size < candidates.size) {
        TextButton(
            onClick = { showAll = !showAll },
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
        ) {
            Text(if (showAll) "Show likely treadmills only" else "Show all devices (${candidates.size})")
        }
    }
    TextButton(
        onClick = onScan,
        modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp)
    ) { Text("Rescan") }
}

@Composable
private fun Connection(name: String, status: String, connected: Boolean) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text(status, color = if (connected) connectedColor else MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Metric(label: String, value: String?, modifier: Modifier, compact: Boolean = false) {
    Card(modifier) {
        Column(Modifier.fillMaxWidth().padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            FitMetricText(label, if (compact) MaterialTheme.typography.labelMedium else MaterialTheme.typography.bodyLarge)
            val valueStyle = if (compact) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge
            FitMetricText(value ?: "—", valueStyle.copy(fontWeight = FontWeight.Bold))
        }
    }
}

@Composable
private fun FitMetricText(text: String, style: TextStyle, color: Color = Color.Unspecified) {
    val measurer = rememberTextMeasurer()
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val widthPx = with(LocalDensity.current) { maxWidth.roundToPx() }
        var size = style.fontSize.value
        val minimum = minOf(size, 10f)
        var fitted = style
        while (size > minimum &&
            measurer.measure(text, style = fitted, softWrap = false, maxLines = 1).size.width > widthPx
        ) {
            size = (size - 1).coerceAtLeast(minimum)
            fitted = style.copy(fontSize = size.sp)
        }
        Text(
            text,
            modifier = Modifier.fillMaxWidth(),
            color = color,
            style = fitted,
            textAlign = TextAlign.Center,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private fun decimal(value: Double, places: Int): String = "%.${places}f".format(Locale.getDefault(), value)

private fun pace(speed: Double?): String {
    if (speed == null || speed <= 0) return "— min/km"
    val seconds = (3600 / speed).roundToInt()
    return "%d:%02d min/km".format(Locale.getDefault(), seconds / 60, seconds % 60)
}

@Composable
private fun TreadmillIcon() {
    val color = MaterialTheme.colorScheme.primary
    Canvas(Modifier.size(22.dp)) {
        val stroke = 2.dp.toPx()
        fun segment(x1: Float, y1: Float, x2: Float, y2: Float) {
            drawLine(color, Offset(x1 * size.width, y1 * size.height),
                Offset(x2 * size.width, y2 * size.height), stroke, StrokeCap.Round)
        }
        segment(0.1f, 0.83f, 0.89f, 0.68f)
        segment(0.69f, 0.71f, 0.58f, 0.25f)
        segment(0.53f, 0.25f, 0.83f, 0.25f)
        segment(0.18f, 0.82f, 0.18f, 0.94f)
        segment(0.83f, 0.70f, 0.83f, 0.84f)
    }
}

private fun estimatedDistance(meters: Double): String = when {
    meters < 1 -> "<1 m"
    meters > 30 -> ">30 m"
    else -> "≈${meters.roundToInt()} m"
}
