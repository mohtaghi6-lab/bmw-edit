package com.mrt.jarvis

import com.mrt.jarvis.dashboard.UiText
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/** Parses res/values/strings.xml like aapt does (quotes, \n, \', \", \uXXXX) for JVM tests and the QA harness. */
object StringsXml {
    fun load(file: File): Map<String, String> {
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
        val nodes = doc.getElementsByTagName("string")
        val out = LinkedHashMap<String, String>()
        for (i in 0 until nodes.length) {
            val e = nodes.item(i) as org.w3c.dom.Element
            out[e.getAttribute("name")] = unescape(e.textContent)
        }
        return out
    }

    fun unescape(raw: String): String {
        val sb = StringBuilder()
        var quoted = false
        var i = 0
        val s = raw
        while (i < s.length) {
            val c = s[i]
            when {
                c == '\\' && i + 1 < s.length -> {
                    val n = s[i + 1]
                    when (n) {
                        'n' -> sb.append('\n'); 't' -> sb.append('\t')
                        'u' -> { sb.append(s.substring(i + 2, i + 6).toInt(16).toChar()); i += 4 }
                        else -> sb.append(n)
                    }
                    i += 2; continue
                }
                c == '"' -> { quoted = !quoted; i++; continue }
                !quoted && (c == '\n' || c == ' ' || c == '\t') -> {
                    if (sb.isEmpty() || sb.last() != ' ') sb.append(' ')
                }
                else -> sb.append(c)
            }
            i++
        }
        return if (raw.trim().startsWith("\"")) sb.toString() else sb.toString().trim()
    }

    fun uiText(root: File = defaultRoot()): UiText {
        val m = load(File(root, "app/src/main/res/values/strings.xml"))
        return UiText { m[it] }
    }

    fun defaultRoot(): File {
        var f: File? = File(".").absoluteFile
        while (f != null) { if (File(f, "app/src/main/res/values/strings.xml").exists()) return f; f = f.parentFile }
        return File(System.getProperty("mrt.root") ?: ".")
    }
}
