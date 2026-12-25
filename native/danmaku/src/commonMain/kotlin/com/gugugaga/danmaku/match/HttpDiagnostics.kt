package com.gugugaga.danmaku.match

import com.gugugaga.core.Redact
import com.gugugaga.core.TransportResponse
























private val FLAG_HEADERS = listOf("server", "cf-mitigated", "cf-ray", "cf-cache-status", "x-mock-reason")






const val CF_RAY_HEADER = "cf-ray"


const val DIAG_RAY_CHARS = 48


const val DIAG_BODY_CHARS = 160


const val DIAG_TITLE_CHARS = 80

private val URL_IN_TEXT = Regex("""[A-Za-z][A-Za-z0-9+.-]*://[^\s"'<>\\]+""")


private val HOST_IN_TEXT = Regex(
    """\b(?:[a-z0-9-]{1,63}\.)+(?:com|net|org|io|cn|cc|xyz|top|me|tv|info|club|site|app|dev|link|vip|co|us|uk|de|jp|ru|su|biz|online|shop|cloud|pro|live|fun|space|website|store|tech|asia|mobi|nl|fr|eu|in|hk|tw|kr|sg)\b""",
    RegexOption.IGNORE_CASE,
)


private val LONG_KEY_RUN = Regex("[A-Za-z0-9_+=-]{32,}")






private val CF_ERROR_PATTERNS = listOf(

    Regex("""cf-error-code["']?\s*[:=>]*\s*["']?(\d{4})""", RegexOption.IGNORE_CASE),

    Regex("""[Ee]rror\s*(?:code\s*[:\-]?\s*)?(\d{4})(?!\d)"""),
    Regex("""[Ee]rror[-\s]?code\s*[:=]\s*["']?(\d{4})(?!\d)"""),
)

private val TITLE = Regex("""<title[^>]*>([\s\S]*?)</title>""", RegexOption.IGNORE_CASE)


fun cloudflareErrorCode(body: String): String? {
    if (body.isEmpty()) return null
    for (re in CF_ERROR_PATTERNS) {
        val m = re.find(body) ?: continue
        val code = m.groupValues[1]
        if (code.length == 4) return code
    }
    return null
}


fun pageTitle(body: String): String? = TITLE.find(body)?.groupValues?.get(1)?.replace(Regex("\\s+"), " ")?.trim()?.takeIf { it.isNotEmpty() }





fun responseDiagnostic(res: TransportResponse, scrub: (String) -> String = { it }): String = responseDiagnostic(res.status, res.headers, res.text, res.protocol, scrub)


fun responseDiagnostic(status: Int, headers: Map<String, String>, body: String, protocol: String? = null, scrub: (String) -> String = { it }): String {
    fun masked(text: String): String =
        HOST_IN_TEXT.replace(LONG_KEY_RUN.replace(URL_IN_TEXT.replace(Redact.text(scrub(text)), "<url>"), "***"), "<host>")

    val flags = FLAG_HEADERS.joinToString(" ") { name ->
        if (name == CF_RAY_HEADER) {
            val ray = headerOf(headers, name)?.replace(Regex("\\s+"), "")?.take(DIAG_RAY_CHARS)?.takeIf { it.isNotEmpty() }
            "$name=${ray ?: "-"}"
        } else {
            "$name=${if (headerOf(headers, name) != null) "yes" else "no"}"
        }
    }
    val contentType = headerOf(headers, "content-type")?.let { masked(it).replace(Regex("\\s+"), " ").trim().take(80) } ?: "-"

    val cfError = cloudflareErrorCode(scrub(body)) ?: "-"
    val title = pageTitle(scrub(body))?.let { masked(it).take(DIAG_TITLE_CHARS) }
    val snippet = masked(body.take(1000)).replace(Regex("\\s+"), " ").trim().take(DIAG_BODY_CHARS)
    val titlePart = if (title == null) "title=-" else "title=\"$title\""
    return "danmaku status=$status protocol=${protocol ?: "?"} $flags content-type=$contentType cf-error=$cfError $titlePart body=\"$snippet\""
}