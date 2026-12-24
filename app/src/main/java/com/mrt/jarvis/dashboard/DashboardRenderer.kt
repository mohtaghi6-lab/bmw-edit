package com.mrt.jarvis.dashboard

import com.mrt.jarvis.can.CanState
import com.mrt.jarvis.vehicle.Signal
import com.mrt.jarvis.vehicle.Source
import com.mrt.jarvis.vehicle.TripMath
import com.mrt.jarvis.vehicle.VehicleSnapshot
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Draws the whole main dashboard on a [G] surface. Pure Kotlin (no android.*), so the QA harness
 * renders exactly this code. Layout is proportional to the surface size (no fixed pixel positions);
 * [density] is only used to keep text above a readable minimum.
 *
 * BMW-7-series-INSPIRED luxury look (dark, glass panels, thin light arcs) — no BMW marks or assets.
 */
class DashboardRenderer(private val t: UiText) {
    enum class Hit { NONE, ORB, CAN_STATUS, SETTINGS, GPS, INTERNET, BLUETOOTH }

    private val hitKinds = ArrayList<Hit>()
    private val hitRects = ArrayList<FloatArray>()

    private var u = 1f
    private var minText = 9f
    private fun sz(v: Float) = max(v * u, minText)

    fun hitTest(x: Float, y: Float): Hit {
        for (i in hitRects.indices.reversed()) {
            val r = hitRects[i]
            if (x >= r[0] && x <= r[0] + r[2] && y >= r[1] && y <= r[1] + r[3]) return hitKinds[i]
        }
        return Hit.NONE
    }

    private fun hit(k: Hit, x: Float, y: Float, w: Float, h: Float) { hitKinds.add(k); hitRects.add(floatArrayOf(x, y, w, h)) }

    fun draw(g: G, w: Float, h: Float, s: DisplayState, a: Anim, density: Float = 1f) {
        hitKinds.clear(); hitRects.clear()
        u = min(w / 1080f, h / 600f)
        minText = 9f * density
        val pad = 16 * u
        // background: deep vertical gradient + soft accent glows (cached shaders on Android)
        g.roundGrad(0f, 0f, w, h, 0f, Theme.BG_TOP, Theme.BG_BOTTOM)
        g.radial(w * 0.5f, h * 0.55f, w * 0.42f, Draw.withAlpha(s.accent, 0x22), Draw.withAlpha(s.accent, 0))
        g.radial(w * 0.5f, h * 1.05f, w * 0.6f, 0x22000000, 0x00000000)

        val topH = 58 * u
        val botH = 96 * u
        topBar(g, w, topH, pad, s)

        val midTop = topH + 4 * u
        val midBot = h - botH - 10 * u
        val midH = midBot - midTop
        val r = min(w * 0.175f, midH * 0.5f - 4 * u)
        val gcx = w * 0.205f
        val cy = midTop + midH / 2f
        val snap = s.snap

        // LEFT: speedometer
        val spR = snap[Signal.SPEED]
        val spMax = if (s.metric) 220f else 140f
        val spVal = if (spR.known) (if (s.metric) a.speed else TripMath.kmToMi(a.speed.toDouble()).toFloat()) else Float.NaN
        gauge(g, gcx, cy, r, spVal, spMax, 20f, 40f, -1f, 1f,
            if (spR.known) Fa.n(Math.round(spVal)) else t["na"],
            t[if (s.metric) "unit_kmh" else "unit_mph"], t["lbl_speed"], spR.source, spR.known, s.accent)

        // RIGHT: tachometer (x1000)
        val rpmR = snap[Signal.RPM]
        val rpmVal = if (rpmR.known) a.rpm / 1000f else Float.NaN
        gauge(g, w - gcx, cy, r, rpmVal, 8f, 1f, 1f, s.redline / 1000f, 1f,
            if (rpmR.known) Fa.n(Math.round(a.rpm / 10f) * 10) else t["na"],
            t["unit_rpm_x1000"], t["lbl_rpm"], rpmR.source, rpmR.known, s.accent)

        // CENTER: car + indicators + orb
        val colL = gcx + r + 10 * u
        val colR = w - colL
        center(g, colL, colR, midTop, midBot, s, a)

        bottomBar(g, w, h, botH, pad, s)

        if (s.demo) {
            val bw = g.textW(t["demo_banner"], sz(13f), true) + 28 * u
            val by = topH + 6 * u
            g.round(w / 2 - bw / 2, by, bw, 24 * u, 12 * u, 0xE6FFB020.toInt())
            g.text(t["demo_banner"], w / 2, by + 17 * u, sz(13f), 0xFF1A1200.toInt(), G.CENTER, true)
        }
    }

