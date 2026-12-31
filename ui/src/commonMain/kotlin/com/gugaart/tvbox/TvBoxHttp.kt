package com.gugaart.tvbox

import com.gugugaga.core.platformTmdbHttpClient
import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpRedirect
import io.ktor.client.request.header
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsBytes
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.HttpHeaders
import io.ktor.utils.io.cancel
import io.ktor.utils.io.readAvailable
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout

class TvBoxResponse(
    val status: Int,
    val headers: Map<String, String>,
    val body: ByteArray,
    val finalUrl: String,

    val cut: Boolean = false,
)

fun interface TvBoxHttp {
    suspend fun get(url: String, headers: Map<String, String>): TvBoxResponse


    suspend fun getAtMost(url: String, headers: Map<String, String>, max: Int): TvBoxResponse {
        val r = get(url, headers)
        return if (r.body.size <= max) r else TvBoxResponse(r.status, r.headers, r.body.copyOf(max), r.finalUrl, cut = true)
    }
}

suspend fun TvBoxHttp.get(url: String): TvBoxResponse = get(url, emptyMap())

private const val DEFAULT_USER_AGENT = "okhttp/3.15"
private const val REQUEST_TIMEOUT_MS = 15_000L





fun defaultTvBoxHttp(): TvBoxHttp {
    val client: HttpClient = platformTmdbHttpClient().config {
        followRedirects = true
        install(HttpRedirect) {
            checkHttpMethod = false
        }
    }
    suspend fun fetch(url: String, headers: Map<String, String>, max: Int?): TvBoxResponse =
        try {
            withTimeout(REQUEST_TIMEOUT_MS) {
                client.prepareGet(url) {
                    var hasUa = false
                    for ((k, v) in headers) {
                        if (k.equals(HttpHeaders.UserAgent, ignoreCase = true)) hasUa = true
                        header(k, asciiHeaderValue(v))
                    }
                    if (!hasUa) header(HttpHeaders.UserAgent, DEFAULT_USER_AGENT)
                }.execute { resp ->
                    val respHeaders = LinkedHashMap<String, String>()
                    for ((name, values) in resp.headers.entries()) {
                        respHeaders[name.lowercase()] = values.joinToString(", ")
                    }
                    var cut = false
                    val body = if (max == null) resp.bodyAsBytes() else {
                        val channel = resp.bodyAsChannel()
                        var buf = ByteArray(minOf(max + 1, 64 * 1024))
                        var n = 0
                        while (n <= max) {
                            if (n == buf.size) buf = buf.copyOf(minOf(max + 1, buf.size * 2))
                            val got = channel.readAvailable(buf, n, buf.size - n)
                            if (got < 0) break
                            n += got
                        }
                        cut = n > max
                        if (cut) channel.cancel(null)
                        buf.copyOf(minOf(n, max))
                    }
                    TvBoxResponse(
                        status = resp.status.value,
                        headers = respHeaders,
                        body = body,
                        finalUrl = resp.call.request.url.toString(),
                        cut = cut,
                    )
                }
            }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            throw IllegalStateException("request timed out after ${REQUEST_TIMEOUT_MS}ms: $url", e)
        }
    return object : TvBoxHttp {
        override suspend fun get(url: String, headers: Map<String, String>) = fetch(url, headers, null)
        override suspend fun getAtMost(url: String, headers: Map<String, String>, max: Int) = fetch(url, headers, max)
    }
}

private const val HEX_UPPER = "0123456789ABCDEF"

internal fun asciiHeaderValue(v: String): String {
    if (v.all { it.code in 0x20..0x7e }) return v
    val sb = StringBuilder(v.length + 8)
    var i = 0
    while (i < v.length) {
        val c = v[i]
        if (c.code in 0x20..0x7e) {
            sb.append(c)
            i++
        } else {
            val n = if (c.isHighSurrogate() && i + 1 < v.length && v[i + 1].isLowSurrogate()) 2 else 1
            for (b in v.substring(i, i + n).encodeToByteArray()) {
                sb.append('%')
                sb.append(HEX_UPPER[(b.toInt() shr 4) and 0xf])
                sb.append(HEX_UPPER[b.toInt() and 0xf])
            }
            i += n
        }
    }
    return sb.toString()
}

