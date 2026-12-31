package com.gugaart.ui.download

import io.ktor.client.HttpClient
import io.ktor.client.request.header
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.HttpHeaders
import io.ktor.http.contentLength
import io.ktor.utils.io.readAvailable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull








class DownloadRequest(val url: String, val headers: Map<String, String>) {
    override fun toString(): String = "DownloadRequest(headers=${headers.keys})"
}


class DownloadResponse(
    val status: Int,
    val contentLength: Long?,
    val contentRange: String?,
    val read: suspend (ByteArray) -> Int,
)

interface DownloadTransport {

    suspend fun <T> open(url: String, headers: Map<String, String>, from: Long, use: suspend (DownloadResponse) -> T): T
}


class KtorDownloadTransport(private val client: HttpClient) : DownloadTransport {
    override suspend fun <T> open(url: String, headers: Map<String, String>, from: Long, use: suspend (DownloadResponse) -> T): T =
        client.prepareGet(url) {
            headers.forEach { (k, v) -> header(k, v) }
            if (from > 0) header(HttpHeaders.Range, "bytes=$from-")
        }.execute { resp ->
            val channel = resp.bodyAsChannel()
            use(
                DownloadResponse(resp.status.value, resp.contentLength(), resp.headers[HttpHeaders.ContentRange]) { buf ->
                    val n = channel.readAvailable(buf, 0, buf.size)
                    if (n <= 0 && channel.isClosedForRead) -1 else n.coerceAtLeast(0)
                },
            )
        }
}


sealed interface Opened {

    data class Append(val total: Long?) : Opened


    data class Restart(val total: Long?) : Opened


    data object Complete : Opened


    data class Refused(val status: Int, val retriable: Boolean) : Opened
}


fun parseContentRange(v: String?): Triple<Long, Long, Long?>? {
    val m = Regex("""^\s*bytes\s+(\d+)-(\d+)/(\d+|\*)\s*$""", RegexOption.IGNORE_CASE).find(v ?: return null) ?: return null
    val start = m.groupValues[1].toLongOrNull() ?: return null
    val end = m.groupValues[2].toLongOrNull() ?: return null
    if (end < start) return null
    return Triple(start, end, m.groupValues[3].toLongOrNull())
}


fun decideOpen(status: Int, have: Long, contentLength: Long?, contentRange: String?): Opened = when {
    status == 206 -> {
        val r = parseContentRange(contentRange)
        when {
            r == null -> if (have == 0L) Opened.Restart(contentLength) else Opened.Refused(status, retriable = true)
            r.first == have -> Opened.Append(r.third ?: contentLength?.let { have + it })
            r.first == 0L -> Opened.Restart(r.third ?: contentLength)
            else -> Opened.Refused(status, retriable = true)
        }
    }
    status in 200..299 -> Opened.Restart(contentLength?.takeIf { it >= 0 })
    status == 416 -> if (have > 0) Opened.Complete else Opened.Refused(status, retriable = false)
    status == 408 || status == 429 || status >= 500 -> Opened.Refused(status, retriable = true)
    else -> Opened.Refused(status, retriable = false)
}


fun refusalReason(status: Int): String = when (status) {
    401 -> "登录已失效"
    403 -> "没有下载权限"
    404, 410 -> "服务器文件不存在"
    else -> "服务器拒绝（$status）"
}


sealed interface TransferResult {
    data class Done(val total: Long) : TransferResult
    data class Failed(val reason: String, val status: Int? = null) : TransferResult
}


fun retryDelayMs(failures: Int): Long = 2_000L shl (failures - 1).coerceIn(0, 4)


const val PROGRESS_RESETS_RETRIES = 1L shl 20

private sealed interface Attempt {
    data object Complete : Attempt
    data class Retry(val reason: String, val progressed: Boolean) : Attempt
    data class Fatal(val reason: String, val status: Int?) : Attempt
}