    // ---------------------------------------------------------------- top bar
    private fun linkColor(l: Link) = when (l) {
        Link.OK -> Theme.GREEN
        Link.SEARCHING -> Theme.AMBER
        Link.OFF, Link.NO_PERMISSION -> Theme.RED
        Link.UNKNOWN -> Theme.DIM
    }

    private fun canColor(c: CanState) = when (c) {
        CanState.LIVE -> Theme.GREEN
        CanState.WAITING, CanState.SEARCHING, CanState.STALE -> Theme.AMBER
        CanState.UNAVAILABLE -> Theme.RED
        CanState.DISABLED -> Theme.DIM
    }

    private fun topBar(g: G, w: Float, topH: Float, pad: Float, s: DisplayState) {
        g.roundGrad(0f, 0f, w, topH, 0f, 0x22FFFFFF, 0x05FFFFFF)
        g.line(0f, topH, w, topH, max(1f, u), 0x1FFFFFFF)
        // right (RTL start): time + Jalali date
        val time = Fa.time(s.now)
        val tsz = sz(30f)
        g.text(time, w - pad, topH * 0.5f + tsz * 0.36f, tsz, Theme.TEXT, G.RIGHT, true)
        val tw = g.textW(time, tsz, true)
        g.text(Fa.dateLong(s.now, t), w - pad - tw - 14 * u, topH * 0.5f + sz(15f) * 0.36f, sz(15f), Theme.TEXT2, G.RIGHT, false)

        // left: settings gear then status chips
        val gs = topH * 0.62f
        val gx = pad
        val gy = (topH - gs) / 2
        g.round(gx, gy, gs, gs, gs / 2, 0x14FFFFFF)
        g.roundStroke(gx, gy, gs, gs, gs / 2, max(1f, u), 0x26FFFFFF)
        gear(g, gx + gs / 2, gy + gs / 2, gs * 0.26f, Theme.TEXT2)
        hit(Hit.SETTINGS, gx - 6 * u, 0f, gs + 12 * u, topH)

        var x = gx + gs + 10 * u
        val ch = topH * 0.5f
        val cyc = topH / 2
        fun chip(label: String, color: Int, k: Hit) {
            val tsz2 = sz(13f)
            val cw = g.textW(label, tsz2, false) + 30 * u
            g.round(x, cyc - ch / 2, cw, ch, ch / 2, 0x12FFFFFF)
            g.roundStroke(x, cyc - ch / 2, cw, ch, ch / 2, max(1f, u * 0.8f), Draw.withAlpha(color, 0x66))
            g.circle(x + 11 * u, cyc, 4 * u, color)
            g.text(label, x + 20 * u, cyc + tsz2 * 0.36f, tsz2, Theme.TEXT, G.LEFT, false)
            hit(k, x, 0f, cw, topH)
            x += cw + 8 * u
        }
        chip(t["st_gps"] + " " + t[when (s.gps) {
            Link.OK -> "st_gps_fix"; Link.SEARCHING -> "st_gps_search"; Link.OFF -> "st_off"; Link.NO_PERMISSION -> "st_no_perm"; Link.UNKNOWN -> "na"
        }], linkColor(s.gps), Hit.GPS)
        chip(t["st_internet"], linkColor(s.internet), Hit.INTERNET)
        chip(t["st_bt"], linkColor(s.bluetooth), Hit.BLUETOOTH)
        chip(t["st_can"] + " " + t[when (s.can) {
            CanState.LIVE -> "can_live"; CanState.WAITING -> "can_waiting"; CanState.SEARCHING -> "can_searching"
            CanState.STALE -> "can_stale"; CanState.UNAVAILABLE -> "can_unavailable"; CanState.DISABLED -> "can_disabled"
        }], canColor(s.can), Hit.CAN_STATUS)
    }

    private fun gear(g: G, cx: Float, cy: Float, r: Float, c: Int) {
        for (i in 0 until 8) {
            val an = Math.toRadians(i * 45.0)
            g.line(cx + (r * 0.9f * cos(an)).toFloat(), cy + (r * 0.9f * sin(an)).toFloat(),
                cx + (r * 1.35f * cos(an)).toFloat(), cy + (r * 1.35f * sin(an)).toFloat(), r * 0.42f, c)
        }
        g.ring(cx, cy, r * 0.82f, r * 0.42f, c)
    }

