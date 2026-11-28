package org.treadmillbridge

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FtmsSpeedTest {
    @Test
    fun readsCapturedTreadmillSpeed() {
        val packet = "8c 05 1a 04 be 00 00 00 00 00 00 10 00 ff ff ff 00 ae 00"
            .split(" ").map { it.toInt(16).toByte() }.toByteArray()
        assertEquals(TreadmillReading(10.50, 190, 0.0), decodeTreadmillReading(packet))
        assertNull(decodeTreadmillReading(packet.copyOf(4)))
    }

    @Test
    fun decodesSignedInclineWhenDistanceIsAbsent() {
        val packet = byteArrayOf(8, 0, 0, 0, -15, -1, 0, 0)
        assertEquals(TreadmillReading(0.0, null, -1.5), decodeTreadmillReading(packet))
    }

    @Test
    fun distinguishesZeroFromMissingSpeed() {
        assertEquals(0.0, decodeTreadmillReading(byteArrayOf(0, 0, 0, 0))?.speedKmh)
        assertNull(decodeTreadmillReading(byteArrayOf(1, 0)))
    }
}
