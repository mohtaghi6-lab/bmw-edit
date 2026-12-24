# MRT1 — داشبورد هوشمند پژو پارس / Smart dashboard for Peugeot Pars

**فارسی** | [English](#english)

برنامهٔ بومی اندروید (Kotlin) برای مانیتور XY Auto J6.8 (اندروید ۱۰، ۲ گیگ رم، Cortex-A7 ۳۲ بیتی) روی **پژو پارس ۱۳۹۲/۱۳۹۳ (داشبورد جدید)**.
ظاهر تیره و شیشه‌ای با *الهام* از خودروهای لوکس (بدون هیچ نشان یا فایل BMW). دستیار صوتی فارسی **MRT / جارویس**.

## اصل مهم: هیچ دادهٔ ساختگی
هر مقداری که منبع واقعی ندارد «--» / «نامشخص» نشان داده می‌شود. هر عدد منبعش را کنارش دارد: `CAN`، `GPS` یا `نمایشی`.
سرعت و مسافت سفر می‌توانند از GPS خود دستگاه بیایند (در تنظیمات قابل خاموش کردن). باتری خود مانیتور هرگز به‌جای باتری خودرو نشان داده نمی‌شود.
«حالت نمایشی» فقط در تنظیمات است، پیش‌فرض خاموش، و وقتی روشن است نوار «حالت نمایشی» بالای صفحه دیده می‌شود.

## نصب
1. فایل `MRT1-v1.0.0.apk` را روی فلش بریزید و در مانیتور با File Manager نصب کنید (اجازهٔ «نصب از منابع ناشناس» را بدهید).
2. در اولین اجرا اجازهٔ **مکان** (برای سرعت GPS) و **میکروفون** (برای دستیار) را بدهید.
3. پیام «نمایش روی برنامه‌های دیگر» را تأیید کنید و برای MRT1 روشن کنید (برای اجرای خودکار لازم است).

## اجرای خودکار هنگام روشن شدن خودرو
- تنظیمات ← عمومی ← «اجرا هنگام روشن شدن دستگاه» (پیش‌فرض روشن).
- اندروید ۱۰ اجازه نمی‌دهد برنامه‌ها خودشان از پس‌زمینه باز شوند؛ با اجازهٔ **Display over other apps** برنامه مستقیم باز می‌شود. بدون آن، یک اعلان «برای باز کردن لمس کنید» می‌آید.
- اختیاری: تنظیمات ← «استفاده به‌عنوان صفحه اصلی»، سپس دکمهٔ Home را بزنید و MRT1 را انتخاب کنید (بعضی مانیتورها اجازه نمی‌دهند).
- مانیتورهای XY معمولاً در تنظیمات کارخانه بخش «Auto start / برنامهٔ پیش‌فرض بعد از روشن شدن» هم دارند؛ اگر بود MRT1 را آنجا انتخاب کنید.

## کلید OpenAI
تنظیمات ← هوش مصنوعی ← کلید را وارد و «ذخیره» بزنید. کلید با Android Keystore (AES-GCM) رمزگذاری می‌شود و فقط روی همان دستگاه می‌ماند؛ داخل کد، APK یا git نیست.
مدل (پیش‌فرض `gpt-4o-mini`) و آدرس پایه (پیش‌فرض `https://api.openai.com/v1`، هر سرویس سازگار با OpenAI) قابل تغییرند.
بدون اینترنت یا بدون کلید، دستیار پیام فارسی می‌دهد و داشبورد بدون مشکل کار می‌کند. فرمان‌های خودرو، پخش و سیستم بدون اینترنت کار می‌کنند.

## دستیار صوتی
روی دایرهٔ MRT بزنید و صحبت کنید (نگه داشتن آن = تایپ فرمان). نمونه‌ها: «سرعت چنده؟»، «دور موتور»، «درها بسته‌ان؟»، «آهنگ بعدی»، «صدا رو زیاد کن»، «مسیریابی به میدان آزادی»، «وضعیت CAN»، «تنظیمات».
تشخیص گفتار فارسی به یک سرویس نصب‌شده (مثلاً برنامهٔ Google با زبان فارسی) نیاز دارد؛ اگر نباشد پیام فارسی واضح نمایش داده می‌شود. گفتار (TTS) فارسی هم به موتور نصب‌شده بستگی دارد.
«کلمهٔ بیدارباش» (MRT/جارویس) پیش‌فرض خاموش است؛ چون میکروفون و پردازنده را دائم مشغول می‌کند.

## CAN
برنامه هنگام اجرا برنامه‌های CAN مانیتور (`com.xygala.*`، `com.microntek.*`، `com.syu.*`، hiworld …)، درگاه‌های `/dev/ttyS*`، دستگاه‌های USB سریال و SocketCAN را جستجو می‌کند. فقط داده‌هایی با نام واضح و در بازهٔ منطقی پذیرفته می‌شوند.
اگر چیزی پیدا نشود: «CAN: در دسترس نیست» با دلیل. **عیب‌یابی**: انگشت را روی نشان CAN نگه دارید (یا تنظیمات ← عیب‌یابی) ← «ضبط ۳ دقیقه» ← «ذخیره و اشتراک» (فایل در `Download/MRT1`). این فایل برای افزودن رمزگشایی دقیق پارس لازم است.

## ساخت
- **با Gradle / Android Studio**: پروژه را باز کنید؛ یا `./gradlew assembleRelease` و `./gradlew testReleaseUnitTest` (AGP 8.2.2، Kotlin 1.9.22، JDK 17، compileSdk 29). برای امضا `keystore.properties.example` را به `keystore.properties` کپی کنید.
- **بدون Gradle**: `scripts/env.example.sh` را به `local.properties.sh` کپی و مسیرها را تنظیم کنید، سپس `scripts/build-apk.sh` (aapt2 → kotlinc → R8 → zipalign → apksigner) و `scripts/test.sh` (تست‌های JVM).
- تصاویر QA: `qa/render.sh` (همان کد رسم برنامه با Java2D).

---

## English

Native Android (Kotlin, no AndroidX) dashboard for an XY Auto J6.8 head unit (Android 10, 2 GB, 32-bit Cortex-A7) in a **Peugeot Pars 1392/1393 (new dashboard)**. Dark glass look *inspired by* luxury cars (no BMW logos/assets). Persian RTL UI and a Persian voice assistant, **MRT / Jarvis**.

**No invented data.** Every value without a real source shows `--` / «نامشخص», and each value shows its source (`CAN`, `GPS`, `DEMO`). GPS may supply speed and trip only (toggle in Settings). The head unit's own battery is never shown as the car battery. Demo mode lives only in Settings, is off by default, and shows a banner.

### Install
Sideload `MRT1-v1.0.0.apk`, grant Location + Microphone, and allow **Display over other apps** (needed for auto-start on Android 10).

### Auto-start
Settings → General → *Start on boot* (default on). With the overlay permission the app starts directly after BOOT_COMPLETED / QUICKBOOT_POWERON; without it a high-priority full-screen-intent notification is posted. Optionally enable *Use as Home app* (an activity-alias with the HOME category, disabled by default) and pick MRT1 with the Home button. LOCKED_BOOT_COMPLETED is received but ignored (storage is still locked).

### OpenAI key
Settings → AI → enter key → Save. The key is encrypted with an Android-Keystore AES-GCM key and stored only as ciphertext in SharedPreferences. It is never in the source, APK or git. Model (default `gpt-4o-mini`) and base URL (any OpenAI-compatible endpoint) are configurable. Without internet or a key the assistant answers with a Persian message; the dashboard is unaffected.

### Build
- Gradle: `./gradlew assembleRelease testReleaseUnitTest` (AGP 8.2.2 / Kotlin 1.9.22 / Gradle 8.4 / JDK 17 / compileSdk 29). Signing via `keystore.properties` (see example).
- Without Gradle: copy `scripts/env.example.sh` to `local.properties.sh`, then `scripts/build-apk.sh` and `scripts/test.sh`.
- QA screenshots: `qa/render.sh` renders the app's own `DashboardRenderer`/`DiagnosticsRenderer` Kotlin code through a Java2D implementation of the `G` drawing interface (not a pixel-exact Android Canvas).

### Architecture
```
UI (DashboardView / Settings / Diagnostics)
  └─ DashboardViewModel  (plain holder; polls 10 Hz fast / 2 Hz slow, redraws only on change)
       └─ VehicleDataRepository  (merges sources; demo isolated; staleness; GPS only speed+trip)
            ├─ CanManager (CanProvider, CanMessage, CanSignal, CanDecoder)   source CAN
            ├─ AndroidVehicleProvider (GPS speed + trip)                     source GPS
            └─ DemoProvider (demo mode only)                                 source DEMO
voice/  CommandRouter (LOCAL_VEHICLE, MEDIA, SYSTEM, NAVIGATION, VOICE, AI_GENERAL), VoiceController, TtsSpeaker, MediaControl, Assistant
ai/     OpenAIService (HttpURLConnection), SecureKeyStore (Keystore AES-GCM), PromptBuilder
diagnostics/  CrashHandler (relaunch ≤2 in 2 min), AppLog, SystemInfo (getprop), Diagnostics screen + 3-min CAN capture/export
```
`DashboardViewModel` is a small ViewModel-like holder (no Jetpack) to keep the APK small and dependency-free.

### Known limits
Untested on the real head unit. CAN may remain unavailable: the head unit's CAN box currently reports *Disconnected*, and the Pars broadcast format is unknown (heuristic decoding only for clearly named extras). Serial `/dev/ttyS*` nodes are listed but never opened (they belong to the MCU). USB-serial and SocketCAN are detected but not read. Persian speech recognition requires an installed recognizer with Persian. The touch-mirror option only affects MRT1's own window.

Fonts: Vazir (SIL Open Font License).
