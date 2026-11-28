package org.treadmillbridge

import kotlin.math.roundToInt

internal fun diagnosticMeasurement(speedKmh: Double): ByteArray {
    require(speedKmh in 0.0..MAX_SIMULATED_SPEED)
    return speedMeasurement(speedKmh)
}

internal fun speedMeasurement(speedKmh: Double): ByteArray {
    val speed = (speedKmh / 3.6 * 256).roundToInt()
    return byteArrayOf(0, speed.toByte(), (speed shr 8).toByte(), 0)
}
