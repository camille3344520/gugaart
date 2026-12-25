package com.gugugaga.app.danmaku

import com.gugugaga.app.login.probeFailureReason
import com.gugugaga.danmaku.match.HttpError
import com.gugugaga.danmaku.match.NetworkError
import com.gugugaga.danmaku.match.TimeoutError
import com.gugugaga.ds.theme.GuguColors









enum class DanmakuProbeVisual { Idle, Testing, Ok, NoCache, Error }

const val DANMAKU_PROBE_OK = "可用"
const val DANMAKU_PROBE_BAD = "不可用"






const val DANMAKU_CACHE_NOT_SHARED = "服务器缓存未共享，需在服务器上配置 Redis"


data class DanmakuProbeVerdict(val ok: Boolean, val text: String,  val warning: Boolean = false)

fun danmakuProbeChipLabel(state: DanmakuProbeVisual): String = when (state) {
    DanmakuProbeVisual.Idle -> "测试连接"
    DanmakuProbeVisual.Testing -> "正在检测…"
    DanmakuProbeVisual.Ok, DanmakuProbeVisual.NoCache -> DANMAKU_PROBE_OK
    DanmakuProbeVisual.Error -> "不可用，点击重试"
}


fun danmakuProbeVerdict(state: DanmakuProbeVisual, failure: Throwable?): DanmakuProbeVerdict? = when (state) {
    DanmakuProbeVisual.Idle, DanmakuProbeVisual.Testing -> null
    DanmakuProbeVisual.Ok -> DanmakuProbeVerdict(true, DANMAKU_PROBE_OK)
    DanmakuProbeVisual.NoCache -> DanmakuProbeVerdict(true, DANMAKU_CACHE_NOT_SHARED, warning = true)
    DanmakuProbeVisual.Error -> DanmakuProbeVerdict(false, "$DANMAKU_PROBE_BAD：${danmakuProbeFailureReason(failure)}")
}






data class DanmakuProbeTint(val icon: androidx.compose.ui.graphics.Color, val text: androidx.compose.ui.graphics.Color)

fun danmakuProbeTint(state: DanmakuProbeVisual, colors: GuguColors): DanmakuProbeTint = when (state) {
    DanmakuProbeVisual.NoCache -> DanmakuProbeTint(colors.warning, colors.text)
    DanmakuProbeVisual.Error -> DanmakuProbeTint(colors.danger, colors.text)
    else -> DanmakuProbeTint(colors.success, colors.text)
}

private val REFUSED = Regex("refused", RegexOption.IGNORE_CASE)










fun danmakuProbeFailureReason(e: Throwable?): String = when {
    e == null -> "检测失败"
    e is TimeoutError -> "连接超时"
    e is HttpError && e.status == 401 -> "令牌不对（401）"
    e is HttpError && e.status == 403 -> "访问被拒绝（403），检查令牌或服务器防火墙"
    e is HttpError && e.status == 429 -> "请求太频繁（429），稍后再试"
    e is HttpError && e.status >= 500 -> "服务器出错（${e.status}）"
    e is HttpError -> "地址不对，不是弹幕服务器（${e.status}）"
    e is NetworkError -> if (REFUSED.containsMatchIn(e.message.orEmpty())) "连接被拒绝，检查端口" else probeFailureReason(e)
    else -> probeFailureReason(e)
}
