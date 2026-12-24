package com.mrt.jarvis.vehicle

/**
 * Single source of truth for vehicle values (pure Kotlin, thread-safe).
 *
 * Providers ([com.mrt.jarvis.can.CanManager], [AndroidVehicleProvider], [DemoProvider]) push
 * readings tagged with their [Source]. [snapshot] merges them with fixed rules:
 *  - demo mode ON  -> only DEMO readings are shown (nothing real is mixed in),
 *  - demo mode OFF -> DEMO readings are never shown; CAN wins over GPS;
 *  - GPS may only supply SPEED and TRIP_KM, and SPEED only while [gpsSpeedFallback] is on;
 *  - a reading older than its signal's maxAge becomes unknown.
 * Nothing is ever invented here: unknown stays unknown.
 */
class VehicleDataRepository(private val clock: () -> Long = { System.currentTimeMillis() }) {
    private val n = Signal.values().size
    private val can = arrayOfNulls<Reading>(n)
    private val gps = arrayOfNulls<Reading>(n)
    private val demo = arrayOfNulls<Reading>(n)

    @Volatile var demoMode = false
    @Volatile var gpsSpeedFallback = true
    /** incremented on every change (cheap change detection for the UI) */
    @Volatile var version = 0L
        private set

    private fun table(src: Source) = when (src) {
        Source.CAN -> can
        Source.GPS -> gps
        Source.DEMO -> demo
        Source.NONE -> null
    }

    /** returns false when the value was rejected (wrong source for the signal or NaN) */
    @Synchronized
    fun put(src: Source, sig: Signal, value: Double, timeMs: Long = clock()): Boolean {
        if (value.isNaN() || value.isInfinite()) return false
        if (src == Source.GPS && sig != Signal.SPEED && sig != Signal.TRIP_KM) return false
        val t = table(src) ?: return false
        val old = t[sig.ordinal]
        t[sig.ordinal] = Reading(value, src, timeMs)
        if (old == null || old.value != value) version++
        return true
    }

    fun putBool(src: Source, sig: Signal, on: Boolean, timeMs: Long = clock()) = put(src, sig, if (on) 1.0 else 0.0, timeMs)

    /** forget everything a source said (e.g. CAN went silent, GPS lost permission) */
    @Synchronized
    fun clear(src: Source) {
        val t = table(src) ?: return
        for (i in t.indices) t[i] = null
        version++
    }

    @Synchronized
    fun clear(src: Source, sig: Signal) {
        val t = table(src) ?: return
        if (t[sig.ordinal] != null) { t[sig.ordinal] = null; version++ }
    }

    @Synchronized
    fun snapshot(now: Long = clock()): VehicleSnapshot {
        val out = Array(n) { Reading.NONE }
        for (s in Signal.values()) {
            val i = s.ordinal
            out[i] = if (demoMode) fresh(demo[i], s, now) else {
                fresh(can[i], s, now) ?: if (s == Signal.SPEED && !gpsSpeedFallback) null else fresh(gps[i], s, now)
            } ?: Reading.NONE
        }
        return VehicleSnapshot(out, now)
    }

    private fun fresh(r: Reading?, s: Signal, now: Long): Reading? {
        if (r == null || !r.known) return null
        if (s.maxAgeMs != Long.MAX_VALUE && now - r.timeMs > s.maxAgeMs) return null
        return r
    }
}
