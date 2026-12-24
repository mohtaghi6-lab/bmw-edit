package com.mrt.jarvis

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Matrix
import android.media.session.MediaSession
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.EditText
import android.widget.Toast
import com.mrt.jarvis.dashboard.DashboardRenderer
import com.mrt.jarvis.dashboard.DashboardView
import com.mrt.jarvis.dashboard.DashboardViewModel
import com.mrt.jarvis.diagnostics.AppLog
import com.mrt.jarvis.diagnostics.DiagnosticsActivity
import com.mrt.jarvis.settings.SettingsActivity
import com.mrt.jarvis.voice.Assistant

/** Main dashboard: immersive full screen, Persian RTL, MRT/Jarvis orb. */
class MainActivity : Activity() {
    private lateinit var app: MrtApp
    private lateinit var vm: DashboardViewModel
    private lateinit var view: DashboardView
    private lateinit var assistant: Assistant
    private var session: MediaSession? = null
    private val h = Handler(Looper.getMainLooper())
    private val mirror = Matrix()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        app = application as MrtApp
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContentView(R.layout.activity_main)
        view = findViewById(R.id.dashboard)
        vm = DashboardViewModel(app)
        view.vm = vm
        vm.onChanged = { view.invalidate() }
        assistant = Assistant(this, vm)
        view.listener = object : DashboardView.Listener {
            override fun onHit(hit: DashboardRenderer.Hit, longPress: Boolean) = onDashboardHit(hit, longPress)
        }
        firstRun()
    }

    private fun onDashboardHit(hit: DashboardRenderer.Hit, longPress: Boolean) {
        when (hit) {
            DashboardRenderer.Hit.ORB -> if (longPress) typeCommand() else assistant.pushToTalk()
            DashboardRenderer.Hit.CAN_STATUS -> if (longPress) openDiagnostics() else {
                val st = app.can.status
                Toast.makeText(this, app.text[st.reasonKey], Toast.LENGTH_LONG).show()
            }
            DashboardRenderer.Hit.SETTINGS -> openSettings()
            DashboardRenderer.Hit.GPS -> if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) askPermissions()
            else -> {}
        }
    }

    private fun typeCommand() {
        val e = EditText(this).apply { hint = getString(R.string.type_command_hint); textDirection = View.TEXT_DIRECTION_RTL }
        AlertDialog.Builder(this).setTitle(R.string.type_command_title).setView(e)
            .setPositiveButton(R.string.ok) { _, _ -> val s = e.text.toString(); if (s.isNotBlank()) assistant.handle(s) }
            .setNegativeButton(R.string.cancel, null).show()
    }

    private fun firstRun() {
        if (app.settings.firstRunDone) return
        app.settings.firstRunDone = true
        askPermissions()
        if (!Settings.canDrawOverlays(this)) {
            AlertDialog.Builder(this).setTitle(R.string.overlay_title).setMessage(R.string.overlay_message)
                .setPositiveButton(R.string.overlay_open) { _, _ -> openOverlaySettings() }
                .setNegativeButton(R.string.later, null).show()
        }
    }

    fun askPermissions() {
        val need = arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.RECORD_AUDIO)
            .filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
        if (need.isNotEmpty()) requestPermissions(need.toTypedArray(), REQ_PERMS)
    }

    fun openOverlaySettings() {
        try { startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))) }
        catch (t: Throwable) { AppLog.w("main", "overlay settings unavailable", t); Toast.makeText(this, R.string.overlay_unavailable, Toast.LENGTH_LONG).show() }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) app.android.start()
    }

    override fun onStart() {
        super.onStart()
        app.android.start()
    }

    override fun onResume() {
        super.onResume()
        applyWindowSettings()
        vm.start()
        assistant.foreground = true
        assistant.resumeWake()
        if (app.settings.steeringKeys) startSession()
    }

    override fun onPause() {
        assistant.foreground = false
        assistant.pauseAll()
        stopSession()
        vm.stop()
        super.onPause()
    }

    override fun onStop() {
        app.android.stop()
        super.onStop()
    }

    override fun onDestroy() {
        assistant.destroy()
        super.onDestroy()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) applyImmersive()
    }

    private fun applyWindowSettings() {
        applyImmersive()
        val lp = window.attributes
        val b = app.settings.brightness
        lp.screenBrightness = if (b < 0) WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE else b.coerceIn(0.05f, 1f)
        window.attributes = lp
        view.invalidate()
    }

    @Suppress("DEPRECATION")
    private fun applyImmersive() {
        window.decorView.systemUiVisibility = if (app.settings.fullscreen)
            (View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                    or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_LAYOUT_STABLE)
        else View.SYSTEM_UI_FLAG_VISIBLE
    }

    /**
     * Optional fix for head units whose touch panel is mirrored horizontally ("swap left and right").
     * Only MRT1's own window is affected; OFF by default.
     */
    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (!app.settings.mirrorTouchX) return super.dispatchTouchEvent(ev)
        val w = window.decorView.width.toFloat()
        mirror.reset(); mirror.setScale(-1f, 1f); mirror.postTranslate(w, 0f)
        val copy = MotionEvent.obtain(ev)
        copy.transform(mirror)
        val r = super.dispatchTouchEvent(copy)
        copy.recycle()
        return r
    }

    /** voice/search keys start push-to-talk while MRT1 is in front; every other key goes to the system */
    override fun dispatchKeyEvent(e: KeyEvent): Boolean {
        if (e.keyCode == KeyEvent.KEYCODE_VOICE_ASSIST || e.keyCode == KeyEvent.KEYCODE_SEARCH || e.keyCode == KeyEvent.KEYCODE_ASSIST) {
            if (e.action == KeyEvent.ACTION_UP) assistant.pushToTalk()
            return true
        }
        return super.dispatchKeyEvent(e)
    }

    /**
     * "Steering-wheel keys to MRT" (Settings, OFF by default): while MRT1 is in the foreground a MediaSession
     * takes media buttons. HEADSETHOOK/VOICE -> push-to-talk; other media keys are handed back to the music
     * player by deactivating our session and re-dispatching them, so playback control is not lost.
     */
    private fun startSession() {
        if (session != null) return
        val s = MediaSession(this, "MRT1")
        s.setCallback(object : MediaSession.Callback() {
            override fun onMediaButtonEvent(i: Intent): Boolean {
                @Suppress("DEPRECATION") val k = i.getParcelableExtra<KeyEvent>(Intent.EXTRA_KEY_EVENT) ?: return false
                if (k.keyCode == KeyEvent.KEYCODE_HEADSETHOOK || k.keyCode == KeyEvent.KEYCODE_VOICE_ASSIST) {
                    if (k.action == KeyEvent.ACTION_UP) assistant.pushToTalk()
                    return true
                }
                if (k.action == KeyEvent.ACTION_DOWN) {
                    s.isActive = false
                    val am = getSystemService(AUDIO_SERVICE) as android.media.AudioManager
                    am.dispatchMediaKeyEvent(k)
                    am.dispatchMediaKeyEvent(KeyEvent.changeAction(k, KeyEvent.ACTION_UP))
                    h.postDelayed({ if (session === s) s.isActive = true }, 600)
                }
                return true
            }
        })
        s.isActive = true
        session = s
    }

    private fun stopSession() { session?.let { it.isActive = false; it.release() }; session = null }

    fun goHome() { /* the dashboard is home */ }
    fun openSettings() = startActivity(Intent(this, SettingsActivity::class.java))
    fun openDiagnostics() = startActivity(Intent(this, DiagnosticsActivity::class.java))

    companion object {
        const val REQ_PERMS = 1
        const val REQ_MIC = 2
    }
}
