import com.mrt.jarvis.dashboard.G
import java.awt.*
import java.awt.font.TextLayout
import java.awt.geom.*
import java.util.ArrayDeque

/** QA ONLY: Java2D implementation of the app's G drawing interface (the app uses android.graphics.Canvas). */
class J2DG(private val g: Graphics2D, private val reg: Font, private val bold: Font) : G {
    private val tx = ArrayDeque<AffineTransform>()
    private val clips = ArrayDeque<Shape>()
    private var p = Path2D.Float()
    init {
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE)
        g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON)
    }
    private fun c(c: Int) = Color(c, true)
    override fun save() { tx.push(g.transform); clips.push(g.clip ?: Rectangle(-10000, -10000, 40000, 40000)) }
    override fun restore() { g.transform = tx.pop(); g.clip = clips.pop() }
    override fun clip(x: Float, y: Float, w: Float, h: Float) = g.clip(Rectangle2D.Float(x, y, w, h))
    override fun rect(x: Float, y: Float, w: Float, h: Float, c: Int) { g.color = c(c); g.fill(Rectangle2D.Float(x, y, w, h)) }
    override fun round(x: Float, y: Float, w: Float, h: Float, r: Float, c: Int) { g.color = c(c); g.fill(RoundRectangle2D.Float(x, y, w, h, 2 * r, 2 * r)) }
    override fun roundStroke(x: Float, y: Float, w: Float, h: Float, r: Float, sw: Float, c: Int) { g.color = c(c); g.stroke = BasicStroke(sw); g.draw(RoundRectangle2D.Float(x, y, w, h, 2 * r, 2 * r)) }
    override fun roundGrad(x: Float, y: Float, w: Float, h: Float, r: Float, c1: Int, c2: Int) { g.paint = GradientPaint(x, y, c(c1), x, y + h, c(c2)); g.fill(if (r <= 0) Rectangle2D.Float(x, y, w, h) else RoundRectangle2D.Float(x, y, w, h, 2 * r, 2 * r)) }
    override fun circle(cx: Float, cy: Float, r: Float, c: Int) { g.color = c(c); g.fill(Ellipse2D.Float(cx - r, cy - r, 2 * r, 2 * r)) }
    override fun ring(cx: Float, cy: Float, r: Float, sw: Float, c: Int) { g.color = c(c); g.stroke = BasicStroke(sw); g.draw(Ellipse2D.Float(cx - r, cy - r, 2 * r, 2 * r)) }
    override fun radial(cx: Float, cy: Float, r: Float, cIn: Int, cOut: Int) { if (r <= 0) return; g.paint = RadialGradientPaint(cx, cy, r, floatArrayOf(0f, 1f), arrayOf(c(cIn), c(cOut))); g.fill(Ellipse2D.Float(cx - r, cy - r, 2 * r, 2 * r)) }
    override fun line(x1: Float, y1: Float, x2: Float, y2: Float, sw: Float, c: Int) { g.color = c(c); g.stroke = BasicStroke(sw, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND); g.draw(Line2D.Float(x1, y1, x2, y2)) }
    override fun arc(cx: Float, cy: Float, r: Float, start: Float, sweep: Float, sw: Float, c: Int, roundCap: Boolean) {
        g.color = c(c); g.stroke = BasicStroke(sw, if (roundCap) BasicStroke.CAP_ROUND else BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND)
        g.draw(Arc2D.Float(cx - r, cy - r, 2 * r, 2 * r, -start, -sweep, Arc2D.OPEN))
    }
    override fun pBegin() { p = Path2D.Float() }
    override fun pMove(x: Float, y: Float) = p.moveTo(x, y)
    override fun pLine(x: Float, y: Float) = p.lineTo(x, y)
    override fun pQuad(x1: Float, y1: Float, x: Float, y: Float) = p.quadTo(x1, y1, x, y)
    override fun pClose() = p.closePath()
    override fun pFill(c: Int) { g.color = c(c); g.fill(p) }
    override fun pStroke(sw: Float, c: Int) { g.color = c(c); g.stroke = BasicStroke(sw, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND); g.draw(p) }
    override fun pFillGrad(x1: Float, y1: Float, x2: Float, y2: Float, c1: Int, c2: Int) { g.paint = GradientPaint(x1, y1, c(c1), x2, y2, c(c2)); g.fill(p) }
    private fun f(size: Float, b: Boolean) = (if (b) bold else reg).deriveFont(size)
    override fun text(s: String, x: Float, y: Float, size: Float, c: Int, align: Int, bold: Boolean) {
        if (s.isEmpty()) return
        val tl = TextLayout(s, f(size, bold), g.fontRenderContext)
        val w = tl.advance
        val dx = when (align) { G.CENTER -> -w / 2; G.RIGHT -> -w; else -> 0f }
        g.color = c(c); tl.draw(g, x + dx, y)
    }
    override fun textW(s: String, size: Float, bold: Boolean): Float = if (s.isEmpty()) 0f else TextLayout(s, f(size, bold), g.fontRenderContext).advance
}
