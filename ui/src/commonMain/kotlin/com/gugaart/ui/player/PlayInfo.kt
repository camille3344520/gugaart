package com.gugaart.ui.player

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gugaart.ui.components.Rule
import com.gugaart.ui.theme.Guga
import com.gugugaga.app.player.PlayController
import com.gugugaga.app.player.PlayerDebug
import com.gugugaga.app.player.PlayerSnapshot
import com.gugugaga.core.PlaybackMode
import com.gugugaga.core.describeAudioStream
import com.gugugaga.core.formatBitrate
import com.gugugaga.core.hdrLabel
import com.gugugaga.core.resolutionLabel
import com.gugugaga.core.videoCodecLabel
import kotlinx.coroutines.delay
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/*
 * 播放信息（主理人 2026-12-08，借鉴 CapyPlayer）：内核面板底下一组只读的行——内核和硬解 / 软解、来源和线路、画面、码率、帧率、
 * 音频、网速、缓冲、丢帧、屏幕刷新率。慢的时候自己就能看出是网慢（网速、缓冲）还是解码慢（软解、丢帧）。
 * 只写画面是什么，不写地址、令牌、服务器（[PlayerDebug.route] 只有「直连 / 代理」两个字）。
 */

/** 只有一个内核的平台上「内核」那一格的词（面板里只有播放信息）。 */
const val INFO_WORD = "信息"

@Immutable
data class InfoRow(val key: String, val label: String, val value: String)

private fun modeWord(m: PlaybackMode): String = when (m) {
    PlaybackMode.Direct -> "直接播放"
    PlaybackMode.Remux -> "转封装"
    PlaybackMode.Transcode -> "转码"
}

private fun sourceWord(kind: String): String? = when (kind) {
    "strm-target" -> "strm 直连"
    "emby" -> "Emby 中转"
    else -> null
}

/** 23.976 / 25 / 59.94：最多三位小数，去掉末尾的 0。 */
internal fun rateText(v: Double): String {
    val r = (v * 1000).roundToLong()
    val whole = r / 1000
    val frac = (r % 1000).toString().padStart(3, '0').trimEnd('0')
    return if (frac.isEmpty()) "$whole" else "$whole.$frac"
}

/** 播放信息的行。[speed]：控件上那一格的字（NetSpeed.kt，已含「多连接 N 条」）。纯函数，有单测。 */
fun playInfoRows(snap: PlayerSnapshot, debug: PlayerDebug?, speed: String?): List<InfoRow> {
    val rows = ArrayList<InfoRow>()
    val source = snap.resolved?.mediaSource
    val video = source?.mediaStreams?.firstOrNull { it.type == "Video" }
    val stats = debug?.stats
    snap.engineId?.let { id ->
        val dec = when (stats?.hardware) {
            true -> "硬解" + (stats.decoder?.takeIf { it.length <= 12 }?.let { " $it" } ?: "")
            false -> "软解"
            null -> null
        }
        rows += InfoRow("engine", "内核", listOfNotNull(engineShort(id), dec).joinToString(" · "))
    }
    val from = listOfNotNull(snap.mode?.let(::modeWord), snap.source?.kind?.let(::sourceWord), "多连接".takeIf { snap.accelerated }).joinToString(" · ")
    if (from.isNotEmpty()) rows += InfoRow("source", "来源", from)
    debug?.route?.let { rows += InfoRow("route", "线路", it) }
    val w = video?.width ?: snap.videoSize?.width
    val h = video?.height ?: snap.videoSize?.height
    val picture = listOf(resolutionLabel(w, h), videoCodecLabel(video?.codec), hdrLabel(video) ?: "").filter { it.isNotEmpty() }.joinToString(" · ")
    if (picture.isNotEmpty()) rows += InfoRow("picture", "画面", picture)
    formatBitrate(video?.bitRate ?: source?.bitrate).takeIf { it.isNotEmpty() }?.let { rows += InfoRow("bitrate", "码率", it) }
    (video?.realFrameRate ?: video?.averageFrameRate ?: snap.videoSize?.fps)?.toDouble()?.takeIf { it > 0 }?.let { rows += InfoRow("fps", "帧率", "${rateText(it)} fps") }
    val audio = snap.audioIndex?.let { i -> source?.mediaStreams?.firstOrNull { it.type == "Audio" && it.index == i } }
        ?: source?.mediaStreams?.firstOrNull { it.type == "Audio" && it.isDefault == true }
        ?: source?.mediaStreams?.firstOrNull { it.type == "Audio" }
    describeAudioStream(audio).takeIf { it.isNotEmpty() }?.let { rows += InfoRow("audio", "音频", it) }
    speed?.let { rows += InfoRow("speed", "网速", it.removePrefix("网速 ")) }
    debug?.engine?.bufferedAheadMs?.let { rows += InfoRow("buffer", "缓冲", "前方 ${(it / 1000).roundToInt()} 秒") }
    stats?.droppedFrames?.let { rows += InfoRow("dropped", "丢帧", "$it") }
    stats?.displayHz?.let { rows += InfoRow("display", "屏幕", "${rateText(it)} Hz") }
    return rows
}

/** 面板开着时每秒问一次上游（[PlayController.debug]：内核的缓冲、硬解、丢帧、刷新率）。 */
@Composable
fun rememberPlayInfo(controller: PlayController, snap: PlayerSnapshot, speed: String?): List<InfoRow> {
    val debug by produceState<PlayerDebug?>(null, controller) {
        while (true) {
            value = runCatching { controller.debug() }.getOrNull()
            delay(1_000)
        }
    }
    return remember(snap, debug, speed) { playInfoRows(snap, debug, speed) }
}

/** 页边面板里的只读几行：左边小字名、右边值（长的折两行）。 */
@Composable
fun PanelInfo(rows: List<InfoRow>) {
    val colors = Guga.colors
    val t = Guga.player
    Column(Modifier.fillMaxWidth().testTag("play-info")) {
        for (r in rows) {
            Row(Modifier.fillMaxWidth().heightIn(min = 26.dp * t.k).padding(vertical = 3.dp * t.k).testTag("play-info-${r.key}"), verticalAlignment = Alignment.CenterVertically) {
                BasicText(r.label, Modifier.width(40.dp * t.k), style = Guga.song(t.note, color = colors.dim), maxLines = 1)
                BasicText(r.value, Modifier.weight(1f), style = Guga.song(t.note, color = colors.ink), maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Rule()
        }
    }
}
