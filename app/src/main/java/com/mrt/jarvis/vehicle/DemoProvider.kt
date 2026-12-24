package com.mrt.jarvis.vehicle

import kotlin.math.PI
import kotlin.math.max
import kotlin.math.sin

/**
 * DEMO MODE data only (Settings → «حالت نمایشی», OFF by default). Values are tagged
 * [Source.DEMO]; the repository shows them only while demo mode is on, and the dashboard
 * shows a «حالت نمایشی» banner. Pure Kotlin: [fill] is deterministic for a given time.
 */
class DemoProvider(private val repo: VehicleDataRepository) {
    private val t0 = 0L

    fun fill(now: Long) {
        val s = (now - t0) / 1000.0
        val speed = max(0.0, 62 + 38 * sin(s * 2 * PI / 40) + 6 * sin(s * 2 * PI / 7))
        val gear = when { speed < 18 -> 1; speed < 35 -> 2; speed < 55 -> 3; speed < 80 -> 4; else -> 5 }
        val rpm = 850 + speed * 3600 / (gear * 22.0)
        val src = Source.DEMO
        repo.put(src, Signal.SPEED, Math.round(speed).toDouble(), now)
        repo.put(src, Signal.RPM, Math.round(rpm / 10) * 10.0, now)
        repo.put(src, Signal.FUEL, 62.0, now)
        repo.put(src, Signal.COOLANT, 89.0, now)
        repo.put(src, Signal.BATTERY_V, 13.9, now)
        repo.put(src, Signal.OUTSIDE_TEMP, 14.0, now)
        repo.put(src, Signal.TRIP_KM, 128.4 + (s % 3600) / 60.0, now)
        val phase = ((now / 1000) % 30).toInt()
        repo.putBool(src, Signal.DOOR_FL, false, now)
        repo.putBool(src, Signal.DOOR_FR, phase in 20..24, now)
        repo.putBool(src, Signal.DOOR_RL, false, now)
        repo.putBool(src, Signal.DOOR_RR, false, now)
        repo.putBool(src, Signal.TRUNK, false, now)
        repo.putBool(src, Signal.HOOD, false, now)
        repo.putBool(src, Signal.BELT_UNFASTENED, false, now)
        repo.putBool(src, Signal.LIGHTS, true, now)
        repo.putBool(src, Signal.HIGH_BEAM, false, now)
        repo.putBool(src, Signal.TURN_LEFT, phase in 5..9, now)
        repo.putBool(src, Signal.TURN_RIGHT, false, now)
        repo.putBool(src, Signal.PARK_BRAKE, false, now)
        repo.putBool(src, Signal.BRAKE, speed < 20, now)
        repo.putBool(src, Signal.REVERSE, false, now)
        repo.putBool(src, Signal.ENGINE_RUNNING, true, now)
    }
}
