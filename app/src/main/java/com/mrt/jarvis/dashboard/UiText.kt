package com.mrt.jarvis.dashboard

/**
 * Text lookup for the pure (Android-free) renderers and the command router.
 * In the app the lookup reads res/values/strings.xml through Resources; the QA harness and
 * the unit tests parse the very same strings.xml file, so no UI string lives in Kotlin code.
 * Templates use %1$s style placeholders and receive already Persian-formatted numbers.
 */
class UiText(private val lookup: (String) -> String?) {
    private val cache = HashMap<String, String>()
    /** keys requested but missing (reported by diagnostics/tests) */
    val missing = LinkedHashSet<String>()

    operator fun get(key: String): String {
        cache[key]?.let { return it }
        val v = try { lookup(key) } catch (t: Throwable) { null }
        if (v == null) { missing.add(key); return key }
        cache[key] = v
        return v
    }

    fun f(key: String, vararg args: Any): String = try {
        String.format(java.util.Locale.ROOT, get(key), *args)
    } catch (t: Throwable) { get(key) }
}
