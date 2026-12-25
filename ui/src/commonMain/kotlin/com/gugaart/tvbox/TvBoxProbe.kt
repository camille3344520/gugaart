package com.gugaart.tvbox

import com.gugugaga.app.net.STRM_DEFAULT_UA
import com.gugugaga.core.platformTmdbHttpClient
import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpRedirect
import io.ktor.client.request.header
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.HttpHeaders
import io.ktor.http.URLParserException
import io.ktor.utils.io.cancel
import io.ktor.utils.io.readAvailable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull






object TvBoxProbe {
    const val TIMEOUT_MS = 3_000L
    private const val HEAD_BYTES = 1024





    enum class Verdict { Media, Dead, Unknown, NoReply, NoData }


    class Reply(val status: Int, val contentType: String?, val head: ByteArray, val cut: Boolean = false)

    fun interface Fetch {
        suspend fun head(url: String, headers: Map<String, String>): Reply
    }

    private val client: HttpClient by lazy { clientFrom(platformTmdbHttpClient()) }


    internal fun clientFrom(base: HttpClient): HttpClient = base.config {
        followRedirects = true
        install(HttpRedirect) {
            checkHttpMethod = false
            allowHttpsDowngrade = true
        }
    }


    internal var fetch: Fetch = Fetch { url, headers -> fetchHead(client, url, headers) }
    internal var timeoutMs: Long = TIMEOUT_MS

    internal fun reset() {
        fetch = Fetch { url, headers -> fetchHead(client, url, headers) }
        timeoutMs = TIMEOUT_MS
    }


    suspend fun check(url: String, headers: Map<String, String>): Verdict = when (val v = look(url, headers)) {
        Verdict.NoReply -> Verdict.Dead
        Verdict.NoData -> Verdict.Media
        else -> v
    }

    suspend fun look(url: String, headers: Map<String, String>): Verdict {
        if (!url.startsWith("http://", ignoreCase = true) && !url.startsWith("https://", ignoreCase = true)) return Verdict.Unknown
        return try {

            withTimeoutOrNull(timeoutMs + 300) { classify(fetch.head(url, headers)) } ?: Verdict.NoReply
        } catch (e: CancellationException) {
            currentCoroutineContext().ensureActive()
            Verdict.NoReply
        } catch (e: Exception) {
            if (engineMayDiffer(e)) Verdict.Unknown else Verdict.Dead
        }
    }

    internal suspend fun fetchHead(client: HttpClient, url: String, headers: Map<String, String>): Reply = withTimeout(timeoutMs) {
        val began = kotlin.time.TimeSource.Monotonic.markNow()
        client.prepareGet(url) {
            for ((k, v) in headers) if (!k.equals(HttpHeaders.Range, ignoreCase = true)) header(k, asciiHeaderValue(v))
            if (headers.keys.none { it.equals(HttpHeaders.UserAgent, ignoreCase = true) }) header(HttpHeaders.UserAgent, STRM_DEFAULT_UA)

            if (!looksLikePlaylist(url)) header(HttpHeaders.Range, "bytes=0-${HEAD_BYTES - 1}")
        }.execute { resp ->
            val channel = resp.bodyAsChannel()
            val buf = ByteArray(HEAD_BYTES)
            var n = 0
            val left = (timeoutMs - began.elapsedNow().inWholeMilliseconds - 50).coerceAtLeast(1)
            val whole = withTimeoutOrNull(left) {
                while (n < buf.size) {
                    val got = channel.readAvailable(buf, n, buf.size - n)
                    if (got < 0) break
                    n += got
                }
                true
            }
            channel.cancel(null)
            Reply(resp.status.value, resp.headers[HttpHeaders.ContentType], buf.copyOf(n), cut = whole == null)
        }
    }

    private fun looksLikePlaylist(url: String) = "m3u8" in url.lowercase()


    internal fun engineMayDiffer(e: Throwable): Boolean {
        var x: Throwable? = e
        var depth = 0
        while (x != null && depth++ < 6) {
            if (x is IllegalArgumentException || x is URLParserException) return true
            val name = x::class.simpleName.orEmpty()
            if (listOf("SSL", "Cert", "TLS", "UnknownService").any { it in name }) return true

            if (APPLE_TLS.containsMatchIn(x.message.orEmpty())) return true
            x = x.cause
        }
        return false
    }


    private val APPLE_TLS = Regex("NSURLErrorDomain Code=-(120[0-6]|1022)\\b")


    internal fun classify(r: Reply): Verdict {

        if (r.status == 405 || r.status == 416 || r.status == 501) return Verdict.Unknown

        if (r.status in 300..399) return Verdict.Unknown
        if (r.status !in 200..299) return Verdict.Dead
        val type = r.contentType.orEmpty().lowercase()
        if (r.head.isEmpty()) {
            val media = type.startsWith("video/") || type.startsWith("audio/") || "mpegurl" in type || "octet-stream" in type
            return if (r.cut && media) Verdict.NoData else Verdict.Dead
        }

        if (r.head.any { b -> b in 0..8 || b in 14..31 && b.toInt() != 27 }) return Verdict.Media
        val text = r.head.decodeToString().trimStart('\uFEFF', ' ', '\t', '\r', '\n')
        if (text.isEmpty()) return Verdict.Dead
        if (text.startsWith("#EXTM3U", ignoreCase = true) || "<MPD" in text) return Verdict.Media

        return Verdict.Dead
    }
}
