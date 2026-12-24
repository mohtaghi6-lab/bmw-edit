package com.mrt.jarvis.diagnostics

import com.mrt.jarvis.can.CanState
import com.mrt.jarvis.can.CanStatus
import com.mrt.jarvis.dashboard.Draw
import com.mrt.jarvis.dashboard.Fa
import com.mrt.jarvis.dashboard.G
import com.mrt.jarvis.dashboard.Theme
import com.mrt.jarvis.dashboard.UiText
import kotlin.math.max
import kotlin.math.min

/** Pure data for the diagnostics screen. */
class DiagnosticsData {
    var now = 0L
    var can = CanStatus()
    var recording = false
    var recordLeftMs = 0L
    var recordCount = 0L
    var lastExport = ""
    val recent = ArrayList<String>()
    val system = ArrayList<Pair<String, String>>()
    val props = ArrayList<Pair<String, String>>()
    val log = ArrayList<String>()
    var touchX = -1f
    var touchY = -1f
    var rawTouchX = -1f
    var touches = 0
    var mirrorX = false
    val scroll = FloatArray(3)
}

/** Draws the diagnostics screen on [G] (same harness approach as the dashboard). */
class DiagnosticsRenderer(private val t: UiText) {
    enum class Hit { NONE, BACK, RECORD, EXPORT, CLEAR_LOG, COL0, COL1, COL2 }

    private val kinds = ArrayList<Hit>()
    private val rects = ArrayList<FloatArray>()
    /** content height per column, for scroll clamping */
    val contentH = FloatArray(3)
    val viewH = FloatArray(3)
    private var u = 1f
    private var minText = 9f
    private fun sz(v: Float) = max(v * u, minText)

    fun hitTest(x: Float, y: Float): Hit {
        for (i in rects.indices.reversed()) {
            val r = rects[i]
            if (x >= r[0] && x <= r[0] + r[2] && y >= r[1] && y <= r[1] + r[3]) return kinds[i]
        }
        return Hit.NONE
    }

    fun draw(g: G, w: Float, h: Float, d: DiagnosticsData, accent: Int, density: Float = 1f) {
        kinds.clear(); rects.clear()
        u = min(w / 1080f, h / 600f)
        minText = 9f * density
        val pad = 14 * u
        g.roundGrad(0f, 0f, w, h, 0f, Theme.BG_TOP, Theme.BG_BOTTOM)
        // header
        val hh = 54 * u
        g.roundGrad(0f, 0f, w, hh, 0f, 0x22FFFFFF, 0x05FFFFFF)
        g.text(t["diag_title"], w - pad, hh / 2 + sz(20f) * 0.36f, sz(20f), Theme.TEXT, G.RIGHT, true)
        var bx = pad
        fun button(label: String, k: Hit, color: Int) {
            val bs = sz(13f)
            val bw = g.textW(label, bs, true) + 26 * u
            val bh = hh * 0.62f
            val by = (hh - bh) / 2
            g.round(bx, by, bw, bh, bh / 2, Draw.withAlpha(color, 0x30))
            g.roundStroke(bx, by, bw, bh, bh / 2, max(1f, u), Draw.withAlpha(color, 0xAA))
            g.text(label, bx + bw / 2, by + bh / 2 + bs * 0.36f, bs, Theme.TEXT, G.CENTER, true)
            kinds.add(k); rects.add(floatArrayOf(bx, 0f, bw, hh))
            bx += bw + 8 * u
        }
        button(t["diag_back"], Hit.BACK, Theme.TEXT2)
        button(if (d.recording) t.f("diag_record_stop", Fa.d(fmtLeft(d.recordLeftMs)), Fa.n(d.recordCount)) else t["diag_record"], Hit.RECORD, if (d.recording) Theme.RED else accent)
        button(t["diag_export"], Hit.EXPORT, accent)
        button(t["diag_clear_log"], Hit.CLEAR_LOG, Theme.AMBER)
        // touch readout between buttons and title
        val touch = if (d.touchX < 0) t["diag_touch_hint"] else t.f("diag_touch", Fa.n(Math.round(d.touchX)), Fa.n(Math.round(d.touchY)), Fa.n(Math.round(d.rawTouchX)), Fa.n(d.touches))
        val titleW = g.textW(t["diag_title"], sz(20f), true)
        Draw.fit(g, touch, (bx + w - pad - titleW) / 2, hh / 2 + sz(12f) * 0.36f, sz(12f), max(10f, w - pad - titleW - bx - 20 * u), Theme.TEXT2, G.CENTER, false)

        // three columns (RTL: CAN on the right)
        val top = hh + 10 * u
        val gap = 10 * u
        val cw = (w - 2 * pad - 2 * gap) / 3
        val ch = h - top - pad
        val cols = listOf(canRows(d), msgRows(d), sysRows(d))
        val titles = listOf(t["diag_col_can"], t["diag_col_msgs"], t["diag_col_system"])
        for (i in 0 until 3) {
            val x = w - pad - (i + 1) * cw - i * gap
            g.roundGrad(x, top, cw, ch, 14 * u, Theme.GLASS_TOP, Theme.GLASS_BOTTOM)
            g.roundStroke(x, top, cw, ch, 14 * u, max(1f, u), Theme.GLASS_EDGE)
            g.text(titles[i], x + cw - 12 * u, top + 24 * u, sz(15f), accent, G.RIGHT, true)
            kinds.add(Hit.values()[Hit.COL0.ordinal + i]); rects.add(floatArrayOf(x, top, cw, ch))
            val bodyTop = top + 34 * u
            val bodyH = ch - 40 * u
            viewH[i] = bodyH
            g.save()
            g.clip(x + 4 * u, bodyTop, cw - 8 * u, bodyH)
            var y = bodyTop - d.scroll[i]
            for ((label, value) in cols[i]) {
                if (label.isNotEmpty()) {
                    y += sz(11.5f) * 1.5f
                    g.text(label, x + cw - 12 * u, y, sz(11.5f), Theme.TEXT2, G.RIGHT, false)
                }
                val lines = Draw.wrap(g, value, sz(12.5f), false, cw - 24 * u, 40)
                for (l in lines) {
                    y += sz(12.5f) * 1.45f
                    if (y > bodyTop - 20 * u && y < bodyTop + bodyH + 20 * u) g.text(l, x + cw - 12 * u, y, sz(12.5f), Theme.TEXT, G.RIGHT, false)
                }
                y += 3 * u
            }
            contentH[i] = y + d.scroll[i] - bodyTop + 10 * u
            g.restore()
            if (contentH[i] > bodyH) { // scrollbar
                val f = bodyH / contentH[i]
                val sy = bodyTop + (d.scroll[i] / contentH[i]) * bodyH
                g.round(x + 4 * u, sy, 3 * u, bodyH * f, 1.5f * u, 0x55FFFFFF)
            }
        }
        // touch crosshair
        if (d.touchX >= 0) {
            g.line(d.touchX, 0f, d.touchX, h, max(1f, u), 0x66FF4D5E)
            g.line(0f, d.touchY, w, d.touchY, max(1f, u), 0x66FF4D5E)
            g.ring(d.touchX, d.touchY, 14 * u, max(1.5f, u * 2), Theme.RED)
        }
    }

