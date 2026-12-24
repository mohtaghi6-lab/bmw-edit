package com.mrt.jarvis.dashboard

import com.mrt.jarvis.StringsXml
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class JalaliTest {
    @Test fun knownDates() {
        assertArrayEquals(intArrayOf(1403, 1, 1), Jalali.fromGregorian(2024, 3, 20))
        assertArrayEquals(intArrayOf(1404, 1, 1), Jalali.fromGregorian(2025, 3, 21))
        assertArrayEquals(intArrayOf(1405, 1, 1), Jalali.fromGregorian(2026, 3, 21))
        assertArrayEquals(intArrayOf(1405, 9, 8), Jalali.fromGregorian(2026, 11, 29))
        assertArrayEquals(intArrayOf(1378, 10, 11), Jalali.fromGregorian(2000, 1, 1))
        assertArrayEquals(intArrayOf(1357, 11, 22), Jalali.fromGregorian(1979, 2, 11))
        assertArrayEquals(intArrayOf(1403, 12, 30), Jalali.fromGregorian(2025, 3, 20)) // 1403 is a leap year
    }

    @Test fun roundTrip() {
        val c = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC"))
        c.set(1990, 0, 1, 12, 0, 0)
        repeat(365 * 45) {
            val g = intArrayOf(c.get(1), c.get(2) + 1, c.get(5))
            val j = Jalali.fromGregorian(g[0], g[1], g[2])
            assertArrayEquals("for ${g.toList()}", g, Jalali.toGregorian(j[0], j[1], j[2]))
            c.add(java.util.Calendar.DAY_OF_MONTH, 1)
        }
    }

    @Test fun persianFormatting() {
        assertEquals("۱۳٫۸", Fa.one(13.84))
        assertEquals("۸۲", Fa.n(82))
        assertEquals("۰۵", Fa.two(5))
        val t = StringsXml.uiText()
        // 2026-11-29 13:42 Tehran = 10:12 UTC
        assertEquals("یکشنبه ۸ آذر ۱۴۰۵", Fa.dateLong(1795947120000L, t))
        assertEquals("۱۳:۴۲", Fa.time(1795947120000L))
    }

    @Test fun normalisation() {
        assertEquals("سرعت چنده", Fa.norm("سرعت چنده؟"))
        assertEquals("ام ار تی", Fa.norm("ام‌آر‌تی"))
        assertEquals("كی 12".replace('ك', 'ک').replace("12", "12"), Fa.norm("كي ۱۲").replace('ي', 'ی'))
    }
}
