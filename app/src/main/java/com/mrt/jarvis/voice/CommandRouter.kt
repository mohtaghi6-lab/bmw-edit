package com.mrt.jarvis.voice

import com.mrt.jarvis.can.CanState
import com.mrt.jarvis.dashboard.Fa
import com.mrt.jarvis.dashboard.UiText
import com.mrt.jarvis.vehicle.Signal
import com.mrt.jarvis.vehicle.Source
import com.mrt.jarvis.vehicle.TripMath
import com.mrt.jarvis.vehicle.VehicleSnapshot

enum class Category { LOCAL_VEHICLE, MEDIA, SYSTEM, NAVIGATION, VOICE, AI_GENERAL }

enum class Intent {
    // LOCAL_VEHICLE
    SPEED, RPM, FUEL, COOLANT, BATTERY, OUTSIDE_TEMP, TRIP, DOORS, BELT, LIGHTS, ENGINE, CAR_STATUS,
    // MEDIA
    PLAY, PAUSE, NEXT, PREVIOUS, VOLUME_UP, VOLUME_DOWN, MUTE,
    // SYSTEM
    HOME, SETTINGS, CAN_STATUS, DIAGNOSTICS, TIME, DATE,
    // NAVIGATION
    NAVIGATE, OPEN_MAP,
    // VOICE
    STOP_TALKING, VOICE_LOUDER, VOICE_QUIETER, WAKE_ON, WAKE_OFF, GREETING,
    // AI_GENERAL
    ASK_AI, EMPTY
}

class Route(val category: Category, val intent: Intent, val arg: String = "", val text: String = "")

/**
 * Offline command router: Persian (and a few English) phrases -> category + intent.
 * Matching works on normalised text ([Fa.norm]). Anything not recognised goes to AI_GENERAL.
 * Keyword lists are matching vocabulary, not UI text; replies come from strings.xml via [UiText].
 */
object CommandRouter {
    private val WAKE = listOf("ام آر تی", "ام ار تی", "امارتی", "ام‌آر‌تی", "mrt", "m r t", "جارویس", "جاروِیس", "jarvis", "جارویز")

    private class R(val cat: Category, val intent: Intent, val all: List<List<String>>)
    /** each rule matches when, for every group, at least one keyword is contained */
    private fun r(cat: Category, intent: Intent, vararg groups: List<String>) = R(cat, intent, groups.toList())

    private val Q = listOf("چند", "چقدر", "چطور", "چه", "چیه", "کجا", "وضعیت", "بگو", "هست", "است", "؟", "میزان", "how", "what")