    // ---------------------------------------------------------------- gauges
    private fun gauge(
        g: G, cx: Float, cy: Float, r: Float, v: Float, maxV: Float, minorStep: Float, labelStep: Float,
        redFrom: Float, labelDiv: Float, big: String, unit: String, title: String, src: Source, known: Boolean, accent: Int
    ) {
        val start = 135f
        val sweep = 270f
        // glass disc
        g.radial(cx, cy, r * 1.02f, 0x1AFFFFFF, 0x02FFFFFF)
        g.ring(cx, cy, r, max(1f, u * 1.2f), 0x2EFFFFFF)
        g.ring(cx, cy, r * 0.62f, max(1f, u), 0x14FFFFFF)
        val ar = r * 0.86f
        val aw = r * 0.06f
        g.arc(cx, cy, ar, start, sweep, aw, 0x1CFFFFFF, false)
        if (redFrom in 0f..maxV) g.arc(cx, cy, ar, start + sweep * redFrom / maxV, sweep * (1 - redFrom / maxV), aw, 0xB3FF4D5E.toInt(), false)
        // ticks + labels
        var i = 0f
        while (i <= maxV + 0.001f) {
            val major = isMultiple(i, labelStep)
            val an = Math.toRadians((start + sweep * i / maxV).toDouble())
            val r1 = r * (if (major) 0.70f else 0.74f)
            val r2 = r * 0.78f
            val red = redFrom in 0f..maxV && i >= redFrom - 0.001f
            g.line(cx + (r1 * cos(an)).toFloat(), cy + (r1 * sin(an)).toFloat(), cx + (r2 * cos(an)).toFloat(), cy + (r2 * sin(an)).toFloat(),
                max(1f, u * (if (major) 2.2f else 1.2f)), if (red) Theme.RED else if (major) 0xCCFFFFFF.toInt() else 0x66FFFFFF)
            if (major) {
                val lr = r * 0.58f
                val lsz = sz(r * 0.085f / u)
                g.text(Fa.n(Math.round(i / labelDiv)), cx + (lr * cos(an)).toFloat(), cy + (lr * sin(an)).toFloat() + lsz * 0.36f, lsz,
                    if (red) Theme.RED else Theme.TEXT2, G.CENTER, false)
            }
            i += minorStep
        }
        // value arc + tip
        if (known && !v.isNaN()) {
            val f = (v / maxV).coerceIn(0f, 1f)
            val hot = redFrom in 0f..maxV && v >= redFrom
            val col = if (hot) Theme.RED else accent
            g.arc(cx, cy, ar, start, sweep * f, aw * 2.4f, Draw.withAlpha(col, 0x30))
            g.arc(cx, cy, ar, start, max(0.5f, sweep * f), aw, col)
            val an = Math.toRadians((start + sweep * f).toDouble())
            val tx = cx + (ar * cos(an)).toFloat(); val ty = cy + (ar * sin(an)).toFloat()
            g.radial(tx, ty, aw * 2.2f, Draw.withAlpha(Theme.WHITE, 0xCC), Draw.withAlpha(col, 0))
            g.circle(tx, ty, aw * 0.55f, Theme.WHITE)
        }
        // centre readout
        val bsz = sz(r * 0.40f / u)
        g.text(big, cx, cy + bsz * 0.30f, bsz, if (known) Theme.TEXT else Theme.DIM, G.CENTER, true)
        g.text(unit, cx, cy + bsz * 0.30f + sz(r * 0.10f / u) * 1.5f, sz(r * 0.10f / u), Theme.TEXT2, G.CENTER, false)
        // title at the top, source pill at the bottom opening of the arc
        g.text(title, cx, cy - r * 0.30f, sz(r * 0.085f / u), Theme.TEXT2, G.CENTER, false)
        srcPill(g, cx, cy + r * 0.74f, src, known, sz(r * 0.075f / u))
    }

    private fun isMultiple(v: Float, step: Float): Boolean {
        val q = v / step
        return Math.abs(q - Math.round(q)) < 0.001f
    }

    private fun srcLabel(src: Source, known: Boolean) = if (!known) t["unknown"] else when (src) {
        Source.CAN -> "CAN"; Source.GPS -> "GPS"; Source.DEMO -> t["src_demo"]; Source.NONE -> t["unknown"]
    }

