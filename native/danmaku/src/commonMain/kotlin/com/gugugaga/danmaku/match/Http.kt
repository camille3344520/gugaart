package com.gugugaga.danmaku.match

import com.gugugaga.core.Transport
import com.gugugaga.core.TransportRequest
import com.gugugaga.core.TransportResponse
import com.gugugaga.danmaku.currentTimeMillis
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlin.random.Random
import kotlin.time.TimeSource








class HttpError(
    message: String,
    val status: Int,

    val url: String,
    val body: String? = null,

    val retryAfterMs: Long? = null,
) : Exception(message)

class NetworkError(message: String, val url: String) : Exception(message)

class TimeoutError(message: String, val url: String) : Exception(message)







class CommentTimeoutError(message: String, val url: String) : Exception(message)


const val DANMAKU_SLOW_COMMENT_MESSAGE = "弹幕服务器响应太慢（超过 45 秒）"


const val DANMAKU_COMMENT_TIMEOUT_MS = 45_000L

class UnsupportedError(message: String) : Exception(message)





class DanmakuUnavailableError : Exception("弹幕服务器暂时取不到这一集的弹幕（上游 503 / 被限流 429），稍后再试")


class Limiter(
    maxConcurrent: Int = 4,
    private val minIntervalMs: Long = 0,
    private val now: () -> Long = monotonicMs(),
    private val sleep: suspend (Long) -> Unit = { delay(it) },
) {
    private val permits = Semaphore(maxOf(1, maxConcurrent))
    private val gate = Mutex()
    private var lastStart = 0L

    suspend fun <T> run(task: suspend () -> T): T {
        permits.acquire()
        try {
            val wait = gate.withLock {
                val t = now()
                val w = maxOf(0L, lastStart + minIntervalMs - t)
                lastStart = t + w
                w
            }
            if (wait > 0) sleep(wait)
            return task()
        } finally {
            permits.release()
        }
    }
}

private fun monotonicMs(): () -> Long {
    val origin = TimeSource.Monotonic.markNow()
    return { origin.elapsedNow().inWholeMilliseconds }
}

class RequestOptions(
    val method: String = "GET",
    val headers: Map<String, String> = emptyMap(),
    val body: String? = null,

    val timeoutMs: Long? = null,

    val retries: Int? = null,

    val okStatuses: Set<Int> = emptySet(),
)

class MatchHttp(
    private val transport: Transport,
    private val timeoutMs: Long = 20_000,
    private val retries: Int = 2,
    private val retryBaseMs: Long = 400,

    private val rateLimitBackoffMs: Long = 2000,
    private val limiter: Limiter = Limiter(),

    secrets: List<String> = emptyList(),

    private val redactUrl: ((String) -> String)? = null,
    private val sleep: suspend (Long) -> Unit = { delay(it) },





    private val userAgent: String? = null,

    private val diag: ((String) -> Unit)? = null,
) {
    private val secrets: List<String> = secrets.filter { it.length >= 4 }


    fun scrub(text: String): String {
        var out = text
        for (s in secrets) out = out.split(s).joinToString("***")
        return out
    }

    fun displayUrl(url: String): String = scrub(redactUrl?.invoke(url) ?: url)

    suspend fun request(url: String, opts: RequestOptions = RequestOptions()): TransportResponse {
        val retries = opts.retries ?: this.retries
        val display = displayUrl(url)
        var lastErr: Throwable? = null
        for (attempt in 0..retries) {
            try {
                val res = limiter.run { once(url, opts, display) }
                if (res.status in 200..299 || res.status in opts.okStatuses) return res

                diag?.invoke(responseDiagnostic(res, ::scrub))
                val retryAfterMs = parseRetryAfterMs(headerOf(res.headers, "retry-after"))
                val retryable = res.status == 429 || res.status >= 500
                if (!retryable || attempt == retries) {
                    throw HttpError("HTTP ${res.status} for $display", res.status, display, scrub(res.text).take(300), retryAfterMs)
                }
                val fallback = if (res.status == 429) maxOf(backoff(attempt), rateLimitBackoffMs * (1L shl attempt)) else backoff(attempt)
                sleep(retryAfterMs?.coerceAtMost(MAX_RETRY_AFTER_MS) ?: fallback)
                lastErr = HttpError("HTTP ${res.status} for $display", res.status, display, retryAfterMs = retryAfterMs)
            } catch (e: HttpError) {
                throw e
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastErr = e
                if (attempt == retries) break
                sleep(backoff(attempt))
            }
        }
        val err = lastErr
        if (err is TimeoutError || err is HttpError) throw err
        throw NetworkError("Network error for $display: ${scrub(err?.message ?: err.toString())}", display)
    }

    suspend fun json(url: String, opts: RequestOptions = RequestOptions()): JsonElement {
        val res = request(url, opts)
        return try {
            Json.parseToJsonElement(res.text)
        } catch (_: Exception) {
            val d = displayUrl(url)
            throw HttpError("Invalid JSON from $d", res.status, d, scrub(res.text).take(200))
        }
    }

    private fun backoff(attempt: Int): Long = retryBaseMs * (1L shl attempt) + Random.nextInt(100)

    private suspend fun once(url: String, opts: RequestOptions, display: String): TransportResponse {
        val t = opts.timeoutMs ?: timeoutMs
        try {
            return withTimeout(t) { transport.execute(TransportRequest(url, opts.method, withUserAgent(opts.headers), opts.body, t)) }
        } catch (e: TimeoutCancellationException) {

            throw TimeoutError("Timeout after ${t}ms for $display", display)
        }
    }





    internal fun withUserAgent(headers: Map<String, String>): Map<String, String> {
        val ua = userAgent?.takeIf { it.isNotBlank() } ?: return headers
        if (headers.keys.any { it.equals("user-agent", ignoreCase = true) }) return headers
        val out = LinkedHashMap<String, String>(headers.size + 1)
        out["User-Agent"] = ua
        out.putAll(headers)
        return out
    }
}


