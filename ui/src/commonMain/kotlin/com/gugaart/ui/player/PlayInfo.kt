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
import com.gugaart.ui.components.APP_NAME
import com.gugaart.ui.components.Rule
import com.gugaart.ui.data.namedAfterFile
import com.gugaart.ui.data.trackName
import com.gugaart.ui.subtitle.LocalSubtitles
import com.gugaart.ui.theme.Guga
import com.gugaart.ui.tvbox.TvBoxRef
import com.gugugaga.app.player.PlayController
import com.gugugaga.app.player.PlayerDebug
import com.gugugaga.app.player.PlayerSnapshot
import com.gugugaga.app.player.playInfoText
import com.gugugaga.core.PlaybackMode
import com.gugugaga.core.describeAudioStream
import com.gugugaga.core.formatBitrate
import com.gugugaga.core.hdrLabel
import com.gugugaga.core.resolutionLabel
import com.gugugaga.core.videoCodecLabel
import kotlinx.coroutines.delay
import kotlin.math.roundToInt
import kotlin.math.roundToLong








const val INFO_WORD = "信息"

@Immutable
data class InfoRow(val key: String, val label: String, val value: String)

private fun modeWord(m: PlaybackMode): String = when (m) {
    PlaybackMode.Direct -> "直接播放"
    PlaybackMode.Remux -> "转封装"
    PlaybackMode.Transcode -> "转码"
}


private fun sourceWord(kind: String, tvbox: Boolean): String? = when (kind) {
    "strm-target" -> "strm 直连"
    "emby" -> if (tvbox) "订阅站点" else "服务器中转"
    else -> null
}






internal fun copiedPlayInfo(snap: PlayerSnapshot, debug: PlayerDebug?, secret: Boolean = false): String {
    if (secret) return copiedPlayInfo(snap.copy(title = "", subtitle = ""), debug)
    val relay = snap.source?.takeIf { it.kind == "emby" }
        ?.let { it.copy(label = listOfNotNull(sourceWord(it.kind, TvBoxRef.parse(snap.itemId) != null), "加速器".takeIf { snap.accelerated }).joinToString(" · ")) }
    return playInfoText(if (relay == null) snap else snap.copy(source = relay), debug).replaceFirst("咕咕嘎嘎播放器", APP_NAME).lines()
        .joinToString("\n") { if (it.startsWith(SUBTITLE_LINE)) SUBTITLE_LINE + copiedSubtitle(snap) else it }
}

private const val SUBTITLE_LINE = "字幕："


private fun copiedSubtitle(snap: PlayerSnapshot): String {
    val now = snap.subtitleIndex ?: return "关"
    val own = snap.resolved?.mediaSource?.mediaStreams.orEmpty().firstOrNull { it.index == now }
    if (now > -LocalSubtitles.BASE_INDEX && now < LocalSubtitles.BASE_INDEX) {

        return if (own != null && namedAfterFile(own)) trackName(own.copy(title = null, displayTitle = null)).text else subtitleWordValue(snap)
    }
    val online = now < 0 || own?.title?.startsWith(ONLINE_SUBTITLE) == true
    return if (online) ONLINE_SUBTITLE else "本机字幕"
}


private const val ONLINE_SUBTITLE = "在线字幕"


internal fun rateText(v: Double): String {
    val r = (v * 1000).roundToLong()
    val whole = r / 1000
    val frac = (r % 1000).toString().padStart(3, '0').trimEnd('0')
    return if (frac.isEmpty()) "$whole" else "$whole.$frac"
}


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
    val from = listOfNotNull(snap.mode?.let(::modeWord), snap.source?.kind?.let { sourceWord(it, TvBoxRef.parse(snap.itemId) != null) }, "多连接".takeIf { snap.accelerated }).joinToString(" · ")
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
    debug?.engine?.bufferedAheadMs?.let { rows += InfoRow("buffer", "缓冲", "${(it / 1000).roundToInt()} 秒") }
    stats?.droppedFrames?.let { rows += InfoRow("dropped", "丢帧", "$it") }
    stats?.displayHz?.let { rows += InfoRow("display", "屏幕", "${rateText(it)} Hz") }
    return rows
}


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
