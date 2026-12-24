package com.mrt.jarvis.can

import com.mrt.jarvis.vehicle.Signal
import java.util.Locale

/**
 * Pure heuristic decoder for CAN data re-broadcast by head-unit CAN apps (XY Auto / Raise / Hiworld …).
 * The real extras layout of the Peugeot Pars profile is unknown, so ONLY clearly named extras
 * with values in sane ranges are accepted. Raw bytes are never interpreted. Everything that
 * arrives is still recorded raw for diagnostics/capture so a real mapping can be added later.
 */
object CanDecoder {

    private class Rule(val signal: Signal, val names: List<String>, val exact: List<String> = emptyList(),
                       val min: Double = 0.0, val max: Double = 1.0, val excl: List<String> = emptyList())

    private val numeric = listOf(
        Rule(Signal.RPM, listOf("rpm", "enginespeed", "engine_speed", "engine_rpm", "enginerpm"), listOf("rev", "revs"), 0.0, 9000.0),
        Rule(Signal.SPEED, listOf("vehiclespeed", "vehicle_speed", "carspeed", "car_speed", "speed_kmh", "speedkmh"), listOf("speed", "spd", "vspeed"), 0.0, 300.0, listOf("rpm", "engine", "fan", "wiper")),
        Rule(Signal.COOLANT, listOf("coolant", "watertemp", "water_temp", "enginetemp", "engine_temp"), emptyList(), -40.0, 150.0),
        Rule(Signal.BATTERY_V, listOf("batteryvolt", "battery_volt", "batvolt", "bat_volt", "voltage"), listOf("volt", "battery_v", "batv"), 6.0, 18.0),
        Rule(Signal.FUEL, listOf("fuelpercent", "fuel_percent", "fuellevel", "fuel_level", "fuel_pct"), listOf("fuel", "oil_level_pct"), 0.0, 100.0, listOf("consum", "range", "lit", "l100", "avg")),
        Rule(Signal.OUTSIDE_TEMP, listOf("outtemp", "out_temp", "outsidetemp", "outside_temp", "ambienttemp", "ambient_temp", "exttemp"), emptyList(), -40.0, 70.0),
    )

    private val booleans = listOf(
        Rule(Signal.DOOR_FL, listOf("door_fl", "doorfl", "frontleftdoor", "front_left_door", "leftfrontdoor", "left_front_door", "door_lf", "doorlf")),
        Rule(Signal.DOOR_FR, listOf("door_fr", "doorfr", "frontrightdoor", "front_right_door", "rightfrontdoor", "right_front_door", "door_rf", "doorrf")),
        Rule(Signal.DOOR_RL, listOf("door_rl", "doorrl", "rearleftdoor", "rear_left_door", "leftreardoor", "left_rear_door", "door_lr", "doorlr")),
        Rule(Signal.DOOR_RR, listOf("door_rr", "doorrr", "rearrightdoor", "rear_right_door", "rightreardoor", "right_rear_door")),
        Rule(Signal.TRUNK, listOf("trunk", "tailgate", "backdoor", "back_door", "bootlid", "boot_open")),
        Rule(Signal.HOOD, listOf("hood", "bonnet", "enginecover", "engine_cover")),
        Rule(Signal.BELT_UNFASTENED, listOf("seatbelt", "seat_belt", "beltwarn", "belt_warn", "driverbelt", "driver_belt")),
        Rule(Signal.HIGH_BEAM, listOf("highbeam", "high_beam", "farlight", "far_light", "mainbeam", "main_beam")),
        Rule(Signal.LIGHTS, listOf("headlight", "head_light", "lowbeam", "low_beam", "smalllight", "small_light", "lighton", "light_on", "dippedbeam")),
        Rule(Signal.TURN_LEFT, listOf("turnleft", "turn_left", "leftturn", "left_turn", "leftsignal", "left_signal", "leftindicator")),
        Rule(Signal.TURN_RIGHT, listOf("turnright", "turn_right", "rightturn", "right_turn", "rightsignal", "right_signal", "rightindicator")),
        Rule(Signal.PARK_BRAKE, listOf("handbrake", "hand_brake", "parkbrake", "park_brake", "parkingbrake", "parking_brake", "epb")),
        Rule(Signal.REVERSE, listOf("reverse", "backcar", "back_car", "reversegear", "reverse_gear", "rgear"), emptyList(), 0.0, 1.0, listOf("camera_type", "mirror")),
        Rule(Signal.BRAKE, listOf("brakepedal", "brake_pedal", "brakelight", "brake_light", "footbrake", "foot_brake"), listOf("brake")),
        Rule(Signal.ENGINE_RUNNING, listOf("engineon", "engine_on", "enginerunning", "engine_running", "engine_state"), emptyList()),
    )