internal const val MAX_RETRY_AFTER_MS = 15_000L


internal fun headerOf(headers: Map<String, String>, name: String): String? =
    headers[name] ?: headers.entries.firstOrNull { it.key.equals(name, ignoreCase = true) }?.value

private val MONTHS = listOf("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec")


private val RFC_DATE = Regex("""(?:[A-Za-z]{3,},?\s+)?(\d{1,2})[ -]([A-Za-z]{3})[ -](\d{2,4})\s+(\d{1,2}):(\d{2}):(\d{2})""")


private val ASCTIME_DATE = Regex("""[A-Za-z]{3}\s+([A-Za-z]{3})\s+(\d{1,2})\s+(\d{1,2}):(\d{2}):(\d{2})\s+(\d{4})""")





internal fun parseRetryAfterMs(value: String?, nowMs: Long = currentTimeMillis()): Long? {
    val raw = value?.trim().orEmpty()
    if (raw.isEmpty()) return null
    raw.toDoubleOrNull()?.let { seconds ->
        if (!seconds.isFinite() || seconds < 0) return 0
        return (seconds * 1000).toLong()
    }
    RFC_DATE.find(raw)?.let { m ->
        val day = m.groupValues[1].toIntOrNull() ?: return null
        val month = MONTHS.indexOf(m.groupValues[2].lowercase()) + 1
        if (month == 0) return null
        var year = m.groupValues[3].toIntOrNull() ?: return null

        if (year < 100) year += if (year >= 70) 1900 else 2000
        val at = epochMs(year, month, day, m.groupValues[4].toIntOrNull() ?: return null, m.groupValues[5].toIntOrNull() ?: return null, m.groupValues[6].toIntOrNull() ?: return null)
        return maxOf(0L, at - nowMs)
    }
    ASCTIME_DATE.find(raw)?.let { m ->
        val month = MONTHS.indexOf(m.groupValues[1].lowercase()) + 1
        if (month == 0) return null
        val at = epochMs(
            m.groupValues[6].toIntOrNull() ?: return null,
            month,
            m.groupValues[2].toIntOrNull() ?: return null,
            m.groupValues[3].toIntOrNull() ?: return null,
            m.groupValues[4].toIntOrNull() ?: return null,
            m.groupValues[5].toIntOrNull() ?: return null,
        )
        return maxOf(0L, at - nowMs)
    }
    return null
}

private fun epochMs(year: Int, month: Int, day: Int, hour: Int, minute: Int, second: Int): Long =
    daysFromCivil(year, month, day) * 86_400_000L + hour * 3_600_000L + minute * 60_000L + second * 1000L


private fun daysFromCivil(year: Int, month: Int, day: Int): Long {
    val y = if (month <= 2) year - 1 else year
    val era = (if (y >= 0) y else y - 399) / 400
    val yearOfEra = y - era * 400
    val dayOfYear = (153 * (if (month > 2) month - 3 else month + 9) + 2) / 5 + day - 1
    val dayOfEra = yearOfEra * 365 + yearOfEra / 4 - yearOfEra / 100 + dayOfYear
    return era * 146097L + dayOfEra - 719468L
}
