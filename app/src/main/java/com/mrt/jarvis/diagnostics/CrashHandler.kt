package com.mrt.jarvis.diagnostics

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.mrt.jarvis.RelaunchReceiver

/**
 * Global uncaught-exception handler: logs the crash, then schedules a relaunch — at most
 * 2 relaunches within 2 minutes (crash loop guard) — and lets the process die.
 */
object CrashHandler {
    private const val WINDOW_MS = 120_000L
    private const val MAX_RELAUNCH = 2

    fun install(ctx: Context) {
        val app = ctx.applicationContext
        val prev = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { th, ex ->
            try {
                AppLog.e("crash", "uncaught in ${th.name}", ex)
                if (allowRelaunch(app, System.currentTimeMillis())) {
                    val pi = PendingIntent.getBroadcast(app, 7, Intent(app, RelaunchReceiver::class.java), PendingIntent.FLAG_UPDATE_CURRENT)
                    val am = app.getSystemService(Context.ALARM_SERVICE) as AlarmManager
                    am.set(AlarmManager.RTC, System.currentTimeMillis() + 1500, pi)
                    AppLog.w("crash", "relaunch scheduled")
                } else AppLog.w("crash", "relaunch limit reached (2 in 2 min); not restarting")
            } catch (ignored: Throwable) {}
            if (prev != null) prev.uncaughtException(th, ex) else { android.os.Process.killProcess(android.os.Process.myPid()); System.exit(10) }
        }
    }

    /** records the attempt synchronously; true when fewer than 2 relaunches happened in the last 2 min */
    fun allowRelaunch(ctx: Context, now: Long): Boolean {
        val p = ctx.getSharedPreferences("mrt1_crash", Context.MODE_PRIVATE)
        val recent = (p.getString("relaunch", "") ?: "").split(',').mapNotNull { it.toLongOrNull() }.filter { now - it < WINDOW_MS }
        if (recent.size >= MAX_RELAUNCH) return false
        p.edit().putString("relaunch", (recent + now).joinToString(",")).commit()
        return true
    }
}
