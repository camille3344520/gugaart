package com.gugugaga.core

import io.ktor.client.HttpClient
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.request.url
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpMethod
import io.ktor.http.content.TextContent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.serializer
import kotlin.math.abs
import kotlin.math.floor


expect fun platformHttpClient(): HttpClient






expect fun platformTmdbHttpClient(): HttpClient





val EmbyJson: Json = Json {
    ignoreUnknownKeys = true
    explicitNulls = false
    encodeDefaults = true
    isLenient = true
    coerceInputValues = true
}


fun interface EmbyLogger {
    fun log(line: String)
}






private val BENIGN_HEADERS = setOf("accept", "content-type", "user-agent", "x-emby-authorization", "accept-language", "accept-encoding", "range")

class TransportRequest(
    val url: String,
    val method: String,
    val headers: Map<String, String>,
    val body: String? = null,
    val timeoutMs: Long? = null,
) {

    fun knownSecrets(): List<String> = buildList {

        for ((k, v) in headers) if (v.isNotEmpty() && k.lowercase() !in BENIGN_HEADERS) add(v)
        headers.entries.firstOrNull { it.key.equals("X-Emby-Authorization", true) }?.value?.let { auth ->
            Regex("Token=\"([^\"]*)\"").find(auth)?.groupValues?.get(1)?.takeIf { it.isNotEmpty() }?.let(::add)
        }
        Regex("[?&](?:api_key|X-Emby-Token)=([^&#]*)", RegexOption.IGNORE_CASE).findAll(url).forEach { m ->
            m.groupValues[1].takeIf { it.isNotEmpty() }?.let(::add)
        }

        body?.let { b ->
            Regex("""\"(?:Pw|Password|PasswordMd5|PasswordSha1)\"\s*:\s*\"((?:[^\"\\]|\\.)*)\"""").findAll(b).forEach { m ->
                val raw = m.groupValues[1]
                val value = try { Json.decodeFromString<String>("\"$raw\"") } catch (_: Exception) { raw }
                if (value.isNotEmpty()) add(value)
                if (raw.isNotEmpty() && raw != value) add(raw)
            }
        }
    }


    override fun toString(): String = "TransportRequest($method ${Redact.url(url)} headers=${Redact.headers(headers)})"
}

class TransportResponse(
    val status: Int,

    val headers: Map<String, String>,
    val text: String,

    val url: String,




    val protocol: String? = null,
) {
    override fun toString(): String = "TransportResponse($status ${Redact.url(url)} ${text.length} chars)"
}





fun interface Transport {
    suspend fun execute(req: TransportRequest): TransportResponse
}


class KtorTransport(private val client: HttpClient) : Transport {
    override suspend fun execute(req: TransportRequest): TransportResponse {
        try {
            val response = client.request {
                configure(req)
            }
            val text = response.bodyAsText()
            val headers = LinkedHashMap<String, String>()
            for ((name, values) in response.headers.entries()) headers[name.lowercase()] = values.joinToString(", ")
            return TransportResponse(response.status.value, headers, text, response.call.request.url.toString(), response.version.toString())
        } catch (e: CancellationException) {
            throw e
        } catch (e: EmbyException) {
            throw e
        } catch (e: Throwable) {
            val what = e::class.simpleName ?: "error"
            throw EmbyException(
                EmbyException.Kind.Network,
                "Network error: $what: ${Redact.text(e.message ?: "", req.knownSecrets())}",
                url = req.url,
            )
        }
    }

    private fun HttpRequestBuilder.configure(req: TransportRequest) {
        method = HttpMethod.parse(req.method.uppercase())
        url(req.url)
        var contentType: ContentType? = null
        for ((k, v) in req.headers) {
            if (k.equals("Content-Type", true)) {
                contentType = runCatching { ContentType.parse(v) }.getOrNull()
                continue
            }
            headers.append(k, asciiHeaderValue(v))
        }
        val body = req.body
        if (body != null) setBody(TextContent(body, contentType ?: ContentType.Text.Plain))
    }
}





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

