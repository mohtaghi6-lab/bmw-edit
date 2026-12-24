package com.mrt.jarvis

import android.app.Application
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import com.mrt.jarvis.ai.OpenAIService
import com.mrt.jarvis.ai.SecureKeyStore
import com.mrt.jarvis.can.CanManager
import com.mrt.jarvis.dashboard.UiText
import com.mrt.jarvis.diagnostics.AppLog
import com.mrt.jarvis.diagnostics.CrashHandler
import com.mrt.jarvis.settings.AppSettings
import com.mrt.jarvis.vehicle.AndroidVehicleProvider
import com.mrt.jarvis.vehicle.DemoProvider
import com.mrt.jarvis.vehicle.Source
import com.mrt.jarvis.vehicle.SystemStatusMonitor
import com.mrt.jarvis.vehicle.VehicleDataRepository
import com.mrt.jarvis.voice.TtsSpeaker

/** Process-wide singletons (plain framework; no DI / AndroidX). */
class MrtApp : Application() {
    lateinit var settings: AppSettings; private set
    lateinit var repo: VehicleDataRepository; private set
    lateinit var can: CanManager; private set
    lateinit var android: AndroidVehicleProvider; private set
    lateinit var status: SystemStatusMonitor; private set
    lateinit var text: UiText; private set
    lateinit var keys: SecureKeyStore; private set
    lateinit var ai: OpenAIService; private set
    val tts: TtsSpeaker by lazy { TtsSpeaker(this) }
    lateinit var regular: Typeface; private set
    lateinit var bold: Typeface; private set
    private lateinit var demo: DemoProvider
    private val main = Handler(Looper.getMainLooper())

    override fun onCreate() {
        super.onCreate()
        AppLog.init(this)
        CrashHandler.install(this)
        AppLog.i("app", "start ${packageManager.getPackageInfo(packageName, 0).versionName}")
        settings = AppSettings(this)
        // strings.xml lookup by name for the pure renderers/router (resolved once, then cached)
        text = UiText { name -> resources.getIdentifier(name, "string", packageName).takeIf { it != 0 }?.let { getString(it) } }
        repo = VehicleDataRepository()
        repo.demoMode = settings.demo
        repo.gpsSpeedFallback = settings.gpsSpeed
        can = CanManager(this, repo).also { it.enabled = settings.canMode != "none" }
        android = AndroidVehicleProvider(this, repo, settings)
        status = SystemStatusMonitor(this).also { it.start() }
        keys = SecureKeyStore(this)
        ai = OpenAIService()
        demo = DemoProvider(repo)
        regular = try { Typeface.createFromAsset(assets, "fonts/vazir_regular.ttf") } catch (t: Throwable) { Typeface.DEFAULT }
        bold = try { Typeface.createFromAsset(assets, "fonts/vazir_bold.ttf") } catch (t: Throwable) { Typeface.DEFAULT_BOLD }
        can.start()
        applyDemo()
    }

    private val demoTick = object : Runnable {
        override fun run() {
            if (!settings.demo) return
            demo.fill(System.currentTimeMillis())
            main.postDelayed(this, 100)
        }
    }

    /** demo data is generated only while demo mode is on */
    fun applyDemo() {
        repo.demoMode = settings.demo
        main.removeCallbacks(demoTick)
        if (settings.demo) main.post(demoTick) else repo.clear(Source.DEMO)
    }

    fun applyCanMode() {
        can.enabled = settings.canMode != "none"
        can.restart()
    }
}