    private fun fmtLeft(ms: Long): String { val s = max(0L, ms / 1000); return "${s / 60}:${if (s % 60 < 10) "0" else ""}${s % 60}" }

    private fun ago(d: DiagnosticsData, ms: Long): String =
        if (ms <= 0) t["diag_never"] else t.f("diag_ago", Fa.n(max(0L, (d.now - ms) / 1000)))

    private fun canRows(d: DiagnosticsData): List<Pair<String, String>> {
        val c = d.can
        val st = t[when (c.state) {
            CanState.LIVE -> "can_live"; CanState.WAITING -> "can_waiting"; CanState.SEARCHING -> "can_searching"
            CanState.STALE -> "can_stale"; CanState.UNAVAILABLE -> "can_unavailable"; CanState.DISABLED -> "can_disabled"
        }]
        val none = t["diag_none"]
        return listOf(
            t["diag_can_state"] to st,
            t["diag_can_reason"] to t[c.reasonKey],
            t["diag_can_provider"] to c.provider.ifEmpty { none },
            t["diag_can_protocol"] to c.protocol.ifEmpty { none },
            t["diag_can_service"] to c.serviceStatus.ifEmpty { none },
            t["diag_can_last"] to ago(d, c.lastMsgMs),
            t["diag_can_counts"] to t.f("diag_can_counts_v", Fa.n(c.msgCount), Fa.n(c.rxCount), Fa.n(c.txCount), Fa.n(c.errCount)),
            t["diag_can_actions"] to Fa.n(c.actionsListened),
            t["diag_can_decoded"] to c.lastDecoded.ifEmpty { none },
            t["diag_can_raw"] to c.lastRaw.ifEmpty { none },
            t["diag_can_packages"] to (if (c.packages.isEmpty()) none else c.packages.joinToString("\n")),
            t["diag_can_components"] to (if (c.components.isEmpty()) none else c.components.take(12).joinToString("\n")),
            t["diag_can_dev"] to (if (c.devNodes.isEmpty()) none else c.devNodes.joinToString("\n")),
            t["diag_can_usb"] to (if (c.usb.isEmpty()) none else c.usb.joinToString("\n")),
            t["diag_can_socketcan"] to c.socketCan.ifEmpty { none },
        )
    }

    private fun msgRows(d: DiagnosticsData): List<Pair<String, String>> {
        val out = ArrayList<Pair<String, String>>()
        out.add(t["diag_capture"] to (if (d.recording) t.f("diag_capture_on", Fa.d(fmtLeft(d.recordLeftMs)), Fa.n(d.recordCount)) else t["diag_capture_off"]))
        if (d.lastExport.isNotEmpty()) out.add(t["diag_export_last"] to d.lastExport)
        out.add(t["diag_recent"] to (if (d.recent.isEmpty()) t["diag_no_msgs"] else ""))
        for (m in d.recent.takeLast(30).reversed()) out.add("" to m)
        return out
    }

    private fun sysRows(d: DiagnosticsData): List<Pair<String, String>> {
        val out = ArrayList<Pair<String, String>>()
        out.addAll(d.system)
        out.add(t["diag_props"] to (if (d.props.isEmpty()) t["diag_none"] else ""))
        for ((k, v) in d.props) out.add("" to "$k = $v")
        out.add(t["diag_log"] to (if (d.log.isEmpty()) t["diag_log_empty"] else ""))
        for (l in d.log.takeLast(60).reversed()) out.add("" to l)
        return out
    }
}
