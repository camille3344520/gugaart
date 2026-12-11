package com.gugaart.ui.tv.phone

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withTimeoutOrNull
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.security.SecureRandom
import kotlin.concurrent.thread

/** 局域网里这台机器的 IPv4（有线 / 无线优先，跳过回环和虚拟网卡）。没有 = null。 */
internal fun lanAddress(): InetAddress? = runCatching {
    NetworkInterface.getNetworkInterfaces().toList()
        .filter { it.isUp && !it.isLoopback && !it.isVirtual }
        .sortedBy { n -> val name = n.name.lowercase(); if (name.startsWith("wlan") || name.startsWith("eth") || name.startsWith("en")) 0 else 1 }
        .flatMap { it.inetAddresses.toList() }
        .firstOrNull { it is Inet4Address && it.isSiteLocalAddress }
}.getOrNull()

private class JvmPhoneFormHost(
    private val ss: ServerSocket,
    override val url: String,
    private val key: String,
    private val page: () -> PhonePage,
    private val submit: suspend (PhoneForm) -> String?,
) : PhoneFormHost {
    // 2.2 审查：局域网里谁都连得上这个端口（还没对上地址里的钥匙就要先读请求头）。同时最多 [MAX_CONN] 个、用自己的几条线程
    // （不占应用共用的 IO 线程池），每个连接最多活 [DEADLINE_MS]（一个字节一个字节慢慢发的也会被关掉），离开登录页全关。
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(MAX_CONN))
    private val timers = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val open: MutableSet<Socket> = java.util.concurrent.ConcurrentHashMap.newKeySet()
    private val busy = Mutex()

    init {
        thread(isDaemon = true, name = "gugaart-phone-login") {
            while (!ss.isClosed) {
                val c = try { ss.accept() } catch (_: Exception) { break }
                if (open.size >= MAX_CONN) {
                    runCatching { c.close() }
                    continue
                }
                open += c
                val deadline = timers.launch {
                    kotlinx.coroutines.delay(DEADLINE_MS)
                    runCatching { c.close() }
                }
                scope.launch {
                    try {
                        runCatching { c.use { serve(it) } }
                    } finally {
                        open -= c
                        deadline.cancel()
                    }
                }
            }
        }
    }

    private suspend fun serve(c: Socket) {
        c.soTimeout = 15_000
        val input = BufferedInputStream(c.getInputStream())
        val head = ByteArrayOutputStream()
        // 请求头读到空行（最多 8 KB）
        var last4 = 0
        while (head.size() < 8192) {
            val b = input.read()
            if (b < 0) return
            head.write(b)
            last4 = (last4 shl 8) or b
            if (last4 == 0x0D0A0D0A) break
        }
        // 不用 ByteArrayOutputStream.toString(Charset)：安卓 13 才有，电视最低安卓 9（旧电视上每个请求都直接断开）
        val lines = head.toByteArray().decodeToString().split("\r\n")
        val parts = lines.firstOrNull()?.split(' ') ?: return
        if (parts.size < 2) return
        val method = parts[0]
        val path = parts[1].substringBefore('?')
        if (path != "/$key") return reply(c, 404, "<p>没有这一页</p>")
        when (method) {
            "GET" -> reply(c, 200, PhoneFormPage.html(page()))
            "POST" -> {
                val len = lines.firstOrNull { it.startsWith("content-length:", ignoreCase = true) }?.substringAfter(':')?.trim()?.toIntOrNull() ?: 0
                if (len <= 0 || len > PhoneFormPage.MAX_BODY) return reply(c, 413, PhoneFormPage.html(page(), "内容太长"))
                val body = ByteArray(len)
                var got = 0
                while (got < len) {
                    val n = input.read(body, got, len - got)
                    if (n < 0) break
                    got += n
                }
                val form = PhoneFormPage.form(PhoneFormPage.parse(body.decodeToString(0, got)))
                if (!busy.tryLock()) return reply(c, 200, PhoneFormPage.html(page(), "电视正在登录，稍等再交", last = form.copy(password = "")))
                try {
                    // 空串 = 登好了；超时 = null
                    val why = withTimeoutOrNull(45_000) { submit(form) ?: "" } ?: "电视没有回应"
                    if (why.isEmpty()) reply(c, 200, PhoneFormPage.html(page(), ok = true))
                    else reply(c, 200, PhoneFormPage.html(page(), why, last = form.copy(password = "")))
                } finally {
                    busy.unlock()
                }
            }
            else -> reply(c, 405, "")
        }
    }

    private fun reply(c: Socket, status: Int, html: String) {
        val bytes = html.toByteArray(Charsets.UTF_8)
        val reason = when (status) { 200 -> "OK"; 404 -> "Not Found"; 405 -> "Method Not Allowed"; else -> "Payload Too Large" }
        val out = c.getOutputStream()
        out.write("HTTP/1.1 $status $reason\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: ${bytes.size}\r\nCache-Control: no-store\r\nConnection: close\r\n\r\n".toByteArray(Charsets.US_ASCII))
        out.write(bytes)
        out.flush()
    }

    override fun stop() {
        runCatching { ss.close() }
        // 正在回话的那一个（登好了就会离开登录页）让它说完再收；还连着的全关掉（阻塞在读上的线程取消不了，只能关连接）
        timers.launch {
            kotlinx.coroutines.delay(10_000)
            open.toList().forEach { runCatching { it.close() } }
            open.clear()
            scope.cancel()
            timers.cancel()
        }
    }

    private companion object {
        const val MAX_CONN = 8
        /** 一个连接从接上到关最多多久：读请求 + 电视那边登录（最多 45 秒）+ 回话。 */
        const val DEADLINE_MS = 60_000L
    }
}

/** 安卓电视（和电脑的电视版式）：在局域网地址上、18000–19999 里随机一个空端口起服务。 */
actual fun startPhoneForm(page: () -> PhonePage, submit: suspend (PhoneForm) -> String?): PhoneFormHost? {
    val ip = lanAddress() ?: return null
    val rnd = SecureRandom()
    val key = (1..10).map { "abcdefghjkmnpqrstuvwxyz23456789"[rnd.nextInt(31)] }.joinToString("")
    repeat(24) {
        val port = PhoneFormPage.PORT_FROM + rnd.nextInt(PhoneFormPage.PORT_TO - PhoneFormPage.PORT_FROM + 1)
        val ss = runCatching { ServerSocket().apply { reuseAddress = true; bind(InetSocketAddress(ip, port), 8) } }.getOrNull() ?: return@repeat
        return JvmPhoneFormHost(ss, "http://${ip.hostAddress}:$port/$key", key, page, submit)
    }
    return null
}
