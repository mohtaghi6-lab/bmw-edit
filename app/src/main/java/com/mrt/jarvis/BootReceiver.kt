package com.mrt.jarvis

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Settings
import com.mrt.jarvis.diagnostics.AppLog
import com.mrt.jarvis.settings.AppSettings

/**
 * Auto start after boot. LOCKED_BOOT_COMPLETED arrives before the user storage is unlocked: the receiver
 * is directBootAware but does nothing then (it must not touch normal storage); BOOT_COMPLETED /
 * QUICKBOOT_POWERON (fast-boot head units) do the launch.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, i: Intent) {
        val a = i.action ?: return
        if (a == Intent.ACTION_LOCKED_BOOT_COMPLETED) return
        try {
            if (!AppSettings(ctx).startOnBoot) return
            AppLog.init(ctx); AppLog.i("boot", a)
            AutoStart.launch(ctx, "boot")
        } catch (t: Throwable) { AppLog.e("boot", "failed", t) }
    }
}

/** Fired by the crash handler's alarm (max 2 relaunches / 2 min). */
class RelaunchReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, i: Intent) { AutoStart.launch(ctx, "relaunch") }
}

object AutoStart {
    private const val CHANNEL = "mrt1_start"
    @Volatile private var last = 0L

    /**
     * Android 10 blocks background activity starts unless the app holds "display over other apps"
     * (SYSTEM_ALERT_WINDOW). With it we start directly; without it we post a high-priority
     * notification with a full-screen intent (the system may show it as a heads-up the user taps).
     */
    fun launch(ctx: Context, why: String) {
        val now = System.currentTimeMillis()
        if (now - last < 20_000) return
        last = now
        val open = Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
        if (Settings.canDrawOverlays(ctx)) {
            try { ctx.startActivity(open); AppLog.i("autostart", "direct ($why)"); return } catch (t: Throwable) { AppLog.w("autostart", "direct start failed", t) }
        }
        try {
            val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(NotificationChannel(CHANNEL, ctx.getString(R.string.notif_channel), NotificationManager.IMPORTANCE_HIGH))
            val pi = PendingIntent.getActivity(ctx, 1, open, PendingIntent.FLAG_UPDATE_CURRENT)
            val n = Notification.Builder(ctx, CHANNEL)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(ctx.getString(R.string.app_name))
                .setContentText(ctx.getString(R.string.notif_tap_to_open))
                .setCategory(Notification.CATEGORY_CALL)
                .setFullScreenIntent(pi, true)
                .setContentIntent(pi)
                .setAutoCancel(true)
                .build()
            nm.notify(1, n)
            AppLog.i("autostart", "full-screen notification ($why)")
        } catch (t: Throwable) { AppLog.e("autostart", "notification failed", t) }
    }
}
