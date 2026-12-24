package com.mrt.jarvis.can

import com.mrt.jarvis.vehicle.Signal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CanDecoderTest {
    private fun map(vararg p: Pair<String, Any?>) = linkedMapOf(*p)
    private fun dec(vararg p: Pair<String, Any?>) = CanDecoder.decode(map(*p)).associate { it.signal to it.value }

    @Test fun namedNumbersInRange() {
        val d = dec("engine_rpm" to 2450, "vehicleSpeed" to "82", "waterTemp" to 91, "battery_volt" to 13.9, "fuelLevel" to 55, "outTemp" to -3)
        assertEquals(2450.0, d[Signal.RPM]!!, 0.0)
        assertEquals(82.0, d[Signal.SPEED]!!, 0.0)
        assertEquals(91.0, d[Signal.COOLANT]!!, 0.0)
        assertEquals(13.9, d[Signal.BATTERY_V]!!, 0.0)
        assertEquals(55.0, d[Signal.FUEL]!!, 0.0)
        assertEquals(-3.0, d[Signal.OUTSIDE_TEMP]!!, 0.0)
        assertEquals(1.0, d[Signal.ENGINE_RUNNING]!!, 0.0) // derived from real rpm
    }

    @Test fun outOfRangeAndJunkRejected() {
        val d = dec("rpm" to 25000, "speed" to 999, "coolant" to 300, "volt" to 48, "fuel" to 140, "data" to byteArrayOf(1, 2, 3), "speed2" to "abc")
        assertTrue(d.toString(), d.isEmpty())
    }

    @Test fun ambiguousKeysIgnored() {
        val d = dec("fanSpeed" to 3, "wiperSpeed" to 2, "fuel_consumption" to 7.5, "unknown_0x3A" to 1)
        assertTrue(d.toString(), d.isEmpty())
    }

    @Test fun booleans() {
        val d = dec("door_fl" to true, "doorFR" to 0, "trunk" to "open", "handbrake" to 1, "reverse" to false, "highBeam" to "on", "seatbelt" to 1, "turn_left" to 1)
        assertEquals(1.0, d[Signal.DOOR_FL]!!, 0.0)
        assertEquals(0.0, d[Signal.DOOR_FR]!!, 0.0)
        assertEquals(1.0, d[Signal.TRUNK]!!, 0.0)
        assertEquals(1.0, d[Signal.PARK_BRAKE]!!, 0.0)
        assertEquals(0.0, d[Signal.REVERSE]!!, 0.0)
        assertEquals(1.0, d[Signal.HIGH_BEAM]!!, 0.0)
        assertEquals(1.0, d[Signal.BELT_UNFASTENED]!!, 0.0)
        assertEquals(1.0, d[Signal.TURN_LEFT]!!, 0.0)
    }

    @Test fun nonBinaryBooleanRejected() {
        assertTrue(dec("door_fl" to 7, "reverse" to "maybe").isEmpty())
    }

    @Test fun actionHeuristics() {
        assertTrue(CanDecoder.looksLikeAction("com.xygala.canbus.CAR_INFO", "com.xygala.canbus"))
        assertTrue(CanDecoder.looksLikeAction("com.xygala.canbus.action.update", "com.xygala.canbus"))
        assertFalse(CanDecoder.looksLikeAction("com.xygala.canbus.MainActivity", "com.xygala.canbus"))
        assertFalse(CanDecoder.looksLikeAction("com.example.FOO_BAR", "com.xygala.canbus"))
        assertFalse(CanDecoder.looksLikeAction("com.xygala.canbus.res.xml", "com.xygala.canbus"))
        assertEquals("0A FF".replace(" ", ""), CanDecoder.hex(byteArrayOf(10, -1)))
    }
}
