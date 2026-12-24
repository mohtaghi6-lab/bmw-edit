package com.mrt.jarvis.settings

import android.Manifest
import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import com.mrt.jarvis.MrtApp
import com.mrt.jarvis.R
import com.mrt.jarvis.ai.PromptBuilder
import com.mrt.jarvis.dashboard.Fa
import com.mrt.jarvis.dashboard.Link
import com.mrt.jarvis.dashboard.Theme
import com.mrt.jarvis.diagnostics.DiagnosticsActivity
import com.mrt.jarvis.voice.VoiceController

/** Settings (Persian, RTL). Built from framework widgets; every label comes from strings.xml. */
class SettingsActivity : Activity() {
    private lateinit var app: MrtApp
    private lateinit var s: AppSettings
    private lateinit var root: LinearLayout
    private var voice: VoiceController? = null
    private val updaters = ArrayList<() -> Unit>()

    private fun dp(v: Float) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, resources.displayMetrics).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        app = application as MrtApp
        s = app.settings
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContentView(R.layout.activity_settings)
        window.decorView.layoutDirection = View.LAYOUT_DIRECTION_RTL
        root = findViewById(R.id.settings_root)
        findViewById<Button>(R.id.settings_back).setOnClickListener { finish() }
        build()
    }

    override fun onResume() { super.onResume(); updaters.forEach { it() } }
    override fun onDestroy() { voice?.destroy(); super.onDestroy() }

    // ------------------------------------------------------------ UI helpers
    private fun card(): LinearLayout {
        val c = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16f), dp(8f), dp(16f), dp(12f))
            background = GradientDrawable().apply { cornerRadius = dp(16f).toFloat(); setColor(0x14FFFFFF); setStroke(dp(1f), 0x33FFFFFF) }
        }
        root.addView(c, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(12f) })
        return c
    }

    private fun title(c: LinearLayout, res: Int) = c.addView(TextView(this).apply {
        setText(res); setTextColor(Theme.ACCENTS[s.accent.coerceIn(0, 3)]); textSize = 18f; typeface = app.bold
        setPadding(0, dp(6f), 0, dp(6f))
    })

    private fun label(text: CharSequence, size: Float = 15f, color: Int = Theme.TEXT) = TextView(this).apply {
        this.text = text; setTextColor(color); textSize = size; typeface = app.regular; textDirection = View.TEXT_DIRECTION_ANY_RTL
    }

    private fun note(c: LinearLayout, text: CharSequence): TextView = label(text, 13f, Theme.TEXT2).also { c.addView(it) }

    private fun row(c: LinearLayout, res: Int, right: View, desc: Int = 0) {
        val r = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, dp(6f), 0, dp(6f)) }
        val texts = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        texts.addView(label(getString(res)))
        if (desc != 0) texts.addView(label(getString(desc), 12.5f, Theme.TEXT2))
        r.addView(texts, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        r.addView(right)
        c.addView(r)
    }

    private fun switch(c: LinearLayout, res: Int, desc: Int, get: () -> Boolean, set: (Boolean) -> Unit) {
        val sw = Switch(this).apply { isChecked = get(); setOnCheckedChangeListener { _, v -> set(v) } }
        row(c, res, sw, desc)
        updaters.add { if (sw.isChecked != get()) sw.isChecked = get() }
    }

    private fun button(textRes: Int, onClick: () -> Unit) = Button(this).apply {
        setText(textRes); typeface = app.regular; isAllCaps = false; setOnClickListener { onClick() }
    }

    private fun seek(c: LinearLayout, res: Int, max: Int, get: () -> Int, set: (Int) -> Unit, fmt: (Int) -> String) {
        val v = label(fmt(get()), 14f, Theme.TEXT2)
        row(c, res, v)
        c.addView(SeekBar(this).apply {
            this.max = max; progress = get()
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar, p: Int, fromUser: Boolean) { if (fromUser) { set(p); v.text = fmt(p) } }
                override fun onStartTrackingTouch(sb: SeekBar) {}
                override fun onStopTrackingTouch(sb: SeekBar) {}
            })
        })
    }

    private fun choice(c: LinearLayout, res: Int, options: List<Int>, get: () -> Int, set: (Int) -> Unit) {
        c.addView(label(getString(res)).apply { setPadding(0, dp(6f), 0, dp(4f)) })
        val r = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val bs = ArrayList<Button>()
        fun refresh() { bs.forEachIndexed { i, b -> b.alpha = if (i == get()) 1f else 0.45f } }
        options.forEachIndexed { i, o -> val b = button(o) { set(i); refresh() }; bs.add(b); r.addView(b) }
        refresh(); updaters.add { refresh() }
        c.addView(r)
    }

    private fun edit(hint: Int, value: String, password: Boolean = false) = EditText(this).apply {
        setHint(hint); setText(value); setTextColor(Theme.TEXT); setHintTextColor(Theme.DIM); textSize = 14f
        textDirection = View.TEXT_DIRECTION_LTR; isSingleLine = true
        inputType = if (password) InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD else InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
    }

    private fun toast(res: Int) = Toast.makeText(this, res, Toast.LENGTH_SHORT).show()

    // ------------------------------------------------------------ sections
    private fun build() {
        general(); vehicle(); voiceSection(); ai(); diagnostics(); demo(); about()
    }

    private fun general() {
        val c = card(); title(c, R.string.set_general)
        switch(c, R.string.set_start_on_boot, R.string.set_start_on_boot_desc, { s.startOnBoot }, { s.startOnBoot = it })
        val overlay = note(c, "")
        updaters.add { overlay.setText(if (Settings.canDrawOverlays(this)) R.string.overlay_granted else R.string.overlay_missing) }
        c.addView(button(R.string.overlay_open) {
            try { startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))) } catch (t: Throwable) { toast(R.string.overlay_unavailable) }
        })
        val home = ComponentName(this, "com.mrt.jarvis.HomeAlias")
        switch(c, R.string.set_as_home, R.string.set_as_home_desc,
            { packageManager.getComponentEnabledSetting(home) == PackageManager.COMPONENT_ENABLED_STATE_ENABLED },
            { on -> packageManager.setComponentEnabledSetting(home, if (on) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP) })
        switch(c, R.string.set_fullscreen, 0, { s.fullscreen }, { s.fullscreen = it })
        switch(c, R.string.set_brightness_system, 0, { s.brightness < 0 }, { s.brightness = if (it) -1f else 0.8f; applyBrightness() })
        seek(c, R.string.set_brightness, 95, { if (s.brightness < 0) 75 else ((s.brightness - 0.05f) * 100).toInt() },
            { s.brightness = 0.05f + it / 100f; applyBrightness() }, { Fa.n(it + 5) + "٪" })
        choice(c, R.string.set_accent, listOf(R.string.accent_blue, R.string.accent_cyan, R.string.accent_amber, R.string.accent_champagne), { s.accent }, { s.accent = it })
    }

    private fun applyBrightness() {
        val lp = window.attributes
        lp.screenBrightness = if (s.brightness < 0) WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE else s.brightness
        window.attributes = lp
    }

    private fun vehicle() {
        val c = card(); title(c, R.string.set_vehicle)
        row(c, R.string.set_model, label(getString(R.string.model_pars), 14f, Theme.TEXT2))
        choice(c, R.string.set_can_provider, listOf(R.string.can_auto, R.string.can_none), { if (s.canMode == "none") 1 else 0 }) {
            s.canMode = if (it == 1) "none" else "auto"; app.applyCanMode()
        }
        val proto = note(c, "")
        updaters.add { val st = app.can.status; proto.text = getString(R.string.set_can_protocol, st.protocol.ifEmpty { getString(R.string.unknown) }) }
        choice(c, R.string.set_units, listOf(R.string.units_km, R.string.units_mi), { if (s.metric) 0 else 1 }) { s.metric = it == 0 }
        switch(c, R.string.set_gps_speed, R.string.set_gps_speed_desc, { s.gpsSpeed }, { s.gpsSpeed = it; app.repo.gpsSpeedFallback = it })
        seek(c, R.string.set_redline, 35, { (s.redline - 4000) / 100 }, { s.redline = 4000 + it * 100 }, { Fa.n(4000 + it * 100) })
        c.addView(button(R.string.set_reset_trip) { app.android.resetTrip(); toast(R.string.trip_reset_done) })
        switch(c, R.string.set_mirror_touch, R.string.set_mirror_touch_desc, { s.mirrorTouchX }, { s.mirrorTouchX = it })
        switch(c, R.string.set_steering, R.string.set_steering_desc, { s.steeringKeys }, { s.steeringKeys = it })
    }

    private fun voiceSection() {
        val c = card(); title(c, R.string.set_voice)
        row(c, R.string.set_language, label(getString(R.string.lang_fa), 14f, Theme.TEXT2))
        val vc = VoiceController(this).also { voice = it }
        val status = note(c, "")
        updaters.add {
            val stt = getString(if (vc.available()) R.string.stt_installed else R.string.stt_missing)
            val tts = getString(if (!app.tts.ready) R.string.tts_not_ready else if (app.tts.persian) R.string.tts_fa_ok else R.string.tts_fa_missing)
            status.text = "$stt\n$tts"
        }
        val result = note(c, "")
        val btns = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        btns.addView(button(R.string.mic_test) {
            if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 3); return@button
            }
            result.setText(R.string.orb_hint_listening)
            vc.listen(object : VoiceController.Callback {
                override fun onListening() {}
                override fun onLevel(pct: Int) { result.text = getString(R.string.mic_level, Fa.n(pct)) }
                override fun onResult(text: String) { result.text = getString(R.string.mic_heard, text) }
                override fun onError(reasonKey: String) { result.text = app.text[reasonKey] }
            })
        })
        btns.addView(button(R.string.tts_test) {
            if (!app.tts.say(getString(R.string.tts_sample), s.voiceVolume)) result.text = app.text["reply_no_tts"]
        })
        c.addView(btns)
        switch(c, R.string.set_wake, R.string.set_wake_desc, { s.wakeWord }, { s.wakeWord = it })
        seek(c, R.string.set_voice_volume, 90, { ((s.voiceVolume - 0.1f) * 100).toInt() }, { s.voiceVolume = 0.1f + it / 100f }, { Fa.n(it + 10) + "٪" })
    }

    private fun ai() {
        val c = card(); title(c, R.string.set_ai)
        switch(c, R.string.set_ai_enable, 0, { s.aiEnabled }, { s.aiEnabled = it })
        val keyState = note(c, "")
        updaters.add { keyState.text = app.keys.masked()?.let { getString(R.string.ai_key_saved, it) } ?: getString(R.string.ai_key_none) }
        val keyEdit = edit(R.string.ai_key_hint, "", password = true)
        c.addView(keyEdit)
        val kb = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        kb.addView(button(R.string.save) {
            val k = keyEdit.text.toString().trim()
            if (k.length < 8) { toast(R.string.ai_key_invalid); return@button }
            if (app.keys.save(k)) { keyEdit.setText(""); toast(R.string.ai_key_saved_toast) } else toast(R.string.ai_key_save_failed)
            updaters.forEach { it() }
        })
        kb.addView(button(R.string.delete) { app.keys.clear(); updaters.forEach { it() } })
        c.addView(kb)
        note(c, getString(R.string.ai_key_note))
        c.addView(label(getString(R.string.ai_model)).apply { setPadding(0, dp(8f), 0, 0) })
        val model = edit(R.string.ai_model_hint, s.aiModel); c.addView(model)
        c.addView(label(getString(R.string.ai_base)).apply { setPadding(0, dp(8f), 0, 0) })
        val base = edit(R.string.ai_base_hint, s.aiBaseUrl); c.addView(base)
        val net = note(c, "")
        updaters.add {
            net.text = getString(R.string.ai_internet, getString(when (app.status.internet) {
                Link.OK -> R.string.net_ok; Link.SEARCHING -> R.string.net_unvalidated; Link.OFF -> R.string.net_off; else -> R.string.unknown
            }))
        }
        val result = note(c, "")
        val ab = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        ab.addView(button(R.string.save) {
            s.aiModel = model.text.toString().trim(); s.aiBaseUrl = base.text.toString().trim()
            model.setText(s.aiModel); base.setText(s.aiBaseUrl); toast(R.string.saved)
        })
        ab.addView(button(R.string.ai_test) {
            s.aiModel = model.text.toString().trim(); s.aiBaseUrl = base.text.toString().trim()
            val key = app.keys.load()
            if (key == null) { result.setText(R.string.reply_ai_no_key); return@button }
            if (!app.status.online) { result.setText(R.string.reply_ai_no_net); return@button }
            result.setText(R.string.orb_hint_thinking)
            app.ai.ask(s.aiBaseUrl, s.aiModel, key, PromptBuilder.systemPrompt(app.repo.snapshot(), app.text, System.currentTimeMillis()), getString(R.string.ai_test_question)) { r ->
                result.text = if (r.ok) r.text else getString(R.string.reply_ai_error, r.text)
            }
        })
        c.addView(ab)
    }

    private fun diagnostics() {
        val c = card(); title(c, R.string.set_diagnostics)
        note(c, getString(R.string.set_diag_desc))
        c.addView(button(R.string.open_diagnostics) { startActivity(Intent(this, DiagnosticsActivity::class.java)) })
    }

    private fun demo() {
        val c = card(); title(c, R.string.set_demo)
        switch(c, R.string.set_demo_switch, R.string.set_demo_desc, { s.demo }, { s.demo = it; app.applyDemo() })
    }

    private fun about() {
        val c = card(); title(c, R.string.set_about)
        val ver = try { packageManager.getPackageInfo(packageName, 0).versionName } catch (t: Throwable) { "?" }
        note(c, getString(R.string.about_text, ver))
    }
}
