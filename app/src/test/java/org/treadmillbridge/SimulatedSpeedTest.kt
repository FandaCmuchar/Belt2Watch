package org.treadmillbridge

import org.junit.Assert.assertEquals
import org.junit.Test

class SimulatedSpeedTest {
    @Test
    fun speedControlUsesTenthsOfAKilometerPerHour() {
        val wheel = SimulatedUnit.SPEED
        assertEquals(10.5, wheel.speedAt(wheel.valueFor(10.5)), 0.0)
        assertEquals(30.0, wheel.speedAt(wheel.max), 0.0)
    }

    @Test
    fun paceControlConvertsSixMinutesPerKilometer() {
        val wheel = SimulatedUnit.PACE
        assertEquals(10.0, wheel.speedAt(60), 0.0)
        assertEquals(60, wheel.valueFor(10.0))
        assertEquals(1.0, wheel.speedAt(wheel.max), 0.0)
    }
    @Test
    fun wholeSideStopsAndDecimalSideWraps() {
        val dial = SimulatedUnit.SPEED
        assertEquals(100, dial.rollDecimal(109, 1))
        assertEquals(109, dial.rollDecimal(100, -1))
        assertEquals(300, dial.rollWhole(300, 1))
        assertEquals(0, dial.rollWhole(0, -1))
        assertEquals(300, dial.rollDecimal(300, -1))
        assertEquals(300, dial.rollWhole(295, 1))
        assertEquals(0, dial.rollWhole(5, -1))
    }

    @Test
    fun paceDecimalIsOneTenthOfAMinute() {
        val dial = SimulatedUnit.PACE
        assertEquals(61, dial.rollDecimal(60, 1))
        assertEquals(3600.0 / 366, dial.speedAt(61), 0.0)
    }
    @Test
    fun zeroSpeedIsRepresentableInPaceMode() {
        val dial = SimulatedUnit.PACE
        assertEquals(0, dial.valueFor(0.0))
        assertEquals(0.0, dial.speedAt(0), 0.0)
        assertEquals(61, dial.rollDecimal(0, 1))
    }
}
