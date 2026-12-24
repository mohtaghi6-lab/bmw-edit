package com.mrt.jarvis.ai

import com.mrt.jarvis.dashboard.Fa
import com.mrt.jarvis.dashboard.UiText
import com.mrt.jarvis.vehicle.Signal
import com.mrt.jarvis.vehicle.Source
import com.mrt.jarvis.vehicle.VehicleSnapshot
import org.json.JSONArray
import org.json.JSONObject

/** Builds the Persian system prompt (template in strings.xml) with a snapshot of real vehicle data. */
object PromptBuilder {
    fun vehicleSummary(s: VehicleSnapshot, t: UiText): String {
        val lines = ArrayList<String>()
        fun add(label: String, sig: Signal, fmt: (Double) -> String) {
            val r = s[sig]
            val v = if (r.known) fmt(r.value) + " (" + src(r.source, t) + ")" else t["unknown"]
            lines.add("- $label: $v")
        }
        add(t["lbl_speed"], Signal.SPEED) { Fa.n(Math.round(it)) + " " + t["unit_kmh"] }
        add(t["lbl_rpm"], Signal.RPM) { Fa.n(Math.round(it)) }
        add(t["lbl_fuel"], Signal.FUEL) { Fa.n(Math.round(it)) + "٪" }
        add(t["lbl_coolant"], Signal.COOLANT) { Fa.n(Math.round(it)) + "°C" }
        add(t["lbl_battery"], Signal.BATTERY_V) { Fa.one(it) + "V" }
        add(t["lbl_outside"], Signal.OUTSIDE_TEMP) { Fa.n(Math.round(it)) + "°C" }
        add(t["lbl_trip"], Signal.TRIP_KM) { Fa.one(it) + " " + t["unit_km"] }
        return lines.joinToString("\n")
    }

    fun src(s: Source, t: UiText) = when (s) {
        Source.CAN -> "CAN"; Source.GPS -> "GPS"; Source.DEMO -> t["src_demo"]; Source.NONE -> t["unknown"]
    }

    fun systemPrompt(s: VehicleSnapshot, t: UiText, now: Long): String =
        t.f("ai_system_prompt", Fa.dateLong(now, t) + " " + Fa.time(now), vehicleSummary(s, t))

    /** OpenAI chat-completions request body */
    fun body(model: String, system: String, history: List<Pair<String, String>>, question: String): String {
        val msgs = JSONArray()
        msgs.put(JSONObject().put("role", "system").put("content", system))
        for ((role, content) in history.takeLast(6)) msgs.put(JSONObject().put("role", role).put("content", content))
        msgs.put(JSONObject().put("role", "user").put("content", question))
        return JSONObject().put("model", model).put("messages", msgs).put("max_tokens", 300).put("temperature", 0.6).toString()
    }
}
