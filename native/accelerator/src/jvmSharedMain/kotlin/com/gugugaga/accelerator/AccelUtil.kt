package com.gugugaga.accelerator

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

internal const val KIB = 1024L
internal const val MIB = 1024L * 1024L

internal fun clamp(n: Double, lo: Double, hi: Double): Double = minOf(hi, maxOf(lo, n))


internal fun intOption(v: Double?, lo: Int, hi: Int, dflt: Int): Int {
    if (v == null || v.isNaN() || v.isInfinite()) return dflt
    return clamp(Math.round(v).toDouble(), lo.toDouble(), hi.toDouble()).toInt()
}





internal fun backoffDelay(attempt: Int, baseMs: Long, capMs: Long, rand: Double): Long {
    val shift = (attempt - 1).coerceIn(0, 30)
    val d = minOf(capMs.toDouble(), baseMs.toDouble() * (1L shl shift).toDouble())
    return Math.round(d / 2 + rand * (d / 2))
}






internal fun redactText(text: String): String =
    Regex("https?://[^\\s\"'<>)]+").replace(text) { redactUrl(it.value) }





internal fun lowerKeys(h: Map<String, String>?): Map<String, String> {
    if (h == null) return emptyMap()
    val out = LinkedHashMap<String, String>()
    for ((k, v) in h) out[k.lowercase()] = v
    return out
}


private val FORBIDDEN_UPSTREAM = setOf("host", "range", "if-range", "connection", "content-length", "transfer-encoding", "accept-encoding", "upgrade", "te", "expect")


internal fun sameOrigin(a: String, b: String): Boolean {
    val ua = a.toHttpUrlOrNull() ?: return false
    val ub = b.toHttpUrlOrNull() ?: return false
    return ua.scheme == ub.scheme && ua.host == ub.host && ua.port == ub.port
}

internal data class UpstreamHeaderInput(

    val url: String,

    val sourceUrl: String,

    val headers: Map<String, String>? = null,

    val cdnHeaders: Map<String, String>? = null,
    val userAgent: String,

    val range: String? = null,
)






internal fun buildUpstreamHeaders(i: UpstreamHeaderInput): Map<String, String> {
    val out = LinkedHashMap<String, String>()
    out["user-agent"] = i.userAgent
    out["accept"] = "*/*"
    out["accept-encoding"] = "identity"
    val extra = lowerKeys(if (sameOrigin(i.url, i.sourceUrl)) i.headers else i.cdnHeaders)
    for ((k, v) in extra) if (k !in FORBIDDEN_UPSTREAM) out[k] = v
    if (!i.range.isNullOrEmpty()) out["range"] = i.range
    return out
}





internal data class ContentRange(val start: Long, val end: Long,  val total: Long?)

private val CONTENT_RANGE = Regex("^\\s*bytes\\s+(\\d+)\\s*-\\s*(\\d+)\\s*/\\s*(\\d+|\\*)\\s*$", RegexOption.IGNORE_CASE)
private val UNSATISFIED_RANGE = Regex("^\\s*bytes\\s+\\*\\s*/\\s*(\\d+)\\s*$", RegexOption.IGNORE_CASE)


internal fun parseContentRange(v: String?): ContentRange? {
    if (v == null) return null
    val m = CONTENT_RANGE.matchEntire(v) ?: return null
    val start = safeInt(m.groupValues[1]) ?: return null
    val end = safeInt(m.groupValues[2]) ?: return null
    if (end < start) return null
    val totalRaw = m.groupValues[3]
    val total = if (totalRaw == "*") null else (safeInt(totalRaw) ?: return null)
    if (total != null && end >= total) return null
    return ContentRange(start, end, total)
}


internal fun parseUnsatisfiedRange(v: String?): Long? {
    if (v == null) return null
    return UNSATISFIED_RANGE.matchEntire(v)?.groupValues?.get(1)?.toLongOrNull()
}

private val MIME_BY_EXT = mapOf(
    "mp4" to "video/mp4", "m4v" to "video/mp4", "mkv" to "video/x-matroska", "webm" to "video/webm",
    "mov" to "video/quicktime", "avi" to "video/x-msvideo", "ts" to "video/mp2t", "m2ts" to "video/mp2t",
    "flv" to "video/x-flv", "wmv" to "video/x-ms-wmv", "mpg" to "video/mpeg", "mpeg" to "video/mpeg",
    "mp3" to "audio/mpeg", "flac" to "audio/flac", "aac" to "audio/aac", "m4a" to "audio/mp4",
    "ogg" to "audio/ogg", "opus" to "audio/ogg", "wav" to "audio/wav",
)
private val GENERIC_TYPES = setOf("application/octet-stream", "binary/octet-stream", "application/force-download", "application/x-download", "")
private val EXT_REGEX = Regex("\\.([A-Za-z0-9]{2,5})$")


internal fun pickContentType(upstream: String?, vararg urls: String): String {
    val t = (upstream ?: "").substringBefore(';').trim().lowercase()
    if (t !in GENERIC_TYPES) return upstream!!.trim()
    for (u in urls) {
        val path = u.toHttpUrlOrNull()?.encodedPath ?: continue
        val ext = EXT_REGEX.find(path)?.groupValues?.get(1)?.lowercase() ?: continue
        MIME_BY_EXT[ext]?.let { return it }
    }
    return if (!upstream.isNullOrBlank()) upstream.trim() else "application/octet-stream"
}


private fun safeInt(digits: String): Long? = digits.toLongOrNull()?.takeIf { it <= 9_007_199_254_740_991L }
