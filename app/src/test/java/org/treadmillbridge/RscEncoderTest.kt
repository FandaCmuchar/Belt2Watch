package org.treadmillbridge

import org.junit.Assert.assertArrayEquals
import org.junit.Test

class RscEncoderTest {
    @Test
    fun encodesDiagnosticSpeedInLittleEndian() {
        assertArrayEquals(byteArrayOf(0, 0, 0, 0), diagnosticMeasurement(0.0))
        assertArrayEquals(byteArrayOf(0, 0xab.toByte(), 1, 0), diagnosticMeasurement(6.0))
        assertArrayEquals(byteArrayOf(0, 0xc7.toByte(), 2, 0), diagnosticMeasurement(10.0))
        assertArrayEquals(byteArrayOf(0, 0x55, 3, 0), diagnosticMeasurement(12.0))
    }
}
