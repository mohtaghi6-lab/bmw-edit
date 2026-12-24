package com.mrt.jarvis.ai

import android.os.Handler
import android.os.Looper
import com.mrt.jarvis.diagnostics.AppLog
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

/**
 * OpenAI-compatible chat completions over HttpURLConnection (no SDK). Base URL and model are
 * configurable (default https://api.openai.com/v1, gpt-4o-mini). Runs on one background thread and
 * calls back on the main thread. Errors never reach the dashboard; they come back as text.
 */
class OpenAIService {
    private val exec = Executors.newSingleThreadExecutor { r -> Thread(r, "ai").apply { isDaemon = true } }
    private val main = Handler(Looper.getMainLooper())
    private val history = ArrayList<Pair<String, String>>()

    class Result(val ok: Boolean, val text: String)

    fun ask(baseUrl: String, model: String, apiKey: String, system: String, question: String, cb: (Result) -> Unit) {
        val hist = synchronized(history) { ArrayList(history) }
        exec.execute {
            val r = try {
                val body = PromptBuilder.body(model, system, hist, question)
                val url = URL(baseUrl.trimEnd('/') + "/chat/completions")
                val c = url.openConnection() as HttpURLConnection
                c.connectTimeout = 10_000; c.readTimeout = 30_000
                c.requestMethod = "POST"; c.doOutput = true
                c.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                c.setRequestProperty("Authorization", "Bearer $apiKey")
                c.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                val code = c.responseCode
                val txt = (if (code in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() } ?: ""
                c.disconnect()
                if (code !in 200..299) {
                    val msg = try { JSONObject(txt).optJSONObject("error")?.optString("message") } catch (t: Throwable) { null }
                    AppLog.w("ai", "HTTP $code ${msg ?: ""}".take(200))
                    Result(false, "HTTP $code" + (msg?.let { " — " + it.take(120) } ?: ""))
                } else {
                    val content = JSONObject(txt).getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content").trim()
                    synchronized(history) {
                        history.add("user" to question); history.add("assistant" to content)
                        while (history.size > 12) history.removeAt(0)
                    }
                    Result(true, content)
                }
            } catch (t: Throwable) {
                AppLog.w("ai", "request failed", t)
                Result(false, t.javaClass.simpleName + (t.message?.let { ": " + it.take(100) } ?: ""))
            }
            main.post { cb(r) }
        }
    }
}
