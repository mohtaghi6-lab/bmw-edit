package com.mrt.jarvis.diagnostics

import android.content.Context
import android.util.Log
import com.mrt.jarvis.dashboard.Fa
import java.io.File
import java.io.FileWriter
import java.io.PrintWriter
import java.io.StringWriter

/** Program log: in-memory ring (for the diagnostics screen) + capped file in the app's private storage. */
object AppLog {
    private const val MAX_LINES = 300
    private const val MAX_FILE = 256 * 1024L
    private val lines = ArrayDeque<String>()
    private var file: File? = null

    fun init(ctx: Context) { file = File(ctx.filesDir, "mrt1.log") }

    fun i(tag: String, msg: String) = add('I', tag, msg, null)
    fun w(tag: String, msg: String, t: Throwable? = null) = add('W', tag, msg, t)
    fun e(tag: String, msg: String, t: Throwable? = null) = add('E', tag, msg, t)

    @Synchronized
    private fun add(level: Char, tag: String, msg: String, t: Throwable?) {
        val now = System.currentTimeMillis()
        val time = Fa.tehran(now).let { String.format(java.util.Locale.US, "%02d:%02d:%02d", it.get(11), it.get(12), it.get(13)) }
        val line = "$time $level $tag: $msg" + (t?.let { " — " + it.javaClass.simpleName + ": " + it.message } ?: "")
        lines.addLast(line)
        while (lines.size > MAX_LINES) lines.removeFirst()
        try {
            when (level) { 'E' -> Log.e("MRT1/$tag", msg, t); 'W' -> Log.w("MRT1/$tag", msg, t); else -> Log.i("MRT1/$tag", msg) }
        } catch (ignored: Throwable) {}
        val f = file ?: return
        try {
            if (f.length() > MAX_FILE) { f.renameTo(File(f.parentFile, "mrt1.log.1")) }
            FileWriter(f, true).use { w ->
                w.write(line); w.write("\n")
                if (t != null && level == 'E') { val sw = StringWriter(); t.printStackTrace(PrintWriter(sw)); w.write(sw.toString().take(4000)); w.write("\n") }
            }
        } catch (ignored: Throwable) {}
    }

    @Synchronized fun recent(): List<String> = ArrayList(lines)

    @Synchronized fun clear() {
        lines.clear()
        try { file?.delete(); file?.let { File(it.parentFile, "mrt1.log.1").delete() } } catch (ignored: Throwable) {}
    }

    fun fileText(): String = try { file?.takeIf { it.exists() }?.readText() ?: "" } catch (t: Throwable) { "" }
}
