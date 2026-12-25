package com.gugugaga.accelerator

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread


internal class PlayerRequest(val method: String, val target: String, val version: String, val headers: Map<String, String>)

private val ALLOWED_HOSTNAMES = setOf("127.0.0.1", "localhost", "[::1]")
private val ROUTE = Regex("^/s/([0-9a-f]{32})(?:/.*)?$")
private val HOST_HEADER = Regex("^(\\[[0-9a-f:]+\\]|[^:\\s]+)(?::(\\d+))?$", RegexOption.IGNORE_CASE)


internal fun isLoopbackAddress(addr: String?): Boolean {
    if (addr == null) return false
    val a = addr.lowercase()
    return a == "::1" || a.startsWith("127.") || a.startsWith("::ffff:127.") || a == "0:0:0:0:0:0:0:1"
}





internal fun isAllowedHostHeader(host: String?, port: Int): Boolean {
    if (host == null) return false
    val m = HOST_HEADER.matchEntire(host.trim()) ?: return false
    val name = m.groupValues[1].lowercase()
    if (name !in ALLOWED_HOSTNAMES) return false
    val p = m.groupValues[2].ifEmpty { "80" }.toIntOrNull() ?: return false
    return p == port
}


internal fun matchSessionPath(rawTarget: String?): String? {
    if (rawTarget == null) return null
    val q = rawTarget.indexOf('?')
    val path = if (q >= 0) rawTarget.substring(0, q) else rawTarget
    return ROUTE.matchEntire(path)?.groupValues?.get(1)
}

private val REASONS = mapOf(
    200 to "OK", 204 to "No Content", 206 to "Partial Content", 400 to "Bad Request", 403 to "Forbidden", 404 to "Not Found",
    405 to "Method Not Allowed", 416 to "Range Not Satisfiable", 500 to "Internal Server Error", 502 to "Bad Gateway",
)

private const val MAX_HEADER_BYTES = 64 * 1024
private const val KEEP_ALIVE_TIMEOUT_MS = 30_000
private const val HEADERS_TIMEOUT_MS = 15_000







