package com.gugugaga.core

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive








@Serializable
data class ServerAddress(val baseUrl: String, val apiPrefix: String = "") {
    val apiBase: String get() = baseUrl.trimEnd('/') + apiPrefix
}

fun apiBaseOf(a: ServerAddress): String = a.baseUrl + a.apiPrefix

fun isSameAddress(a: ServerAddress, b: ServerAddress): Boolean =
    a.baseUrl.lowercase() == b.baseUrl.lowercase() && a.apiPrefix == b.apiPrefix

data class ParsedServerInput(

    val candidates: List<String>,

    val apiPrefixHint: String?,
    val hadScheme: Boolean,
)





private const val JS_WS_CLASS = "\\t\\n\\u000B\\f\\r \\u00A0\\u1680\\u2000-\\u200A\\u2028\\u2029\\u202F\\u205F\\u3000\\uFEFF"
private val JS_WS = Regex("[$JS_WS_CLASS]+")
private val JS_WS_EDGE = Regex("^[$JS_WS_CLASS]+|[$JS_WS_CLASS]+$")

internal fun jsTrim(s: String): String = s.replace(JS_WS_EDGE, "")
internal fun removeJsWhitespace(s: String): String = s.replace(JS_WS, "")

private fun foldFullwidth(s: String): String {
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

private val IPV4_RE = Regex("^\\d{1,3}(\\.\\d{1,3}){3}$")

private fun isIpv4Text(host: String): Boolean = IPV4_RE.matches(host)


fun isLanHost(host: String): Boolean {
    val h = host.lowercase().removePrefix("[").removeSuffix("]")
    if (h == "localhost" || h.endsWith(".local") || h.endsWith(".lan") || h.endsWith(".home")) return true
    if (h.contains(':')) return true
    if (!h.contains('.')) return true
    if (isIpv4Text(h)) {
        val p = h.split('.').map { it.toInt() }
        val a = p[0]
        val b = p[1]
        return a == 10 || a == 127 || (a == 192 && b == 168) || (a == 172 && b in 16..31) || (a == 169 && b == 254)
    }
    return false
}

private val SCHEME_RE = Regex("^([a-z][a-z0-9+.-]*)://", RegexOption.IGNORE_CASE)
private val PATH_WEB_RE = Regex("/web(/index\\.html)?$", RegexOption.IGNORE_CASE)
private val PATH_INFO_RE = Regex("/System/Info(/Public)?$", RegexOption.IGNORE_CASE)
private val PATH_EMBY_RE = Regex("/emby$", RegexOption.IGNORE_CASE)









fun parseServerInput(input: String): ParsedServerInput {
    var raw = removeJsWhitespace(foldFullwidth(jsTrim(input)))
    if (raw.isEmpty()) throw EmbyException(EmbyException.Kind.Config, "Server address is empty")

    val schemeMatch = SCHEME_RE.find(raw)
    val hadScheme = schemeMatch != null
    if (schemeMatch != null) {
        val scheme = schemeMatch.groupValues[1].lowercase()
        if (scheme != "http" && scheme != "https") {
            throw EmbyException(EmbyException.Kind.Config, "Unsupported scheme \"$scheme\" (use http or https)")
        }
    } else {
        raw = "placeholder://$raw"
    }

    val url = WhatwgUrl.parse(raw) ?: throw EmbyException(EmbyException.Kind.Config, "Invalid server address: ${Redact.text(input)}")
    val host = url.hostname
    if (host.isEmpty()) throw EmbyException(EmbyException.Kind.Config, "Invalid server address: ${Redact.text(input)}")


    var path = url.pathname.trimEnd('/')
    path = path.replace(PATH_WEB_RE, "")
    path = path.replace(PATH_INFO_RE, "")
    var apiPrefixHint: String? = null
    if (PATH_EMBY_RE.containsMatchIn(path)) {
        path = path.replace(PATH_EMBY_RE, "")
        apiPrefixHint = "/emby"
    }
    path = path.trimEnd('/')

    val portPart = if (url.port.isNotEmpty()) ":${url.port}" else ""
    val hostPart = if (host.contains(':') && !host.startsWith("[")) "[$host]" else host
    val authority = "$hostPart$portPart"

    val candidates: List<String> = if (hadScheme) {
        listOf("${schemeMatch.groupValues[1].lowercase()}://$authority$path")
    } else {
        val httpsFirst = url.port == "8920" || url.port == "443" || (url.port.isEmpty() && !isLanHost(host))
        val http = "http://$authority$path"
        val https = "https://$authority$path"
        if (httpsFirst) listOf(https, http) else listOf(http, https)
    }
    return ParsedServerInput(candidates, apiPrefixHint, hadScheme)
}


fun normalizeServerUrl(input: String): String = parseServerInput(input).candidates[0]





data class ProbeAttempt(
    val url: String,
    val ok: Boolean,
    val status: Int? = null,
    val error: String? = null,
)

data class ServerProbeResult(
    val address: ServerAddress,
    val info: PublicSystemInfo,
    val latencyMs: Long,
    val attempts: List<ProbeAttempt>,
)


class ServerProbeError(
    message: String,
    val attempts: List<ProbeAttempt>,
    kind: Kind = Kind.Network,
) : EmbyException(kind, message)

private fun looksLikePublicInfo(v: kotlinx.serialization.json.JsonElement?): Boolean {
    val o = (v as? JsonObject) ?: return false
    val id = (o["Id"] as? JsonPrimitive)?.takeIf { it.isString }
    val name = (o["ServerName"] as? JsonPrimitive)?.takeIf { it.isString }
    val version = (o["Version"] as? JsonPrimitive)?.takeIf { it.isString }
    return id != null && (name != null || version != null)
}








suspend fun probeServer(
    input: String,
    transport: Transport,
    timeoutMs: Long = 6000,
    headers: Map<String, String> = emptyMap(),
    now: () -> Long = ::monotonicMillis,
): ServerProbeResult {
    val parsed = parseServerInput(input)
    val attempts = ArrayList<ProbeAttempt>()
    val prefixes = if (parsed.apiPrefixHint == "") listOf("", "/emby") else listOf("/emby", "")

    for (base in parsed.candidates) {
        val started = now()
        val results = coroutineScope {
            prefixes.map { prefix ->
                async {
                    val url = joinUrl("$base$prefix", "/System/Info/Public")
                    var attempt: ProbeAttempt
                    var hit: Pair<String, PublicSystemInfo>? = null

                    val cached = PublicInfoCache.get(url)
                    if (cached != null) {
                        hit = prefix to cached
                        attempt = ProbeAttempt(url, true, 200)
                    } else try {
                        val res = EmbyHttp(transport, "$base$prefix", { headers }, timeoutMs, NO_RETRY)
                            .request("GET", "/System/Info/Public")
                        val json = try {
                            Json.parseToJsonElement(res.text)
                        } catch (_: Exception) {
                            null
                        }
                        attempt = if (res.status != 200) {
                            ProbeAttempt(url, false, res.status, "HTTP ${res.status}")
                        } else if (json == null) {
                            ProbeAttempt(url, false, res.status, "not JSON")
                        } else if (!looksLikePublicInfo(json)) {
                            ProbeAttempt(url, false, res.status, "not an Emby server")
                        } else {
                            hit = prefix to EmbyJson.decodeFromJsonElement(PublicSystemInfo.serializer(), json)
                            ProbeAttempt(url, true, res.status)
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: EmbyException) {
                        attempt = when {
                            e.status != null -> ProbeAttempt(url, false, e.status, "HTTP ${e.status}")
                            else -> ProbeAttempt(url, false, null, e.message ?: e.kind.name)
                        }
                    }
                    if (cached == null) hit?.second?.let { PublicInfoCache.put(url, it) }
                    attempt to hit
                }
            }.awaitAll()
        }

        for ((attempt, _) in results) attempts.add(attempt)
        val hit = results.firstNotNullOfOrNull { it.second }
        if (hit != null) {
            return ServerProbeResult(ServerAddress(base, hit.first), hit.second, now() - started, attempts.toList())
        }
    }
    val sawResponse = attempts.any { it.status != null }
    val allTimeouts = attempts.isNotEmpty() && attempts.all { Regex("timed out", RegexOption.IGNORE_CASE).containsMatchIn(it.error ?: "") }
    throw ServerProbeError(
        if (sawResponse) {
            "Reached \"${Redact.text(input)}\" but it does not look like an Emby server"
        } else {
            "Cannot reach \"${Redact.text(input)}\" (${attempts.mapNotNull { it.error }.firstOrNull() ?: "no response"})"
        },
        attempts.toList(),
        if (sawResponse) EmbyException.Kind.Parse else if (allTimeouts) EmbyException.Kind.Timeout else EmbyException.Kind.Network,
    )
}












internal class WhatwgUrl(val scheme: String, val hostname: String, val port: String, val pathname: String) {
    companion object {
        fun parse(raw: String): WhatwgUrl? {
            val m = SCHEME_RE.find(raw) ?: return null
            val scheme = m.groupValues[1].lowercase()
            val special = scheme == "http" || scheme == "https"
            var rest = raw.substring(m.value.length)
            if (special) rest = rest.trimStart('/', '\\')

            var end = rest.length
            for (i in rest.indices) {
                val c = rest[i]
                if (c == '/' || c == '?' || c == '#' || (special && c == '\\')) {
                    end = i
                    break
                }
            }
            var authority = rest.substring(0, end)
            val after = rest.substring(end)

            val at = authority.lastIndexOf('@')
            if (at >= 0) authority = authority.substring(at + 1)


            val hostText: String
            var portText = ""
            if (authority.startsWith("[")) {
                val close = authority.indexOf(']')
                if (close < 0) return null
                hostText = authority.substring(0, close + 1)
                val tail = authority.substring(close + 1)
                if (tail.isNotEmpty()) {
                    if (!tail.startsWith(":")) return null
                    portText = tail.substring(1)
                }
            } else {
                val colon = authority.indexOf(':')
                if (colon >= 0) {
                    hostText = authority.substring(0, colon)
                    portText = authority.substring(colon + 1)
                } else {
                    hostText = authority
                }
            }

            var port = ""
            if (portText.isNotEmpty()) {
                if (!portText.all { it in '0'..'9' }) return null
                val n = portText.trimStart('0').ifEmpty { "0" }
                if (n.length > 5 || n.toInt() > 65535) return null
                port = n
            }
            if (special && ((scheme == "http" && port == "80") || (scheme == "https" && port == "443"))) port = ""

            val hostname: String = if (hostText.startsWith("[")) {
                if (!hostText.endsWith("]")) return null
                "[" + (parseIpv6(hostText.substring(1, hostText.length - 1)) ?: return null) + "]"
            } else if (special) {
                parseSpecialHost(hostText) ?: return null
            } else {
                parseOpaqueHost(hostText) ?: return null
            }


            var pathText = after
            val cut = pathText.indexOfFirst { it == '?' || it == '#' }
            if (cut >= 0) pathText = pathText.substring(0, cut)
            if (special) pathText = pathText.replace('\\', '/')
            val pathname = if (pathText.isEmpty()) {
                if (special) "/" else ""
            } else {
                normalizePath(pathText)
            }
            return WhatwgUrl(scheme, hostname, port, pathname)
        }

        private fun isDoubleDot(s: String): Boolean = when (s.lowercase()) {
            "..", ".%2e", "%2e.", "%2e%2e" -> true
            else -> false
        }

        private fun isSingleDot(s: String): Boolean = s == "." || s.lowercase() == "%2e"

        private fun normalizePath(path: String): String {
            val segs = path.substring(1).split('/')
            val out = ArrayList<String>()
            for ((i, s) in segs.withIndex()) {
                val last = i == segs.lastIndex
                when {
                    isDoubleDot(s) -> {
                        if (out.isNotEmpty()) out.removeAt(out.lastIndex)
                        if (last) out.add("")
                    }
                    isSingleDot(s) -> if (last) out.add("")
                    else -> out.add(percentEncode(s, PATH_ENCODE))
                }
            }
            return "/" + out.joinToString("/")
        }


        private const val PATH_ENCODE = " \"#<>?`{}"
        private const val NO_EXTRA = ""

        private fun percentEncode(s: String, extra: String): String {
            var needs = false
            for (c in s) if (c.code < 0x21 || c.code > 0x7e || extra.indexOf(c) >= 0) {
                needs = true
                break
            }
            if (!needs) return s
            val sb = StringBuilder()
            var i = 0
            while (i < s.length) {
                val c = s[i]
                if (c.code in 0x21..0x7e && extra.indexOf(c) < 0) {
                    sb.append(c)
                    i++
                } else {
                    val n = if (c.isHighSurrogate() && i + 1 < s.length && s[i + 1].isLowSurrogate()) 2 else 1
                    for (b in s.substring(i, i + n).encodeToByteArray()) {
                        sb.append('%')
                        sb.append("0123456789ABCDEF"[(b.toInt() shr 4) and 0xf])
                        sb.append("0123456789ABCDEF"[b.toInt() and 0xf])
                    }
                    i += n
                }
            }
            return sb.toString()
        }

        private const val FORBIDDEN_HOST = "\u0000\t\n\r #/:<>?@[\\]^|"

        private fun parseOpaqueHost(input: String): String? {
            for (c in input) if (FORBIDDEN_HOST.indexOf(c) >= 0) return null
            return percentEncode(input, NO_EXTRA)
        }

        private fun parseSpecialHost(input: String): String? {
            val decoded = percentDecodeUtf8(input)
            val ascii = domainToAscii(decoded) ?: return null
            if (ascii.isEmpty()) return null
            for (c in ascii) {
                if (c.code <= 0x1f || c == ' ' || c == '#' || c == '/' || c == ':' || c == '<' || c == '>' || c == '?' || c == '@' ||
                    c == '[' || c == '\\' || c == ']' || c == '^' || c == '|' || c == '%' || c.code == 0x7f
                ) return null
            }
            if (endsInANumber(ascii)) return parseIpv4(ascii)
            return ascii
        }

        private fun percentDecodeUtf8(s: String): String {
            if (s.indexOf('%') < 0) return s
            val bytes = ArrayList<Byte>()
            var i = 0
            while (i < s.length) {
                val c = s[i]
                if (c == '%' && i + 2 < s.length && hexDigit(s[i + 1]) >= 0 && hexDigit(s[i + 2]) >= 0) {
                    bytes.add(((hexDigit(s[i + 1]) shl 4) or hexDigit(s[i + 2])).toByte())
                    i += 3
                } else {
                    val n = if (c.isHighSurrogate() && i + 1 < s.length && s[i + 1].isLowSurrogate()) 2 else 1
                    for (b in s.substring(i, i + n).encodeToByteArray()) bytes.add(b)
                    i += n
                }
            }
            return bytes.toByteArray().decodeToString()
        }

        private fun hexDigit(c: Char): Int = when (c) {
            in '0'..'9' -> c - '0'
            in 'a'..'f' -> c - 'a' + 10
            in 'A'..'F' -> c - 'A' + 10
            else -> -1
        }


        private fun domainToAscii(domain: String): String? {
            val lower = domain.lowercase()
            if (lower.all { it.code < 0x80 }) return lower
            val labels = lower.split('.', '。', '．', '｡')
            val out = ArrayList<String>(labels.size)
            for (label in labels) {
                if (label.all { it.code < 0x80 }) out.add(label)
                else out.add("xn--" + (punycodeEncode(label) ?: return null))
            }
            return out.joinToString(".")
        }



        private fun parseIpv4Number(input: String): Long? {
            if (input.isEmpty()) return null
            var s = input
            var radix = 10
            if (s.length >= 2 && (s.startsWith("0x") || s.startsWith("0X"))) {
                s = s.substring(2)
                radix = 16
            } else if (s.length >= 2 && s.startsWith("0")) {
                s = s.substring(1)
                radix = 8
            }
            if (s.isEmpty()) return 0
            var v = 0L
            for (c in s) {
                val d = hexDigit(c)
                if (d < 0 || d >= radix) return null
                v = v * radix + d
                if (v > 0xFFFFFFFFFFL) v = 0xFFFFFFFFFFL
            }
            return v
        }

        private fun endsInANumber(host: String): Boolean {
            val parts = host.split('.').toMutableList()
            if (parts.last().isEmpty()) {
                if (parts.size == 1) return false
                parts.removeAt(parts.lastIndex)
            }
            val last = parts.last()
            if (last.isNotEmpty() && last.all { it in '0'..'9' }) return true
            return parseIpv4Number(last) != null
        }

        private fun parseIpv4(host: String): String? {
            val parts = host.split('.').toMutableList()
            if (parts.last().isEmpty() && parts.size > 1) parts.removeAt(parts.lastIndex)
            if (parts.size > 4) return null
            val numbers = ArrayList<Long>()
            for (p in parts) numbers.add(parseIpv4Number(p) ?: return null)
            for (i in 0 until numbers.size - 1) if (numbers[i] > 255) return null
            var limit = 1L
            repeat(5 - numbers.size) { limit *= 256 }
            if (numbers.last() >= limit) return null
            var ipv4 = numbers.last()
            for (i in 0 until numbers.size - 1) {
                var m = 1L
                repeat(3 - i) { m *= 256 }
                ipv4 += numbers[i] * m
            }
            return "${(ipv4 shr 24) and 0xff}.${(ipv4 shr 16) and 0xff}.${(ipv4 shr 8) and 0xff}.${ipv4 and 0xff}"
        }




        fun parseIpv6(input: String): String? {
            val address = IntArray(8)
            var pieceIndex = 0
            var compress = -1
            var p = 0
            val n = input.length
            if (n == 0) return null
            if (input[p] == ':') {
                if (p + 1 >= n || input[p + 1] != ':') return null
                p += 2
                pieceIndex++
                compress = pieceIndex
            }
            while (p < n) {
                if (pieceIndex == 8) return null
                if (input[p] == ':') {
                    if (compress != -1) return null
                    p++
                    pieceIndex++
                    compress = pieceIndex
                    continue
                }
                var value = 0
                var length = 0
                while (length < 4 && p < n && hexDigit(input[p]) >= 0) {
                    value = value * 16 + hexDigit(input[p])
                    p++
                    length++
                }
                if (p < n && input[p] == '.') {
                    if (length == 0) return null
                    p -= length
                    if (pieceIndex > 6) return null
                    var numbersSeen = 0
                    while (p < n) {
                        var ipv4Piece = -1
                        if (numbersSeen > 0) {
                            if (input[p] == '.' && numbersSeen < 4) p++ else return null
                        }
                        if (p >= n || input[p] !in '0'..'9') return null
                        while (p < n && input[p] in '0'..'9') {
                            val d = input[p] - '0'
                            ipv4Piece = if (ipv4Piece == -1) d else if (ipv4Piece == 0) return null else ipv4Piece * 10 + d
                            if (ipv4Piece > 255) return null
                            p++
                        }
                        address[pieceIndex] = address[pieceIndex] * 0x100 + ipv4Piece
                        numbersSeen++
                        if (numbersSeen == 2 || numbersSeen == 4) pieceIndex++
                    }
                    if (numbersSeen != 4) return null
                    break
                } else if (p < n && input[p] == ':') {
                    p++
                    if (p >= n) return null
                } else if (p < n) {
                    return null
                }
                address[pieceIndex] = value
                pieceIndex++
            }
            if (compress != -1) {
                var swaps = pieceIndex - compress
                pieceIndex = 7
                while (pieceIndex != 0 && swaps > 0) {
                    val t = address[compress + swaps - 1]
                    address[compress + swaps - 1] = address[pieceIndex]
                    address[pieceIndex] = t
                    pieceIndex--
                    swaps--
                }
            } else if (pieceIndex != 8) return null


            var bestStart = -1
            var bestLen = 0
            var i = 0
            while (i < 8) {
                if (address[i] == 0) {
                    var j = i
                    while (j < 8 && address[j] == 0) j++
                    if (j - i > bestLen) {
                        bestLen = j - i
                        bestStart = i
                    }
                    i = j
                } else i++
            }
            if (bestLen < 2) bestStart = -1
            val sb = StringBuilder()
            var ignore0 = false
            for (k in 0 until 8) {
                if (ignore0 && address[k] == 0) continue
                if (ignore0) ignore0 = false
                if (bestStart == k) {
                    sb.append(if (k == 0) "::" else ":")
                    ignore0 = true
                    continue
                }
                sb.append(address[k].toString(16))
                if (k != 7) sb.append(':')
            }
            return sb.toString()
        }



        private fun adapt(delta0: Int, numPoints: Int, first: Boolean): Int {
            var delta = if (first) delta0 / 700 else delta0 / 2
            delta += delta / numPoints
            var k = 0
            while (delta > ((36 - 1) * 26) / 2) {
                delta /= 36 - 1
                k += 36
            }
            return k + (36 - 1 + 1) * delta / (delta + 38)
        }

        private fun pyDigit(d: Int): Char = if (d < 26) 'a' + d else '0' + (d - 26)

        private fun codePoints(s: String): IntArray {
            val out = ArrayList<Int>(s.length)
            var i = 0
            while (i < s.length) {
                val c = s[i]
                if (c.isHighSurrogate() && i + 1 < s.length && s[i + 1].isLowSurrogate()) {
                    out.add(((c.code - 0xD800) shl 10) + (s[i + 1].code - 0xDC00) + 0x10000)
                    i += 2
                } else {
                    out.add(c.code)
                    i++
                }
            }
            return out.toIntArray()
        }

        private fun punycodeEncode(input: String): String? {
            val cps = codePoints(input)
            val output = StringBuilder()
            var n = 128
            var delta = 0
            var bias = 72
            for (c in cps) if (c < 128) output.append(c.toChar())
            val b = output.length
            var h = b
            if (b > 0) output.append('-')
            while (h < cps.size) {
                var m = Int.MAX_VALUE
                for (c in cps) if (c >= n && c < m) m = c
                if (m == Int.MAX_VALUE) return null
                delta += (m - n) * (h + 1)
                n = m
                for (c in cps) {
                    if (c < n) delta++
                    if (c == n) {
                        var q = delta
                        var k = 36
                        while (true) {
                            val t = if (k <= bias) 1 else if (k >= bias + 26) 26 else k - bias
                            if (q < t) break
                            output.append(pyDigit(t + (q - t) % (36 - t)))
                            q = (q - t) / (36 - t)
                            k += 36
                        }
                        output.append(pyDigit(q))
                        bias = adapt(delta, h + 1, h == b)
                        delta = 0
                        h++
                    }
                }
                delta++
                n++
            }
            return output.toString()
        }
    }
}

