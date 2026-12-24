package com.mrt.jarvis.dashboard

import android.content.Context
import android.graphics.Canvas
import android.os.Handler
import android.os.Looper
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import com.mrt.jarvis.MrtApp

/**
 * Custom view hosting [DashboardRenderer]. Redraws only when the view model reports a change; the
 * speed/RPM readouts ease toward new values for ~150 ms at ≤30 fps and then stop. During reverse
 * (real signal) all easing is off so nothing competes with the factory camera.
 */
class DashboardView @JvmOverloads constructor(ctx: Context, attrs: AttributeSet? = null) : View(ctx, attrs) {
    interface Listener { fun onHit(hit: DashboardRenderer.Hit, longPress: Boolean) }

    private val app = ctx.applicationContext as MrtApp
    private val g = AndroidG(app.regular, app.bold)
    private val renderer = DashboardRenderer(app.text)
    private val anim = Anim()
    var vm: DashboardViewModel? = null
    var listener: Listener? = null
    private val h = Handler(Looper.getMainLooper())
    private var downHit = DashboardRenderer.Hit.NONE
    private var longFired = false
    private val density = resources.displayMetrics.scaledDensity

    init { isFocusable = false; contentDescription = ctx.getString(com.mrt.jarvis.R.string.app_name) }

    override fun onDraw(canvas: Canvas) {
        val s = vm?.state ?: return
        g.cv = canvas
        val tgt = DashboardRenderer.targets(s.snap)
        var animating = false
        if (s.reverse) { anim.speed = tgt[0]; anim.rpm = tgt[1] } else {
            animating = ease(tgt[0], true) or ease(tgt[1], false)
        }
        val listening = s.assistant == AssistantState.LISTENING || s.assistant == AssistantState.THINKING || s.assistant == AssistantState.SPEAKING
        anim.pulse = if (listening && !s.reverse) ((System.currentTimeMillis() % 1200) / 1200f) else 0f
        renderer.draw(g, width.toFloat(), height.toFloat(), s, anim, density)
        g.cv = null
        if (animating) postInvalidateDelayed(33)
        else if (listening && !s.reverse) postInvalidateDelayed(80)
    }

    /** eases a displayed value toward its target; returns true while still moving */
    private fun ease(target: Float, speed: Boolean): Boolean {
        val cur = if (speed) anim.speed else anim.rpm
        val next = when {
            target.isNaN() || cur.isNaN() -> target
            Math.abs(target - cur) < (if (speed) 0.5f else 15f) -> target
            else -> cur + (target - cur) * 0.45f
        }
        if (speed) anim.speed = next else anim.rpm = next
        return !next.isNaN() && next != target
    }

    private val longPress = Runnable {
        longFired = true
        listener?.onHit(downHit, true)
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downHit = renderer.hitTest(e.x, e.y); longFired = false
                if (downHit != DashboardRenderer.Hit.NONE) h.postDelayed(longPress, 650)
            }
            MotionEvent.ACTION_UP -> {
                h.removeCallbacks(longPress)
                if (!longFired && downHit != DashboardRenderer.Hit.NONE && renderer.hitTest(e.x, e.y) == downHit) {
                    performClick(); listener?.onHit(downHit, false)
                }
            }
            MotionEvent.ACTION_CANCEL -> h.removeCallbacks(longPress)
        }
        return true
    }

    override fun performClick(): Boolean { super.performClick(); return true }
}