    private fun srcPill(g: G, cx: Float, cy: Float, src: Source, known: Boolean, size: Float, align: Int = G.CENTER) {
        val lab = srcLabel(src, known)
        val pw = g.textW(lab, size, false) + size * 1.4f
        val ph = size * 1.6f
        val x = when (align) { G.CENTER -> cx - pw / 2; G.RIGHT -> cx - pw; else -> cx }
        val col = if (!known) Theme.DIM else when (src) { Source.CAN -> Theme.GREEN; Source.GPS -> 0xFF7FB2FF.toInt(); Source.DEMO -> Theme.AMBER; else -> Theme.DIM }
        g.round(x, cy - ph / 2, pw, ph, ph / 2, Draw.withAlpha(col, 0x22))
        g.text(lab, x + pw / 2, cy + size * 0.36f, size, col, G.CENTER, false)
    }

    // ---------------------------------------------------------------- centre column
    private fun center(g: G, colL: Float, colR: Float, top: Float, bot: Float, s: DisplayState, a: Anim) {
        val cx = (colL + colR) / 2
        val colW = colR - colL
        val midH = bot - top
        val carH = midH * 0.47f
        val carW = min(carH * 0.46f, colW * 0.42f)
        val carTop = top + 30 * u
        car(g, cx - carW / 2, carTop, carW, carH, s)

        // turn signals beside the car (blink while the real signal is on)
        val blink = (s.now / 400) % 2 == 0L
        turn(g, cx - carW / 2 - 30 * u, carTop + carH * 0.42f, -1, s.snap.bool(Signal.TURN_LEFT), blink)
        turn(g, cx + carW / 2 + 30 * u, carTop + carH * 0.42f, 1, s.snap.bool(Signal.TURN_RIGHT), blink)

        // indicator chips (2 rows x 4)
        val chipTop = carTop + carH + 12 * u
        val chipH = 26 * u
        val gap = 5 * u
        val cw = (colW - 3 * gap) / 4
        val sn = s.snap
        val doorsOpen = listOf(Signal.DOOR_FL, Signal.DOOR_FR, Signal.DOOR_RL, Signal.DOOR_RR, Signal.TRUNK, Signal.HOOD).map { sn.bool(it) }
        val doors: Boolean? = if (doorsOpen.all { it == null }) null else doorsOpen.any { it == true }
        val chips = listOf(
            Triple("ind_doors", doors, Theme.RED),
            Triple("ind_lights", sn.bool(Signal.LIGHTS), Theme.GREEN),
            Triple("ind_highbeam", sn.bool(Signal.HIGH_BEAM), Theme.HIGHBEAM),
            Triple("ind_brake", sn.bool(Signal.BRAKE), Theme.RED),
            Triple("ind_belt", sn.bool(Signal.BELT_UNFASTENED), Theme.RED),
            Triple("ind_parkbrake", sn.bool(Signal.PARK_BRAKE), Theme.RED),
            Triple("ind_reverse", sn.bool(Signal.REVERSE), Theme.WHITE),
            Triple("ind_engine", sn.bool(Signal.ENGINE_RUNNING), Theme.GREEN),
        )
        for ((i, c) in chips.withIndex()) {
            val row = i / 4
            val col = i % 4
            val x = colR - (col + 1) * cw - col * gap      // RTL: first chip at the right
            val y = chipTop + row * (chipH + gap)
            indicator(g, x, y, cw, chipH, t[c.first], c.second, c.third)
        }

        // MRT / JARVIS orb (push-to-talk)
        val orbR = min(34 * u, colW * 0.16f)
        val orbCy = chipTop + 2 * chipH + gap + 14 * u + orbR
        orb(g, cx, orbCy, orbR, s, a)
        hit(Hit.ORB, cx - orbR * 1.6f, orbCy - orbR * 1.4f, orbR * 3.2f, orbR * 2.8f + 30 * u)
        g.text(t["orb_name"], cx, orbCy + orbR + sz(13f) * 1.35f, sz(13f), Theme.TEXT, G.CENTER, true)
        val hint = t[when (s.assistant) {
            AssistantState.IDLE -> "orb_hint_idle"; AssistantState.LISTENING -> "orb_hint_listening"
            AssistantState.THINKING -> "orb_hint_thinking"; AssistantState.SPEAKING -> "orb_hint_speaking"
            AssistantState.WAKE_LISTENING -> "orb_hint_wake"
        }]
        Draw.fit(g, hint, cx, orbCy + orbR + sz(13f) * 1.35f + sz(11.5f) * 1.45f, sz(11.5f), colW + 40 * u, Theme.TEXT2, G.CENTER, false)

        // assistant bubble overlay (transient)
        if ((s.userText.isNotEmpty() || s.answerText.isNotEmpty()) && (s.assistant != AssistantState.IDLE || s.now < s.bubbleUntil)) {
            bubble(g, cx, chipTop - 4 * u, colW + 90 * u, s)
        }
    }