internal class LoopbackServer(
    dispatcher: CoroutineDispatcher,
    private val cors: Boolean = true,
    bindPort: Int = 0,
    private val handler: suspend (sessionId: String, req: PlayerRequest, res: PlayerResponse) -> Unit,
) {
    private val serverSocket = ServerSocket(bindPort, 64, InetAddress.getByAddress(byteArrayOf(127, 0, 0, 1)))
    private val scope = CoroutineScope(SupervisorJob() + dispatcher)
    private val closedFlag = AtomicBoolean(false)
    private val sockets = CopyOnWriteArrayList<Socket>()

    val port: Int = serverSocket.localPort
    val origin: String = "http://127.0.0.1:$port"


    fun connections(): Int = sockets.size

    init {
        thread(name = "gugu-accel-accept", isDaemon = true) {
            while (!closedFlag.get()) {
                val s = try {
                    serverSocket.accept()
                } catch (_: IOException) {
                    break
                }
                sockets.add(s)
                scope.launch {
                    try {
                        serveConnection(s)
                    } finally {
                        sockets.remove(s)
                        closeQuietly(s)
                    }
                }
            }
        }
    }


    fun close() {
        if (!closedFlag.compareAndSet(false, true)) return
        closeQuietly(serverSocket)
        for (s in sockets) closeQuietly(s)
        scope.cancel()
    }



    private sealed interface Parsed {
        class Request(val value: PlayerRequest) : Parsed
        data object Bad : Parsed
    }

    private inner class Conn(val socket: Socket) {
        val input = BufferedInputStream(socket.getInputStream(), 16 * 1024)
        val output = BufferedOutputStream(socket.getOutputStream(), 32 * 1024)
        val closed = AtomicBoolean(false)
        val busy = AtomicInteger(0)
        val listeners = CopyOnWriteArrayList<() -> Unit>()

        fun markClosed() {
            if (closed.compareAndSet(false, true)) for (l in listeners) runCatching(l)
        }

        fun abort() {
            closeQuietly(socket)
            markClosed()
        }


        fun readLoop(queue: Channel<Parsed>) {
            try {
                socket.soTimeout = KEEP_ALIVE_TIMEOUT_MS
                while (!closed.get()) {
                    val parsed = try {
                        readRequest()
                    } catch (_: SocketTimeoutException) {
                        if (busy.get() > 0) continue
                        break
                    } ?: break
                    queue.trySend(parsed)
                    if (parsed is Parsed.Bad) break
                }
            } catch (_: IOException) {

            } finally {
                markClosed()
                queue.close()
            }
        }


        private fun readRequest(): Parsed? {
            val first = input.read()
            if (first < 0) return null
            socket.soTimeout = HEADERS_TIMEOUT_MS
            val sb = StringBuilder()
            try {
                sb.append(first.toChar())
                var size = 1

                var last = first and 0xff
                while (true) {
                    if (size > MAX_HEADER_BYTES) return Parsed.Bad
                    val c = input.read()
                    if (c < 0) return null
                    sb.append(c.toChar())
                    size++
                    last = (last shl 8) or c
                    if (last == 0x0d0a0d0a || (last and 0xffff) == 0x0a0a) break
                }
            } catch (e: SocketTimeoutException) {
                throw IOException("request headers timed out", e)
            }
            socket.soTimeout = KEEP_ALIVE_TIMEOUT_MS
            val lines = sb.toString().split("\r\n", "\n").filter { it.isNotEmpty() }
            if (lines.isEmpty()) return Parsed.Bad
            val parts = lines[0].split(' ')
            if (parts.size != 3 || !parts[2].startsWith("HTTP/1.")) return Parsed.Bad
            val headers = LinkedHashMap<String, String>()
            for (i in 1 until lines.size) {
                val idx = lines[i].indexOf(':')
                if (idx <= 0) return Parsed.Bad
                val name = lines[i].substring(0, idx).trim().lowercase()
                val value = lines[i].substring(idx + 1).trim()
                headers[name] = headers[name]?.let { "$it, $value" } ?: value
            }

            val cl = headers["content-length"]?.toLongOrNull()
            if (cl != null && cl > 0) {
                if (cl > 1 shl 20) return Parsed.Bad
                var left = cl
                while (left > 0) {
                    val skipped = input.skip(left)
                    if (skipped <= 0) {
                        if (input.read() < 0) return null
                        left--
                    } else {
                        left -= skipped
                    }
                }
            }
            if (headers["transfer-encoding"]?.contains("chunked", ignoreCase = true) == true) return Parsed.Bad
            return Parsed.Request(PlayerRequest(parts[0], parts[1], parts[2], headers))
        }
    }

    private inner class ConnResponse(
        private val conn: Conn,
        private val isHead: Boolean,
        private val extraHeaders: Map<String, String>,
        private val forceClose: Boolean = false,
    ) : PlayerResponse {
        @Volatile
        override var headSent = false
            private set


        @Volatile
        var keepAlive = true
            private set

        override val isClosed: Boolean get() = conn.closed.get()

        override fun onClose(cb: () -> Unit): AutoCloseable {
            conn.listeners.add(cb)
            if (conn.closed.get()) runCatching(cb)
            return AutoCloseable { conn.listeners.remove(cb) }
        }

        override fun writeHead(status: Int, headers: Map<String, String>) {
            if (headSent) return
            headSent = true
            val sb = StringBuilder()
            sb.append("HTTP/1.1 ").append(status).append(' ').append(REASONS[status] ?: "OK").append("\r\n")
            val all = LinkedHashMap<String, String>()
            all.putAll(headers)
            all.putAll(extraHeaders)
            val hasLength = all.keys.any { it.equals("Content-Length", ignoreCase = true) }
            if ((!hasLength && status != 204) || forceClose) {
                all["Connection"] = "close"
                keepAlive = false
            } else {
                all["Connection"] = "keep-alive"
            }
            for ((k, v) in all) sb.append(k).append(": ").append(v).append("\r\n")
            sb.append("\r\n")
            try {
                conn.output.write(sb.toString().toByteArray(Charsets.ISO_8859_1))
                if (isHead || status == 204 || status == 416) conn.output.flush()
            } catch (_: IOException) {
                conn.abort()
            }
        }

        override fun write(buf: ByteArray, off: Int, len: Int): Boolean {
            if (conn.closed.get()) return false
            return try {
                if (isHead) return true
                conn.output.write(buf, off, len)
                conn.output.flush()
                true
            } catch (_: IOException) {
                conn.abort()
                false
            }
        }

        override fun end() {
            if (!headSent) writeHead(200, mapOf("Content-Length" to "0"))
            try {
                conn.output.flush()
            } catch (_: IOException) {
                conn.abort()
            }
            if (!keepAlive) conn.abort()
        }

        override fun abort() = conn.abort()

        override fun sendError(status: Int, code: String, message: String) {
            if (headSent || conn.closed.get()) {
                conn.abort()
                return
            }
            val body = """{"error":"$code","message":${jsonString(message)}}""".toByteArray(Charsets.UTF_8)
            writeHead(
                status,
                linkedMapOf("Content-Type" to "application/json; charset=utf-8", "Content-Length" to body.size.toString(), "Cache-Control" to "no-store"),
            )
            try {
                if (!isHead) conn.output.write(body)
                conn.output.flush()
            } catch (_: IOException) {
                conn.abort()
            }
        }
    }

    private suspend fun serveConnection(sock: Socket) {
        sock.tcpNoDelay = true
        val conn = Conn(sock)
        val queue = Channel<Parsed>(Channel.UNLIMITED)
        val reader = scope.launch { conn.readLoop(queue) }
        try {
            if (!isLoopbackAddress(sock.inetAddress?.hostAddress) && sock.inetAddress?.isLoopbackAddress != true) {
                ConnResponse(conn, false, emptyMap()).sendError(403, "forbidden_peer", "forbidden")
                return
            }
            for (item in queue) {
                if (item is Parsed.Bad) {
                    ConnResponse(conn, false, emptyMap()).sendError(400, "bad_request", "bad request")
                    return
                }
                conn.busy.incrementAndGet()
                val keep = try {
                    handleRequest(conn, (item as Parsed.Request).value)
                } finally {
                    conn.busy.decrementAndGet()
                }
                if (!keep || conn.closed.get()) return
            }
        } finally {
            reader.cancel()
            conn.abort()
        }
    }


    private suspend fun handleRequest(conn: Conn, req: PlayerRequest): Boolean {
        val isHead = req.method.equals("HEAD", ignoreCase = true)
        val extra = LinkedHashMap<String, String>()
        val clientWantsClose = req.headers["connection"]?.contains("close", ignoreCase = true) == true || req.version == "HTTP/1.0"
        val res = ConnResponse(conn, isHead, extra, forceClose = clientWantsClose)

        if (!isAllowedHostHeader(req.headers["host"], port)) {
            res.sendError(403, "forbidden_host", "forbidden")
            return false
        }
        if (cors) {
            extra["Access-Control-Allow-Origin"] = "*"
            extra["Access-Control-Expose-Headers"] = "Content-Length, Content-Range, Accept-Ranges, Content-Type"
        }
        val id = matchSessionPath(req.target)
        if (id == null) {
            res.sendError(404, "not_found", "not found")
            return !clientWantsClose && res.keepAlive
        }
        if (req.method.equals("OPTIONS", ignoreCase = true)) {
            res.writeHead(
                204,
                linkedMapOf(
                    "Access-Control-Allow-Methods" to "GET, HEAD, OPTIONS",
                    "Access-Control-Allow-Headers" to "Range, If-Range, Content-Type",
                    "Access-Control-Allow-Private-Network" to "true",
                    "Access-Control-Max-Age" to "600",
                    "Content-Length" to "0",
                ),
            )
            res.end()
            return !clientWantsClose
        }
        if (!req.method.equals("GET", ignoreCase = true) && !isHead) {
            extra["Allow"] = "GET, HEAD, OPTIONS"
            res.sendError(405, "method_not_allowed", "method not allowed")
            return !clientWantsClose
        }
        try {
            handler(id, req, res)
        } catch (e: kotlin.coroutines.cancellation.CancellationException) {
            throw e
        } catch (_: Throwable) {
            if (!res.headSent) res.sendError(500, "internal", "internal") else conn.abort()
        }
        if (!res.headSent) res.sendError(500, "internal", "no response")
        return !clientWantsClose && res.keepAlive && !conn.closed.get()
    }
}

private fun jsonString(s: String): String {
    val sb = StringBuilder("\"")
    for (c in s) {
        when {
            c == '"' -> sb.append("\\\"")
            c == '\\' -> sb.append("\\\\")
            c == '\n' -> sb.append("\\n")
            c == '\r' -> sb.append("\\r")
            c == '\t' -> sb.append("\\t")
            c < ' ' -> sb.append(String.format("\\u%04x", c.code))
            else -> sb.append(c)
        }
    }
    return sb.append('"').toString()
}

private fun closeQuietly(c: java.io.Closeable) {
    try {
        c.close()
    } catch (_: IOException) {
    }
}
