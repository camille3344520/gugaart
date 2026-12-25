package com.gugaart.tvbox.spider

import android.util.Log
import java.io.BufferedInputStream
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.util.concurrent.Executors
import kotlin.random.Random









class SpiderProxyServer(private val handler: (Map<String, String>) -> Array<Any?>?) {
    private var server: ServerSocket? = null
    private val pool = Executors.newCachedThreadPool { r -> Thread(r, "gugaart-spider-proxy").apply { isDaemon = true } }

    val port: Int get() = server?.localPort ?: -1

    @Synchronized
    fun start(): Int {
        server?.let { return it.localPort }

        val anyAddress: InetAddress? = null



        var ss: ServerSocket? = null
        for (p in FONGMI_PORTS) if (ss == null) ss = runCatching { ServerSocket(p, 50, anyAddress) }.getOrNull()
        repeat(60) {
            if (ss == null) ss = runCatching { ServerSocket(Random.nextInt(PORT_MIN, PORT_MAX + 1), 50, anyAddress) }.getOrNull()
        }
        val s = ss ?: throw IllegalStateException("本地代理在 $PORT_MIN–$PORT_MAX 里找不到空端口")
        server = s
        Thread({
            while (!s.isClosed) {
                val c = try {
                    s.accept()
                } catch (_: Exception) {
                    break
                }
                pool.execute { serve(c) }
            }
        }, "gugaart-spider-proxy-accept").apply { isDaemon = true }.start()
        return s.localPort
    }

    @Synchronized
    fun stop() {
        runCatching { server?.close() }
        server = null
    }

    private fun serve(c: Socket) {
        c.use { sock ->
            sock.soTimeout = 30_000
            val input = BufferedInputStream(sock.getInputStream())
            val out = sock.getOutputStream()
            val requestLine = readLine(input) ?: return
            val parts = requestLine.split(' ')
            if (parts.size < 2) return writeSimple(out, 400, "bad request")
            val method = parts[0].uppercase()
            val target = parts[1]
            val headers = LinkedHashMap<String, String>()
            while (true) {
                val line = readLine(input) ?: break
                if (line.isEmpty()) break
                val i = line.indexOf(':')
                if (i > 0) headers[line.substring(0, i).trim().lowercase()] = line.substring(i + 1).trim()
            }
            val path = target.substringBefore('?')
            if (path != "/proxy" || (method != "GET" && method != "HEAD" && method != "POST")) return writeSimple(out, 404, "not found")
            val params = LinkedHashMap<String, String>()
            params.putAll(parseQuery(target.substringAfter('?', "")))
            params.putAll(headers)

            if (params["do"] == "ck") return writeSimple(out, 200, "ok")
            val rs = try {
                handler(params)
            } catch (e: Throwable) {
                Log.w(TAG, "proxy failed: ${e.javaClass.name}: ${e.message}")
                return writeSimple(out, 500, "proxy error")
            }
            if (rs == null || rs.size < 3) return writeSimple(out, 404, "no handler")
            writeResult(out, rs, head = method == "HEAD")
        }
    }

    private fun writeResult(out: OutputStream, rs: Array<Any?>, head: Boolean) {
        val code = (rs[0] as? Number)?.toInt() ?: 500
        val mime = rs[1]?.toString()?.takeIf { it.isNotEmpty() } ?: "application/octet-stream"
        val body: InputStream = when (val b = rs[2]) {
            is InputStream -> b
            is ByteArray -> ByteArrayInputStream(b)
            null -> ByteArrayInputStream(ByteArray(0))
            else -> ByteArrayInputStream(b.toString().toByteArray())
        }
        body.use { stream ->
            val sb = StringBuilder()
            sb.append("HTTP/1.1 ").append(code).append(' ').append(reason(code)).append("\r\n")
            sb.append("Content-Type: ").append(mime).append("\r\n")
            @Suppress("UNCHECKED_CAST")
            val extra = (rs.getOrNull(3) as? Map<Any?, Any?>).orEmpty()
            for ((k, v) in extra) {
                val name = k?.toString() ?: continue
                if (name.equals("Content-Type", true) || name.equals("Transfer-Encoding", true) || name.equals("Connection", true)) continue
                val value = v?.toString() ?: continue
                if ('\r' in name || '\n' in name || '\r' in value || '\n' in value) continue
                sb.append(name).append(": ").append(value).append("\r\n")
            }
            sb.append("Connection: close\r\n\r\n")
            out.write(sb.toString().toByteArray(Charsets.UTF_8))
            if (!head) stream.copyTo(out, 64 * 1024)
            out.flush()
        }
    }

    private fun writeSimple(out: OutputStream, code: Int, text: String) {
        val body = text.toByteArray()
        out.write("HTTP/1.1 $code ${reason(code)}\r\nContent-Type: text/plain\r\nContent-Length: ${body.size}\r\nConnection: close\r\n\r\n".toByteArray())
        out.write(body)
        out.flush()
    }

    private fun readLine(input: InputStream): String? {
        val buf = java.io.ByteArrayOutputStream()
        while (true) {
            val b = input.read()
            if (b < 0) return if (buf.size() == 0) null else buf.toString("UTF-8")
            if (b == '\n'.code) break
            if (b != '\r'.code) buf.write(b)
            if (buf.size() > 64 * 1024) return null
        }
        return buf.toString("UTF-8")
    }

    companion object {
        private const val TAG = "GugaSpider"
        val FONGMI_PORTS = intArrayOf(9978, 9979)
        const val PORT_MIN = 18000
        const val PORT_MAX = 19999

        fun parseQuery(q: String): Map<String, String> {
            val out = LinkedHashMap<String, String>()
            if (q.isEmpty()) return out
            for (pair in q.split('&')) {
                if (pair.isEmpty()) continue
                val k = pair.substringBefore('=')
                val v = pair.substringAfter('=', "")
                out[decode(k)] = decode(v)
            }
            return out
        }

        private fun decode(s: String) = runCatching { URLDecoder.decode(s, "UTF-8") }.getOrDefault(s)

        private fun reason(code: Int) = when (code) {
            200 -> "OK"
            206 -> "Partial Content"
            301 -> "Moved Permanently"
            302 -> "Found"
            304 -> "Not Modified"
            400 -> "Bad Request"
            403 -> "Forbidden"
            404 -> "Not Found"
            416 -> "Range Not Satisfiable"
            500 -> "Internal Server Error"
            else -> "Status"
        }
    }
}