    private fun indicator(g: G, x: Float, y: Float, w: Float, h: Float, label: String, on: Boolean?, color: Int) {
        val r = h / 2
        when (on) {
            null -> { // unknown: dim, outlined
                g.roundStroke(x, y, w, h, r, max(1f, u * 0.8f), 0x1FFFFFFF)
                Draw.fit(g, label, x + w / 2, y + h / 2 + sz(12f) * 0.36f, sz(12f), w - 8 * u, 0xFF3C475A.toInt(), G.CENTER, false)
            }
            false -> {
                g.round(x, y, w, h, r, 0x10FFFFFF)
                g.roundStroke(x, y, w, h, r, max(1f, u * 0.8f), 0x26FFFFFF)
                Draw.fit(g, label, x + w / 2, y + h / 2 + sz(12f) * 0.36f, sz(12f), w - 8 * u, Theme.TEXT2, G.CENTER, false)
            }
            true -> {
                g.round(x, y, w, h, r, Draw.withAlpha(color, 0x38))
                g.roundStroke(x, y, w, h, r, max(1f, u), color)
                Draw.fit(g, label, x + w / 2, y + h / 2 + sz(12f) * 0.36f, sz(12f), w - 8 * u, Theme.WHITE, G.CENTER, true)
            }
        }
    }

    private fun turn(g: G, cx: Float, cy: Float, dir: Int, on: Boolean?, blink: Boolean) {
        val s = 11 * u
        val col = when (on) { null -> 0x14FFFFFF; false -> 0x40FFFFFF; true -> if (blink) Theme.GREEN else 0x40FFFFFF }
        g.pBegin()
        g.pMove(cx + dir * s, cy)
        g.pLine(cx, cy - s * 0.8f)
        g.pLine(cx, cy - s * 0.35f)
        g.pLine(cx - dir * s * 0.9f, cy - s * 0.35f)
        g.pLine(cx - dir * s * 0.9f, cy + s * 0.35f)
        g.pLine(cx, cy + s * 0.35f)
        g.pLine(cx, cy + s * 0.8f)
        g.pClose()
        if (on == true && blink) { g.radial(cx, cy, s * 2.2f, Draw.withAlpha(Theme.GREEN, 0x55), Draw.withAlpha(Theme.GREEN, 0)); g.pFill(col) }
        else g.pStroke(max(1f, u * 1.2f), col)
    }

