package com.mrt.jarvis.voice

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent as AIntent
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast
import com.mrt.jarvis.MainActivity
import com.mrt.jarvis.MrtApp
import com.mrt.jarvis.ai.PromptBuilder
import com.mrt.jarvis.dashboard.AssistantState
import com.mrt.jarvis.dashboard.DashboardViewModel
import com.mrt.jarvis.diagnostics.AppLog
import com.mrt.jarvis.vehicle.Signal

/** MRT / Jarvis: speech in -> CommandRouter -> local action / real-data reply / AI -> speech + bubble out. */
class Assistant(private val act: MainActivity, private val vm: DashboardViewModel) {
    private val app = act.applicationContext as MrtApp
    val voice = VoiceController(act)
    private val media = MediaControl(act)
    private val t = app.text
    private var ttsWarned = false
    var foreground = false

    fun pushToTalk() {
        if (voice.active) { voice.cancel(); vm.assistant(AssistantState.IDLE); resumeWake(); return }
        app.tts.stop()
        if (act.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            act.requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), MainActivity.REQ_MIC)
            respond(t["reply_no_mic"]); return
        }
        voice.listen(object : VoiceController.Callback {
            override fun onListening() = vm.assistant(AssistantState.LISTENING, user = "", answer = "")
            override fun onLevel(pct: Int) { vm.state.micLevel = pct }
            override fun onResult(text: String) = handle(text)
            override fun onError(reasonKey: String) { respond(t[reasonKey]) }
        })
    }

    fun handle(text: String) {
        val route = CommandRouter.route(text)
        AppLog.i("assistant", "${route.category}/${route.intent}")
        vm.assistant(AssistantState.THINKING, user = text, answer = "")
        val cs = app.can.status
        val ctx = CommandRouter.Context(app.repo.snapshot(), app.settings.metric, cs.state, t[cs.reasonKey])
        when (route.category) {
            Category.LOCAL_VEHICLE -> respond(CommandRouter.reply(route, ctx, t) ?: t["reply_empty"])
            Category.MEDIA -> {
                try {
                    when (route.intent) {
                        Intent.PLAY -> media.play(); Intent.PAUSE -> media.pause(); Intent.NEXT -> media.next()
                        Intent.PREVIOUS -> media.previous(); Intent.VOLUME_UP -> media.volumeUp(); Intent.VOLUME_DOWN -> media.volumeDown()
                        Intent.MUTE -> media.mute(); else -> {}
                    }
                } catch (e: Throwable) { AppLog.e("media", "key", e) }
                show(t["reply_media_done"])   // not spoken: would talk over the music
            }
            Category.SYSTEM -> when (route.intent) {
                Intent.HOME -> { act.goHome(); show(t["reply_home"]) }
                Intent.SETTINGS -> { show(t["reply_settings"]); act.openSettings() }
                Intent.DIAGNOSTICS -> { show(t["reply_diag"]); act.openDiagnostics() }
                else -> respond(CommandRouter.reply(route, ctx, t) ?: t["reply_empty"])
            }
            Category.NAVIGATION -> {
                val q = if (route.intent == Intent.NAVIGATE) route.arg else ""
                val i = AIntent(AIntent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(q))).addFlags(AIntent.FLAG_ACTIVITY_NEW_TASK)
                try {
                    act.startActivity(i)
                    respond(if (q.isNotEmpty()) t.f("reply_nav", q) else t["reply_map"])
                } catch (e: ActivityNotFoundException) { respond(t["reply_nav_none"]) }
            }
            Category.VOICE -> when (route.intent) {
                Intent.STOP_TALKING -> { app.tts.stop(); vm.assistant(AssistantState.IDLE); resumeWake() }
                Intent.VOICE_LOUDER -> { app.settings.voiceVolume = (app.settings.voiceVolume + 0.2f).coerceAtMost(1f); respond(t["reply_voice_louder"]) }
                Intent.VOICE_QUIETER -> { app.settings.voiceVolume = (app.settings.voiceVolume - 0.2f).coerceAtLeast(0.2f); respond(t["reply_voice_quieter"]) }
                Intent.WAKE_ON -> { app.settings.wakeWord = true; respond(t["reply_wake_on"]) }
                Intent.WAKE_OFF -> { app.settings.wakeWord = false; voice.stopWakeLoop(); respond(t["reply_wake_off"]) }
                else -> respond(CommandRouter.reply(route, ctx, t) ?: t["reply_empty"])
            }
            Category.AI_GENERAL -> askAi(route.text.ifEmpty { text })
        }
    }

    private fun askAi(q: String) {
        val s = app.settings
        if (!s.aiEnabled) { respond(t["reply_ai_off"]); return }
        val key = app.keys.load()
        if (key.isNullOrBlank()) { respond(t["reply_ai_no_key"]); return }
        if (!app.status.online) { respond(t["reply_ai_no_net"]); return }
        val sys = PromptBuilder.systemPrompt(app.repo.snapshot(), t, System.currentTimeMillis())
        app.ai.ask(s.aiBaseUrl, s.aiModel, key, sys, q) { r ->
            respond(if (r.ok) r.text else t.f("reply_ai_error", r.text))
        }
    }

    /** bubble only (no speech) */
    private fun show(text: String) {
        vm.assistant(AssistantState.IDLE, answer = text)
        resumeWake()
    }

    fun respond(text: String) {
        vm.assistant(AssistantState.SPEAKING, answer = text)
        val spoken = app.tts.say(text, app.settings.voiceVolume) { vm.assistant(AssistantState.IDLE); resumeWake() }
        if (!spoken) {
            if (app.tts.ready && !app.tts.persian && !ttsWarned) { ttsWarned = true; Toast.makeText(act, t["reply_no_tts"], Toast.LENGTH_LONG).show() }
        }
    }

    /** wake-word loop only while foreground, enabled, and not reversing */
    fun resumeWake() {
        val reverse = app.repo.snapshot().bool(Signal.REVERSE) == true
        if (!foreground || !app.settings.wakeWord || reverse || voice.active || !voice.available()) return
        if (act.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) return
        if (vm.state.assistant == AssistantState.IDLE) vm.assistant(AssistantState.WAKE_LISTENING)
        voice.startWakeLoop { phrase ->
            val cmd = CommandRouter.stripWake(phrase)
            vm.assistant(AssistantState.IDLE)
            if (cmd.isBlank()) pushToTalk() else handle(phrase)
        }
    }

    fun pauseAll() {
        voice.stopWakeLoop(); voice.cancel()
        if (vm.state.assistant != AssistantState.IDLE) vm.assistant(AssistantState.IDLE)
    }

    fun destroy() { voice.destroy() }
}
