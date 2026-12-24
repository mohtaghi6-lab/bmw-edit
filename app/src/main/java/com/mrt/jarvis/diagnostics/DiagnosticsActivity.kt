package com.mrt.jarvis.diagnostics

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Matrix
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Toast
import com.mrt.jarvis.MrtApp
import com.mrt.jarvis.R
import com.mrt.jarvis.can.CanCapture
import com.mrt.jarvis.dashboard.AndroidG
import com.mrt.jarvis.dashboard.Theme
import java.util.concurrent.Executors

/** Hidden diagnostics: long-press the CAN chip on the dashboard, or Settings → Diagnostics. */
class DiagnosticsActivity : Activity() {
    private lateinit var app: MrtApp
    private lateinit var dv: DiagnosticsView
    private val h = Handler(Looper.getMainLooper())
    private val io = Executors.newSingleThreadExecutor()
    private val mirror = Matrix()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        app = application as MrtApp
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContentView(R.layout.activity_diagnostics)
        dv = findViewById(R.id.diagnostics)
        dv.data.mirrorX = app.settings.mirrorTouchX
        dv.onAction = { onAction(it) }
        io.execute {
            val sys = SystemInfo.basics(this); val props = SystemInfo.props()
            h.post { dv.data.system.clear(); dv.data.system.addAll(sys); dv.data.props.clear(); dv.data.props.addAll(props); dv.invalidate() }
        }
    }

    private val refresh = object : Runnable {
        override fun run() {
            val d = dv.data
            app.can.capture.tick()
            d.now = System.currentTimeMillis()
            d.can = app.can.status
            d.recording = app.can.capture.recording
            d.recordLeftMs = app.can.capture.endsAt - d.now
            d.recordCount = app.can.capture.count
            d.recent.clear(); d.recent.addAll(app.can.recentMessages())
            d.log.clear(); d.log.addAll(AppLog.recent())
            dv.invalidate()
            h.postDelayed(this, 1000)
        }
    }

    override fun onResume() { super.onResume(); h.post(refresh) }
    override fun onPause() { h.removeCallbacks(refresh); super.onPause() }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        dv.rawX = ev.x
        if (!app.settings.mirrorTouchX) return super.dispatchTouchEvent(ev)
        mirror.reset(); mirror.setScale(-1f, 1f); mirror.postTranslate(window.decorView.width.toFloat(), 0f)
        val c = MotionEvent.obtain(ev); c.transform(mirror)
        val r = super.dispatchTouchEvent(c); c.recycle(); return r
    }

    private fun onAction(hit: DiagnosticsRenderer.Hit) {
        when (hit) {
            DiagnosticsRenderer.Hit.BACK -> finish()
            DiagnosticsRenderer.Hit.RECORD -> {
                val cap = app.can.capture
                if (cap.recording) cap.stop() else {
                    val st = app.can.status
                    cap.start(180_000L, "# MRT1 CAN capture ${CanCapture.stamp()}\n# state=${st.state} provider=${st.provider}\n# packages=${st.packages}\n# actions=${st.actionsListened}\n# dev=${st.devNodes}\n# usb=${st.usb}\n# socketcan=${st.socketCan}")
                }
                h.post(refresh)
            }
            DiagnosticsRenderer.Hit.EXPORT -> export()
            DiagnosticsRenderer.Hit.CLEAR_LOG -> { AppLog.clear(); h.post(refresh) }
            else -> {}
        }
    }

    private fun export() {
        val d = dv.data
        io.execute {
            val sb = StringBuilder("MRT1 diagnostics report ${CanCapture.stamp()}\n\n== System ==\n")
            d.system.forEach { sb.append(it.first).append(": ").append(it.second).append('\n') }
            sb.append("\n== CAN ==\n")
            val c = app.can.status
            sb.append("state=${c.state} reason=${c.reasonKey}\nprovider=${c.provider}\nprotocol=${c.protocol}\nservices=${c.serviceStatus}\n")
            sb.append("msgs=${c.msgCount} rx=${c.rxCount} tx=${c.txCount} err=${c.errCount} last=${c.lastMsgMs}\nlastDecoded=${c.lastDecoded}\nlastRaw=${c.lastRaw}\n")
            sb.append("packages=${c.packages}\ncomponents=${c.components}\ndev=${c.devNodes}\nusb=${c.usb}\nsocketcan=${c.socketCan}\nactions=${c.actionsListened}\n")
            sb.append("\n== Recent messages ==\n"); app.can.recentMessages().forEach { sb.append(it).append('\n') }
            sb.append("\n== Properties ==\n"); d.props.forEach { sb.append(it.first).append('=').append(it.second).append('\n') }
            sb.append("\n== Program log ==\n").append(AppLog.fileText().takeLast(200_000))
            app.can.capture.lastFile?.takeIf { it.exists() }?.let { f ->
                sb.append("\n== Last CAN capture: ${f.name} ==\n")
                sb.append(try { f.readText().take(1_500_000) } catch (t: Throwable) { "unreadable: $t" })
            }
            val res = try { CanCapture.export(this, "mrt1_report_${CanCapture.stamp()}.txt", sb.toString()) } catch (t: Throwable) { AppLog.e("export", "failed", t); null }
            h.post {
                if (res == null) { Toast.makeText(this, R.string.export_failed, Toast.LENGTH_LONG).show(); return@post }
                d.lastExport = res.second
                Toast.makeText(this, getString(R.string.export_saved, res.second), Toast.LENGTH_LONG).show()
                res.first?.let { uri ->
                    val share = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    try { startActivity(Intent.createChooser(share, getString(R.string.diag_export))) } catch (t: Throwable) { AppLog.w("export", "no share target", t) }
                }
                dv.invalidate()
            }
        }
    }
}

