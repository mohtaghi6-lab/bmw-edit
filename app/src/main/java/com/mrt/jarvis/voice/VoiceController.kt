package com.mrt.jarvis.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import com.mrt.jarvis.diagnostics.AppLog

/**
 * SpeechRecognizer in fa-IR (EXTRA_PREFER_OFFLINE set; whether offline Persian works depends on the
 * installed recognizer). Push-to-talk via [listen]; optional wake-word loop via [startWakeLoop]
 * (continuous recognition — costs CPU/battery and may play the recognizer's beep; OFF by default).
 */
class VoiceController(private val ctx: Context) {
    interface Callback {
        fun onListening()
        fun onLevel(pct: Int)
        fun onResult(text: String)
        fun onError(reasonKey: String)
    }

    private val h = Handler(Looper.getMainLooper())
    private var sr: SpeechRecognizer? = null
    var active = false; private set
    private var wakeLoop = false
    private var wakeCb: ((String) -> Unit)? = null
    private var backoff = 1000L

    fun available(): Boolean = try { SpeechRecognizer.isRecognitionAvailable(ctx) } catch (t: Throwable) { false }

    private fun intent(): Intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        putExtra(RecognizerIntent.EXTRA_LANGUAGE, "fa-IR")
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "fa-IR")
        putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
        putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
        putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, ctx.packageName)
    }

    private fun recognizer(): SpeechRecognizer {
        sr?.let { return it }
        return SpeechRecognizer.createSpeechRecognizer(ctx).also { sr = it }
    }

    /** push-to-talk (main thread) */
    fun listen(cb: Callback) {
        stopWakeLoop()
        if (!available()) { cb.onError("reply_no_stt"); return }
        try {
            val r = recognizer()
            r.setRecognitionListener(object : Base() {
                override fun onReadyForSpeech(p: Bundle?) { active = true; cb.onListening() }
                override fun onRmsChanged(v: Float) { cb.onLevel(((v + 2) * 8).toInt().coerceIn(0, 100)) }
                override fun onError(e: Int) { active = false; cb.onError(errorKey(e)) }
                override fun onResults(b: Bundle?) {
                    active = false
                    cb.onResult(b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull() ?: "")
                }
            })
            active = true
            r.startListening(intent())
        } catch (t: Throwable) { active = false; AppLog.e("stt", "listen", t); cb.onError("reply_no_stt") }
    }

    fun cancel() {
        active = false
        try { sr?.cancel() } catch (ignored: Throwable) {}
    }

    /** continuous listening; [onWake] gets the full recognised phrase when it contains a wake word */
    fun startWakeLoop(onWake: (String) -> Unit) {
        if (!available()) return
        wakeLoop = true; wakeCb = onWake; backoff = 1000L
        h.removeCallbacks(wakeRun); h.post(wakeRun)
    }

    fun stopWakeLoop() {
        if (!wakeLoop) return
        wakeLoop = false; h.removeCallbacks(wakeRun); cancel()
    }

    val wakeRunning: Boolean get() = wakeLoop

    private val wakeRun: Runnable = object : Runnable { override fun run() = wakeStep() }

    private fun wakeStep() {
        if (!wakeLoop) return
        try {
            val r = recognizer()
            r.setRecognitionListener(object : Base() {
                override fun onError(e: Int) {
                    if (!wakeLoop) return
                    backoff = if (e == SpeechRecognizer.ERROR_RECOGNIZER_BUSY || e == SpeechRecognizer.ERROR_CLIENT) 3000L
                    else if (e == SpeechRecognizer.ERROR_NETWORK || e == SpeechRecognizer.ERROR_NETWORK_TIMEOUT || e == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) 30_000L
                    else 600L
                    h.postDelayed(wakeRun, backoff)
                }
                override fun onResults(b: Bundle?) {
                    val all = b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                    val hit = all.firstOrNull { CommandRouter.containsWake(it) }
                    if (hit != null && wakeLoop) { wakeLoop = false; wakeCb?.invoke(hit); return }
                    if (wakeLoop) h.postDelayed(wakeRun, 300)
                }
            })
            r.startListening(intent())
        } catch (t: Throwable) { AppLog.e("stt", "wake", t); h.postDelayed(wakeRun, 10_000) }
    }

    fun destroy() {
        stopWakeLoop()
        try { sr?.destroy() } catch (ignored: Throwable) {}
        sr = null
    }

    private fun errorKey(e: Int) = when (e) {
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "reply_no_mic"
        SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "stt_no_match"
        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT, SpeechRecognizer.ERROR_SERVER -> "stt_network"
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "stt_busy"
        else -> "stt_failed"
    }

    private open class Base : RecognitionListener {
        override fun onReadyForSpeech(p: Bundle?) {}
        override fun onBeginningOfSpeech() {}
        override fun onRmsChanged(v: Float) {}
        override fun onBufferReceived(b: ByteArray?) {}
        override fun onEndOfSpeech() {}
        override fun onError(e: Int) {}
        override fun onResults(b: Bundle?) {}
        override fun onPartialResults(b: Bundle?) {}
        override fun onEvent(t: Int, b: Bundle?) {}
    }
}
