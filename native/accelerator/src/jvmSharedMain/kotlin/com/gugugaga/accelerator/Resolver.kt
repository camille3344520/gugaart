package com.gugugaga.accelerator

import kotlinx.coroutines.delay
import okhttp3.Call
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import kotlin.coroutines.cancellation.CancellationException

internal data class ResolvedSource(

    val url: String,

    val redirects: List<String>,

    val acceptsRanges: Boolean,
    val totalBytes: Long? = null,
    val contentType: String? = null,
    val etag: String? = null,
    val lastModified: String? = null,





    val head: ProbeHead? = null,
)


internal class ProbeHead(val response: UpstreamResponse, val call: Call?, val end: Long)

internal class ResolveParams(
    val sourceUrl: String,
    val headers: Map<String, String>,
    val cdnHeaders: Map<String, String>,
    val userAgent: String,
    val maxRedirects: Int,
    val upstream: Upstream,




    val headBytes: Long = 1,
)

private val REDIRECT_STATUS = setOf(301, 302, 303, 307, 308)





internal suspend fun resolveSource(p: ResolveParams): ResolvedSource {
    val start: HttpUrl = p.sourceUrl.toHttpUrlOrNull() ?: throw AccelException(AccelErrorCode.InvalidUrl, "source url must be an absolute http(s) URL")
    var current = start
    val redirects = ArrayList<String>()
    val seen = hashSetOf(current.toString())

    var hop = 0
    while (true) {
        val headers = buildUpstreamHeaders(
            UpstreamHeaderInput(
                url = current.toString(), sourceUrl = p.sourceUrl, headers = p.headers, cdnHeaders = p.cdnHeaders,
                userAgent = p.userAgent, range = "bytes=0-${maxOf(1L, p.headBytes) - 1}",
            ),
        )
        var call: Call? = null
        val res = p.upstream.get(current.toString(), headers) { call = it }
        val status = res.status
        var keep = false
        try {
            if (status in REDIRECT_STATUS) {
                val loc = res.header("location") ?: throw AccelException(AccelErrorCode.BadRedirect, "HTTP $status without Location", status = status)
                if (hop >= p.maxRedirects) throw AccelException(AccelErrorCode.TooManyRedirects, "more than ${p.maxRedirects} redirects", status = status)

                val next = current.resolve(loc) ?: throw AccelException(AccelErrorCode.BadRedirect, "unusable Location", status = status)
                val nextUrl = next.toString()
                if (!seen.add(nextUrl)) throw AccelException(AccelErrorCode.RedirectLoop, "redirect loop", status = status)
                redirects.add(nextUrl)
                current = next
                hop++
                res.drainAndClose()
                continue
            }

            val contentType = res.header("content-type")
            val etag = res.header("etag")
            val lastModified = res.header("last-modified")

            if (status == 206) {
                val cr = parseContentRange(res.header("content-range"))
                if (p.headBytes > 1 && cr != null && cr.start == 0L && cr.total != null && cr.total > 0L && cr.end >= 0L) {

                    keep = true
                    return ResolvedSource(current.toString(), redirects, true, cr.total, contentType, etag, lastModified, ProbeHead(res, call, cr.end))
                }
                res.drainAndClose()
                return if (cr != null && cr.start == 0L && cr.total != null) {
                    ResolvedSource(current.toString(), redirects, true, cr.total, contentType, etag, lastModified)
                } else {

                    ResolvedSource(current.toString(), redirects, false, null, contentType, etag, lastModified)
                }
            }

            if (status == 200) {

                val cl = res.header("content-length")?.toLongOrNull()?.takeIf { it >= 0 }
                res.close()
                return ResolvedSource(current.toString(), redirects, false, cl, contentType, etag, lastModified)
            }

            if (status == 416) {

                val total = parseUnsatisfiedRange(res.header("content-range"))
                res.drainAndClose()
                if (total == 0L) return ResolvedSource(current.toString(), redirects, true, 0L, contentType, etag, lastModified)
            }

            res.drainAndClose()
            throw AccelException(
                AccelErrorCode.BadStatus, "probe answered HTTP $status", status = status,
                retryable = status == 408 || status == 429 || status >= 500,
            )
        } finally {
            if (!keep) res.close()
        }
    }
}


internal suspend fun resolveWithRetry(p: ResolveParams, attempts: Int = 3, rand: () -> Double = Math::random): ResolvedSource {
    var last: AccelException? = null
    for (i in 1..attempts) {
        try {
            return resolveSource(p)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            val err = e.toAccelException()
            last = err
            if (!err.retryable || i == attempts) throw err
            delay(backoffDelay(i, 200, 1500, rand()))
        }
    }
    throw last ?: AccelException(AccelErrorCode.Internal, "resolve failed")
}


internal class FollowedResponse(
    val url: String,

    val redirects: List<String>,
    val response: UpstreamResponse,
    val call: Call?,
)






internal suspend fun openFollowing(p: ResolveParams, firstUrl: String, range: String?): FollowedResponse {
    val start: HttpUrl = firstUrl.toHttpUrlOrNull() ?: throw AccelException(AccelErrorCode.InvalidUrl, "source url must be an absolute http(s) URL")
    var current = start
    val redirects = ArrayList<String>()
    val seen = hashSetOf(current.toString())
    var hop = 0
    while (true) {
        val headers = buildUpstreamHeaders(
            UpstreamHeaderInput(
                url = current.toString(), sourceUrl = p.sourceUrl, headers = p.headers, cdnHeaders = p.cdnHeaders,
                userAgent = p.userAgent, range = range,
            ),
        )
        var call: Call? = null
        val res = p.upstream.get(current.toString(), headers) { call = it }
        val status = res.status
        if (status !in REDIRECT_STATUS) return FollowedResponse(current.toString(), redirects, res, call)
        try {
            val loc = res.header("location") ?: throw AccelException(AccelErrorCode.BadRedirect, "HTTP $status without Location", status = status)
            if (hop >= p.maxRedirects) throw AccelException(AccelErrorCode.TooManyRedirects, "more than ${p.maxRedirects} redirects", status = status)
            val next = current.resolve(loc) ?: throw AccelException(AccelErrorCode.BadRedirect, "unusable Location", status = status)
            val nextUrl = next.toString()
            if (!seen.add(nextUrl)) throw AccelException(AccelErrorCode.RedirectLoop, "redirect loop", status = status)
            redirects.add(nextUrl)
            current = next
            hop++
        } finally {
            res.drainAndClose()
        }
    }
}