    private val rules: List<R> = listOf(
        // VOICE first (short control phrases)
        r(Category.VOICE, Intent.WAKE_OFF, listOf("کلمه بیدار", "بیدارباش", "بیدار باش", "wake"), listOf("خاموش", "غیرفعال", "off")),
        r(Category.VOICE, Intent.WAKE_ON, listOf("کلمه بیدار", "بیدارباش", "بیدار باش", "wake"), listOf("روشن", "فعال", "on")),
        r(Category.VOICE, Intent.STOP_TALKING, listOf("ساکت", "بسه", "سکوت کن", "حرف نزن", "stop talking", "shut up")),
        r(Category.VOICE, Intent.VOICE_LOUDER, listOf("بلندتر حرف", "بلندتر صحبت", "صدای خودت", "صدات"), listOf("بلند", "زیاد", "بیشتر")),
        r(Category.VOICE, Intent.VOICE_QUIETER, listOf("اهسته تر حرف", "اهسته تر صحبت", "صدای خودت", "صدات", "یواش تر حرف"), listOf("کم", "اهسته", "یواش")),
        // NAVIGATION
        r(Category.NAVIGATION, Intent.NAVIGATE, listOf("مسیریابی", "مسیر یابی", "مسیر", "منو ببر", "من رو ببر", "منو برسون", "برو به", "navigate", "navigation to"), listOf(" به ", " تا ", "به ", "to ")),
        r(Category.NAVIGATION, Intent.OPEN_MAP, listOf("نقشه", "مسیریاب", "map")),
        // MEDIA
        r(Category.MEDIA, Intent.NEXT, listOf("اهنگ بعد", "بعدی", "اهنگ رو عوض", "next")),
        r(Category.MEDIA, Intent.PREVIOUS, listOf("اهنگ قبل", "قبلی", "previous")),
        r(Category.MEDIA, Intent.MUTE, listOf("بی صدا", "بیصدا", "قطع صدا", "mute")),
        r(Category.MEDIA, Intent.VOLUME_UP, listOf("صدا", "ولوم", "volume"), listOf("زیاد", "بلند", "بیشتر", "up")),
        r(Category.MEDIA, Intent.VOLUME_DOWN, listOf("صدا", "ولوم", "volume"), listOf("کم", "پایین", "اهسته", "down")),
        r(Category.MEDIA, Intent.PAUSE, listOf("موزیک", "اهنگ", "موسیقی", "پخش", "music"), listOf("قطع", "متوقف", "نگه", "استپ", "pause", "stop")),
        r(Category.MEDIA, Intent.PAUSE, listOf("توقف پخش", "مکث")),
        r(Category.MEDIA, Intent.PLAY, listOf("موزیک", "اهنگ", "موسیقی", "music", "پخش"), listOf("پخش", "بذار", "بزار", "پلی", "play", "شروع", "ادامه")),
        // SYSTEM
        r(Category.SYSTEM, Intent.CAN_STATUS, listOf("can", "کن باس", "کنباس", "کان باس", "شبکه خودرو")),
        r(Category.SYSTEM, Intent.DIAGNOSTICS, listOf("عیب یابی", "عیبیابی", "تشخیص", "دیاگ", "diagnostic")),
        r(Category.SYSTEM, Intent.SETTINGS, listOf("تنظیمات", "settings")),
        r(Category.SYSTEM, Intent.HOME, listOf("صفحه اصلی", "خانه", "داشبورد", "home")),
        r(Category.SYSTEM, Intent.TIME, listOf("ساعت"), listOf("چند", "چنده", "الان", "بگو", "what")),
        r(Category.SYSTEM, Intent.DATE, listOf("تاریخ", "امروز چندم", "چندمه", "date")),
        // LOCAL_VEHICLE
        r(Category.LOCAL_VEHICLE, Intent.RPM, listOf("دور موتور", "دورموتور", "rpm")),
        r(Category.LOCAL_VEHICLE, Intent.COOLANT, listOf("دمای موتور", "دمای اب", "دمای مایع", "حرارت موتور", "اب موتور", "coolant", "engine temp")),
        r(Category.LOCAL_VEHICLE, Intent.OUTSIDE_TEMP, listOf("دمای بیرون", "دمای هوا", "هوای بیرون", "بیرون چند درجه", "outside")),
        r(Category.LOCAL_VEHICLE, Intent.SPEED, listOf("سرعت", "speed", "چند میرم", "با چه سرعتی")),
        r(Category.LOCAL_VEHICLE, Intent.FUEL, listOf("بنزین", "سوخت", "باک", "fuel")),
        r(Category.LOCAL_VEHICLE, Intent.BATTERY, listOf("باتری", "ولتاژ", "battery", "باطری")),
        r(Category.LOCAL_VEHICLE, Intent.TRIP, listOf("مسافت", "کیلومتر سفر", "چقدر رانندگی", "سفر", "پیمایش", "trip")),
        r(Category.LOCAL_VEHICLE, Intent.DOORS, listOf("در ها", "درها", "درب", "در باز", "صندوق", "کاپوت", "door")),
        r(Category.LOCAL_VEHICLE, Intent.BELT, listOf("کمربند", "belt")),
        r(Category.LOCAL_VEHICLE, Intent.LIGHTS, listOf("چراغ", "نور بالا", "light")),
        r(Category.LOCAL_VEHICLE, Intent.ENGINE, listOf("موتور روشن", "موتور خاموش", "روشنه", "engine")),
        r(Category.LOCAL_VEHICLE, Intent.CAR_STATUS, listOf("وضعیت ماشین", "وضعیت خودرو", "ماشین چطوره", "خودرو چطوره", "car status", "گزارش خودرو")),
        // greeting last
        r(Category.VOICE, Intent.GREETING, listOf("سلام", "hello", "hi ", "درود")),
    )