/** Custom-drawn diagnostics surface (renderer shared with the QA harness) + touch test + column scrolling. */
class DiagnosticsView @JvmOverloads constructor(ctx: Context, attrs: AttributeSet? = null) : View(ctx, attrs) {
    private val app = ctx.applicationContext as MrtApp
    private val g = AndroidG(app.regular, app.bold)
    private val renderer = DiagnosticsRenderer(app.text)
    val data = DiagnosticsData()
    var onAction: ((DiagnosticsRenderer.Hit) -> Unit)? = null
    var rawX = -1f
    private var downHit = DiagnosticsRenderer.Hit.NONE
    private var lastY = 0f
    private var moved = 0f

    override fun onDraw(c: Canvas) {
        g.cv = c
        renderer.draw(g, width.toFloat(), height.toFloat(), data, Theme.ACCENTS[app.settings.accent.coerceIn(0, 3)], resources.displayMetrics.scaledDensity)
        g.cv = null
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        data.touchX = e.x; data.touchY = e.y; data.rawTouchX = if (rawX >= 0) rawX else e.x
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { data.touches++; downHit = renderer.hitTest(e.x, e.y); lastY = e.y; moved = 0f }
            MotionEvent.ACTION_MOVE -> {
                val col = downHit.ordinal - DiagnosticsRenderer.Hit.COL0.ordinal
                if (col in 0..2) {
                    val dy = lastY - e.y; moved += Math.abs(dy); lastY = e.y
                    val max = Math.max(0f, renderer.contentH[col] - renderer.viewH[col])
                    data.scroll[col] = (data.scroll[col] + dy).coerceIn(0f, max)
                }
            }
            MotionEvent.ACTION_UP -> {
                if (moved < 12 && renderer.hitTest(e.x, e.y) == downHit && downHit.ordinal < DiagnosticsRenderer.Hit.COL0.ordinal) { performClick(); onAction?.invoke(downHit) }
            }
        }
        invalidate()
        return true
    }

    override fun performClick(): Boolean { super.performClick(); return true }
}