suspend fun runTransfer(
    transport: DownloadTransport,
    storage: DownloadStorage,
    part: String,
    finalName: String,
    knownTotal: Long,
    request: suspend () -> DownloadRequest,
    onProgress: (done: Long, total: Long) -> Unit,
    retries: Int = 3,
    stallMs: Long = 30_000,
    sleep: suspend (Long) -> Unit = { delay(it) },
    onRestart: () -> Unit = {},
): TransferResult {
    var total = knownTotal.coerceAtLeast(0)
    var failures = 0
    while (true) {
        val have = storage.length(part).coerceAtLeast(0)
        if (total > 0 && have > total) storage.delete(part)
        val attempt: Attempt = try {
            val req = request()
            val start = storage.length(part).coerceAtLeast(0)
            transport.open(req.url, req.headers, start) { r ->

                if (start > 0 && decideOpen(r.status, start, r.contentLength, r.contentRange) is Opened.Restart) onRestart()
                attemptBody(r, storage, part, start, total, stallMs, onProgress) { total = it }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Attempt.Retry("网络中断", progressed = false)
        }
        when (attempt) {
            Attempt.Complete -> return if (storage.rename(part, finalName)) TransferResult.Done(total) else TransferResult.Failed("保存失败")
            is Attempt.Fatal -> return TransferResult.Failed(attempt.reason, attempt.status)
            is Attempt.Retry -> {
                failures = if (attempt.progressed) 0 else failures + 1
                if (failures > retries) return TransferResult.Failed(attempt.reason)
                sleep(retryDelayMs(failures.coerceAtLeast(1)))
            }
        }
    }
}


private const val SUBTITLE_MAX_BYTES = 8 * 1024 * 1024


suspend fun fetchSubtitle(transport: DownloadTransport, storage: DownloadStorage, url: String, name: String, stallMs: Long = 20_000): Boolean {
    val part = partNameOf(name)
    val ok = try {
        transport.open(url, emptyMap(), 0) { r ->
            if (r.status !in 200..299) return@open false
            val sink = storage.open(part, append = false)
            var written = 0L
            try {
                val buf = ByteArray(32 * 1024)
                while (true) {
                    val n = withTimeoutOrNull(stallMs) { r.read(buf) } ?: return@open false
                    if (n < 0) break
                    if (n == 0) continue
                    written += n
                    if (written > SUBTITLE_MAX_BYTES) return@open false
                    sink.write(buf, 0, n)
                }
            } finally {
                sink.close()
            }
            written > 0 && (r.contentLength == null || written >= r.contentLength)
        }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        false
    }
    if (ok && storage.rename(part, name)) return true
    storage.delete(part)
    return false
}

private suspend fun attemptBody(
    r: DownloadResponse,
    storage: DownloadStorage,
    part: String,
    have: Long,
    knownTotal: Long,
    stallMs: Long,
    onProgress: (Long, Long) -> Unit,
    setTotal: (Long) -> Unit,
): Attempt {
    val d = decideOpen(r.status, have, r.contentLength, r.contentRange)
    val total: Long
    val start: Long
    when (d) {
        Opened.Complete -> return if (knownTotal <= 0 || have == knownTotal) {
            setTotal(have)
            Attempt.Complete
        } else {
            storage.delete(part)
            Attempt.Retry("文件不完整", progressed = false)
        }
        is Opened.Refused -> return if (d.retriable) Attempt.Retry("服务器繁忙（${d.status}）", progressed = false) else Attempt.Fatal(refusalReason(d.status), d.status)
        is Opened.Append -> {
            start = have
            total = d.total?.takeIf { it > 0 } ?: knownTotal
        }
        is Opened.Restart -> {
            start = 0
            total = d.total?.takeIf { it > 0 } ?: knownTotal
        }
    }
    if (total > 0) {
        setTotal(total)
        val free = storage.freeBytes()
        if (free != null && free < total - start) return Attempt.Fatal("存储空间不足", null)
    }
    val sink = storage.open(part, append = d is Opened.Append)
    var written = start
    try {
        val buf = ByteArray(64 * 1024)
        while (true) {
            val n = withTimeoutOrNull(stallMs) { r.read(buf) } ?: return Attempt.Retry("网络中断", written - start >= PROGRESS_RESETS_RETRIES)
            if (n < 0) break
            if (n == 0) continue
            sink.write(buf, 0, n)
            written += n
            onProgress(written, total)
        }
    } finally {
        sink.close()
    }
    val progressed = written - start >= PROGRESS_RESETS_RETRIES
    return when {
        total > 0 && written < total -> Attempt.Retry("网络中断", progressed)
        total > 0 && written > total -> {
            storage.delete(part)
            Attempt.Retry("文件不完整", progressed = false)
        }
        else -> {
            setTotal(written)
            Attempt.Complete
        }
    }
}