    fun stripWake(text: String): String {
        var t = " " + Fa.norm(text) + " "
        for (w in WAKE) t = t.replace(" " + Fa.norm(w) + " ", " ")
        // Speech recognizers often return the English prefix as "Hey Jarvis".
        // After removing the wake word, discard the now-orphaned greeting so a
        // bare wake phrase opens push-to-talk instead of being sent to the AI.
        t = t.replace(Regex("^\\\\s*(hey|hi|hello)\\\\s+"), " ")
        return t.trim().trimStart('،', ',').trim()
    }

    fun containsWake(text: String): Boolean {
        val t = " " + Fa.norm(text) + " "
        return WAKE.any { t.contains(" " + Fa.norm(it) + " ") }
    }

    fun route(input: String): Route {
        val t = stripWake(input)
        if (t.isEmpty()) return Route(Category.VOICE, Intent.EMPTY, text = t)
        val padded = " $t "
        for (rule in rules) {
            if (rule.all.all { grp -> grp.any { kw -> padded.contains(Fa.norm(kw).let { if (kw.startsWith(" ") || kw.endsWith(" ")) kw else it }) } }) {
                val arg = if (rule.intent == Intent.NAVIGATE) destination(t) else ""
                if (rule.intent == Intent.NAVIGATE && arg.isEmpty()) continue
                return Route(rule.cat, rule.intent, arg, t)
            }
        }
        return Route(Category.AI_GENERAL, Intent.ASK_AI, text = t)
    }

    /** "مسیریابی به میدان آزادی" -> "میدان آزادی" */
    fun destination(t: String): String {
        val markers = listOf("مسیریابی به ", "مسیر یابی به ", "مسیر به ", "منو ببر به ", "من رو ببر به ", "منو برسون به ", "برو به ", "navigate to ", "navigation to ", "مسیریابی تا ", "مسیر تا ")
        for (m in markers) {
            val i = t.indexOf(m)
            if (i >= 0) return t.substring(i + m.length).replace(Regex("\\s*(رو|را|برو|بریم)$"), "").trim()
        }
        val i = t.lastIndexOf(" به ")
        return if (i >= 0) t.substring(i + 4).trim() else ""
    }

    // ---------------- replies (real data only) ----------------

    class Context(
        val snap: VehicleSnapshot,
        val metric: Boolean = true,
        val canState: CanState = CanState.UNAVAILABLE,
        val canReason: String = "",
        val now: Long = System.currentTimeMillis()
    )

    private fun srcNote(t: UiText, s: Source) = when (s) {
        Source.GPS -> t["reply_src_gps"]
        Source.DEMO -> t["reply_src_demo"]
        else -> ""
    }