    /** Original top-view sedan silhouette (front = up) with real-signal overlays. */
    private fun car(g: G, x: Float, y: Float, w: Float, h: Float, s: DisplayState) {
        fun X(f: Float) = x + w * f
        fun Y(f: Float) = y + h * f
        val sn = s.snap
        val lights = sn.bool(Signal.LIGHTS) == true
        val high = sn.bool(Signal.HIGH_BEAM) == true
        // headlight beams (drawn under the body)
        if (high) {
            g.pBegin(); g.pMove(X(0.15f), Y(0.05f)); g.pLine(X(-0.35f), Y(-0.20f) - 0 * u); g.pLine(X(1.35f), Y(-0.20f)); g.pLine(X(0.85f), Y(0.05f)); g.pClose()
            g.pFillGrad(0f, Y(0.05f), 0f, Y(-0.20f), Draw.withAlpha(Theme.HIGHBEAM, 0x70), Draw.withAlpha(Theme.HIGHBEAM, 0))
        } else if (lights) {
            g.pBegin(); g.pMove(X(0.18f), Y(0.05f)); g.pLine(X(0.0f), Y(-0.10f)); g.pLine(X(1.0f), Y(-0.10f)); g.pLine(X(0.82f), Y(0.05f)); g.pClose()
            g.pFillGrad(0f, Y(0.05f), 0f, Y(-0.10f), 0x66FFF3C4, 0x00FFF3C4)
        }
        // shadow
        g.radial(X(0.5f), Y(0.52f), h * 0.62f, 0x66000000, 0x00000000)
        // body
        g.pBegin()
        g.pMove(X(0.20f), Y(0.05f))
        g.pQuad(X(0.5f), Y(-0.015f), X(0.80f), Y(0.05f))
        g.pQuad(X(0.93f), Y(0.08f), X(0.93f), Y(0.22f))
        g.pLine(X(0.95f), Y(0.50f))
        g.pLine(X(0.93f), Y(0.86f))
        g.pQuad(X(0.92f), Y(0.985f), X(0.5f), Y(0.995f))
        g.pQuad(X(0.08f), Y(0.985f), X(0.07f), Y(0.86f))
        g.pLine(X(0.05f), Y(0.50f))
        g.pLine(X(0.07f), Y(0.22f))
        g.pQuad(X(0.07f), Y(0.08f), X(0.20f), Y(0.05f))
        g.pClose()
        g.pFillGrad(X(0f), 0f, X(1f), 0f, 0xFF1A2232.toInt(), 0xFF2B3548.toInt())
        g.pStroke(max(1f, u * 1.3f), 0x66C8D6EE)
        // hood / trunk panels (red when open)
        val hood = sn.bool(Signal.HOOD) == true
        val trunk = sn.bool(Signal.TRUNK) == true
        g.pBegin(); g.pMove(X(0.16f), Y(0.08f)); g.pQuad(X(0.5f), Y(0.04f), X(0.84f), Y(0.08f)); g.pLine(X(0.80f), Y(0.28f)); g.pLine(X(0.20f), Y(0.28f)); g.pClose()
        if (hood) { g.pFill(0x55FF4D5E); g.pStroke(max(1f, u * 1.4f), Theme.RED) } else g.pStroke(max(1f, u * 0.8f), 0x22FFFFFF)
        g.pBegin(); g.pMove(X(0.20f), Y(0.82f)); g.pLine(X(0.80f), Y(0.82f)); g.pLine(X(0.84f), Y(0.95f)); g.pQuad(X(0.5f), Y(0.985f), X(0.16f), Y(0.95f)); g.pClose()
        if (trunk) { g.pFill(0x55FF4D5E); g.pStroke(max(1f, u * 1.4f), Theme.RED) } else g.pStroke(max(1f, u * 0.8f), 0x22FFFFFF)
        // glass: windshield, roof, rear window
        g.pBegin(); g.pMove(X(0.20f), Y(0.30f)); g.pQuad(X(0.5f), Y(0.26f), X(0.80f), Y(0.30f)); g.pLine(X(0.74f), Y(0.42f)); g.pLine(X(0.26f), Y(0.42f)); g.pClose()
        g.pFillGrad(0f, Y(0.28f), 0f, Y(0.42f), Draw.withAlpha(s.accent, 0x55), 0xCC0A1322.toInt())
        g.round(X(0.25f), Y(0.43f), w * 0.50f, h * 0.26f, w * 0.06f, 0xFF141B28.toInt())
        g.pBegin(); g.pMove(X(0.26f), Y(0.70f)); g.pLine(X(0.74f), Y(0.70f)); g.pLine(X(0.79f), Y(0.80f)); g.pQuad(X(0.5f), Y(0.82f), X(0.21f), Y(0.80f)); g.pClose()
        g.pFill(0xCC0A1322.toInt())
        // mirrors
        g.round(X(-0.04f), Y(0.31f), w * 0.11f, h * 0.035f, h * 0.017f, 0xFF2B3548.toInt())
        g.round(X(0.93f), Y(0.31f), w * 0.11f, h * 0.035f, h * 0.017f, 0xFF2B3548.toInt())
        // doors: seams, and a swung-open red door when the real signal says open
        door(g, X(0.06f), Y(0.33f), Y(0.56f), -1, sn.bool(Signal.DOOR_FL), w)
        door(g, X(0.055f), Y(0.57f), Y(0.78f), -1, sn.bool(Signal.DOOR_RL), w)
        door(g, X(0.94f), Y(0.33f), Y(0.56f), 1, sn.bool(Signal.DOOR_FR), w)
        door(g, X(0.945f), Y(0.57f), Y(0.78f), 1, sn.bool(Signal.DOOR_RR), w)
        // head lamps
        val lampOn = if (lights || high) 0xFFFFF3C4.toInt() else 0x66C8D6EE
        g.round(X(0.16f), Y(0.055f), w * 0.18f, h * 0.022f, h * 0.011f, lampOn)
        g.round(X(0.66f), Y(0.055f), w * 0.18f, h * 0.022f, h * 0.011f, lampOn)
        // rear lamps: brake red glow, reverse white
        val brake = sn.bool(Signal.BRAKE) == true
        val rev = sn.bool(Signal.REVERSE) == true
        val tail = if (brake) Theme.RED else if (lights) 0xFFB3242F.toInt() else 0x66802030
        if (brake) { g.radial(X(0.24f), Y(0.97f), w * 0.22f, 0x99FF4D5E.toInt(), 0x00FF4D5E); g.radial(X(0.76f), Y(0.97f), w * 0.22f, 0x99FF4D5E.toInt(), 0x00FF4D5E) }
        g.round(X(0.14f), Y(0.955f), w * 0.2f, h * 0.02f, h * 0.01f, tail)
        g.round(X(0.66f), Y(0.955f), w * 0.2f, h * 0.02f, h * 0.01f, tail)
        if (rev) { g.radial(X(0.5f), Y(1.0f), w * 0.35f, 0xAAFFFFFF.toInt(), 0x00FFFFFF); g.round(X(0.44f), Y(0.96f), w * 0.12f, h * 0.016f, h * 0.008f, Theme.WHITE) }
    }