private val CONTENT_TYPE_CHARSET_RE = Regex("""charset\s*=\s*["']?\s*([A-Za-z0-9._-]+)""", RegexOption.IGNORE_CASE)
private val META_CHARSET_RE = Regex("""<meta\b[^>]*?\bcharset\s*=\s*["']?\s*([A-Za-z0-9._-]+)""", RegexOption.IGNORE_CASE)
private val XML_ENCODING_RE = Regex("""<\?xml\b[^>]*?\bencoding\s*=\s*["']([A-Za-z0-9._-]+)["']""", RegexOption.IGNORE_CASE)

private val GB_CHARSETS = setOf(
    "gbk", "gb2312", "gb_2312", "gb_2312-80", "csgb2312", "gb18030", "x-gbk", "cp936", "ms936",
)





fun decodeText(body: ByteArray, contentType: String?): String {
    if (body.isEmpty()) return ""

    val hasUtf8Bom = body.size >= 3 &&
        (body[0].toInt() and 0xFF) == 0xEF &&
        (body[1].toInt() and 0xFF) == 0xBB &&
        (body[2].toInt() and 0xFF) == 0xBF
    val hasUtf16LeBom = body.size >= 2 &&
        (body[0].toInt() and 0xFF) == 0xFF &&
        (body[1].toInt() and 0xFF) == 0xFE
    val hasUtf16BeBom = body.size >= 2 &&
        (body[0].toInt() and 0xFF) == 0xFE &&
        (body[1].toInt() and 0xFF) == 0xFF

    val headerCharset = contentType?.let { CONTENT_TYPE_CHARSET_RE.find(it)?.groupValues?.get(1) }
    val sniffedCharset = if (headerCharset != null) {
        null
    } else {
        val headLen = minOf(body.size, 4096)
        val head = CharArray(headLen) { (body[it].toInt() and 0xFF).toChar() }.concatToString()
        META_CHARSET_RE.find(head)?.groupValues?.get(1)
            ?: XML_ENCODING_RE.find(head)?.groupValues?.get(1)
    }

    val chosen = (headerCharset ?: sniffedCharset)?.trim()?.lowercase()
    val raw = when {
        hasUtf8Bom && (chosen == null || chosen == "utf-8" || chosen == "utf8") ->
            body.decodeToString(3, body.size)
        hasUtf16LeBom && (chosen == null || chosen == "utf-16le" || chosen == "utf16le" || chosen == "utf-16") ->
            decodeUtf16(body, 2, littleEndian = true)
        hasUtf16BeBom && (chosen == null || chosen == "utf-16be" || chosen == "utf16be" || chosen == "utf-16") ->
            decodeUtf16(body, 2, littleEndian = false)
        chosen == null -> {
            strictUtf8OrNull(body)
                ?: platformDecodeCharset(body, "GB18030", strict = true)
                ?: body.decodeToString()
        }
        chosen in GB_CHARSETS ->
            platformDecodeCharset(body, "GB18030", strict = false) ?: body.decodeToString()
        chosen == "utf-8" || chosen == "utf8" ->
            body.decodeToString()
        chosen == "utf-16le" || chosen == "utf16le" ->
            decodeUtf16(body, if (hasUtf16LeBom) 2 else 0, littleEndian = true)
        chosen == "utf-16be" || chosen == "utf16be" ->
            decodeUtf16(body, if (hasUtf16BeBom) 2 else 0, littleEndian = false)
        else ->
            platformDecodeCharset(body, chosen, strict = false) ?: body.decodeToString()
    }
    return raw.removePrefix("\uFEFF")
}

private fun strictUtf8OrNull(bytes: ByteArray): String? = try {
    bytes.decodeToString(0, bytes.size, throwOnInvalidSequence = true)
} catch (_: Exception) {
    null
}

private fun decodeUtf16(bytes: ByteArray, from: Int, littleEndian: Boolean): String {
    val count = (bytes.size - from) / 2
    if (count <= 0) return ""
    val chars = CharArray(count)
    for (i in 0 until count) {
        val a = bytes[from + i * 2].toInt() and 0xFF
        val b = bytes[from + i * 2 + 1].toInt() and 0xFF
        chars[i] = (if (littleEndian) (b shl 8) or a else (a shl 8) or b).toChar()
    }
    return chars.concatToString()
}
