package com.mrt.jarvis.can

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.mrt.jarvis.diagnostics.AppLog
import java.io.BufferedWriter
import java.io.File
import java.io.FileWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Records every received CAN message to a private file for a fixed time; exports to Download/MRT1. */
class CanCapture(private val ctx: Context) {
    @Volatile var recording = false; private set
    @Volatile var endsAt = 0L; private set
    @Volatile var count = 0L; private set
    @Volatile var lastFile: File? = null; private set
    private var w: BufferedWriter? = null

    @Synchronized
    fun start(durationMs: Long, header: String) {
        stop()
        val dir = File(ctx.filesDir, "captures").apply { mkdirs() }
        dir.listFiles()?.sortedBy { it.lastModified() }?.dropLast(4)?.forEach { it.delete() }   // keep last 5
        val f = File(dir, "can_" + stamp() + ".txt")
        w = BufferedWriter(FileWriter(f))
        w?.write(header); w?.write("\n")
        lastFile = f; count = 0; endsAt = System.currentTimeMillis() + durationMs; recording = true
        AppLog.i("capture", "started ${f.name}")
    }

    @Synchronized
    fun write(m: CanMessage) {
        if (!recording) return
        if (System.currentTimeMillis() > endsAt) { stop(); return }
        try {
            w?.write("${m.timeMs}\t${m.origin}\t" + m.fields.entries.joinToString("; ") { "${it.key}:${it.value}" } + "\n")
            count++
            if (count % 50 == 0L) w?.flush()
        } catch (t: Throwable) { AppLog.e("capture", "write", t); stop() }
    }

    @Synchronized
    fun stop() {
        if (!recording && w == null) return
        recording = false
        try { w?.write("# end, $count messages\n"); w?.close() } catch (ignored: Throwable) {}
        w = null
        AppLog.i("capture", "stopped, $count messages")
    }

    /** checks the timer (called by the diagnostics screen tick) */
    fun tick() { if (recording && System.currentTimeMillis() > endsAt) stop() }

    companion object {
        fun stamp(): String = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())

        /**
         * Writes [text] to Download/MRT1/[name]. Android 10+: MediaStore (no storage permission).
         * Android 9: app-specific external dir (path returned; no share Uri).
         * Returns (shareUri or null, human-readable location).
         */
        fun export(ctx: Context, name: String, text: String): Pair<Uri?, String> {
            if (Build.VERSION.SDK_INT >= 29) {
                val cv = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                    put(MediaStore.MediaColumns.MIME_TYPE, "text/plain")
                    put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/MRT1")
                }
                val uri = ctx.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv)
                    ?: throw IllegalStateException("MediaStore insert failed")
                ctx.contentResolver.openOutputStream(uri)!!.use { it.write(text.toByteArray()) }
                return uri to "Download/MRT1/$name"
            }
            val dir = File(ctx.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "MRT1").apply { mkdirs() }
            val f = File(dir, name); f.writeText(text)
            return null to f.absolutePath
        }
    }
}