    private fun door(g: G, x: Float, y1: Float, y2: Float, dir: Int, open: Boolean?, w: Float) {
        if (open == true) {
            val len = y2 - y1
            g.line(x, y1, x + dir * len * 0.62f, y1 + len * 0.78f, max(2f, u * 3f), Theme.RED)
            g.radial(x + dir * len * 0.3f, y1 + len * 0.4f, len * 0.6f, 0x44FF4D5E, 0x00FF4D5E)
        } else {
            g.line(x, y1, x, y2, max(1f, u), if (open == false) 0x44FFFFFF else 0x1AFFFFFF)
        }
    }

    private fun orb(g: G, cx: Float, cy: Float, r: Float, s: DisplayState, a: Anim) {
        val active = s.assistant == AssistantState.LISTENING || s.assistant == AssistantState.THINKING || s.assistant == AssistantState.SPEAKING
        val acc = s.accent
        g.radial(cx, cy, r * (if (active) 2.1f + a.pulse * 0.4f else 1.7f), Draw.withAlpha(acc, if (active) 0x70 else 0x38), Draw.withAlpha(acc, 0))
        g.circle(cx, cy, r, 0xFF0A1220.toInt())
        g.radial(cx, cy - r * 0.2f, r, Draw.withAlpha(acc, 0x88), Draw.withAlpha(acc, 0x08))
        g.ring(cx, cy, r, max(1.5f, u * 2f), Draw.withAlpha(acc, 0xDD))
        if (s.assistant == AssistantState.LISTENING) {
            val lr = r + 5 * u + (s.micLevel / 100f) * 14 * u
            g.ring(cx, cy, lr, max(1f, u * 1.5f), Draw.withAlpha(acc, 0x99))
        }
        if (s.wakeWord && s.assistant == AssistantState.WAKE_LISTENING) g.ring(cx, cy, r + 4 * u, max(1f, u), Draw.withAlpha(acc, 0x55))
        g.text("MRT", cx, cy + sz(17f) * 0.36f, sz(17f), Theme.WHITE, G.CENTER, true)
    }

    private fun bubble(g: G, cx: Float, bottomY: Float, maxW: Float, s: DisplayState) {
        val pad = 12 * u
        val us = sz(13f)
        val asz = sz(15f)
        val uLines = if (s.userText.isEmpty()) emptyList() else Draw.wrap(g, "«" + s.userText + "»", us, false, maxW - 2 * pad, 2)
        val aLines = if (s.answerText.isEmpty()) emptyList() else Draw.wrap(g, s.answerText, asz, false, maxW - 2 * pad, 3)
        val hgt = pad * 2 + uLines.size * us * 1.45f + aLines.size * asz * 1.5f
        val y = bottomY - hgt
        g.round(cx - maxW / 2, y, maxW, hgt, 14 * u, 0xF00B1220.toInt())
        g.roundStroke(cx - maxW / 2, y, maxW, hgt, 14 * u, max(1f, u), Draw.withAlpha(s.accent, 0x88))
        var ty = y + pad
        for (l in uLines) { ty += us * 1.45f; g.text(l, cx + maxW / 2 - pad, ty - us * 0.35f, us, Theme.TEXT2, G.RIGHT, false) }
        for (l in aLines) { ty += asz * 1.5f; g.text(l, cx + maxW / 2 - pad, ty - asz * 0.4f, asz, Theme.TEXT, G.RIGHT, false) }
    }

