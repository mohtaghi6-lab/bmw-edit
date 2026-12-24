package com.mrt.jarvis.dashboard

/**
 * Thin drawing surface used by the dashboard and diagnostics renderers.
 * The app implements it on android.graphics.Canvas ([AndroidG]); the offscreen QA harness
 * (qa/J2DG.kt) implements the same calls with Java2D, so the exact same renderer code is
 * drawn to PNG for review. Coordinates are pixels of the target surface.
 * Angles are degrees, 0 = 3 o'clock, clockwise (Android convention).
 */
interface G {
    fun save()
    fun restore()
    fun clip(x: Float, y: Float, w: Float, h: Float)

    fun rect(x: Float, y: Float, w: Float, h: Float, c: Int)
    fun round(x: Float, y: Float, w: Float, h: Float, r: Float, c: Int)
    fun roundStroke(x: Float, y: Float, w: Float, h: Float, r: Float, sw: Float, c: Int)
    /** vertical gradient c1 (top) to c2 (bottom) */
    fun roundGrad(x: Float, y: Float, w: Float, h: Float, r: Float, c1: Int, c2: Int)
    fun circle(cx: Float, cy: Float, r: Float, c: Int)
    fun ring(cx: Float, cy: Float, r: Float, sw: Float, c: Int)
    /** disc with radial gradient from cIn (centre) to cOut (edge) */
    fun radial(cx: Float, cy: Float, r: Float, cIn: Int, cOut: Int)
    fun line(x1: Float, y1: Float, x2: Float, y2: Float, sw: Float, c: Int)
    /** stroked arc; round caps when [roundCap] */
    fun arc(cx: Float, cy: Float, r: Float, start: Float, sweep: Float, sw: Float, c: Int, roundCap: Boolean = true)

    fun pBegin()
    fun pMove(x: Float, y: Float)
    fun pLine(x: Float, y: Float)
    fun pQuad(x1: Float, y1: Float, x: Float, y: Float)
    fun pClose()
    fun pFill(c: Int)
    fun pStroke(sw: Float, c: Int)
    fun pFillGrad(x1: Float, y1: Float, x2: Float, y2: Float, c1: Int, c2: Int)

    /** y is the baseline. Bidi (Persian RTL + Latin) is handled by the platform text engine. */
    fun text(s: String, x: Float, y: Float, size: Float, c: Int, align: Int, bold: Boolean)
    fun textW(s: String, size: Float, bold: Boolean): Float

    companion object {
        const val LEFT = 0
        const val CENTER = 1
        const val RIGHT = 2
    }
}

/** Shared helpers on top of [G]. */
object Draw {
    /** Greedy word wrap; very long tokens (hex dumps) are hard-broken. */
    fun wrap(g: G, text: String, size: Float, bold: Boolean, maxW: Float, maxLines: Int = 50): List<String> {
        val out = ArrayList<String>()
        for (para in text.split('\n')) {
            var line = StringBuilder()
            for (raw in para.split(' ')) {
                var word = raw
                while (word.isNotEmpty() && g.textW(word, size, bold) > maxW) {
                    // hard break
                    if (line.isNotEmpty()) { out.add(line.toString()); line = StringBuilder() }
                    var n = word.length
                    while (n > 1 && g.textW(word.substring(0, n), size, bold) > maxW) n = maxOf(1, n * 3 / 4)
                    out.add(word.substring(0, n)); word = word.substring(n)
                    if (out.size >= maxLines) return out
                }
                if (word.isEmpty()) continue
                val cand = if (line.isEmpty()) word else "$line $word"
                if (g.textW(cand, size, bold) <= maxW) { line = StringBuilder(cand) } else {
                    if (line.isNotEmpty()) out.add(line.toString())
                    line = StringBuilder(word)
                }
                if (out.size >= maxLines) return out
            }
            if (line.isNotEmpty()) out.add(line.toString())
            if (out.size >= maxLines) return out
        }
        return out
    }

    /** Draw text shrunk to fit [maxW] (never below 60% of [size]), ellipsised beyond that. */
    fun fit(g: G, s: String, x: Float, y: Float, size: Float, maxW: Float, c: Int, align: Int, bold: Boolean) {
        var sz = size
        while (sz > size * 0.6f && g.textW(s, sz, bold) > maxW) sz *= 0.92f
        var str = s
        if (g.textW(str, sz, bold) > maxW) {
            while (str.length > 2 && g.textW("$str…", sz, bold) > maxW) str = str.substring(0, str.length - 1)
            str = "$str…"
        }
        g.text(str, x, y, sz, c, align, bold)
    }

    fun withAlpha(c: Int, a: Int): Int = (c and 0x00FFFFFF) or ((a and 0xFF) shl 24)
}
