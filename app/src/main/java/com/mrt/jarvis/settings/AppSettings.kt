package com.mrt.jarvis.settings

import android.content.Context
import android.content.SharedPreferences

/** Typed wrapper over SharedPreferences. The OpenAI key is stored only encrypted (see ai.SecureKeyStore). */
class AppSettings(ctx: Context) {
    val prefs: SharedPreferences = ctx.getSharedPreferences("mrt1", Context.MODE_PRIVATE)

    private fun b(k: String, d: Boolean) = prefs.getBoolean(k, d)
    private fun setB(k: String, v: Boolean) = prefs.edit().putBoolean(k, v).apply()

    var startOnBoot: Boolean get() = b("start_on_boot", true); set(v) = setB("start_on_boot", v)
    var fullscreen: Boolean get() = b("fullscreen", true); set(v) = setB("fullscreen", v)
    /** window brightness 0.05..1, or -1 = follow system */
    var brightness: Float get() = prefs.getFloat("brightness", -1f); set(v) = prefs.edit().putFloat("brightness", v).apply()
    var accent: Int get() = prefs.getInt("accent", 0); set(v) = prefs.edit().putInt("accent", v).apply()
    /** "auto" or "none" */
    var canMode: String get() = prefs.getString("can_mode", "auto") ?: "auto"; set(v) = prefs.edit().putString("can_mode", v).apply()
    var metric: Boolean get() = b("units_metric", true); set(v) = setB("units_metric", v)
    var gpsSpeed: Boolean get() = b("gps_speed", true); set(v) = setB("gps_speed", v)
    var redline: Int get() = prefs.getInt("redline", 6000); set(v) = prefs.edit().putInt("redline", v).apply()
    var wakeWord: Boolean get() = b("wake_word", false); set(v) = setB("wake_word", v)
    /** TTS volume 0.1..1 */
    var voiceVolume: Float get() = prefs.getFloat("voice_volume", 1f); set(v) = prefs.edit().putFloat("voice_volume", v).apply()
    var aiEnabled: Boolean get() = b("ai_enabled", true); set(v) = setB("ai_enabled", v)
    var aiModel: String get() = prefs.getString("ai_model", DEFAULT_MODEL) ?: DEFAULT_MODEL; set(v) = prefs.edit().putString("ai_model", v.ifBlank { DEFAULT_MODEL }).apply()
    var aiBaseUrl: String get() = prefs.getString("ai_base", DEFAULT_BASE) ?: DEFAULT_BASE; set(v) = prefs.edit().putString("ai_base", v.ifBlank { DEFAULT_BASE }).apply()
    var demo: Boolean get() = b("demo", false); set(v) = setB("demo", v)
    var mirrorTouchX: Boolean get() = b("mirror_touch_x", false); set(v) = setB("mirror_touch_x", v)
    var steeringKeys: Boolean get() = b("steering_keys", false); set(v) = setB("steering_keys", v)
    var firstRunDone: Boolean get() = b("first_run_done", false); set(v) = setB("first_run_done", v)
    var tripKm: Double get() = prefs.getFloat("trip_km", 0f).toDouble(); set(v) = prefs.edit().putFloat("trip_km", v.toFloat()).apply()

    companion object {
        const val DEFAULT_MODEL = "gpt-4o-mini"
        const val DEFAULT_BASE = "https://api.openai.com/v1"
    }
}