private const val HEX_UPPER = "0123456789ABCDEF"





private const val URI_UNRESERVED = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_.!~*'()"


fun encodeURIComponent(s: String): String {
    var plain = true
    for (c in s) if (URI_UNRESERVED.indexOf(c) < 0) {
        plain = false
        break
    }
    if (plain) return s
    val sb = StringBuilder(s.length + 16)
    for (b in s.encodeToByteArray()) {
        val v = b.toInt() and 0xff
        if (v < 0x80 && URI_UNRESERVED.indexOf(v.toChar()) >= 0) sb.append(v.toChar())
        else {
            sb.append('%')
            sb.append(HEX_UPPER[v shr 4])
            sb.append(HEX_UPPER[v and 0xf])
        }
    }
    return sb.toString()
}


fun decodeURIComponentOrNull(s: String): String? {
    if (s.indexOf('%') < 0) return s
    val out = ArrayList<Byte>(s.length)
    var i = 0
    while (i < s.length) {
        val c = s[i]
        if (c == '%') {
            if (i + 2 >= s.length) return null
            val hi = hexVal(s[i + 1])
            val lo = hexVal(s[i + 2])
            if (hi < 0 || lo < 0) return null
            out.add(((hi shl 4) or lo).toByte())
            i += 3
        } else {
            val n = if (c.isHighSurrogate() && i + 1 < s.length && s[i + 1].isLowSurrogate()) 2 else 1
            for (b in s.substring(i, i + n).encodeToByteArray()) out.add(b)
            i += n
        }
    }
    return try {
        out.toByteArray().decodeToString(throwOnInvalidSequence = true)
    } catch (_: Exception) {
        null
    }
}

fun decodeURIComponentLenient(s: String): String = decodeURIComponentOrNull(s) ?: s

private fun hexVal(c: Char): Int = when (c) {
    in '0'..'9' -> c - '0'
    in 'a'..'f' -> c - 'a' + 10
    in 'A'..'F' -> c - 'A' + 10
    else -> -1
}





fun jsNumberToString(d: Double): String {
    if (d.isNaN()) return "NaN"
    if (d.isInfinite()) return if (d > 0) "Infinity" else "-Infinity"
    if (d == 0.0) return "0"
    if (d == floor(d) && abs(d) < 1e15) return d.toLong().toString()
    val neg = d < 0
    val s = abs(d).toString()
    val (mant, exp) = if (s.contains('E')) s.substringBefore('E') to s.substringAfter('E').toInt() else s to 0
    val intPart = mant.substringBefore('.')
    val frac = if (mant.contains('.')) mant.substringAfter('.') else ""
    var digits = (intPart + frac).trimStart('0')
    val lead = (intPart + frac).length - digits.length

    val n = intPart.length - lead + exp
    digits = digits.trimEnd('0').ifEmpty { "0" }
    val body = when {
        n in 1..21 -> if (digits.length <= n) digits + "0".repeat(n - digits.length) else digits.substring(0, n) + "." + digits.substring(n)
        n in -5..0 -> "0." + "0".repeat(-n) + digits
        else -> {
            val e = n - 1
            val m = if (digits.length == 1) digits else digits[0] + "." + digits.substring(1)
            m + "e" + (if (e >= 0) "+" else "-") + abs(e)
        }
    }
    return if (neg) "-$body" else body
}






typealias QueryParams = Map<String, Any?>

private fun queryValue(v: Any?): String? = when (v) {
    null -> null
    is String -> v
    is Boolean -> if (v) "true" else "false"
    is Double -> jsNumberToString(v)
    is Float -> jsNumberToString(v.toDouble())
    is Enum<*> -> v.name
    else -> v.toString()
}






