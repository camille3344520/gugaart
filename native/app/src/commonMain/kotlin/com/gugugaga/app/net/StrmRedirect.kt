package com.gugugaga.app.net














@kotlin.concurrent.Volatile
var lastStrmHopOutcome: String = ""

expect suspend fun resolveRedirectOnce(url: String, headers: Map<String, String>, proxy: String?, timeoutMs: Int = 4_000): String?






const val STRM_DEFAULT_UA = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/140.0.0.0 Mobile Safari/537.36"










internal fun encodeForRequest(url: String): String = buildString {
    val query = url.indexOf('?')
    var i = 0
    while (i < url.length) {
        val ch = url[i]
        val inPath = query < 0 || i < query
        when {
            ch == '#' && inPath -> append("%23")
            ch.code in 0x21..0x7E -> append(ch)
            ch.isHighSurrogate() && i + 1 < url.length && url[i + 1].isLowSurrogate() -> {
                appendUtf8(url.substring(i, i + 2))
                i++
            }
            else -> appendUtf8(ch.toString())
        }
        i++
    }
}

private fun StringBuilder.appendUtf8(s: String) {
    s.encodeToByteArray().forEach { b -> append('%').append(((b.toInt() and 0xFF) or 0x100).toString(16).substring(1).uppercase()) }
}
