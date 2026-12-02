package com.gugaart.tvbox

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

internal val tvBoxJson: Json = Json {
    ignoreUnknownKeys = true
    isLenient = true
    coerceInputValues = true
}

internal fun JsonObject.str(key: String): String? =
    (this[key] as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }

internal fun JsonObject.rawStr(key: String): String? =
    (this[key] as? JsonPrimitive)?.contentOrNull

internal fun JsonObject.intVal(key: String): Int? {
    val p = this[key] as? JsonPrimitive ?: return null
    return p.intOrNull ?: p.contentOrNull?.trim()?.toIntOrNull()
}

internal fun JsonObject.boolVal(key: String, default: Boolean): Boolean {
    val p = this[key] as? JsonPrimitive ?: return default
    p.booleanOrNull?.let { return it }
    p.intOrNull?.let { return it != 0 }
    val s = p.contentOrNull?.trim()?.lowercase() ?: return default
    return when (s) {
        "1", "true", "yes" -> true
        "0", "false", "no" -> false
        else -> default
    }
}

internal fun JsonObject.strList(key: String): List<String>? {
    val arr = this[key] as? JsonArray ?: return null
    return arr.mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { s -> s.isNotEmpty() } }
}

internal fun JsonElement?.toStringMap(): Map<String, String> {
    val obj = when (this) {
        is JsonObject -> this
        is JsonPrimitive -> {
            val s = contentOrNull?.trim()?.takeIf { it.startsWith("{") } ?: return emptyMap()
            runCatching { tvBoxJson.parseToJsonElement(s) as? JsonObject }.getOrNull() ?: return emptyMap()
        }
        else -> return emptyMap()
    }
    val out = LinkedHashMap<String, String>()
    for ((k, v) in obj) {
        val sv = (v as? JsonPrimitive)?.contentOrNull ?: continue
        out[k] = sv
    }
    return out
}

