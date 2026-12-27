package com.gugaart.ui.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gugaart.ui.theme.Guga
import com.gugaart.ui.theme.GugaColors
import com.gugugaga.app.player.PlayPhase
import com.gugugaga.app.player.PlayerSnapshot
import com.gugugaga.core.MediaSourceInfo
import com.gugugaga.core.MediaStream
import com.gugugaga.core.audioCodecLabel
import com.gugugaga.core.defaultVideoStream
import com.gugugaga.core.hdrLabel
import kotlinx.coroutines.delay




















@Immutable
data class AvCaps(val hdr10: Boolean, val hdr10Plus: Boolean, val hlg: Boolean, val dolbyVision: Boolean, val dolbyVisionDualLayer: Boolean = true)





object DeviceAv {
    var caps: AvCaps? = null
}


const val FORMAT_FLASH_MS = 5_000L


enum class AvKind { Uhd4k, DolbyVision, Hdr10Plus, Hdr10, Hlg, Hdr, Atmos, DtsX, DtsHdMa, TrueHd }


@Immutable
data class FormatBadge(val kind: AvKind, val zh: String, val en: String?, val supported: Boolean?, val note: String?)

private const val SOUND_NOTE = "由音箱 / 功放解码"


fun doviDualLayer(stream: MediaStream?): Boolean =
    Regex("""(?:dovi)?profile\s*7""").containsMatchIn((stream?.extendedVideoSubType ?: "").lowercase())


fun doviFallback(stream: MediaStream?): String? {
    val sub = (stream?.extendedVideoSubType ?: "").lowercase()
    val profile = Regex("""(?:dovi)?profile\s*(\d)(\d)?""").find(sub)?.let { it.groupValues[1] + it.groupValues[2] }
    return when {
        profile == null -> null
        profile.startsWith("7") || profile == "81" || profile == "8" -> "HDR10"
        profile == "84" -> "HLG"
        profile.startsWith("5") -> "SDR"
        else -> null
    }
}





fun hdrKind(video: MediaStream?): String? {
    val label = hdrLabel(video)
    if (label != null && label != "HDR") return label
    val r = (video?.videoRange ?: "").lowercase().replace(" ", "")
    return when {
        "dolbyvision" in r || "dovi" in r -> "Dolby Vision"
        "hdr10+" in r || "hdr10plus" in r -> "HDR10+"
        "hdr10" in r -> "HDR10"
        "hlg" in r -> "HLG"
        else -> label
    }
}


fun formatBadges(source: MediaSourceInfo?, audioIndex: Int?, caps: AvCaps?): List<FormatBadge> {
    if (source == null) return emptyList()
    val streams = source.mediaStreams
    val out = ArrayList<FormatBadge>(2)
    val video = defaultVideoStream(streams)
    fun plain() = "本设备以 SDR 显示"

    if ((video?.width ?: 0) >= 3800 || (video?.height ?: 0) >= 2000) out += FormatBadge(AvKind.Uhd4k, "4K 超高清", "ULTRA HD", null, null)
    when (hdrKind(video)) {
        "Dolby Vision" -> {
            val fallback = doviFallback(video)

            val shown = caps?.let { it.dolbyVision && (it.dolbyVisionDualLayer || !doviDualLayer(video)) }
            val note = when {
                shown == null || shown -> null

                caps.dolbyVision && fallback == "HDR10" -> "本设备不支持双层，以 HDR10 播放"
                fallback == "HDR10" && caps.hdr10 -> "本设备以 HDR10 显示"
                fallback == "HLG" && caps.hlg -> "本设备以 HLG 显示"
                fallback == null && caps.hdr10 -> "本设备以 HDR 显示"
                else -> plain()
            }
            out += FormatBadge(AvKind.DolbyVision, "杜比视界", "DOLBY VISION", shown, note)
        }
        "HDR10+" -> out += FormatBadge(AvKind.Hdr10Plus, "HDR10+", null, caps?.hdr10Plus, if (caps == null || caps.hdr10Plus) null else if (caps.hdr10) "本设备以 HDR10 显示" else plain())
        "HDR10" -> out += FormatBadge(AvKind.Hdr10, "HDR10", null, caps?.hdr10, if (caps == null || caps.hdr10) null else plain())
        "HLG" -> out += FormatBadge(AvKind.Hlg, "HLG", null, caps?.hlg, if (caps == null || caps.hlg) null else plain())
        "HDR" -> out += FormatBadge(AvKind.Hdr, "HDR", null, caps?.hdr10, if (caps == null || caps.hdr10) null else plain())
    }
    val audios = streams.filter { it.type == "Audio" }
    val audio = audios.firstOrNull { it.index == audioIndex } ?: audios.firstOrNull { it.isDefault == true } ?: audios.firstOrNull()
    val a = audio?.let { audioCodecLabel(it) }.orEmpty()
    when {
        a.contains("Atmos") -> out += FormatBadge(AvKind.Atmos, "杜比全景声", "ATMOS", null, SOUND_NOTE)
        a == "DTS:X" -> out += FormatBadge(AvKind.DtsX, "DTS:X", null, null, SOUND_NOTE)
        a == "DTS-HD MA" -> out += FormatBadge(AvKind.DtsHdMa, "DTS-HD MA", "无损", null, SOUND_NOTE)
        a == "TrueHD" -> out += FormatBadge(AvKind.TrueHd, "TrueHD", "无损", null, SOUND_NOTE)
    }
    return out
}