    // ---------------------------------------------------------------- bottom bar
    private fun bottomBar(g: G, w: Float, h: Float, botH: Float, pad: Float, s: DisplayState) {
        val y = h - botH - 4 * u
        val th = botH - 6 * u
        val gap = 10 * u
        val n = 5
        val tw = (w - 2 * pad - (n - 1) * gap) / n
        val sn = s.snap
        val m = s.metric
        data class Tile(val label: String, val sig: Signal, val fmt: (Double) -> String, val unit: String, val bar: ((Double) -> Float)?, val warn: (Double) -> Boolean)
        val tiles = listOf(
            Tile(t["lbl_fuel"], Signal.FUEL, { Fa.n(Math.round(it)) }, "٪", { (it / 100.0).toFloat() }, { it < 12 }),
            Tile(t["lbl_coolant"], Signal.COOLANT, { Fa.n(Math.round(it)) }, "°C", { ((it - 40) / 90.0).toFloat() }, { it >= 108 }),
            Tile(t["lbl_battery"], Signal.BATTERY_V, { Fa.one(it) }, t["unit_volt"], null, { it < 11.8 || it > 15.2 }),
            Tile(t["lbl_trip"], Signal.TRIP_KM, { Fa.one(if (m) it else TripMath.kmToMi(it)) }, t[if (m) "unit_km" else "unit_mi"], null, { false }),
            Tile(t["lbl_outside"], Signal.OUTSIDE_TEMP, { Fa.n(Math.round(it)) }, "°C", null, { it <= 3 }),
        )
        for ((i, tl) in tiles.withIndex()) {
            val x = w - pad - (i + 1) * tw - i * gap   // RTL: first tile at the right
            g.roundGrad(x, y, tw, th, 16 * u, Theme.GLASS_TOP, Theme.GLASS_BOTTOM)
            g.roundStroke(x, y, tw, th, 16 * u, max(1f, u), Theme.GLASS_EDGE)
            g.line(x + 16 * u, y + 1.2f * u, x + tw - 16 * u, y + 1.2f * u, max(1f, u), 0x33FFFFFF)
            val r = sn[tl.sig]
            val lsz = sz(13f)
            g.text(tl.label, x + tw - 14 * u, y + 22 * u, lsz, Theme.TEXT2, G.RIGHT, false)
            srcPill(g, x + 12 * u, y + 18 * u, r.source, r.known, sz(10f), G.LEFT)
            val vsz = sz(28f)
            val vy = y + th * 0.70f
            if (r.known) {
                val v = tl.fmt(r.value)
                val warn = tl.warn(r.value)
                val vw = g.textW(v, vsz, true)
                g.text(v, x + tw - 14 * u, vy, vsz, if (warn) Theme.AMBER else Theme.TEXT, G.RIGHT, true)
                g.text(tl.unit, x + tw - 14 * u - vw - 6 * u, vy, sz(13f), Theme.TEXT2, G.RIGHT, false)
                tl.bar?.let { b ->
                    val f = b(r.value).coerceIn(0f, 1f)
                    val by = y + th - 12 * u
                    g.round(x + 14 * u, by, tw - 28 * u, 4 * u, 2 * u, 0x1FFFFFFF)
                    // RTL fill: grows from the right
                    g.round(x + 14 * u + (tw - 28 * u) * (1 - f), by, (tw - 28 * u) * f, 4 * u, 2 * u, if (warn) Theme.AMBER else s.accent)
                }
            } else {
                g.text(t["na"], x + tw - 14 * u, vy, vsz, Theme.DIM, G.RIGHT, true)
            }
        }
    }

    companion object {
        /** values the view animates toward (km/h, rpm), NaN when unknown */
        fun targets(s: VehicleSnapshot): FloatArray = floatArrayOf(
            s[Signal.SPEED].let { if (it.known) it.value.toFloat() else Float.NaN },
            s[Signal.RPM].let { if (it.known) it.value.toFloat() else Float.NaN }
        )
    }
}