fun buildQueryString(params: QueryParams?): String {
    if (params == null) return ""
    val parts = ArrayList<String>(params.size)
    for ((k, v) in params) {
        if (v == null) continue
        val value: String = when (v) {
            is Iterable<*> -> {
                val items = v.mapNotNull { queryValue(it) }
                if (items.isEmpty()) continue
                items.joinToString(",") { encodeURIComponent(it) }
            }
            is Array<*> -> {
                val items = v.mapNotNull { queryValue(it) }
                if (items.isEmpty()) continue
                items.joinToString(",") { encodeURIComponent(it) }
            }
            else -> {
                val s = queryValue(v) ?: continue
                if (s.isEmpty()) continue
                encodeURIComponent(s)
            }
        }
        parts.add("${encodeURIComponent(k)}=$value")
    }
    return parts.joinToString("&")
}

fun appendQuery(url: String, params: QueryParams?): String {
    val qs = buildQueryString(params)
    if (qs.isEmpty()) return url
    val hashAt = url.indexOf('#')
    val base = if (hashAt >= 0) url.substring(0, hashAt) else url
    val hash = if (hashAt >= 0) url.substring(hashAt) else ""
    val sep = if (base.contains('?')) (if (base.endsWith("?") || base.endsWith("&")) "" else "&") else "?"
    return "$base$sep$qs$hash"
}

fun joinUrl(base: String, path: String): String {
    val b = base.trimEnd('/')
    val p = if (path.startsWith("/")) path else "/$path"
    return "$b$p"
}


fun seg(s: Any): String = encodeURIComponent(queryValue(s) ?: "")





enum class RetryMode {

    Default,


    Always,


    Never,
}

class RequestOptions(
    val query: QueryParams? = null,

    val jsonBody: JsonElement? = null,

    val textBody: String? = null,
    val timeoutMs: Long? = null,
    val headers: Map<String, String> = emptyMap(),
    val retry: RetryMode = RetryMode.Default,

    val retryPolicy: RetryPolicy? = null,
)


class HttpResult(val text: String, val status: Int, val url: String, internal val secrets: List<String> = emptyList()) {
    override fun toString(): String = "HttpResult($status ${Redact.url(url)} ${text.length} chars)"
}

private const val MAX_BODY_SNIPPET = 500





