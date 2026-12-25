package com.gugugaga.app.accel

import com.gugugaga.accelerator.AccelException
import com.gugugaga.accelerator.AcceleratorSessionStats
import com.gugugaga.app.platform.AppLog
import com.gugugaga.app.player.MultiConnection
import com.gugugaga.app.player.RewriteOptions
import com.gugugaga.app.player.RewrittenUrl
import com.gugugaga.app.player.UrlRewriter
import kotlin.math.roundToLong














class AcceleratorUrlRewriter(
    private val accelerator: AcceleratorController,
    private val log: AppLog,
) : UrlRewriter {
    override suspend fun open(url: String, headers: Map<String, String>, cdnHeaders: Map<String, String>, options: RewriteOptions): RewrittenUrl {
        val src = try {
            accelerator.open(url, headers, cdnHeaders, com.gugugaga.accelerator.OpenHints(options.firstUrl, options.bitrateBps))
        } catch (e: AccelException) {
            log.warn("多连接下载无法打开源（${e.code.wire}${e.status?.let { " HTTP $it" } ?: ""}）：${e.message ?: ""}")
            throw e
        }

        return if (src.accelerated) RewrittenUrl(src.sessionId, src.url, describeAcceleratorOpen(src), src.route) else RewrittenUrl("", src.url)
    }

    override suspend fun startupInfo(id: String): String? = accelerator.handle.sessionStats(id)?.let(::describeAcceleratorStartup)

    override suspend fun close(id: String) {
        if (id.isNotEmpty()) accelerator.release(id)
    }

    override suspend fun stats(id: String): String? = accelerator.handle.sessionStats(id)?.let(::describeAcceleratorSession)

    override suspend fun live(id: String): MultiConnection? = accelerator.handle.sessionStats(id)?.let(::multiConnectionOf)
}





fun multiConnectionOf(s: AcceleratorSessionStats): MultiConnection? =
    if (!s.multiConnection || s.activeConnections < 2) null
    else MultiConnection(s.activeConnections, s.speedBps.toDouble(), s.node?.substringBefore(" · "))





fun describeAcceleratorSession(s: AcceleratorSessionStats): String {
    val head = if (s.multiConnection) "多连接 ${s.activeConnections} 条" else "单连接"
    val single = if (!s.multiConnection && s.singleBps > 0) "（量到 ${mbText(s.singleBps.toDouble())}）" else ""
    return "$head · ${mbText(s.speedBps.toDouble())}$single · 预读 ${(s.bufferedAheadBytes / 1_048_576.0).roundToLong()} MiB · 重试 ${s.retries} · 重解析 ${s.reresolves}" +
        (s.hostConnectionLimit?.let { " · 主机上限 $it" } ?: "") + (if (s.viaProxy) " · 经代理" else "") + (s.node?.let { " · 节点 $it" } ?: "")
}


fun mbText(bytesPerSecond: Double): String = "${oneDecimal(bytesPerSecond / 1_000_000.0)} MB/s"





fun describeAcceleratorOpen(s: com.gugugaga.accelerator.AcceleratedSource): String =
    if (s.mode == "pending") "直连优先 · ${if (s.viaProxy) "经代理" else s.route}"
    else "${s.redirects.size} 跳 · 解析 ${s.resolveMs} ms · ${s.mode} · ${if (s.viaProxy) "经代理" else s.route}"


fun describeAcceleratorStartup(s: AcceleratorSessionStats): String? = listOfNotNull(
    s.firstUpstreamByteMs?.let { "上游首字节 +$it ms" },
    s.firstPlayerByteMs?.let { "播放器首字节 +$it ms" },

    s.tailIndex?.let { "尾索引 $it" },
    s.requestLog.takeIf { it.isNotEmpty() }?.let { "请求 ${it.joinToString(", ")}" },
    s.hostConnectionLimit?.let { "主机并发上限 $it（被拒 ${s.throttled} 次）" },
).joinToString(" · ").ifEmpty { null }

private fun oneDecimal(v: Double): String {
    val tenths = (v * 10).roundToLong()
    return "${tenths / 10}.${tenths % 10}"
}
