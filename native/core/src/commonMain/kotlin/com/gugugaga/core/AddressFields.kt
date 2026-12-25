package com.gugugaga.core

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable















@Serializable
enum class Protocol(val scheme: String) {
    @SerialName("http")
    Http("http"),

    @SerialName("https")
    Https("https"),
}

@Serializable
data class AddressParts(
    val protocol: Protocol = Protocol.Http,

    val host: String = "",

    val port: String = "",

    val path: String = "",
)

val EMPTY_PARTS = AddressParts()





val EMBY_PORTS: Map<Protocol, String> = mapOf(Protocol.Http to "8096", Protocol.Https to "8096")


val WEB_PORTS: Map<Protocol, String> = mapOf(Protocol.Http to "80", Protocol.Https to "443")

private val IPV6_BRACKET = Regex("^\\[[0-9a-f:.]+]$", RegexOption.IGNORE_CASE)

fun isIpv4(host: String): Boolean = Regex("^\\d{1,3}(\\.\\d{1,3}){3}$").matches(host)
fun isIpv6(host: String): Boolean = IPV6_BRACKET.matches(host)


fun looksLikeDomain(host: String): Boolean {
    val h = host.lowercase()
    if (h.isEmpty() || isIpv4(h) || isIpv6(h)) return false
    if (h == "localhost" || h.endsWith(".local") || h.endsWith(".lan") || h.endsWith(".home") || h.endsWith(".localdomain")) return false
    return h.contains('.') && h.any { !(it.isDigit() && it.code < 128) && it != '.' }
}


fun defaultPortFor(protocol: Protocol, host: String): String =
    if (looksLikeDomain(host)) WEB_PORTS.getValue(protocol) else EMBY_PORTS.getValue(protocol)

data class ParsedAddressInput(
    val parts: AddressParts,

    val hadScheme: Boolean,

    val strippedCredentials: Boolean,

    val username: String? = null,

    val strippedExtras: Boolean,
)

data class CleanedPath(val path: String, val stripped: Boolean)

private val WEB_TAIL = Regex("/web(/index\\.html)?/?$", RegexOption.IGNORE_CASE)
private val INFO_TAIL = Regex("/System/Info(/Public)?/?$", RegexOption.IGNORE_CASE)


fun cleanPath(raw: String): CleanedPath {
    var p = jsTrim(raw).replace(Regex("/{2,}"), "/")
    var stripped = false
    val before = p
    p = p.replace(WEB_TAIL, "").replace(INFO_TAIL, "")
    if (p != before) stripped = true
    p = p.trimEnd('/')
    if (p.isNotEmpty() && !p.startsWith("/")) p = "/$p"
    return CleanedPath(p, stripped)
}

private fun safeDecode(s: String): String = decodeURIComponentLenient(s)

private val BRACKET_AUTH = Regex("^(\\[[^\\]]*\\])(?::(\\d*))?$")