class EmbyHttp(
    private val transport: Transport,
    val apiBase: String,
    private val headers: () -> Map<String, String>,
    private val timeoutMs: Long = DEFAULT_TIMEOUT_MS,
    private val retry: RetryPolicy = DEFAULT_RETRY,
    private val sleep: Sleep = defaultSleep,
    private val onUnauthorized: ((EmbyException) -> Unit)? = null,
    private val logger: EmbyLogger? = null,
) {
    fun url(path: String, query: QueryParams? = null): String = appendQuery(joinUrl(apiBase, path), query)

    suspend fun request(method: String, path: String, opts: RequestOptions = RequestOptions()): HttpResult =
        execute(method, url(path, opts.query), opts)


    suspend fun requestAbsolute(method: String, absoluteUrl: String, opts: RequestOptions = RequestOptions()): HttpResult =
        execute(method, absoluteUrl, opts)

    suspend inline fun <reified T> get(path: String, opts: RequestOptions = RequestOptions()): T {
        val res = request("GET", path, opts)
        val s = serializer<T>()
        return withContext(Dispatchers.Default) { decode(res, s) }
    }

    suspend inline fun <reified T> post(path: String, opts: RequestOptions = RequestOptions()): T {
        val res = request("POST", path, opts)
        val s = serializer<T>()
        return withContext(Dispatchers.Default) { decode(res, s) }
    }

    suspend inline fun <reified T> delete(path: String, opts: RequestOptions = RequestOptions()): T {
        val res = request("DELETE", path, opts)
        val s = serializer<T>()
        return withContext(Dispatchers.Default) { decode(res, s) }
    }


    suspend fun send(method: String, path: String, opts: RequestOptions = RequestOptions()) {
        request(method, path, opts)
    }

    fun <T> decode(res: HttpResult, ser: KSerializer<T>): T {
        if (res.status == 204 || res.text.isBlank()) {
            throw EmbyException(EmbyException.Kind.Parse, "Empty response from ${Redact.url(res.url)}", status = res.status, url = res.url)
        }
        try {
            return EmbyJson.decodeFromString(ser, res.text)
        } catch (e: SerializationException) {
            throw EmbyException(
                EmbyException.Kind.Parse,
                "Invalid JSON from ${Redact.url(res.url)}: ${e.message?.lineSequence()?.firstOrNull() ?: "decode failed"}",
                status = res.status,
                url = res.url,
                body = Redact.text(res.text.take(MAX_BODY_SNIPPET), res.secrets),
            )
        } catch (e: IllegalArgumentException) {
            throw EmbyException(
                EmbyException.Kind.Parse,
                "Invalid JSON from ${Redact.url(res.url)}: ${e.message?.lineSequence()?.firstOrNull() ?: "decode failed"}",
                status = res.status,
                url = res.url,
                body = Redact.text(res.text.take(MAX_BODY_SNIPPET), res.secrets),
            )
        }
    }

    private fun resolveRetry(method: String, opts: RequestOptions): RetryPolicy {
        if (opts.retry == RetryMode.Never) return NO_RETRY
        val base = opts.retryPolicy ?: retry
        if (opts.retry == RetryMode.Always) return base
        return if (method == "GET") base else NO_RETRY
    }

    private suspend fun execute(method: String, url: String, opts: RequestOptions): HttpResult {
        val reqHeaders = LinkedHashMap<String, String>()
        reqHeaders["Accept"] = "application/json"
        reqHeaders.putAll(headers())
        reqHeaders.putAll(opts.headers)
        var body: String? = null
        if (opts.jsonBody != null) {
            body = opts.jsonBody.toString()
            if (reqHeaders.keys.none { it.equals("content-type", true) }) reqHeaders["Content-Type"] = "application/json"
        } else if (opts.textBody != null) {
            body = opts.textBody
            if (reqHeaders.keys.none { it.equals("content-type", true) }) reqHeaders["Content-Type"] = "text/plain"
        }
        val policy = resolveRetry(method, opts)
        val timeout = opts.timeoutMs ?: timeoutMs
        val shownUrl = Redact.url(url)

        return withRetry(policy, sleep) { attempt ->
            currentCoroutineContext().ensureActive()
            val req = TransportRequest(url, method, reqHeaders, body, timeout)
            val started = monotonicMillis()
            val res: TransportResponse = try {
                withTimeout(timeout) { transport.execute(req) }
            } catch (e: TimeoutCancellationException) {

                currentCoroutineContext().ensureActive()
                throw EmbyException(EmbyException.Kind.Timeout, "Request timed out after ${timeout}ms", url = url)
            } catch (e: CancellationException) {
                throw e
            } catch (e: EmbyException) {
                logger?.log("$method $shownUrl failed (${e.kind}): ${e.message}")
                throw e
            } catch (e: Throwable) {
                val ex = EmbyException(
                    EmbyException.Kind.Network,
                    "Network error: ${e::class.simpleName ?: "error"}: ${Redact.text(e.message ?: "", req.knownSecrets())}",
                    url = url,
                )
                logger?.log("$method $shownUrl failed (${ex.kind}): ${ex.message}")
                throw ex
            }
            val kind = EmbyException.kindForStatus(res.status)
            logger?.log("$method $shownUrl -> ${res.status} (${monotonicMillis() - started} ms)" + if (attempt > 0) " [retry $attempt]" else "")
            if (kind != null) {
                val err = EmbyException(kind, "HTTP ${res.status} for $method $shownUrl", status = res.status, url = url, body = Redact.text(res.text.take(MAX_BODY_SNIPPET), req.knownSecrets()))
                if (kind == EmbyException.Kind.Unauthorized) onUnauthorized?.invoke(err)
                throw err
            }
            HttpResult(res.text, res.status, url, req.knownSecrets())
        }
    }

    companion object {
        const val DEFAULT_TIMEOUT_MS = 15_000L
    }
}

private val monotonicOrigin = kotlin.time.TimeSource.Monotonic.markNow()


internal fun monotonicMillis(): Long = monotonicOrigin.elapsedNow().inWholeMilliseconds
