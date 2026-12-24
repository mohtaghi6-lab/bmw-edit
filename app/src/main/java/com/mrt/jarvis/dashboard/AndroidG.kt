package com.mrt.jarvis.dashboard

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface

/** [G] on android.graphics.Canvas. Reuses paints/paths and caches gradient shaders between frames. */
class AndroidG(private val reg: Typeface, private val bold: Typeface) : G {
    var cv: Canvas? = null
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeJoin = Paint.Join.ROUND }
    private val txt = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG)
    private val path = Path()
    private val rf = RectF()

    private val shaderKeys = arrayOfNulls<FloatArray>(64)
    private val shaders = arrayOfNulls<Shader>(64)
    private var next = 0

    private fun shader(kind: Int, a: Float, b: Float, c: Float, d: Float, c1: Int, c2: Int): Shader {
        val k1 = java.lang.Float.intBitsToFloat(c1); val k2 = java.lang.Float.intBitsToFloat(c2)
        for (i in shaderKeys.indices) {
            val k = shaderKeys[i] ?: continue
            if (k[0] == kind.toFloat() && k[1] == a && k[2] == b && k[3] == c && k[4] == d && k[5].toRawBits() == k1.toRawBits() && k[6].toRawBits() == k2.toRawBits()) return shaders[i]!!
        }
        val s: Shader = if (kind == 0) LinearGradient(a, b, c, d, c1, c2, Shader.TileMode.CLAMP)
        else RadialGradient(a, b, maxOf(0.5f, c), c1, c2, Shader.TileMode.CLAMP)
        val i = next; next = (next + 1) % shaderKeys.size
        shaderKeys[i] = floatArrayOf(kind.toFloat(), a, b, c, d, k1, k2); shaders[i] = s
        return s
    }

    private fun f(c: Int): Paint { fill.shader = null; fill.color = c; return fill }
    private fun s(w: Float, c: Int, round: Boolean = true): Paint {
        stroke.shader = null; stroke.strokeWidth = w; stroke.color = c
        stroke.strokeCap = if (round) Paint.Cap.ROUND else Paint.Cap.BUTT
        return stroke
    }

    override fun save() { cv?.save() }
    override fun restore() { cv?.restore() }
    override fun clip(x: Float, y: Float, w: Float, h: Float) { cv?.clipRect(x, y, x + w, y + h) }
    override fun rect(x: Float, y: Float, w: Float, h: Float, c: Int) { cv?.drawRect(x, y, x + w, y + h, f(c)) }
    override fun round(x: Float, y: Float, w: Float, h: Float, r: Float, c: Int) { rf.set(x, y, x + w, y + h); cv?.drawRoundRect(rf, r, r, f(c)) }
    override fun roundStroke(x: Float, y: Float, w: Float, h: Float, r: Float, sw: Float, c: Int) { rf.set(x, y, x + w, y + h); cv?.drawRoundRect(rf, r, r, s(sw, c)) }
    override fun roundGrad(x: Float, y: Float, w: Float, h: Float, r: Float, c1: Int, c2: Int) {
        fill.color = -1; fill.shader = shader(0, x, y, x, y + h, c1, c2)
        rf.set(x, y, x + w, y + h)
        if (r <= 0f) cv?.drawRect(rf, fill) else cv?.drawRoundRect(rf, r, r, fill)
        fill.shader = null
    }
    override fun circle(cx: Float, cy: Float, r: Float, c: Int) { cv?.drawCircle(cx, cy, r, f(c)) }
    override fun ring(cx: Float, cy: Float, r: Float, sw: Float, c: Int) { cv?.drawCircle(cx, cy, r, s(sw, c)) }
    override fun radial(cx: Float, cy: Float, r: Float, cIn: Int, cOut: Int) {
        if (r <= 0f) return
        fill.color = -1; fill.shader = shader(1, cx, cy, r, 0f, cIn, cOut)
        cv?.drawCircle(cx, cy, r, fill); fill.shader = null
    }
    override fun line(x1: Float, y1: Float, x2: Float, y2: Float, sw: Float, c: Int) { cv?.drawLine(x1, y1, x2, y2, s(sw, c)) }
    override fun arc(cx: Float, cy: Float, r: Float, start: Float, sweep: Float, sw: Float, c: Int, roundCap: Boolean) {
        rf.set(cx - r, cy - r, cx + r, cy + r); cv?.drawArc(rf, start, sweep, false, s(sw, c, roundCap))
    }
    override fun pBegin() { path.rewind() }
    override fun pMove(x: Float, y: Float) { path.moveTo(x, y) }
    override fun pLine(x: Float, y: Float) { path.lineTo(x, y) }
    override fun pQuad(x1: Float, y1: Float, x: Float, y: Float) { path.quadTo(x1, y1, x, y) }
    override fun pClose() { path.close() }
    override fun pFill(c: Int) { cv?.drawPath(path, f(c)) }
    override fun pStroke(sw: Float, c: Int) { cv?.drawPath(path, s(sw, c)) }
    override fun pFillGrad(x1: Float, y1: Float, x2: Float, y2: Float, c1: Int, c2: Int) {
        fill.color = -1; fill.shader = shader(0, x1, y1, x2, y2, c1, c2); cv?.drawPath(path, fill); fill.shader = null
    }
    private fun t(size: Float, c: Int, b: Boolean): Paint { txt.typeface = if (b) bold else reg; txt.textSize = size; txt.color = c; return txt }
    override fun text(s: String, x: Float, y: Float, size: Float, c: Int, align: Int, bold: Boolean) {
        if (s.isEmpty()) return
        val p = t(size, c, bold)
        val w = p.measureText(s)
        val dx = when (align) { G.CENTER -> -w / 2; G.RIGHT -> -w; else -> 0f }
        cv?.drawText(s, x + dx, y, p)
    }
    override fun textW(s: String, size: Float, bold: Boolean): Float = if (s.isEmpty()) 0f else t(size, -1, bold).measureText(s)
}