fun parseAddressInput(input: String, fallback: Protocol = Protocol.Http): ParsedAddressInput? {
    var raw = removeJsWhitespace(foldFullwidthPunctuation(jsTrim(input)))
    if (raw.isEmpty()) return null

    var protocol = fallback
    val scheme = Regex("^([a-z][a-z0-9+.-]*)://", RegexOption.IGNORE_CASE).find(raw)
    val hadScheme = scheme != null
    if (scheme != null) {
        when (scheme.groupValues[1].lowercase()) {
            "http" -> protocol = Protocol.Http
            "https" -> protocol = Protocol.Https
            else -> return null
        }
        raw = raw.substring(scheme.value.length)
    }

    var strippedExtras = false
    val cut = raw.indexOfFirst { it == '?' || it == '#' }
    if (cut >= 0) {
        raw = raw.substring(0, cut)
        strippedExtras = true
    }

    val slash = raw.indexOf('/')
    var authority = if (slash >= 0) raw.substring(0, slash) else raw
    val rawPath = if (slash >= 0) raw.substring(slash) else ""

    var strippedCredentials = false
    var username: String? = null
    val at = authority.lastIndexOf('@')
    if (at >= 0) {
        val userinfo = authority.substring(0, at)
        authority = authority.substring(at + 1)
        strippedCredentials = true
        val name = safeDecode(userinfo.split(':')[0])
        if (name.isNotEmpty()) username = name
    }
    if (authority.isEmpty()) return null

    var host: String
    var port = ""
    val bracket = BRACKET_AUTH.find(authority)
    if (bracket != null) {
        host = bracket.groupValues[1]
        port = bracket.groupValues[2]
    } else if (authority.count { it == ':' } > 1) {
        host = "[$authority]"
    } else {
        val colon = authority.lastIndexOf(':')
        if (colon >= 0) {
            host = authority.substring(0, colon)
            port = authority.substring(colon + 1)
        } else host = authority
    }
    host = host.lowercase()
    if (host.isEmpty() || host == "[]") return null

    val cleaned = cleanPath(rawPath)
    if (cleaned.stripped) strippedExtras = true

    if (!hadScheme && (port == "443" || port == "8920")) protocol = Protocol.Https

    return ParsedAddressInput(AddressParts(protocol, host, port, cleaned.path), hadScheme, strippedCredentials, username, strippedExtras)
}

private fun foldFullwidthPunctuation(s: String): String {
    val sb = StringBuilder(s.length)
    for (c in s) {
        sb.append(
            when (c) {
                '：' -> ':'
                '／' -> '/'
                '。' -> '.'
                '　' -> ' '
                else -> c
            },
        )
    }
    return sb.toString()
}

data class AddressErrors(val host: String? = null, val port: String? = null, val path: String? = null) {
    val isEmpty: Boolean get() = host == null && port == null && path == null
}

private val DNS_LABEL = Regex("^[\\p{L}\\p{N}]([\\p{L}\\p{N}-]{0,61}[\\p{L}\\p{N}])?$")

private fun validIpv4(host: String): Boolean = host.split('.').all { it.toInt() in 0..255 }

private fun validHost(host: String): Boolean {
    if (host.isEmpty()) return false
    if (isIpv6(host)) {
        val inner = host.substring(1, host.length - 1)
        return inner.contains(':') && Regex("^[0-9a-f:.]+$", RegexOption.IGNORE_CASE).matches(inner) && !inner.contains(":::")
    }
    if (host.startsWith("[") || host.endsWith("]")) return false
    if (isIpv4(host)) return validIpv4(host)
    if (Regex("^[\\d.]+$").matches(host)) return false
    if (host.length > 253) return false
    return host.split('.').all { DNS_LABEL.matches(it) }
}

const val MSG_HOST_REQUIRED = "请填写主机地址"
const val MSG_HOST_INVALID = "主机地址格式不正确（不需要填写 http://）"
const val MSG_PORT_INVALID = "端口应为 1–65535 之间的数字"
const val MSG_PATH_INVALID = "路径不能包含空格、? 或 #"
const val MSG_USER_REQUIRED = "请填写用户名"


fun validateAddress(parts: AddressParts): AddressErrors {
    var host: String? = null
    var port: String? = null
    var path: String? = null
    if (jsTrim(parts.host).isEmpty()) host = MSG_HOST_REQUIRED
    else if (!validHost(jsTrim(parts.host))) host = MSG_HOST_INVALID
    val p = jsTrim(parts.port)
    if (p != "") {
        val digitsOnly = p.all { it in '0'..'9' }
        if (!digitsOnly || p.toLongOrNull()?.let { it in 1..65535 } != true) port = MSG_PORT_INVALID
    }
    if (parts.path.any { it == '?' || it == '#' } || Regex("[$JS_WS_CHARS]").containsMatchIn(parts.path)) path = MSG_PATH_INVALID
    return AddressErrors(host, port, path)
}

private const val JS_WS_CHARS = "\\t\\n\\u000B\\f\\r \\u00A0\\u1680\\u2000-\\u200A\\u2028\\u2029\\u202F\\u205F\\u3000\\uFEFF"

fun isValidAddress(parts: AddressParts): Boolean = validateAddress(parts).isEmpty


