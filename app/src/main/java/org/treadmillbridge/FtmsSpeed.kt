package org.treadmillbridge

internal const val SPEED_TIMEOUT_MS = 3500L

private val optionalFieldWidths = intArrayOf(2, 3, 4, 4, 1, 1, 5, 1, 1, 2, 2, 4)

internal data class TreadmillReading(
    val speedKmh: Double,
    val distanceMeters: Int?,
    val inclinePercent: Double?
)

internal fun decodeTreadmillReading(payload: ByteArray): TreadmillReading? {
    if (payload.size < 4) return null
    val flags = payload.unsignedShortAt(0)
    if (flags and 1 != 0 || flags and 0xe000 != 0) return null
    var length = 4
    optionalFieldWidths.forEachIndexed { index, width ->
        if (flags and (1 shl (index + 1)) != 0) length += width
    }
    if (payload.size != length) return null
    var offset = if (flags and 2 != 0) 6 else 4
    val distance = if (flags and 4 != 0) {
        val meters = payload.unsignedShortAt(offset) or ((payload[offset + 2].toInt() and 0xff) shl 16)
        offset += 3
        meters.takeUnless { it == 0xffffff }
    } else null
    val incline = if (flags and 8 != 0) {
        payload.unsignedShortAt(offset).takeUnless { it == 0x7fff }?.toShort()?.div(10.0)
    } else null
    return TreadmillReading(payload.unsignedShortAt(2) / 100.0, distance, incline)
}

private fun ByteArray.unsignedShortAt(index: Int): Int =
    (this[index].toInt() and 0xff) or ((this[index + 1].toInt() and 0xff) shl 8)
