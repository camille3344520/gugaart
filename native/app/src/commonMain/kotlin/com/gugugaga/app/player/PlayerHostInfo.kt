package com.gugugaga.app.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import com.gugugaga.core.PlaybackMode
import com.gugugaga.core.formatBitrate
import com.gugugaga.core.resolutionLabel
import com.gugugaga.core.videoCodecLabel
import kotlin.math.roundToInt











fun throughputLabel(bytesPerSecond: Double?): String? {
    val v = bytesPerSecond?.takeIf { it.isFinite() && it > 0.0 } ?: return null
    return when {
        v >= 1_000_000 -> {
            val tenths = (v / 100_000).roundToInt()
            "${tenths / 10}.${tenths % 10} MB/s"
        }
        v >= 1_000 -> "${(v / 1_000).roundToInt()} KB/s"
        else -> "${v.roundToInt()} B/s"
    }
}







@Composable
fun rememberPlayerSpeed(controller: PlayController): String? {
    val engine by controller.engineFlow.collectAsState()
    val engineFlow = remember(engine) { engine?.throughput }
    val fromEngine by (engineFlow ?: kotlinx.coroutines.flow.MutableStateFlow<Double?>(null)).collectAsState()
    return throughputLabel(fromEngine)
}







fun playInfoText(snap: PlayerSnapshot, debug: PlayerDebug? = null): String {
    val source = snap.resolved?.mediaSource
    val video = source?.mediaStreams?.firstOrNull { it.type == "Video" }
    val engine = when (snap.engineId?.id) {
        null -> null
        "mpv" -> "MPV"
        "exoplayer" -> "ExoPlayer"
        "vlc" -> "libVLC"
        "web" -> "网页"
        else -> snap.engineId!!.id.uppercase()
    }
    val fps = video?.realFrameRate ?: video?.averageFrameRate
    val lines = ArrayList<String>()
    lines += "咕咕嘎嘎播放器 · 播放信息"
    val title = listOfNotNull(snap.title.takeIf { it.isNotBlank() }, snap.subtitle.takeIf { it.isNotBlank() }).joinToString(" · ")
    if (title.isNotEmpty()) lines += "标题：$title"
    engine?.let { lines += "引擎：$it" }
    val route = listOfNotNull(
        snap.mode?.let(::playbackModeLabel),
        snap.source?.label?.takeIf { it.isNotBlank() },
        snap.source?.kind?.let(::sourceKindLabel)?.takeIf { snap.source?.label.isNullOrBlank() },
    ).filter { it.isNotEmpty() }.joinToString(" · ")
    if (route.isNotEmpty()) lines += "来源：$route"
    val tech = ArrayList<String>()
    source?.container?.uppercase()?.takeIf { it.isNotBlank() }?.let { tech += "容器 $it" }
    video?.let { v -> videoCodecLabel(v.codec).takeIf { it.isNotEmpty() }?.let { tech += "编码 $it" } }
    video?.let { v -> resolutionLabel(v.width, v.height).takeIf { it.isNotEmpty() }?.let { tech += "分辨率 $it" } }
    formatBitrate(video?.bitRate ?: source?.bitrate).takeIf { it.isNotEmpty() }?.let { tech += "码率 $it" }
    fps?.takeIf { it > 0 }?.let { tech += "帧率 ${round2(it)} fps" }
    if (tech.isNotEmpty()) lines += "画面：${tech.joinToString(" · ")}"
    if (snap.audio.size > 1) lines += "音轨：${snap.audio.size} 条（当前 ${snap.audio.firstOrNull { it.selected }?.label ?: "未知"}）"
    if (snap.subtitles.isNotEmpty()) lines += "字幕：${snap.subtitleIndex?.let { "第 ${it + 1} 条" } ?: "关闭"}"
    val d = debug?.engine
    if (d != null) {
        val runtime = ArrayList<String>()
        d.videoWidth?.let { w -> d.videoHeight?.let { h -> runtime += "解码 ${w}×$h" } }
        d.fps?.takeIf { it > 0 }?.let { runtime += "实测 ${round2(it)} fps" }
        d.bufferedAheadMs?.takeIf { it > 0 }?.let { runtime += "缓冲 前方 ${(it / 1000).roundToInt()} 秒" }
        if (runtime.isNotEmpty()) lines += "运行：${runtime.joinToString(" · ")}"
    }
    return lines.joinToString("\n")
}

private fun playbackModeLabel(mode: PlaybackMode): String = when (mode) {
    PlaybackMode.Direct -> "直连"
    PlaybackMode.Remux -> "转封装"
    PlaybackMode.Transcode -> "转码"
}

private fun sourceKindLabel(kind: String): String = when (kind) {
    "emby" -> "Emby 中转"
    "strm" -> "strm 直连"
    else -> ""
}