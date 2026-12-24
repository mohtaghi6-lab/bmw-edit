package com.mrt.jarvis.dashboard

import java.util.Calendar
import java.util.SimpleTimeZone
import java.util.TimeZone

/** Jalali (Solar Hijri) calendar conversion (standard arithmetic algorithm). Pure Kotlin. */
object Jalali {
    /** gregorian (y, m 1..12, d) -> intArrayOf(jy, jm 1..12, jd) */
    fun fromGregorian(gy: Int, gm: Int, gd: Int): IntArray {
        val gdm = intArrayOf(0, 31, 59, 90, 120, 151, 181, 212, 243, 273, 304, 334)
        val gy2 = if (gm > 2) gy + 1 else gy
        var days = 355666L + 365L * gy + (gy2 + 3) / 4 - (gy2 + 99) / 100 + (gy2 + 399) / 400 + gd + gdm[gm - 1]
        var jy = -1595L + 33 * (days / 12053)
        days %= 12053
        jy += 4 * (days / 1461)
        days %= 1461
        if (days > 365) { jy += (days - 1) / 365; days = (days - 1) % 365 }
        val jm: Int; val jd: Int
        if (days < 186) { jm = 1 + (days / 31).toInt(); jd = 1 + (days % 31).toInt() }
        else { jm = 7 + ((days - 186) / 30).toInt(); jd = 1 + ((days - 186) % 30).toInt() }
        return intArrayOf(jy.toInt(), jm, jd)
    }

    /** jalali -> gregorian intArrayOf(gy, gm, gd) */
    fun toGregorian(jy0: Int, jm: Int, jd: Int): IntArray {
        val jy = jy0 + 1595
        var days = -355668L + 365L * jy + (jy / 33) * 8 + ((jy % 33) + 3) / 4 + jd + (if (jm < 7) (jm - 1) * 31 else (jm - 7) * 30 + 186)
        var gy = 400 * (days / 146097)
        days %= 146097
        if (days > 36524) {
            days--
            gy += 100 * (days / 36524)
            days %= 36524
            if (days >= 365) days++
        }
        gy += 4 * (days / 1461)
        days %= 1461
        if (days > 365) { gy += (days - 1) / 365; days = (days - 1) % 365 }
        var gd = days + 1
        val leap = (gy % 4 == 0L && gy % 100 != 0L) || gy % 400 == 0L
        val sal = intArrayOf(0, 31, if (leap) 29 else 28, 31, 30, 31, 30, 31, 31, 30, 31, 30, 31)
        var gm = 0
        while (gm < 13 && gd > sal[gm]) { gd -= sal[gm]; gm++ }
        return intArrayOf(gy.toInt(), gm, gd.toInt())
    }
}

/** Persian digits and formatting helpers. */
object Fa {
    private val D = charArrayOf('۰', '۱', '۲', '۳', '۴', '۵', '۶', '۷', '۸', '۹')

    /**
     * Iran Standard Time, fixed UTC+03:30. Iran abolished DST in 2022, but older Android tz data
     * on head units may still apply it, so the dashboard uses the fixed offset.
     */
    val IRAN: TimeZone = SimpleTimeZone(12600000, "IRST")

    /** ASCII digits -> Persian digits; '.' between digits -> Persian decimal separator. */
    fun d(s: String): String {
        val b = StringBuilder(s)
        for (i in b.indices) {
            val c = b[i]
            if (c in '0'..'9') b.setCharAt(i, D[c - '0'])
            else if (c == '.' && i > 0 && i + 1 < b.length && (b[i - 1].isDigit()) && s[i + 1] in '0'..'9') b.setCharAt(i, '٫')
        }
        return b.toString()
    }

    fun n(v: Int): String = d(v.toString())
    fun n(v: Long): String = d(v.toString())
    fun two(v: Int): String = d(if (v < 10) "0$v" else v.toString())

    /** one decimal, e.g. 13.8 -> "۱۳٫۸" */
    fun one(v: Double): String {
        val t = Math.round(v * 10)
        val sign = if (t < 0) "-" else ""
        val a = Math.abs(t)
        return d("$sign${a / 10}.${a % 10}")
    }

    fun tehran(ms: Long): Calendar = Calendar.getInstance(IRAN).apply { timeInMillis = ms }

    fun time(ms: Long): String {
        val c = tehran(ms)
        return two(c.get(Calendar.HOUR_OF_DAY)) + ":" + two(c.get(Calendar.MINUTE))
    }

    /** {jy, jm, jd, dayOfWeek(1=Sunday)} in Tehran time */
    fun jalaliOf(ms: Long): IntArray {
        val c = tehran(ms)
        val j = Jalali.fromGregorian(c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH))
        return intArrayOf(j[0], j[1], j[2], c.get(Calendar.DAY_OF_WEEK))
    }

    /** e.g. "یکشنبه ۸ آذر ۱۴۰۵" — month/weekday names come from strings.xml */
    fun dateLong(ms: Long, t: UiText): String {
        val j = jalaliOf(ms)
        val months = t["jalali_months"].split('|')
        val days = t["weekdays"].split('|')   // Sunday first
        return days[j[3] - 1] + " " + n(j[2]) + " " + months[j[1] - 1] + " " + n(j[0])
    }

    /** normalise Persian/Arabic text for command matching (Arabic yeh/kaf, ZWNJ, digits, punctuation) */
    fun norm(s: String?): String {
        if (s == null) return ""
        val b = StringBuilder(s.length)
        for (ch in s) {
            var c = ch
            when {
                c == 'ي' || c == 'ى' -> c = 'ی'
                c == 'ك' -> c = 'ک'
                c == 'ة' -> c = 'ه'
                c == 'أ' || c == 'إ' || c == 'آ' -> c = 'ا'
                c == '\u200c' || c == '\u200f' || c == '\u200e' || c == '-' || c == '_' -> c = ' '
                c in '۰'..'۹' -> c = '0' + (c - '۰')
                c in '٠'..'٩' -> c = '0' + (c - '٠')
                c == '؟' || c == '?' || c == '!' || c == '.' || c == '،' || c == ',' || c == '«' || c == '»' || c == ':' -> c = ' '
                c in '\u064B'..'\u0652' -> continue
            }
            b.append(c.lowercaseChar())
        }
        return b.toString().replace(Regex("\\s+"), " ").trim()
    }
}
