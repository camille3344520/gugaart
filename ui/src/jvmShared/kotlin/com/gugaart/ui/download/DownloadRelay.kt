package com.gugaart.ui.download

import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.io.RandomAccessFile
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.SecureRandom
import kotlin.concurrent.thread







class DownloadRelay(private val dir: File) {
    private val token = ByteArray(16).also(SecureRandom()::nextBytes).joinToString("") { ((it.toInt() and 0xFF) or 0x100).toString(16).substring(1) }
    private var server: ServerSocket? = null


    @Synchronized
    fun urlOf(name: String): String {
        require(safeFileName(name)) { "bad download file name" }
        val s = server?.takeIf { !it.isClosed } ?: start().also { server = it }
        return "http://127.0.0.1:${s.localPort}/$token/$name"
    }

    @Synchronized
    fun close() {
        runCatching { server?.close() }
        server = null
    }

    private fun start(): ServerSocket {
        val s = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
        thread(isDaemon = true, name = "gugaart-download-relay") {
            try {
                while (true) {
                    val c = s.accept()

                    thread(isDaemon = true, name = "gugaart-download-relay-one") { runCatching { c.use(::serve) } }
                }
            } catch (_: IOException) {

            }
        }
        return s
    }

    private fun serve(c: Socket) {
        c.soTimeout = 15_000
        val input = c.getInputStream().buffered()
        val asked = line(input)?.split(' ')?.takeIf { it.size >= 2 } ?: return
        var range: String? = null
        while (true) {
            val h = line(input)?.takeIf { it.isNotEmpty() } ?: break
            if (h.startsWith("range:", ignoreCase = true)) range = h.substringAfter(':').trim()
        }
        val out = c.getOutputStream()
        val (method, target) = asked
        if (method != "GET" && method != "HEAD") return out.head(405)
        val parts = target.substringBefore('?').split('/')
        val name = parts.getOrNull(2)
        if (parts.size != 3 || parts[1] != token || name == null || !safeFileName(name)) return out.head(404)
        val file = File(dir, name)
        if (!file.isFile) return out.head(404)
        RandomAccessFile(file, "r").use { f ->
            val size = f.length()
            val span = byteSpanOf(range, size)
            if (span == null) return out.head(416, "Content-Range" to "bytes */$size")
            val (from, to) = span
            val partial = range != null && !(from == 0L && to == size - 1)
            out.head(
                if (partial) 206 else 200,
                "Content-Type" to "application/octet-stream",
                "Content-Length" to (to - from + 1).toString(),
                "Content-Range" to if (partial) "bytes $from-$to/$size" else null,
                "Accept-Ranges" to "bytes",
            )
            if (method == "HEAD") return
            f.seek(from)
            var left = to - from + 1
            val buf = ByteArray(64 * 1024)
            while (left > 0) {
                val n = f.read(buf, 0, minOf(left, buf.size.toLong()).toInt())
                if (n <= 0) break
                out.write(buf, 0, n)
                left -= n
            }
            out.flush()
        }
    }

    private fun line(input: InputStream): String? {
        val buf = StringBuilder()
        while (true) {
            val b = input.read()
            if (b < 0) return null
            if (b == '\n'.code) return buf.toString().trimEnd('\r')
            if (buf.length >= 8 * 1024) return null
            buf.append(b.toChar())
        }
    }

    private fun OutputStream.head(status: Int, vararg fields: Pair<String, String?>) {
        val text = buildString {
            append("HTTP/1.1 ").append(status).append(if (status < 400) " OK\r\n" else " Error\r\n")
            for ((k, v) in fields) if (v != null) append(k).append(": ").append(v).append("\r\n")
            if (status !in 200..299) append("Content-Length: 0\r\n")
            append("Connection: close\r\n\r\n")
        }
        write(text.toByteArray(Charsets.ISO_8859_1))
        flush()
    }
}


fun byteSpanOf(range: String?, size: Long): Pair<Long, Long>? {
    val whole = 0L to size - 1
    val spec = range?.trim()?.takeIf { it.startsWith("bytes=", ignoreCase = true) }?.substring(6)?.trim() ?: return whole
    if (',' in spec) return whole
    val a = spec.substringBefore('-', "").trim()
    val b = spec.substringAfter('-', "").trim()
    return if (a.isEmpty()) {
        val last = b.toLongOrNull() ?: return whole
        if (last <= 0 || size <= 0) null else (size - last).coerceAtLeast(0) to size - 1
    } else {
        val from = a.toLongOrNull() ?: return whole
        val to = b.toLongOrNull() ?: (size - 1)
        if (from < 0 || from >= size || to < from) null else from to minOf(to, size - 1)
    }
}


class RelayedDownloadStorage(dir: File, private val files: FileDownloadStorage = FileDownloadStorage(dir)) : DownloadStorage by files {
    private val relay = DownloadRelay(dir)
    override fun fileUrl(name: String): String = relay.urlOf(name)
}
