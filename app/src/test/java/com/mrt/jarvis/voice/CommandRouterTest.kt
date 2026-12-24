package com.mrt.jarvis.voice

import com.mrt.jarvis.StringsXml
import com.mrt.jarvis.can.CanState
import com.mrt.jarvis.vehicle.Signal
import com.mrt.jarvis.vehicle.Source
import com.mrt.jarvis.vehicle.VehicleDataRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CommandRouterTest {
    private val t = StringsXml.uiText()

    private val cases: List<Triple<String, Category, Intent>> = listOf(
        Triple("سرعت چنده؟", Category.LOCAL_VEHICLE, Intent.SPEED),
        Triple("ام‌آر‌تی، با چه سرعتی دارم میرم", Category.LOCAL_VEHICLE, Intent.SPEED),
        Triple("جارویس سرعت خودرو رو بگو", Category.LOCAL_VEHICLE, Intent.SPEED),
        Triple("دور موتور چقدره", Category.LOCAL_VEHICLE, Intent.RPM),
        Triple("RPM", Category.LOCAL_VEHICLE, Intent.RPM),
        Triple("بنزین چقدر دارم", Category.LOCAL_VEHICLE, Intent.FUEL),
        Triple("سوخت باک چند درصده", Category.LOCAL_VEHICLE, Intent.FUEL),
        Triple("دمای موتور چنده", Category.LOCAL_VEHICLE, Intent.COOLANT),
        Triple("دمای آب موتور", Category.LOCAL_VEHICLE, Intent.COOLANT),
        Triple("ولتاژ باتری چنده", Category.LOCAL_VEHICLE, Intent.BATTERY),
        Triple("دمای بیرون چند درجه است", Category.LOCAL_VEHICLE, Intent.OUTSIDE_TEMP),
        Triple("چقدر رانندگی کردم", Category.LOCAL_VEHICLE, Intent.TRIP),
        Triple("درها بسته‌ان؟", Category.LOCAL_VEHICLE, Intent.DOORS),
        Triple("صندوق عقب بازه؟", Category.LOCAL_VEHICLE, Intent.DOORS),
        Triple("کمربند بسته است؟", Category.LOCAL_VEHICLE, Intent.BELT),
        Triple("چراغ‌ها روشنه؟", Category.LOCAL_VEHICLE, Intent.LIGHTS),
        Triple("وضعیت خودرو", Category.LOCAL_VEHICLE, Intent.CAR_STATUS),
        Triple("آهنگ بعدی", Category.MEDIA, Intent.NEXT),
        Triple("آهنگ قبلی رو بذار", Category.MEDIA, Intent.PREVIOUS),
        Triple("موزیک رو قطع کن", Category.MEDIA, Intent.PAUSE),
        Triple("یه آهنگ پخش کن", Category.MEDIA, Intent.PLAY),
        Triple("صدا رو زیاد کن", Category.MEDIA, Intent.VOLUME_UP),
        Triple("صدا رو کم کن", Category.MEDIA, Intent.VOLUME_DOWN),
        Triple("بی‌صدا کن", Category.MEDIA, Intent.MUTE),
        Triple("صفحه اصلی", Category.SYSTEM, Intent.HOME),
        Triple("تنظیمات رو باز کن", Category.SYSTEM, Intent.SETTINGS),
        Triple("وضعیت CAN", Category.SYSTEM, Intent.CAN_STATUS),
        Triple("وضعیت کن باس چیه", Category.SYSTEM, Intent.CAN_STATUS),
        Triple("صفحه عیب‌یابی", Category.SYSTEM, Intent.DIAGNOSTICS),
        Triple("ساعت چنده", Category.SYSTEM, Intent.TIME),
        Triple("امروز چندمه", Category.SYSTEM, Intent.DATE),
        Triple("مسیریابی به میدان آزادی", Category.NAVIGATION, Intent.NAVIGATE),
        Triple("منو ببر به فرودگاه امام", Category.NAVIGATION, Intent.NAVIGATE),
        Triple("نقشه رو باز کن", Category.NAVIGATION, Intent.OPEN_MAP),
        Triple("ساکت شو", Category.VOICE, Intent.STOP_TALKING),
        Triple("صدات رو بلندتر کن", Category.VOICE, Intent.VOICE_LOUDER),
        Triple("کلمه بیدارباش رو روشن کن", Category.VOICE, Intent.WAKE_ON),
        Triple("کلمه بیدارباش رو خاموش کن", Category.VOICE, Intent.WAKE_OFF),
        Triple("سلام جارویس", Category.VOICE, Intent.GREETING),
        Triple("پایتخت فرانسه کجاست", Category.AI_GENERAL, Intent.ASK_AI),
        Triple("یه شعر از حافظ بخون", Category.AI_GENERAL, Intent.ASK_AI),
        Triple("فردا هوا بارونیه؟", Category.AI_GENERAL, Intent.ASK_AI),
    )

    @Test fun routesAllPhrases() {
        val bad = ArrayList<String>()
        for ((p, c, i) in cases) {
            val r = CommandRouter.route(p)
            if (r.category != c || r.intent != i) bad.add("'$p' -> ${r.category}/${r.intent}, expected $c/$i")
        }
        assertTrue("misrouted:\n" + bad.joinToString("\n"), bad.isEmpty())
        assertTrue(cases.size >= 30)
    }

    @Test fun destinationExtracted() {
        assertEquals("میدان ازادی", CommandRouter.route("مسیریابی به میدان آزادی").arg)
        assertEquals("فرودگاه امام", CommandRouter.route("منو ببر به فرودگاه امام").arg)
    }

    @Test fun wakeWords() {
        assertTrue(CommandRouter.containsWake("ام‌آر‌تی سرعت چنده"))
        assertTrue(CommandRouter.containsWake("Jarvis what time"))
        assertTrue(CommandRouter.containsWake("جارویس"))
        assertFalse(CommandRouter.containsWake("سرعت چنده"))
        assertEquals("سرعت چنده", CommandRouter.stripWake("جارویس، سرعت چنده؟"))
        assertEquals("", CommandRouter.stripWake("Hey Jarvis"))
        assertEquals("what is my speed", CommandRouter.stripWake("Hey Jarvis, what is my speed"))
    }

    @Test fun speedReplyUsesRealDataWithPersianDigits() {
        val repo = VehicleDataRepository { 1000L }
        repo.put(Source.CAN, Signal.SPEED, 82.0, 1000L)
        val ctx = CommandRouter.Context(repo.snapshot(1000L), true, CanState.LIVE, "", 0L)
        assertEquals("سرعت خودرو ۸۲ کیلومتر بر ساعت است.", CommandRouter.reply(CommandRouter.route("سرعت چنده"), ctx, t))
    }

    @Test fun speedReplyNoData() {
        val ctx = CommandRouter.Context(VehicleDataRepository { 0L }.snapshot(0L))
        assertEquals("اطلاعات سرعت در دسترس نیست.", CommandRouter.reply(CommandRouter.route("سرعت چنده"), ctx, t))
        assertEquals("اطلاعات دور موتور در دسترس نیست.", CommandRouter.reply(CommandRouter.route("دور موتور"), ctx, t))
        assertEquals("اطلاعات درها در دسترس نیست.", CommandRouter.reply(CommandRouter.route("درها بسته‌ان"), ctx, t))
        assertEquals("هیچ داده واقعی از خودرو در دسترس نیست.", CommandRouter.reply(CommandRouter.route("وضعیت خودرو"), ctx, t))
    }

    @Test fun gpsSpeedIsLabelled() {
        val repo = VehicleDataRepository { 5L }
        repo.put(Source.GPS, Signal.SPEED, 61.6, 5L)
        val r = CommandRouter.reply(CommandRouter.route("سرعت"), CommandRouter.Context(repo.snapshot(5L)), t)!!
        assertEquals("سرعت خودرو ۶۲ کیلومتر بر ساعت است. (منبع: GPS)", r)
    }

    @Test fun batteryDecimalAndDoors() {
        val repo = VehicleDataRepository { 5L }
        repo.put(Source.CAN, Signal.BATTERY_V, 13.84, 5L)
        repo.putBool(Source.CAN, Signal.DOOR_FR, true, 5L)
        repo.putBool(Source.CAN, Signal.TRUNK, false, 5L)
        val ctx = CommandRouter.Context(repo.snapshot(5L))
        assertEquals("ولتاژ باتری خودرو ۱۳٫۸ ولت است.", CommandRouter.reply(CommandRouter.route("باتری"), ctx, t))
        assertEquals("باز است: در جلو راست.", CommandRouter.reply(CommandRouter.route("درها"), ctx, t))
    }

    @Test fun allReplyKeysExist() {
        CommandRouter.reply(CommandRouter.route("وضعیت CAN"), CommandRouter.Context(VehicleDataRepository().snapshot(), canState = CanState.UNAVAILABLE, canReason = "x"), t)
        for (p in cases.map { it.first }) CommandRouter.reply(CommandRouter.route(p), CommandRouter.Context(VehicleDataRepository().snapshot()), t)
        assertTrue("missing: ${t.missing}", t.missing.isEmpty())
    }
}