    /** text reply for LOCAL_VEHICLE and informational SYSTEM intents; null for action intents */
    fun reply(route: Route, c: Context, t: UiText): String? {
        val s = c.snap
        return when (route.intent) {
            Intent.SPEED -> s[Signal.SPEED].let { r ->
                if (!r.known) t["reply_speed_na"] else {
                    val v = if (c.metric) r.value else TripMath.kmToMi(r.value)
                    t.f(if (c.metric) "reply_speed" else "reply_speed_mi", Fa.n(Math.round(v))) + srcNote(t, r.source)
                }
            }
            Intent.RPM -> s[Signal.RPM].let { r -> if (!r.known) t["reply_rpm_na"] else t.f("reply_rpm", Fa.n(Math.round(r.value))) + srcNote(t, r.source) }
            Intent.FUEL -> s[Signal.FUEL].let { r -> if (!r.known) t["reply_fuel_na"] else t.f("reply_fuel", Fa.n(Math.round(r.value))) + srcNote(t, r.source) }
            Intent.COOLANT -> s[Signal.COOLANT].let { r -> if (!r.known) t["reply_coolant_na"] else t.f("reply_coolant", Fa.n(Math.round(r.value))) + srcNote(t, r.source) }
            Intent.BATTERY -> s[Signal.BATTERY_V].let { r -> if (!r.known) t["reply_battery_na"] else t.f("reply_battery", Fa.one(r.value)) + srcNote(t, r.source) }
            Intent.OUTSIDE_TEMP -> s[Signal.OUTSIDE_TEMP].let { r -> if (!r.known) t["reply_outside_na"] else t.f("reply_outside", Fa.n(Math.round(r.value))) + srcNote(t, r.source) }
            Intent.TRIP -> s[Signal.TRIP_KM].let { r ->
                if (!r.known) t["reply_trip_na"] else {
                    val v = if (c.metric) r.value else TripMath.kmToMi(r.value)
                    t.f(if (c.metric) "reply_trip" else "reply_trip_mi", Fa.one(v)) + srcNote(t, r.source)
                }
            }
            Intent.DOORS -> doors(s, t)
            Intent.BELT -> when (s.bool(Signal.BELT_UNFASTENED)) { null -> t["reply_belt_na"]; true -> t["reply_belt_open"]; false -> t["reply_belt_ok"] }
            Intent.LIGHTS -> when (s.bool(Signal.LIGHTS)) {
                null -> t["reply_lights_na"]
                true -> if (s.bool(Signal.HIGH_BEAM) == true) t["reply_lights_high"] else t["reply_lights_on"]
                false -> t["reply_lights_off"]
            }
            Intent.ENGINE -> when (s.bool(Signal.ENGINE_RUNNING)) { null -> t["reply_engine_na"]; true -> t["reply_engine_on"]; false -> t["reply_engine_off"] }
            Intent.CAR_STATUS -> carStatus(c, t)
            Intent.CAN_STATUS -> when (c.canState) {
                CanState.LIVE -> t["reply_can_live"]
                CanState.DISABLED -> t["reply_can_disabled"]
                else -> t.f("reply_can_na", c.canReason)
            }
            Intent.TIME -> t.f("reply_time", Fa.time(c.now))
            Intent.DATE -> t.f("reply_date", Fa.dateLong(c.now, t))
            Intent.GREETING -> t["reply_greeting"]
            Intent.EMPTY -> t["reply_empty"]
            else -> null
        }
    }

    private fun doors(s: VehicleSnapshot, t: UiText): String {
        val sigs = listOf(Signal.DOOR_FL to "door_fl", Signal.DOOR_FR to "door_fr", Signal.DOOR_RL to "door_rl", Signal.DOOR_RR to "door_rr", Signal.TRUNK to "trunk", Signal.HOOD to "hood")
        val known = sigs.filter { s.bool(it.first) != null }
        if (known.isEmpty()) return t["reply_doors_na"]
        val open = known.filter { s.bool(it.first) == true }.map { t[it.second] }
        return if (open.isEmpty()) {
            if (known.size == sigs.size) t["reply_doors_closed"] else t["reply_doors_closed_partial"]
        } else t.f("reply_doors_open", open.joinToString(t["list_sep"]))
    }

    private fun carStatus(c: Context, t: UiText): String {
        val s = c.snap
        val parts = ArrayList<String>()
        if (s[Signal.SPEED].known) parts.add(t.f("status_part_speed", Fa.n(Math.round(s[Signal.SPEED].value))))
        if (s[Signal.RPM].known) parts.add(t.f("status_part_rpm", Fa.n(Math.round(s[Signal.RPM].value))))
        if (s[Signal.COOLANT].known) parts.add(t.f("status_part_coolant", Fa.n(Math.round(s[Signal.COOLANT].value))))
        if (s[Signal.FUEL].known) parts.add(t.f("status_part_fuel", Fa.n(Math.round(s[Signal.FUEL].value))))
        if (s[Signal.BATTERY_V].known) parts.add(t.f("status_part_battery", Fa.one(s[Signal.BATTERY_V].value)))
        return if (parts.isEmpty()) t["reply_status_na"] else t.f("reply_status", parts.joinToString(t["list_sep"]))
    }
}
