package com.gugugaga.app.update

import com.gugugaga.core.platformHttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsBytes
import io.ktor.http.HttpHeaders
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.RandomAccessFile








internal class HttpRangeSource : RangeSource {
    private val client by lazy { platformHttpClient() }

    override suspend fun get(url: String, from: Long, toInclusive: Long): RangeResult = try {
        val res = client.get(url) {
            header(HttpHeaders.Range, "bytes=$from-$toInclusive")
            header(HttpHeaders.Accept, "application/octet-stream")
        }
        val status = res.status.value
        val range = parseContentRange(res.headers[HttpHeaders.ContentRange])
        if (status !in 200..299) {

            RangeResult(status, range.total, null, "服务器返回 HTTP $status")
        } else {
            RangeResult(status, range.total, res.bodyAsBytes(), start = range.start)
        }
    } catch (e: CancellationException) {

        throw e
    } catch (e: Exception) {


        val timedOut = e::class.simpleName?.contains("Timeout", ignoreCase = true) == true
        RangeResult(
            0, null, null,
            problem = if (timedOut) "下载超时" else "连不上更新服务器",
            detail = (e::class.simpleName ?: "error") + ": " + (e.message ?: "").take(300),
        )
    }
}


private class ContentRange(val start: Long?, val total: Long?) {
    companion object {
        val none = ContentRange(null, null)
    }
}

private fun parseContentRange(value: String?): ContentRange {
    val v = value ?: return ContentRange.none
    val afterUnit = v.substringAfter(' ', v).trim()
    val start = afterUnit.substringBefore('/').substringBefore('-').trim().toLongOrNull()
    val total = afterUnit.substringAfter('/', "").trim().toLongOrNull()
    return ContentRange(start, total)
}





internal class FileDownloadTarget(val file: File) : DownloadTarget {
    override val path: String get() = file.absolutePath

    override suspend fun length(): Long = withContext(Dispatchers.IO) { if (file.isFile) file.length() else 0L }

    override suspend fun read(offset: Long, max: Int): ByteArray = withContext(Dispatchers.IO) {
        RandomAccessFile(file, "r").use { raf ->
            val left = (raf.length() - offset).coerceAtLeast(0L).coerceAtMost(max.toLong()).toInt()
            if (left <= 0) ByteArray(0) else ByteArray(left).also { raf.seek(offset); raf.readFully(it) }
        }
    }

    override suspend fun append(bytes: ByteArray) = withContext(Dispatchers.IO) {
        file.parentFile?.mkdirs()
        RandomAccessFile(file, "rw").use { raf ->
            raf.seek(raf.length())
            raf.write(bytes)
        }
    }

    override suspend fun truncate(size: Long) = withContext(Dispatchers.IO) {
        RandomAccessFile(file, "rw").use { it.setLength(size) }
    }

    override suspend fun delete() = withContext(Dispatchers.IO) {
        file.delete()
        Unit
    }
}
