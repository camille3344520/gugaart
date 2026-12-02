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

/*
 * :spider 进程里的本地代理（docs/tvbox-spider.md §5）：听所有网卡（和 FongMi 一样，主理人 2026-11-30 同意对家里网络开放：
 * 爬虫的网页版配置中心 `http://<电视地址>:19988/config` 会跳到 `<电视地址>:9978/proxy?do=pan&action=config`，手机要连得上），
 * 端口先试 FongMi 的 9978 / 9979（jar 自己探这两个），被占了再在 18000–19999 里随机挑。只在 TVBox 版、打开了爬虫开关时才起。
 * `GET|HEAD /proxy?do=…` → 参数表（查询参数 + 请求头，头名小写，和 FongMi 一致）交给 [handler]（= jar 的
 * `com.github.catvod.spider.Proxy.proxy(Map)`），它回 `Object[]{状态码, MIME, InputStream|byte[]|String, Map<String,String> 头?}`。
 * 每个连接一个请求（Connection: close）；有 Content-Length 就照给，没有就关连接收尾。
 */
class SpiderProxyServer(private val handler: (Map<String, String>) -> Array<Any?>?) {
    private var server: ServerSocket? = null
    private val pool = Executors.newCachedThreadPool { r -> Thread(r, "gugaart-spider-proxy").apply { isDaemon = true } }

    val port: Int get() = server?.localPort ?: -1

    @Synchronized
    fun start(): Int {
        server?.let { return it.localPort }
        // 所有网卡（0.0.0.0 / ::）：局域网里的手机要能打开爬虫的网页版配置中心（见文件头）
        val anyAddress: InetAddress? = null
        // 先试 FongMi 的 9978 / 9979：CatVod 的 jar（例如饭太硬 T4 系的光影、糯米）不问宿主，自己去 127.0.0.1:9978、9979 发 `/proxy?do=ck`
        // 找本地代理（实测 adjustPort 只试这两个），找不到就把播放地址拼成 `127.0.0.1:-1`。都被占了再退回 18000–19999 里随机。
        // 这是设备上（电视 / 模拟器里）的端口，不是 PC 上的测试服务。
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
            // jar 探本地代理（adjustPort）：`/proxy?do=ck` 要回 "ok"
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
