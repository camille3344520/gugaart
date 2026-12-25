package com.gugugaga.accelerator

import java.net.IDN
import java.net.InetAddress












private val SENSITIVE_PARAM = Regex("(token|sign|sig|key|secret|auth|pass|pwd|credential|ticket|session|policy|expires?|oss|amz)", RegexOption.IGNORE_CASE)
private val SECRET_SEGMENT = Regex("^[A-Za-z0-9_-]{20,}$")
private val HAS_DIGIT = Regex("\\d")
private val SCHEME = Regex("^([A-Za-z][A-Za-z0-9+.\\-]*):")






internal fun redactUrl(input: String): String {
    val p = try {
        parseHttpUrl(input)
    } catch (_: Exception) {
        null
    } ?: return "<invalid-url>"
    val sb = StringBuilder(p.scheme).append("://")
    if (p.username.isNotEmpty() || p.password.isNotEmpty()) {
        if (p.username.isNotEmpty()) sb.append("***")
        if (p.password.isNotEmpty()) sb.append(":***")
        sb.append('@')
    }
    sb.append(p.host)
    if (p.port != null) sb.append(':').append(p.port)
    sb.append(p.path.split('/').joinToString("/") { seg -> if (SECRET_SEGMENT.matches(seg) && HAS_DIGIT.containsMatchIn(seg)) "***" else seg })
    val q = redactQuery(p.query)
    if (q != null) sb.append('?').append(q)
    return sb.toString()
}

private fun redactQuery(raw: String?): String? {
    if (raw == null) return null
    val pairs = parseForm(raw)
    val masked = pairs.map { it.first }.distinct().filter { SENSITIVE_PARAM.containsMatchIn(it) }
    if (masked.isEmpty()) return raw
    val list = pairs.toMutableList()
    for (k in masked) {
        val first = list.indexOfFirst { it.first == k }
        list[first] = k to "***"
        var i = list.lastIndex
        while (i > first) {
            if (list[i].first == k) list.removeAt(i)
            i--
        }
    }
    return list.joinToString("&") { "${formEncode(it.first)}=${formEncode(it.second)}" }
}





private class HttpParts(
    val scheme: String,
    val username: String,
    val password: String,
    val host: String,

    val port: Int?,
    val path: String,

    val query: String?,
)

private fun parseHttpUrl(raw: String): HttpParts? {
    val s = raw.trim { it.code <= 0x20 }.filter { it != '\t' && it != '\n' && it != '\r' }
    val m = SCHEME.find(s) ?: return null
    val scheme = m.groupValues[1].lowercase()
    if (scheme != "http" && scheme != "https") return null
    var rest = s.substring(m.range.last + 1).substringBefore('#')
    rest = rest.trimStart('/', '\\')
    val end = rest.indexOfFirst { it == '/' || it == '\\' || it == '?' }.let { if (it < 0) rest.length else it }
    val authority = rest.substring(0, end)
    val tail = rest.substring(end)
    val qi = tail.indexOf('?')
    val pathRaw = if (qi >= 0) tail.substring(0, qi) else tail
    val queryRaw = if (qi >= 0) tail.substring(qi + 1) else null

    val at = authority.lastIndexOf('@')
    var username = ""
    var password = ""
    if (at >= 0) {
        val info = authority.substring(0, at)
        val colon = info.indexOf(':')
        username = percentEncode(if (colon >= 0) info.substring(0, colon) else info, USERINFO_SET)
        password = if (colon >= 0) percentEncode(info.substring(colon + 1), USERINFO_SET) else ""
    }
    val hostPort = authority.substring(at + 1)

    val hostText: String
    var portText: String? = null
    if (hostPort.startsWith("[")) {
        val close = hostPort.indexOf(']')
        if (close < 0) return null
        hostText = hostPort.substring(0, close + 1)
        val after = hostPort.substring(close + 1)
        if (after.isNotEmpty()) {
            if (!after.startsWith(":")) return null
            portText = after.substring(1)
        }
    } else {
        val colon = hostPort.indexOf(':')
        if (colon >= 0) {
            hostText = hostPort.substring(0, colon)
            portText = hostPort.substring(colon + 1)
        } else {
            hostText = hostPort
        }
    }
    val host = parseHost(hostText) ?: return null
    var port: Int? = null
    if (!portText.isNullOrEmpty()) {
        if (!portText.all { it in '0'..'9' }) return null
        val n = portText.trimStart('0').ifEmpty { "0" }.toLongOrNull() ?: return null
        if (n > 65535) return null
        port = if ((scheme == "http" && n == 80L) || (scheme == "https" && n == 443L)) null else n.toInt()
    }
    return HttpParts(scheme, username, password, host, port, normalizePath(pathRaw), queryRaw?.let { percentEncode(it, SPECIAL_QUERY_SET) })
}

private fun normalizePath(raw: String): String {
    val parts = raw.replace('\\', '/').removePrefix("/").split('/')
    val out = ArrayList<String>()
    for ((i, p) in parts.withIndex()) {
        val last = i == parts.lastIndex
        when (p.lowercase()) {
            "..", ".%2e", "%2e.", "%2e%2e" -> {
                if (out.isNotEmpty()) out.removeAt(out.lastIndex)
                if (last) out.add("")
            }
            ".", "%2e" -> if (last) out.add("")
            else -> out.add(percentEncode(p, PATH_SET))
        }
    }
    return "/" + out.joinToString("/")
}

private val FORBIDDEN_HOST = " #/:<>?@[\\]^|%\u007f"

