package com.mrt.jarvis.vehicle

/** Where a value came from. NONE = no real source: the UI shows "--" / «نامشخص». */
enum class Source { NONE, CAN, GPS, DEMO }

/**
 * Every vehicle signal the dashboard knows. [maxAgeMs] is how long a reading stays valid
 * without a refresh; boolean states have no own timeout but are cleared when their
 * provider goes silent (see [VehicleDataRepository.clear]).
 */
enum class Signal(val isBoolean: Boolean, val fast: Boolean, val maxAgeMs: Long) {
    SPEED(false, true, 3_000), RPM(false, true, 3_000),
    FUEL(false, false, 120_000), COOLANT(false, false, 60_000), BATTERY_V(false, false, 60_000),
    OUTSIDE_TEMP(false, false, 300_000), TRIP_KM(false, false, Long.MAX_VALUE),
    DOOR_FL(true, false, Long.MAX_VALUE), DOOR_FR(true, false, Long.MAX_VALUE),
    DOOR_RL(true, false, Long.MAX_VALUE), DOOR_RR(true, false, Long.MAX_VALUE),
    TRUNK(true, false, Long.MAX_VALUE), HOOD(true, false, Long.MAX_VALUE),
    BELT_UNFASTENED(true, false, Long.MAX_VALUE), LIGHTS(true, false, Long.MAX_VALUE),
    HIGH_BEAM(true, false, Long.MAX_VALUE), TURN_LEFT(true, false, 5_000), TURN_RIGHT(true, false, 5_000),
    PARK_BRAKE(true, false, Long.MAX_VALUE), BRAKE(true, false, 10_000), REVERSE(true, false, 10_000),
    ENGINE_RUNNING(true, false, 10_000);
}

/** One value with its source and timestamp. value is NaN when unknown; booleans are 1.0 / 0.0. */
class Reading(val value: Double, val source: Source, val timeMs: Long) {
    val known: Boolean get() = source != Source.NONE && !value.isNaN()
    val on: Boolean get() = known && value > 0.5

    companion object {
        val NONE = Reading(Double.NaN, Source.NONE, 0L)
    }
}

/** Immutable view of all signals at one moment. */
class VehicleSnapshot(private val r: Array<Reading>, val timeMs: Long) {
    operator fun get(s: Signal): Reading = r[s.ordinal]

    /** tri-state: null = unknown */
    fun bool(s: Signal): Boolean? { val x = r[s.ordinal]; return if (x.known) x.on else null }

    fun anyKnown(): Boolean = r.any { it.known }

    companion object {
        val EMPTY = VehicleSnapshot(Array(Signal.values().size) { Reading.NONE }, 0L)
    }
}
