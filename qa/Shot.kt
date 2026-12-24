import com.mrt.jarvis.StringsXml
import com.mrt.jarvis.can.CanState
import com.mrt.jarvis.dashboard.*
import com.mrt.jarvis.diagnostics.DiagnosticsData
import com.mrt.jarvis.diagnostics.DiagnosticsRenderer
import com.mrt.jarvis.vehicle.*
import java.awt.Font
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO

/**
 * QA ONLY. Renders the app's real renderer classes (DashboardRenderer / DiagnosticsRenderer, same Kotlin
 * source as the APK) through the Java2D G implementation to PNG. Not a pixel-exact Android Canvas.
 */
fun main(args: Array<String>) {
    val out = File(if (args.isNotEmpty()) args[0] else "/workspace/work/qa"); out.mkdirs()
    val w = if (args.size > 1) args[1].toInt() else 1080
    val h = if (args.size > 2) args[2].toInt() else 600
    val root = StringsXml.defaultRoot()
    val fonts = File(root, "app/src/main/assets/fonts")
    val reg = Font.createFont(Font.TRUETYPE_FONT, File(fonts, "vazir_regular.ttf"))
    val bold = Font.createFont(Font.TRUETYPE_FONT, File(fonts, "vazir_bold.ttf"))
    val t = StringsXml.uiText(root)
    val now = 1795947120000L // 2026-11-29 13:42 Tehran (fixed clock for reproducible shots)

    fun shot(name: String, draw: (G) -> Unit) {
        val img = BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB)
        val g2 = img.createGraphics()
        draw(J2DG(g2, reg, bold))
        g2.dispose()
        ImageIO.write(img, "png", File(out, name))
        println("wrote " + File(out, name))
    }

    val dr = DashboardRenderer(t)
    // 1) no data: nothing real is connected -> every value "--"
    val s = DisplayState().apply {
        this.now = now; gps = Link.SEARCHING; internet = Link.OFF; bluetooth = Link.OK
        can = CanState.UNAVAILABLE; canReasonKey = "can_reason_no_source"
    }
    shot("mrt1_main_nodata.png") { dr.draw(it, w.toFloat(), h.toFloat(), s, Anim()) }

    // 2) demo mode
    val repo = VehicleDataRepository { now }
    repo.demoMode = true
    DemoProvider(repo).fill(now + 7_000)
    val sd = DisplayState().apply {
        this.now = now + 7_000; snap = repo.snapshot(now + 7_000); demo = true; gps = Link.OK; internet = Link.OK; bluetooth = Link.OK
        can = CanState.UNAVAILABLE; canReasonKey = "can_reason_no_source"
        assistant = AssistantState.IDLE; userText = "سرعت چنده؟"
        answerText = com.mrt.jarvis.voice.CommandRouter.reply(com.mrt.jarvis.voice.CommandRouter.route(userText), com.mrt.jarvis.voice.CommandRouter.Context(snap), t)!!; bubbleUntil = this.now + 5000
    }
    val a = Anim().apply { val tg = DashboardRenderer.targets(sd.snap); speed = tg[0]; rpm = tg[1] }
    shot("mrt1_main_demo.png") { dr.draw(it, w.toFloat(), h.toFloat(), sd, a) }

    // 3) diagnostics (QA sample values for layout review)
    val dd = DiagnosticsData().apply {
        this.now = now
        can.state = CanState.UNAVAILABLE; can.reasonKey = "can_reason_no_source"; can.provider = ""; can.protocol = ""
        can.devNodes.add("/dev/ttyS0  (نمی‌توان خواند)"); can.devNodes.add("/dev/ttyS3  (نمی‌توان خواند)")
        can.socketCan = "رابط can0 وجود ندارد"
        system.add("Android" to "10 (API 29)"); system.add("مدل" to "QA-harness")
        props.add("ro.build.display.id" to "QA"); log.add("13:40:02 I can: no CAN app packages found")
        touchX = 540f; touchY = 300f; rawTouchX = 540f; touches = 3
    }
    val diag = DiagnosticsRenderer(t)
    shot("mrt1_diagnostics.png") { diag.draw(it, w.toFloat(), h.toFloat(), dd, Theme.ACCENTS[0]) }
    if (t.missing.isNotEmpty()) { System.err.println("MISSING STRINGS: " + t.missing); System.exit(2) }
}
