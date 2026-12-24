package com.mrt.jarvis.vehicle

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RepositoryTest {
    @Test fun emptyIsUnknown() {
        val s = VehicleDataRepository { 0L }.snapshot(0L)
        for (sig in Signal.values()) assertFalse(sig.name, s[sig].known)
    }

    @Test fun canBeatsGpsAndGpsOnlySpeedTrip() {
        val r = VehicleDataRepository { 100L }
        assertFalse(r.put(Source.GPS, Signal.RPM, 2000.0, 100L))
        r.put(Source.GPS, Signal.SPEED, 50.0, 100L)
        assertEquals(Source.GPS, r.snapshot(100L)[Signal.SPEED].source)
        r.put(Source.CAN, Signal.SPEED, 52.0, 100L)
        assertEquals(Source.CAN, r.snapshot(100L)[Signal.SPEED].source)
    }

    @Test fun gpsFallbackToggle() {
        val r = VehicleDataRepository { 0L }
        r.put(Source.GPS, Signal.SPEED, 40.0, 0L)
        r.gpsSpeedFallback = false
        assertFalse(r.snapshot(0L)[Signal.SPEED].known)
    }

    @Test fun staleFastValueExpires() {
        val r = VehicleDataRepository { 0L }
        r.put(Source.CAN, Signal.SPEED, 40.0, 0L)
        assertTrue(r.snapshot(2_000L)[Signal.SPEED].known)
        assertFalse(r.snapshot(3_500L)[Signal.SPEED].known)
    }

    @Test fun demoIsolation() {
        val r = VehicleDataRepository { 0L }
        r.put(Source.DEMO, Signal.SPEED, 99.0, 0L)
        assertFalse("demo data must never show when demo mode is off", r.snapshot(0L)[Signal.SPEED].known)
        r.put(Source.CAN, Signal.RPM, 900.0, 0L)
        r.demoMode = true
        val s = r.snapshot(0L)
        assertEquals(Source.DEMO, s[Signal.SPEED].source)
        assertFalse("real data is not mixed into demo", s[Signal.RPM].known)
    }

    @Test fun clearSource() {
        val r = VehicleDataRepository { 0L }
        r.putBool(Source.CAN, Signal.DOOR_FL, true, 0L)
        assertEquals(true, r.snapshot(0L).bool(Signal.DOOR_FL))
        r.clear(Source.CAN)
        assertEquals(null, r.snapshot(0L).bool(Signal.DOOR_FL))
    }

    @Test fun tripMath() {
        assertFalse(TripMath.acceptStep(2f, 5f, 1f, 1000))
        assertTrue(TripMath.acceptStep(50f, 5f, 14f, 1000))
        assertFalse(TripMath.acceptStep(50f, 60f, 14f, 1000))
        assertFalse(TripMath.acceptStep(50f, 5f, 500f, 1000))
        assertEquals(null, TripMath.gpsSpeedKmh(true, 10f, 5000))
        assertEquals(36.0, TripMath.gpsSpeedKmh(true, 10f, 500)!!, 0.001)
    }
}
