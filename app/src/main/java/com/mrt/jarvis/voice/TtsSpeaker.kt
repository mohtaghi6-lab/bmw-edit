package com.mrt.jarvis.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.mrt.jarvis.diagnostics.AppLog
import java.util.Locale

/** Android TextToSpeech in fa-IR when the installed engine has Persian; otherwise [persian] stays false. */
class TtsSpeaker(ctx: Context) {
    private val app = ctx.applicationContext
    private val main = Handler(Looper.getMainLooper())
    private var tts: TextToSpeech? = null
    @Volatile var ready = false; private set
    @Volatile var persian = false; private set
    private var done: (() -> Unit)? = null
    private val am = app.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
        .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANT).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
        .build()

    init {
        try {
            tts = TextToSpeech(app) { status ->
                ready = status == TextToSpeech.SUCCESS
                if (!ready) { AppLog.w("tts", "init failed $status"); return@TextToSpeech }
                try {
                    val t = tts!!
                    for (l in listOf(Locale("fa", "IR"), Locale("fa"))) {
                        if (t.isLanguageAvailable(l) >= TextToSpeech.LANG_AVAILABLE) { t.language = l; persian = true; break }
                    }
                    t.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(id: String?) {}
                        override fun onDone(id: String?) = finish()
                        @Deprecated("") override fun onError(id: String?) = finish()
                    })
                    AppLog.i("tts", "ready, persian=$persian engine=${t.defaultEngine}")
                } catch (e: Throwable) { AppLog.e("tts", "setup", e) }
            }
        } catch (t: Throwable) { AppLog.e("tts", "create", t) }
    }

    private fun finish() {
        try { am.abandonAudioFocusRequest(focus) } catch (ignored: Throwable) {}
        val d = done; done = null
        if (d != null) main.post(d)
    }

    /** speaks Persian text; calls [onDone] when finished (or immediately when no Persian voice exists) */
    fun say(text: String, volume: Float, onDone: (() -> Unit)? = null): Boolean {
        val t = tts
        if (t == null || !ready || !persian || text.isBlank()) { onDone?.let { main.post(it) }; return false }
        return try {
            done = onDone
            am.requestAudioFocus(focus)
            val p = Bundle().apply { putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, volume.coerceIn(0.1f, 1f)) }
            t.speak(text.take(800), TextToSpeech.QUEUE_FLUSH, p, "mrt" + System.currentTimeMillis()) == TextToSpeech.SUCCESS
        } catch (e: Throwable) { AppLog.e("tts", "speak", e); finish(); false }
    }

    fun stop() { try { tts?.stop() } catch (ignored: Throwable) {}; finish() }
}