internal fun avMarkVector(art: AvMarkArt, colors: GugaColors): ImageVector {
    val b = ImageVector.Builder("av-mark", art.width.dp, AV_MARK_HEIGHT.dp, art.width, AV_MARK_HEIGHT)
    fun fill(d: String, color: Color, type: PathFillType = PathFillType.NonZero) {
        b.addPath(PathParser().parsePathString(d).toNodes(), pathFillType = type, fill = SolidColor(color))
    }
    fill(art.plate, colors.badgePlate)
    fill(art.frame, colors.ink, PathFillType.EvenOdd)
    fill(art.hairline, colors.dim, PathFillType.EvenOdd)
    fill(art.word, colors.ink)
    fill(art.flank, colors.dim)
    fill(art.caption, colors.dim)
    return b.build()
}





@Stable
class FormatFlashState internal constructor() {
    var visible: Boolean by mutableStateOf(false)
        internal set
    internal var shown by mutableStateOf(false)
}


@Composable
fun rememberFormatFlash(started: Boolean, key: String, showMs: Long = FORMAT_FLASH_MS): FormatFlashState {
    val state = remember(key) { FormatFlashState() }

    LaunchedEffect(started, state) {
        if (started) state.shown = true
    }


    LaunchedEffect(state.shown, state) {
        if (state.shown) {
            state.visible = true
            delay(showMs)
            state.visible = false
        }
    }
    return state
}


@Composable
fun rememberFormatFlash(snap: PlayerSnapshot, showMs: Long = FORMAT_FLASH_MS): FormatFlashState =
    rememberFormatFlash(started = snap.phase == PlayPhase.Ready && !snap.buffering && badgesOf(snap).isNotEmpty(), key = snap.itemId + "|" + snap.sourceId, showMs = showMs)

@Composable
private fun badgesOf(snap: PlayerSnapshot): List<FormatBadge> =
    remember(snap.resolved?.mediaSource, snap.audioIndex) { formatBadges(snap.resolved?.mediaSource, snap.audioIndex, DeviceAv.caps) }






@Composable
fun FormatFlash(snap: PlayerSnapshot, scale: Float, modifier: Modifier = Modifier, showMs: Long = FORMAT_FLASH_MS, notes: Boolean = true, state: FormatFlashState = rememberFormatFlash(snap, showMs)) {
    FormatFlash(badgesOf(snap), state, scale, modifier, notes)
}





@Composable
fun FormatFlash(badges: List<FormatBadge>, started: Boolean, key: String, scale: Float, modifier: Modifier = Modifier, showMs: Long = FORMAT_FLASH_MS, notes: Boolean = true) {
    FormatFlash(badges, rememberFormatFlash(started && badges.isNotEmpty(), key, showMs), scale, modifier, notes)
}

@Composable
private fun FormatFlash(badges: List<FormatBadge>, state: FormatFlashState, scale: Float, modifier: Modifier, notes: Boolean) {
    if (badges.isEmpty()) return
    AnimatedVisibility(state.visible, modifier, enter = fadeIn(tween(260)), exit = fadeOut(tween(600))) {
        FormatBadgeRow(badges, scale, notes = notes)
    }
}


fun formatNoteSp(scale: Float, tv: Boolean): Float = (10f * scale).let { if (tv) maxOf(it, 22f) else it }


fun formatNoteLine(badges: List<FormatBadge>): String? =
    badges.filter { it.note != null }.joinToString("　·　") { "${it.zh}：${it.note}" }.takeIf { it.isNotEmpty() }







@Composable
fun FormatBadgeRow(badges: List<FormatBadge>, scale: Float, modifier: Modifier = Modifier, notes: Boolean = true) {
    if (badges.isEmpty()) return
    val colors = Guga.colors
    val noteLine = if (notes) formatNoteLine(badges) else null
    Column(modifier.testTag("format-badges")) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp * scale), verticalAlignment = Alignment.CenterVertically) {
            for (b in badges) {

                val art = AV_MARK_ART[b.kind] ?: continue
                val mark = remember(art, colors) { avMarkVector(art, colors) }


                Image(mark, listOfNotNull(b.zh, b.en).joinToString(" "), Modifier.size(art.width.dp * scale, AV_MARK_HEIGHT.dp * scale).testTag("format-${b.kind.name.lowercase()}"))
            }
        }
        if (noteLine != null) {
            val size = formatNoteSp(scale, Guga.uiMode == com.gugugaga.ds.theme.UiMode.Tv)

            val phone = Guga.uiMode == com.gugugaga.ds.theme.UiMode.Phone
            val plate = if (phone) Modifier.background(colors.badgePlate).padding(horizontal = 8.dp * scale, vertical = 2.dp * scale) else Modifier
            BasicText(noteLine, Modifier.padding(top = (if (phone) 4.dp else 5.dp) * scale).testTag("format-note").then(plate), style = Guga.note(size.sp, colors.dim), maxLines = 2)
        }
    }
}
