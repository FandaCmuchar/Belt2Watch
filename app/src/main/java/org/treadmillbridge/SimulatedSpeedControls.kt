package org.treadmillbridge

import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilterChip
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.text.DecimalFormatSymbols
import kotlin.math.roundToInt

internal const val MAX_SIMULATED_SPEED = 30.0

internal enum class SimulatedUnit(val label: String) {
    SPEED("km/h"),
    PACE("min/km");

    val min: Int get() = if (this == SPEED) 0 else 20
    val max: Int get() = if (this == SPEED) (MAX_SIMULATED_SPEED * 10).toInt() else 600

    fun speedAt(value: Int): Double = when {
        value == 0 -> 0.0
        this == SPEED -> value / 10.0
        else -> 600.0 / value
    }

    fun valueFor(speed: Double): Int = if (this == SPEED) {
        (speed * 10).roundToInt().coerceIn(min, max)
    } else {
        if (speed == 0.0) 0 else (600.0 / speed).roundToInt().coerceIn(min, max)
    }

    fun rollWhole(value: Int, steps: Int): Int =
        (editableValue(value) + steps * 10).coerceIn(min, max)

    fun rollDecimal(value: Int, steps: Int): Int {
        val current = editableValue(value)
        val whole = current / 10 * 10
        val choices = (max - whole).coerceAtMost(9) + 1
        return whole + Math.floorMod(current % 10 + steps, choices)
    }

    private fun editableValue(value: Int): Int = if (this == PACE && value == 0) 60 else value
}

@Composable
internal fun SimulatedSpeedControls(
    unit: SimulatedUnit,
    roomy: Boolean,
    draft: Int,
    speed: Double,
    activeSource: Boolean,
    transmitting: Boolean,
    onUnit: (SimulatedUnit) -> Unit,
    onDraft: ((Int) -> Int) -> Unit
) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        FilterChip(
            selected = unit == SimulatedUnit.SPEED,
            onClick = { onUnit(SimulatedUnit.SPEED) },
            modifier = Modifier.weight(1f),
            label = {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { Text("Speed · km/h", textAlign = TextAlign.Center) }
            }
        )
        FilterChip(
            selected = unit == SimulatedUnit.PACE,
            onClick = { onUnit(SimulatedUnit.PACE) },
            modifier = Modifier.weight(1f),
            label = {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { Text("Pace · min/km", textAlign = TextAlign.Center) }
            }
        )
    }
    var showBoltMessage by rememberSaveable { mutableStateOf(false) }

    fun roll(steps: Int, wholePart: Boolean) {
        onDraft { current ->
            val crossedTop = if (wholePart) {
                current == unit.max || current + steps * 10 > unit.max
            } else current == unit.max
            showBoltMessage = unit == SimulatedUnit.SPEED && steps > 0 && crossedTop
            if (wholePart) unit.rollWhole(current, steps) else unit.rollDecimal(current, steps)
        }
    }

    val selectedSpeed = unit.speedAt(draft)
    val applied = activeSource && speed == selectedSpeed
    val color = when {
        applied && transmitting -> Color(0xff59dd91)
        applied -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurface
    }
    val whole = draft / 10
    val fraction = draft % 10
    val stoppedPace = unit == SimulatedUnit.PACE && draft == 0
    val separator = DecimalFormatSymbols.getInstance().decimalSeparator

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface
    ) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val compact = maxWidth < 300.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)
            val numberStyle = if (compact) MaterialTheme.typography.headlineLarge else MaterialTheme.typography.displayLarge
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = if (roomy) 14.dp else 0.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                DraggableNumberPart(
                    if (stoppedPace) "–" else whole.toString(),
                    if (unit == SimulatedUnit.SPEED) "Whole kilometers per hour" else "Whole minutes",
                    color, numberStyle
                ) { roll(it, wholePart = true) }
                Text(
                    if (stoppedPace) " " else separator.toString(),
                    modifier = Modifier.padding(bottom = 48.dp),
                    color = color,
                    style = numberStyle,
                    fontWeight = FontWeight.Bold
                )
                DraggableNumberPart(
                    if (stoppedPace) "–" else fraction.toString(),
                    if (unit == SimulatedUnit.SPEED) "Tenths of a kilometer per hour" else "Tenths of a minute",
                    color, numberStyle
                ) { roll(it, wholePart = false) }
                if (!compact) {
                    Text(unit.label, modifier = Modifier.padding(start = 4.dp, bottom = 48.dp), color = color, maxLines = 1)
                }
            }
        }
    }
    Text(
        when {
            stoppedPace && applied -> if (transmitting) "Sending 0 km/h" else "Applied · 0 km/h"
            stoppedPace -> "Stopped · 0 km/h"
            showBoltMessage -> "Even Usain Bolt had to cool down sometime. ⚡"
            applied && transmitting -> "Sending simulated speed"
            applied -> "Applied"
            else -> "Drag up or down on either part to adjust"
        },
        color = color,
        style = MaterialTheme.typography.bodySmall
    )

}

@Composable
private fun DraggableNumberPart(text: String, label: String, color: Color, numberStyle: TextStyle, onStep: (Int) -> Unit) {
    val haptic = LocalHapticFeedback.current
    val update by rememberUpdatedState<(Int) -> Unit> { step ->
        onStep(step)
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.heightIn(min = 72.dp).widthIn(min = 64.dp)
                .semantics {
                    contentDescription = label
                    stateDescription = text
                    customActions = listOf(
                        CustomAccessibilityAction("Increase") { update(1); true },
                        CustomAccessibilityAction("Decrease") { update(-1); true }
                    )
                }
                .pointerInput(Unit) {
                    val pixelsPerStep = 22.dp.toPx()
                    var remainder = 0f
                    detectVerticalDragGestures(
                        onDragStart = { remainder = 0f },
                        onVerticalDrag = { change, dragAmount ->
                            change.consume()
                            remainder -= dragAmount
                            val steps = (remainder / pixelsPerStep).toInt()
                            if (steps != 0) {
                                remainder -= steps * pixelsPerStep
                                update(steps)
                            }
                        }
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            Text(text, color = color, style = numberStyle, fontWeight = FontWeight.Bold)
        }
        Row {
            IconButton(onClick = { update(-1) }, modifier = Modifier.semantics { contentDescription = "Decrease $label" }) { Text("−") }
            IconButton(onClick = { update(1) }, modifier = Modifier.semantics { contentDescription = "Increase $label" }) { Text("+") }
        }
    }
}
