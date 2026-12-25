package com.gugugaga.app.login

import com.gugugaga.core.ServerProbeResult



data class ProbeNotes(

    val insecure: Boolean,
    val lines: List<String>,
)

private val HAD_SCHEME = Regex("^[a-z][a-z0-9+.-]*://", RegexOption.IGNORE_CASE)


fun describeProbe(result: ServerProbeResult, typed: String): ProbeNotes {
    val base = result.address.baseUrl
    val insecure = base.startsWith("http://")
    val hadScheme = HAD_SCHEME.containsMatchIn(typed.trim())
    val lines = ArrayList<String>()
    if (!hadScheme) lines += if (insecure) "未填写协议，已按 HTTP 连接。" else "未填写协议，已自动选用 HTTPS。"
    if (result.address.apiPrefix.isNotEmpty()) lines += "检测到 API 前缀 ${result.address.apiPrefix}，已自动处理。"
    if (insecure) lines += "HTTP 为明文传输，账号密码与媒体流都不加密，建议仅在家庭内网或受信任的网络中使用。"
    return ProbeNotes(insecure, lines)
}


enum class ProbeVisual { Idle, Testing, Ok, Error }





fun probeChipLabel(state: ProbeVisual): String = when (state) {
    ProbeVisual.Idle -> "测试连接"
    ProbeVisual.Testing -> "正在检测…"
    ProbeVisual.Ok -> PROBE_OK
    ProbeVisual.Error -> "服务器不可用，点击重试"
}

const val PROBE_OK = "服务器可用"
const val PROBE_BAD = "服务器不可用"


data class ProbeVerdict(val ok: Boolean, val text: String)

fun probeVerdict(probe: Probe): ProbeVerdict? = when (probe) {
    is Probe.Ok -> ProbeVerdict(true, PROBE_OK)
    is Probe.Failed -> ProbeVerdict(false, "$PROBE_BAD：${probeFailureReason(probe.error)}")
    else -> null
}

private val CERT = Regex("cert|ssl|tls|handshake|pkix|trust", RegexOption.IGNORE_CASE)
private val REFUSED = Regex("refused", RegexOption.IGNORE_CASE)
private val NO_HOST = Regex("unknown ?host|unresolved|resolve|nodename|no such host|name or service", RegexOption.IGNORE_CASE)
private val TIMEOUT = Regex("timed? ?out|timeout", RegexOption.IGNORE_CASE)


fun probeFailureReason(e: Throwable): String {
    val ee = e as? com.gugugaga.core.EmbyException

    val texts = (e as? com.gugugaga.core.ServerProbeError)?.attempts?.joinToString(" ") { it.error.orEmpty() } ?: e.message.orEmpty()
    return when {
        ee?.kind == com.gugugaga.core.EmbyException.Kind.Timeout -> "连接超时"
        ee?.kind == com.gugugaga.core.EmbyException.Kind.Parse -> "地址不对，不是 Emby 服务器"
        ee?.kind == com.gugugaga.core.EmbyException.Kind.Config -> "地址格式不对"
        ee?.kind == com.gugugaga.core.EmbyException.Kind.Unauthorized || ee?.kind == com.gugugaga.core.EmbyException.Kind.Forbidden -> "访问被拒绝"
        ee?.kind == com.gugugaga.core.EmbyException.Kind.Server -> "服务器出错"
        CERT.containsMatchIn(texts) -> "证书无效"
        REFUSED.containsMatchIn(texts) -> "连接被拒绝，检查端口"
        NO_HOST.containsMatchIn(texts) -> "找不到这个地址"
        TIMEOUT.containsMatchIn(texts) -> "连接超时"
        else -> "连不上，检查地址和网络"
    }
}


fun nextCoverIndex(current: Int, count: Int): Int = if (count <= 1) 0 else (current + 1) % count


sealed interface Probe {
    data object Idle : Probe
    data object Testing : Probe
    data class Ok(val input: String, val result: ServerProbeResult) : Probe
    data class Failed(val input: String, val error: Throwable) : Probe

    val visual: ProbeVisual
        get() = when (this) {
            Idle -> ProbeVisual.Idle
            Testing -> ProbeVisual.Testing
            is Ok -> ProbeVisual.Ok
            is Failed -> ProbeVisual.Error
        }
}
