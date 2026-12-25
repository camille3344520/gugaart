package com.gugugaga.app.net

import java.util.concurrent.TimeUnit


private const val PROXY_CACHE_MS = 5_000L

private object ProxyCache {
    @Volatile var at = 0L
    @Volatile var value: SystemProxyInfo? = null
}

actual fun detectSystemProxy(): SystemProxyInfo? {
    val now = System.nanoTime() / 1_000_000
    if (ProxyCache.at != 0L && now - ProxyCache.at < PROXY_CACHE_MS) return ProxyCache.value
    val v = try {
        ProxyRules.detect(System.getenv(), readWindowsInternetSettings(), System::getProperty)
    } catch (_: Exception) {
        null
    }
    ProxyCache.value = v
    ProxyCache.at = now
    return v
}





internal fun readWindowsInternetSettings(): Triple<Boolean, String?, String?>? {
    if (!System.getProperty("os.name", "").startsWith("Windows", ignoreCase = true)) return null
    return try {
        val p = ProcessBuilder("reg", "query", "HKCU\\Software\\Microsoft\\Windows\\CurrentVersion\\Internet Settings")
            .redirectErrorStream(true).start()
        val text = p.inputStream.bufferedReader().readText()
        if (!p.waitFor(3, TimeUnit.SECONDS)) p.destroy()
        parseRegQuery(text)
    } catch (_: Exception) {
        null
    }
}


internal fun parseRegQuery(text: String): Triple<Boolean, String?, String?> {
    fun value(name: String): String? = text.lineSequence()
        .map { it.trim() }
        .firstOrNull { it.startsWith("$name ", ignoreCase = true) || it.startsWith("$name\t", ignoreCase = true) }
        ?.split(Regex("\\s+"), limit = 3)?.getOrNull(2)?.trim()?.takeIf { it.isNotEmpty() }
    val enabled = value("ProxyEnable")?.let { it.removePrefix("0x").toIntOrNull(16) ?: it.toIntOrNull() }?.let { it != 0 } ?: false
    return Triple(enabled, value("ProxyServer"), value("ProxyOverride"))
}
