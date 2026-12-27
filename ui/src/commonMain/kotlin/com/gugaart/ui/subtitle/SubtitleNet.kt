package com.gugaart.ui.subtitle

import com.gugugaga.core.platformHttpClient
import io.ktor.client.HttpClient
import io.ktor.client.request.forms.FormDataContent
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.prepareGet
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsBytes
import io.ktor.client.statement.bodyAsChannel
import io.ktor.utils.io.readAvailable
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.Parameters
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout








class NetText(val status: Int, val text: String, val contentType: String? = null, val failed: String? = null) {
    val ok: Boolean get() = failed == null && status in 200..299
}

class NetBytes(val status: Int, val bytes: ByteArray, val contentType: String? = null, val failed: String? = null) {
    val ok: Boolean get() = failed == null && status in 200..299
}





class RangeAnswer(val status: Int, val bytes: ByteArray?, val total: Long?, val location: String? = null)

interface SubtitleNet {
    suspend fun getText(url: String, headers: Map<String, String> = emptyMap(), timeoutMs: Long = 20_000): NetText

    suspend fun postForm(url: String, form: List<Pair<String, String>>, timeoutMs: Long = 20_000): NetText

    suspend fun getBytes(url: String, headers: Map<String, String> = emptyMap(), timeoutMs: Long = 20_000): NetBytes

    suspend fun range(url: String, headers: Map<String, String>, span: ByteSpan, timeoutMs: Long = 8_000): RangeAnswer?





    suspend fun getBytesCapped(url: String, maxBytes: Long, timeoutMs: Long): NetBytes {
        val r = getBytes(url, emptyMap(), timeoutMs)
        return if (r.ok && r.bytes.size > maxBytes) NetBytes(r.status, ByteArray(0), r.contentType, failed = "文件过大") else r
    }
}


const val SUBTITLE_USER_AGENT = "gugaart"


class KtorSubtitleNet(
    private val follow: HttpClient = platformHttpClient(),
    private val noFollow: HttpClient = follow.config { followRedirects = false },
) : SubtitleNet {
    override suspend fun getText(url: String, headers: Map<String, String>, timeoutMs: Long): NetText = guard({ NetText(0, "", failed = it) }) {
        withTimeout(timeoutMs) {
            follow.prepareGet(url) {
                header(HttpHeaders.UserAgent, SUBTITLE_USER_AGENT)
                for ((k, v) in headers) header(k, v)
            }.execute { r -> NetText(r.status.value, r.bodyAsText(), r.headers[HttpHeaders.ContentType]?.lowercase()) }
        }
    }

    override suspend fun postForm(url: String, form: List<Pair<String, String>>, timeoutMs: Long): NetText = guard({ NetText(0, "", failed = it) }) {
        withTimeout(timeoutMs) {
            val r = follow.post(url) {
                header(HttpHeaders.UserAgent, SUBTITLE_USER_AGENT)
                setBody(FormDataContent(Parameters.build { for ((k, v) in form) append(k, v) }))
            }
            NetText(r.status.value, r.bodyAsText(), r.headers[HttpHeaders.ContentType]?.lowercase())
        }
    }

    override suspend fun getBytes(url: String, headers: Map<String, String>, timeoutMs: Long): NetBytes = guard({ NetBytes(0, ByteArray(0), failed = it) }) {
        withTimeout(timeoutMs) {
            follow.prepareGet(url) {
                header(HttpHeaders.UserAgent, SUBTITLE_USER_AGENT)
                for ((k, v) in headers) header(k, v)
            }.execute { r ->

                val len = r.headers[HttpHeaders.ContentLength]?.toLongOrNull()
                if (len != null && len > MAX_SUBTITLE_BYTES) NetBytes(r.status.value, ByteArray(0), failed = "文件过大")
                else NetBytes(r.status.value, r.bodyAsBytes(), r.headers[HttpHeaders.ContentType]?.lowercase())
            }
        }
    }

    override suspend fun getBytesCapped(url: String, maxBytes: Long, timeoutMs: Long): NetBytes = guard({ NetBytes(0, ByteArray(0), failed = it) }) {
        withTimeout(timeoutMs) {
            follow.prepareGet(url) { header(HttpHeaders.UserAgent, SUBTITLE_USER_AGENT) }.execute { r ->
                val len = r.headers[HttpHeaders.ContentLength]?.toLongOrNull()
                val ct = r.headers[HttpHeaders.ContentType]?.lowercase()
                if (len != null && len > maxBytes) return@execute NetBytes(r.status.value, ByteArray(0), ct, failed = "文件过大")

                val ch = r.bodyAsChannel()
                val out = ByteArrayOutputBuffer()
                val buf = ByteArray(16 * 1024)
                while (true) {
                    val n = ch.readAvailable(buf, 0, buf.size)
                    if (n < 0) break
                    out.write(buf, n)
                    if (out.size > maxBytes) return@execute NetBytes(r.status.value, ByteArray(0), ct, failed = "文件过大")
                }
                NetBytes(r.status.value, out.toByteArray(), ct)
            }
        }
    }

    override suspend fun range(url: String, headers: Map<String, String>, span: ByteSpan, timeoutMs: Long): RangeAnswer? = try {
        withTimeout(timeoutMs) {
            noFollow.prepareGet(url) {
                for ((k, v) in headers) header(k, v)
                header(HttpHeaders.Range, "bytes=${span.offset}-${span.end - 1}")
            }.execute { r ->
                val status = r.status.value
                val total = contentRangeTotal(r.headers[HttpHeaders.ContentRange])
                when {

                    status == 206 -> {
                        val ch = r.bodyAsChannel()
                        val out = ByteArrayOutputBuffer()
                        val buf = ByteArray(16 * 1024)
                        while (out.size < span.length) {
                            val n = ch.readAvailable(buf, 0, minOf(buf.size, span.length - out.size))
                            if (n < 0) break
                            out.write(buf, n)
                        }
                        RangeAnswer(status, out.toByteArray(), total)
                    }
                    status in 300..399 -> RangeAnswer(status, null, null, r.headers[HttpHeaders.Location])

                    else -> RangeAnswer(status, null, total)
                }
            }
        }
    } catch (e: TimeoutCancellationException) {
        null
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    private suspend fun <T> guard(fail: (String) -> T, block: suspend () -> T): T = try {
        block()
    } catch (e: TimeoutCancellationException) {
        fail("请求超时")
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        fail("无法连接")
    }

    companion object {
        const val MAX_SUBTITLE_BYTES = 16L shl 20
    }
}


private class ByteArrayOutputBuffer {
    private var data = ByteArray(64 * 1024)
    var size = 0
        private set

    fun write(src: ByteArray, n: Int) {
        if (size + n > data.size) data = data.copyOf(maxOf(data.size * 2, size + n))
        src.copyInto(data, size, 0, n)
        size += n
    }

    fun toByteArray(): ByteArray = data.copyOf(size)
}


fun contentRangeTotal(value: String?): Long? {
    val v = value?.trim() ?: return null
    val slash = v.lastIndexOf('/')
    if (slash < 0) return null
    return v.substring(slash + 1).trim().toLongOrNull()?.takeIf { it > 0 }
}