fun effectivePort(parts: AddressParts): String = jsTrim(parts.port).ifEmpty { defaultPortFor(parts.protocol, parts.host) }





fun assembleUrl(parts: AddressParts): String {
    val host = jsTrim(parts.host)
    if (host.isEmpty()) return ""
    val port = effectivePort(parts)
    val implicit = port == WEB_PORTS.getValue(parts.protocol)
    return "${parts.protocol.scheme}://${host.lowercase()}${if (implicit) "" else ":$port"}${parts.path}"
}


fun previewUrl(parts: AddressParts): String = assembleUrl(parts).ifEmpty { "${parts.protocol.scheme}://" }





fun addressFromBaseUrl(baseUrl: String): AddressParts = parseAddressInput(baseUrl)?.parts ?: EMPTY_PARTS


fun sameParts(a: AddressParts, b: AddressParts): Boolean =
    a.protocol == b.protocol && a.host.lowercase() == b.host.lowercase() && effectivePort(a) == effectivePort(b) && a.path == b.path



data class LineValue(

    val id: String,
    val address: AddressParts,
    val remark: String,
)

data class ServerFormValue(
    val address: AddressParts,
    val remark: String,
    val username: String,

    val password: String,

    val lines: List<LineValue>,
) {
    override fun toString(): String = "ServerFormValue(address=$address, remark=$remark, username=$username, password=${Redact.MASK}, lines=${lines.size})"
}


fun canConnect(address: AddressParts, username: String): Boolean = isValidAddress(address) && jsTrim(username).isNotEmpty()


fun connectBlocker(address: AddressParts, username: String): String? {
    val e = validateAddress(address)
    e.host?.let { return it }
    e.port?.let { return it }
    e.path?.let { return it }
    if (jsTrim(username).isEmpty()) return MSG_USER_REQUIRED
    return null
}


fun usableLines(main: AddressParts, lines: List<LineValue>): List<LineValue> {
    val seen = ArrayList<AddressParts>()
    seen.add(main)
    val out = ArrayList<LineValue>()
    for (line in lines) {
        if (jsTrim(line.address.host).isEmpty() || !isValidAddress(line.address)) continue
        if (seen.any { sameParts(it, line.address) }) continue
        seen.add(line.address)
        out.add(line)
    }
    return out
}



data class HostInputResult(
    val parts: AddressParts,

    val split: Boolean,

    val focusPort: Boolean,

    val strippedCredentials: Boolean,
    val username: String? = null,
)

private val PARTIAL_SCHEME = Regex("^(h|ht|htt|http|https)(:|:/|://)?$", RegexOption.IGNORE_CASE)
private val HOST_BREAKERS = Regex("[:/@?#$JS_WS_CHARS]")







fun applyHostInput(current: AddressParts, text: String): HostInputResult {
    fun plain(host: String) = HostInputResult(current.copy(host = host), split = false, focusPort = false, strippedCredentials = false)
    val t = jsTrim(text)
    if (!HOST_BREAKERS.containsMatchIn(text) || PARTIAL_SCHEME.matches(t) || (t.startsWith("[") && !t.contains(']'))) return plain(text)

    val parsed = parseAddressInput(text, current.protocol) ?: return plain(text)
    val withoutScheme = text.replace(Regex("^[$JS_WS_CHARS]*[a-z][a-z0-9+.-]*://", RegexOption.IGNORE_CASE), "")
    val hadPath = Regex("/.").containsMatchIn(withoutScheme)
    val parts = AddressParts(
        protocol = parsed.parts.protocol,
        host = parsed.parts.host,
        port = parsed.parts.port,

        path = if (parsed.hadScheme || hadPath) parsed.parts.path else current.path,
    )
    val focusPort = !parsed.hadScheme && parsed.parts.port == "" && Regex("^[^/@?#]*:$").matches(t)
    return HostInputResult(parts, split = true, focusPort = focusPort, strippedCredentials = parsed.strippedCredentials, username = parsed.username)
}


fun sanitizePort(text: String): String = text.filter { it in '0'..'9' }.take(5)
