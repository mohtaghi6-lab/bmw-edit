package com.mrt.jarvis.diagnostics

import android.content.Context
import android.os.Build
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.concurrent.TimeUnit

/** Android / head-unit information readable without root. */
object SystemInfo {
    private val INTERESTING = listOf("ro.build.", "ro.product.", "ro.board.", "ro.hardware", "ro.boot.hardware", "ro.serialno",
        "ro.mcu", "ro.fota", "persist.sys.mcu", "ro.xy", "persist.xy", "ro.fyt", "persist.fyt", "ro.sys.", "ro.vendor.build",
        "ro.lcd", "ro.sf.lcd_density", "sys.mcu", "persist.can", "ro.can", "persist.sys.can")

    fun basics(ctx: Context): List<Pair<String, String>> {
        val dm = ctx.resources.displayMetrics
        val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as android.app.ActivityManager
        val mi = android.app.ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
        val ver = try { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName } catch (t: Throwable) { "?" }
        return listOf(
            "MRT1" to "$ver (${ctx.packageName})",
            "Android" to "${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
            "Device" to "${Build.MANUFACTURER} ${Build.MODEL} / ${Build.DEVICE} / ${Build.HARDWARE}",
            "ABI" to Build.SUPPORTED_ABIS.joinToString(),
            "Display" to "${dm.widthPixels}×${dm.heightPixels} px, density ${dm.density} (${dm.densityDpi} dpi)",
            "RAM" to "${mi.availMem / 1048576} / ${mi.totalMem / 1048576} MB free, low=${mi.lowMemory}, class=${am.memoryClass} MB",
            "Build" to Build.DISPLAY,
        )
    }

    /** ro.* (and MCU/CAN related) properties via the getprop tool (no root needed), with reflection fallback */
    fun props(): List<Pair<String, String>> {
        val out = ArrayList<Pair<String, String>>()
        try {
            val p = ProcessBuilder("getprop").redirectErrorStream(true).start()
            BufferedReader(InputStreamReader(p.inputStream)).use { r ->
                val re = Regex("^\\[(.+?)]: \\[(.*)]$")
                r.lineSequence().take(3000).forEach { line ->
                    val m = re.find(line) ?: return@forEach
                    val k = m.groupValues[1]
                    if (INTERESTING.any { k.startsWith(it) } || k.contains("mcu", true) || k.contains("canbus", true)) out.add(k to m.groupValues[2].take(120))
                }
            }
            p.waitFor(2, TimeUnit.SECONDS); p.destroy()
        } catch (t: Throwable) { AppLog.w("sysinfo", "getprop failed", t) }
        if (out.isEmpty()) {
            for (k in listOf("ro.build.display.id", "ro.product.model", "ro.board.platform", "ro.hardware", "ro.build.fingerprint")) {
                get(k)?.let { out.add(k to it) }
            }
        }
        return out.take(80)
    }

    /** android.os.SystemProperties.get via reflection (may be restricted on some builds) */
    fun get(key: String): String? = try {
        val c = Class.forName("android.os.SystemProperties")
        (c.getMethod("get", String::class.java).invoke(null, key) as? String)?.takeIf { it.isNotEmpty() }
    } catch (t: Throwable) { null }
}