    fun num(v: Any?): Double {
        return when (v) {
            is Number -> v.toDouble()
            is String -> {
                val s = v.trim()
                if (s.isEmpty() || s.length > 12) Double.NaN else s.toDoubleOrNull() ?: Double.NaN
            }
            else -> Double.NaN
        }
    }

    /** strict boolean: Boolean, 0/1, "true"/"false", "on"/"off", "open"/"close(d)" */
    fun bool(v: Any?): Boolean? = when (v) {
        is Boolean -> v
        is Number -> when (v.toDouble()) { 0.0 -> false; 1.0 -> true; else -> null }
        is String -> when (v.trim().lowercase(Locale.US)) {
            "1", "true", "on", "open", "opened" -> true
            "0", "false", "off", "close", "closed" -> false
            else -> null
        }
        else -> null
    }

    private fun matches(r: Rule, key: String): Boolean {
        if (r.excl.any { key.contains(it) }) return false
        return r.exact.contains(key) || r.names.any { key.contains(it) }
    }

    /** decodes clearly named extras; unknown keys are ignored (they are still in the raw capture) */
    fun decode(extras: Map<String, Any?>): List<CanSignal> {
        val out = ArrayList<CanSignal>()
        val used = HashSet<Signal>()
        for ((k0, v) in extras) {
            val key = k0.lowercase(Locale.US)
            // booleans first so "reverse" is not mistaken for something numeric
            var done = false
            for (r in booleans) {
                if (r.signal in used || !matches(r, key)) continue
                val b = bool(v) ?: continue
                out.add(CanSignal(r.signal, if (b) 1.0 else 0.0, k0)); used.add(r.signal); done = true; break
            }
            if (done) continue
            val d = num(v)
            if (d.isNaN() || d.isInfinite()) continue
            for (r in numeric) {
                if (r.signal in used || !matches(r, key)) continue
                if (d < r.min || d > r.max) continue
                out.add(CanSignal(r.signal, d, k0)); used.add(r.signal); break
            }
        }
        // derived, still from a real signal: engine running if real RPM > 300
        if (Signal.ENGINE_RUNNING !in used) out.firstOrNull { it.signal == Signal.RPM }?.let {
            out.add(CanSignal(Signal.ENGINE_RUNNING, if (it.value > 300) 1.0 else 0.0, it.fromKey + "(rpm>300)"))
        }
        return out
    }

    fun hex(d: ByteArray?, max: Int = 64): String {
        if (d == null) return ""
        val s = StringBuilder()
        for (i in 0 until minOf(d.size, max)) s.append(String.format(Locale.US, "%02X", d[i].toInt() and 0xff))
        if (d.size > max) s.append("…(").append(d.size).append(')')
        return s.toString()
    }

    /** true for dex strings that look like broadcast action names of CAN apps (not class names/files) */
    fun looksLikeAction(s: String?, pkg: String?): Boolean {
        if (s == null || s.indexOf('.') < 0 || s.endsWith(".") || s.startsWith(".")) return false
        val l = s.lowercase(Locale.US)
        val ours = PREFIXES.any { s.startsWith(it) } || s.startsWith("android.intent.action.CAN") || (pkg != null && s.startsWith("$pkg."))
        if (!ours) return false
        if (l.endsWith(".java") || l.endsWith(".xml") || l.endsWith(".png") || l.contains("$") || l.contains("..")) return false
        val last = s.substring(s.lastIndexOf('.') + 1)
        if (last.length < 3) return false
        if (last == last.uppercase(Locale.US)) return true            // ...CAR_INFO
        if (last[0].isUpperCase()) return false                      // ...MainActivity (class)
        if (l.contains(".action.") || l.contains(".intent.")) return true
        val ll = last.lowercase(Locale.US)
        return listOf("action", "broadcast", "canbus", "sync", "data", "info").any { ll.contains(it) }
    }

    /** package prefixes of known head-unit CAN apps */
    val PREFIXES = listOf("com.xygala.", "com.microntek.", "com.syu.", "com.hiworld.", "com.hzbhd.", "com.fyt.", "com.ts.can", "com.raise.", "com.nwd.", "com.hct.", "com.android.canbus")
}