/**
 * 剥离 JSON 中的 `//` 行注释 / 行尾注释、`/* ... */` 块注释，以及对象 / 数组尾逗号。
 * 字符串内部（例如 `"http://..."`）原样保留。
 */
internal fun stripJsonCommentsAndTrailingCommas(input: String): String {
    val noComments = stripComments(input)
    return stripTrailingCommas(noComments)
}

private fun stripComments(s: String): String {
    val sb = StringBuilder(s.length)
    var i = 0
    var inString = false
    var escaped = false
    while (i < s.length) {
        val c = s[i]
        if (inString) {
            sb.append(c)
            if (escaped) {
                escaped = false
            } else if (c == '\\') {
                escaped = true
            } else if (c == '"') {
                inString = false
            }
            i++
            continue
        }
        if (c == '"') {
            inString = true
            sb.append(c)
            i++
            continue
        }
        if (c == '/' && i + 1 < s.length) {
            val next = s[i + 1]
            if (next == '/') {
                i += 2
                while (i < s.length && s[i] != '\n' && s[i] != '\r') i++
                continue
            }
            if (next == '*') {
                i += 2
                while (i + 1 < s.length && !(s[i] == '*' && s[i + 1] == '/')) i++
                i = if (i + 1 < s.length) i + 2 else s.length
                continue
            }
        }
        sb.append(c)
        i++
    }
    return sb.toString()
}

private fun stripTrailingCommas(s: String): String {
    val sb = StringBuilder(s.length)
    var i = 0
    var inString = false
    var escaped = false
    while (i < s.length) {
        val c = s[i]
        if (inString) {
            sb.append(c)
            if (escaped) {
                escaped = false
            } else if (c == '\\') {
                escaped = true
            } else if (c == '"') {
                inString = false
            }
            i++
            continue
        }
        if (c == '"') {
            inString = true
            sb.append(c)
            i++
            continue
        }
        if (c == ',') {
            var j = i + 1
            while (j < s.length && s[j].isWhitespace()) j++
            if (j < s.length && (s[j] == '}' || s[j] == ']')) {
                i++
                continue
            }
        }
        sb.append(c)
        i++
    }
    return sb.toString()
}

internal fun resolveTvBoxRef(baseUrl: String, ref: String): String {
    val trimmed = ref.trim()
    if (trimmed.isEmpty()) return trimmed
    if (trimmed.startsWith("//")) {
        val scheme = baseUrl.substringBefore("://", missingDelimiterValue = "https")
        return "$scheme:$trimmed"
    }
    if (!trimmed.startsWith("./") && !trimmed.startsWith("../") && !trimmed.startsWith("/")) {
        return trimmed
    }
    return resolveUri(baseUrl, trimmed)
}

internal fun resolveJsonElementRefs(baseUrl: String, el: JsonElement): JsonElement = when (el) {
    is JsonObject -> JsonObject(el.mapValues { (_, v) -> resolveJsonElementRefs(baseUrl, v) })
    is JsonArray -> JsonArray(el.map { resolveJsonElementRefs(baseUrl, it) })
    is JsonPrimitive -> if (el.isString) JsonPrimitive(resolveTvBoxRef(baseUrl, el.content)) else el
    JsonNull -> el
}

internal fun resolveUri(baseUri: String, referenceUri: String): String {
    if (referenceUri.isEmpty()) return baseUri
    val refIdx = uriIndices(referenceUri)
    if (refIdx.schemeColon != -1) {
        return removeDotSegments(referenceUri, refIdx.path, refIdx.query)
    }
    val baseIdx = uriIndices(baseUri)
    if (baseIdx.schemeColon == -1 && !baseUri.startsWith("/")) return referenceUri
    if (refIdx.fragment == 0) {
        return baseUri.substring(0, baseIdx.fragment) + referenceUri
    }
    if (refIdx.query == 0) {
        return baseUri.substring(0, baseIdx.query) + referenceUri
    }
    if (refIdx.path != 0) {
        val baseLimit = baseIdx.schemeColon + 1
        val combined = baseUri.substring(0, baseLimit) + referenceUri
        return removeDotSegments(combined, baseLimit + refIdx.path, baseLimit + refIdx.query)
    }
    if (referenceUri[refIdx.path] == '/') {
        if (referenceUri.startsWith("//")) {
            val schemeEnd = if (baseIdx.schemeColon >= 0) baseIdx.schemeColon + 1 else 0
            return baseUri.substring(0, schemeEnd) + referenceUri
        }
        val combined = baseUri.substring(0, baseIdx.path) + referenceUri
        return removeDotSegments(combined, baseIdx.path, baseIdx.path + refIdx.query)
    }
    if (baseIdx.schemeColon + 2 < baseIdx.path && baseIdx.path == baseIdx.query) {
        val combined = baseUri.substring(0, baseIdx.path) + "/" + referenceUri
        return removeDotSegments(combined, baseIdx.path, baseIdx.path + refIdx.query + 1)
    }
    val lastSlash = baseUri.lastIndexOf('/', baseIdx.query - 1)
    val baseLimit = if (lastSlash == -1) baseIdx.path else lastSlash + 1
    val combined = baseUri.substring(0, baseLimit) + referenceUri
    return removeDotSegments(combined, baseIdx.path, baseLimit + refIdx.query)
}

private data class UriIdx(val schemeColon: Int, val path: Int, val query: Int, val fragment: Int)

private fun uriIndices(uri: String): UriIdx {
    if (uri.isEmpty()) return UriIdx(-1, 0, 0, 0)
    val len = uri.length
    var frag = uri.indexOf('#')
    if (frag == -1) frag = len
    var query = uri.indexOf('?')
    if (query == -1 || query > frag) query = frag
    var schemeLimit = uri.indexOf('/')
    if (schemeLimit == -1 || schemeLimit > query) schemeLimit = query
    var schemeColon = uri.indexOf(':')
    if (schemeColon > schemeLimit) schemeColon = -1
    val hasAuth = schemeColon + 2 < query && uri.length > schemeColon + 2 &&
        uri[schemeColon + 1] == '/' && uri[schemeColon + 2] == '/'
    val path = if (hasAuth) {
        val p = uri.indexOf('/', schemeColon + 3)
        if (p == -1 || p > query) query else p
    } else {
        schemeColon + 1
    }
    return UriIdx(schemeColon, path, query, frag)
}

private fun removeDotSegments(raw: String, initialOffset: Int, initialLimit: Int): String {
    if (initialOffset >= initialLimit) return raw
    val uri = StringBuilder(raw)
    var offset = initialOffset
    var limit = initialLimit
    if (offset < uri.length && uri[offset] == '/') offset++
    var segStart = offset
    var i = offset
    while (i <= limit) {
        val nextStart = when {
            i == limit -> i
            uri[i] == '/' -> i + 1
            else -> {
                i++
                continue
            }
        }
        if (i == segStart + 1 && uri[segStart] == '.') {
            uri.deleteRange(segStart, nextStart)
            limit -= nextStart - segStart
            i = segStart
        } else if (i == segStart + 2 && uri[segStart] == '.' && uri[segStart + 1] == '.') {
            val prevStart = uri.lastIndexOf('/', segStart - 2) + 1
            val removeFrom = maxOf(prevStart, offset)
            uri.deleteRange(removeFrom, nextStart)
            limit -= nextStart - removeFrom
            segStart = prevStart
            i = prevStart
        } else {
            i++
            segStart = i
        }
    }
    return uri.toString()
}

private const val URI_UNRESERVED = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_.!~*'()"
private const val HEX_UPPER = "0123456789ABCDEF"

internal fun encodeUrlComponent(s: String): String {
    val sb = StringBuilder(s.length + 8)
    for (b in s.encodeToByteArray()) {
        val v = b.toInt() and 0xFF
        if (v < 0x80 && URI_UNRESERVED.indexOf(v.toChar()) >= 0) {
            sb.append(v.toChar())
        } else {
            sb.append('%')
            sb.append(HEX_UPPER[v shr 4])
            sb.append(HEX_UPPER[v and 0x0F])
        }
    }
    return sb.toString()
}

internal fun decodeUrlComponent(s: String): String {
    if ('%' !in s) return s
    val out = ArrayList<Byte>(s.length)
    var i = 0
    while (i < s.length) {
        val c = s[i]
        if (c == '%' && i + 2 < s.length) {
            val hi = hexDigit(s[i + 1])
            val lo = hexDigit(s[i + 2])
            if (hi >= 0 && lo >= 0) {
                out.add(((hi shl 4) or lo).toByte())
                i += 3
                continue
            }
        }
        for (b in c.toString().encodeToByteArray()) out.add(b)
        i++
    }
    return try {
        out.toByteArray().decodeToString(throwOnInvalidSequence = true)
    } catch (_: Exception) {
        s
    }
}

internal fun mergeQuery(baseUrl: String, params: Map<String, String>): String {
    if (params.isEmpty()) return baseUrl
    val fragIdx = baseUrl.indexOf('#')
    val beforeFrag = if (fragIdx >= 0) baseUrl.substring(0, fragIdx) else baseUrl
    val frag = if (fragIdx >= 0) baseUrl.substring(fragIdx) else ""
    val qIdx = beforeFrag.indexOf('?')
    val base = if (qIdx >= 0) beforeFrag.substring(0, qIdx) else beforeFrag
    val existing = LinkedHashMap<String, String>()
    if (qIdx >= 0 && qIdx + 1 < beforeFrag.length) {
        for (pair in beforeFrag.substring(qIdx + 1).split('&')) {
            if (pair.isEmpty()) continue
            val eq = pair.indexOf('=')
            val k = if (eq >= 0) decodeUrlComponent(pair.substring(0, eq)) else decodeUrlComponent(pair)
            val v = if (eq >= 0) decodeUrlComponent(pair.substring(eq + 1)) else ""
            existing[k] = v
        }
    }
    for ((k, v) in params) {
        existing[k] = v
    }
    val qs = existing.entries.joinToString("&") { (k, v) ->
        "${encodeUrlComponent(k)}=${encodeUrlComponent(v)}"
    }
    return if (qs.isEmpty()) "$base$frag" else "$base?$qs$frag"
}

internal fun hexDigit(c: Char): Int = when (c) {
    in '0'..'9' -> c - '0'
    in 'a'..'f' -> c - 'a' + 10
    in 'A'..'F' -> c - 'A' + 10
    else -> -1
}

internal fun isHexString(s: String): Boolean =
    s.isNotEmpty() && s.length % 2 == 0 && s.all { hexDigit(it) >= 0 }

internal fun hexToBytes(hex: String): ByteArray {
    require(hex.length % 2 == 0) { "Odd hex length" }
    return ByteArray(hex.length / 2) { i ->
        val hi = hexDigit(hex[i * 2])
        val lo = hexDigit(hex[i * 2 + 1])
        require(hi >= 0 && lo >= 0) { "Invalid hex character" }
        ((hi shl 4) or lo).toByte()
    }
}

@OptIn(ExperimentalEncodingApi::class)
internal fun decodeBase64Lenient(raw: String): ByteArray? {
    val clean = raw.filterNot { it.isWhitespace() }
        .replace('-', '+')
        .replace('_', '/')
    if (clean.isEmpty()) return null
    val mod = clean.length % 4
    val padded = when (mod) {
        0 -> clean
        2 -> "$clean=="
        3 -> "$clean="
        else -> return null
    }
    return runCatching { Base64.Default.decode(padded) }.getOrNull()
}

@OptIn(ExperimentalEncodingApi::class)
internal fun encodeBase64(bytes: ByteArray): String = Base64.Default.encode(bytes)
