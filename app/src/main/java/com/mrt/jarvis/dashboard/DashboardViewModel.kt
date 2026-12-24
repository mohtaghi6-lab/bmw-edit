package com.mrt.jarvis.dashboard

import android.os.Handler
import android.os.Looper
import com.mrt.jarvis.MrtApp
import com.mrt.jarvis.vehicle.Signal

/**
 * ViewModel-like holder (plain framework; no AndroidX). Polls the repository on the main thread and
 * asks the view to redraw only when something visible changed:
 *  - fast values (speed, rpm): checked every 200 ms (5 Hz),
 *  500 ms GPS updates and event-driven CAN readings do not need a 10 Hz repository poll.
 * The view never redraws on a timer when nothing changed.
 */
class DashboardViewModel(private val app: MrtApp) {
    val state = DisplayState()
    var onChanged: (() -> Unit)? = null
    private val h = Handler(Looper.getMainLooper())
    private var running = false
    private var tick = 0
    private var lastFast = ""
    private var lastSlow = ""

    private val loop = object : Runnable {
        override fun run() {
            if (!running) return
            update()
            h.postDelayed(this, 200)
        }
    }

    fun start() { if (!running) { running = true; lastFast = ""; lastSlow = ""; h.post(loop) } }
    fun stop() { running = false; h.removeCallbacks(loop) }

    private fun update() {
        val now = System.currentTimeMillis()
        val snap = app.repo.snapshot(now)
        val sp = snap[Signal.SPEED]; val rp = snap[Signal.RPM]
        val fastKey = "${sp.source}${Math.round(if (sp.known) sp.value else -1.0)}|${rp.source}${Math.round(if (rp.known) rp.value / 10 else -1.0)}"
        var changed = false
        if (fastKey != lastFast) { lastFast = fastKey; changed = true }
        if (tick++ % 5 == 0) {
            val s = state
            s.gps = app.android.gpsLink
            s.internet = app.status.internet
            s.bluetooth = app.status.bluetooth
            val cs = app.can.status
            s.can = cs.state; s.canReasonKey = cs.reasonKey
            s.demo = app.settings.demo
            s.metric = app.settings.metric
            s.redline = app.settings.redline
            s.accent = Theme.ACCENTS[app.settings.accent.coerceIn(0, Theme.ACCENTS.size - 1)]
            s.reverse = snap.bool(Signal.REVERSE) == true
            val sb = StringBuilder()
            for (sig in Signal.values()) if (!sig.fast) { val r = snap[sig]; sb.append(r.source.ordinal).append(if (r.known) Math.round(r.value * 10) else -9999).append(',') }
            val blinking = snap.bool(Signal.TURN_LEFT) == true || snap.bool(Signal.TURN_RIGHT) == true
            sb.append(s.gps).append(s.internet).append(s.bluetooth).append(s.can).append(s.demo).append(s.metric).append(s.redline).append(s.accent)
            sb.append(now / 60_000).append(if (blinking) (now / 400) % 2 else 0).append(s.assistant).append(s.userText.length).append(s.answerText.length)
            sb.append(now < s.bubbleUntil)
            val slowKey = sb.toString()
            if (slowKey != lastSlow) { lastSlow = slowKey; changed = true }
        }
        state.snap = snap
        state.now = now
        if (changed) onChanged?.invoke()
    }

    /** assistant UI changes (called by the Assistant on the main thread) */
    fun assistant(st: AssistantState, user: String? = null, answer: String? = null, level: Int = 0) {
        state.assistant = st
        user?.let { state.userText = it }
        answer?.let { state.answerText = it }
        state.micLevel = level
        if (answer != null) state.bubbleUntil = System.currentTimeMillis() + 8_000
        state.wakeWord = app.settings.wakeWord
        lastSlow = ""
        onChanged?.invoke()
    }
}