private fun parseHost(text: String): String? {
    if (text.startsWith("[")) {
        if (!text.endsWith("]")) return null
        return parseIpv6(text.substring(1, text.length - 1))?.let { "[$it]" }
    }
    val decoded = percentDecode(text)
    if (decoded.isEmpty()) return null
    val ascii = try {
        IDN.toASCII(decoded.lowercase(), IDN.ALLOW_UNASSIGNED).lowercase()
    } catch (_: Exception) {
        return null
    }
    if (ascii.isEmpty() || ascii.any { it.code <= 0x20 || it in FORBIDDEN_HOST }) return null
    return ascii
}

private fun parseIpv6(text: String): String? {
    if (text.isEmpty() || !text.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' || it == ':' || it == '.' }) return null
    val bytes = try {
        InetAddress.getByName(text).address
    } catch (_: Exception) {
        return null
    }
    val full = if (bytes.size == 16) bytes else ByteArray(16).also { b -> b[10] = 0xff.toByte(); b[11] = 0xff.toByte(); for (i in 0 until 4) b[12 + i] = bytes[i] }
    val pieces = IntArray(8) { ((full[it * 2].toInt() and 0xff) shl 8) or (full[it * 2 + 1].toInt() and 0xff) }
    var bestAt = -1
    var bestLen = 0
    var i = 0
    while (i < 8) {
        if (pieces[i] == 0) {
            var j = i
            while (j < 8 && pieces[j] == 0) j++
            if (j - i > bestLen) {
                bestAt = i
                bestLen = j - i
            }
            i = j
        } else {
            i++
        }
    }
    if (bestLen < 2) bestAt = -1
    val sb = StringBuilder()
    var k = 0
    while (k < 8) {
        if (k == bestAt) {
            sb.append(if (k == 0) "::" else ":")
            k += bestLen
            continue
        }
        sb.append(Integer.toHexString(pieces[k]))
        if (k != 7) sb.append(':')
        k++
    }
    return sb.toString()
}





private fun c0(c: Int) = c <= 0x1f || c > 0x7e
private val QUERY_SET: (Int) -> Boolean = { c -> c0(c) || c == ' '.code || c == '"'.code || c == '#'.code || c == '<'.code || c == '>'.code }
private val SPECIAL_QUERY_SET: (Int) -> Boolean = { c -> QUERY_SET(c) || c == '\''.code }


private val PATH_SET: (Int) -> Boolean = { c -> QUERY_SET(c) || c == '?'.code || c == '`'.code || c == '{'.code || c == '}'.code }
private val USERINFO_SET: (Int) -> Boolean = { c -> PATH_SET(c) || c == '/'.code || c == ':'.code || c == ';'.code || c == '='.code || c == '@'.code || (c in '['.code..'^'.code) || c == '|'.code }

private const val HEX = "0123456789ABCDEF"


private fun utf8(cp: Int): ByteArray =
    if (cp in 0xD800..0xDFFF) byteArrayOf(0xEF.toByte(), 0xBF.toByte(), 0xBD.toByte()) else String(Character.toChars(cp)).toByteArray(Charsets.UTF_8)

private fun percentEncode(s: String, set: (Int) -> Boolean): String {
    val sb = StringBuilder(s.length + 8)
    var i = 0
    while (i < s.length) {
        val cp = s.codePointAt(i)
        i += Character.charCount(cp)
        if (cp < 0x80 && !set(cp)) {
            sb.append(cp.toChar())
        } else {
            for (b in utf8(cp)) sb.append('%').append(HEX[(b.toInt() shr 4) and 0xf]).append(HEX[b.toInt() and 0xf])
        }
    }
    return sb.toString()
}

private fun percentDecode(s: String, plusIsSpace: Boolean = false): String {
    val bytes = java.io.ByteArrayOutputStream(s.length)
    val src = s.toByteArray(Charsets.UTF_8)
    var i = 0
    while (i < src.size) {
        val b = src[i].toInt() and 0xff
        if (b == '%'.code && i + 2 < src.size && hex(src[i + 1]) >= 0 && hex(src[i + 2]) >= 0) {
            bytes.write(hex(src[i + 1]) * 16 + hex(src[i + 2]))
            i += 3
        } else if (b == '+'.code && plusIsSpace) {
            bytes.write(' '.code)
            i++
        } else {
            bytes.write(b)
            i++
        }
    }
    return String(bytes.toByteArray(), Charsets.UTF_8)
}

private fun hex(b: Byte): Int = when (val c = b.toInt().toChar()) {
    in '0'..'9' -> c - '0'
    in 'a'..'f' -> c - 'a' + 10
    in 'A'..'F' -> c - 'A' + 10
    else -> -1
}


private fun parseForm(raw: String): List<Pair<String, String>> =
    raw.split('&').filter { it.isNotEmpty() }.map { part ->
        val eq = part.indexOf('=')
        val name = if (eq >= 0) part.substring(0, eq) else part
        val value = if (eq >= 0) part.substring(eq + 1) else ""
        percentDecode(name, plusIsSpace = true) to percentDecode(value, plusIsSpace = true)
    }


private fun formEncode(s: String): String {
    val sb = StringBuilder(s.length + 8)
    var i = 0
    while (i < s.length) {
        val cp = s.codePointAt(i)
        i += Character.charCount(cp)
        val c = cp.toChar()
        when {
            cp == ' '.code -> sb.append('+')
            cp < 0x80 && (c in 'a'..'z' || c in 'A'..'Z' || c in '0'..'9' || c == '*' || c == '-' || c == '.' || c == '_') -> sb.append(c)
            else -> for (b in utf8(cp)) sb.append('%').append(HEX[(b.toInt() shr 4) and 0xf]).append(HEX[b.toInt() and 0xf])
        }
    }
    return sb.toString()
}
