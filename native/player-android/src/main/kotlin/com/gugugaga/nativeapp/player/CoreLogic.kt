package com.gugugaga.nativeapp.player

import com.gugugaga.app.player.AspectMode
import com.gugugaga.app.player.PlayerEvent
import com.gugugaga.core.EngineId
import java.util.Locale







object TrackIds {

    fun exo(prefix: Char, group: Int, track: Int): String = "$prefix$group.$track"


    fun parseExo(id: String, prefix: Char): Pair<Int, Int>? {
        if (id.length < 2 || id[0] != prefix) return null
        val parts = id.substring(1).split('.')
        if (parts.size != 2) return null
        val g = parts[0].toIntOrNull() ?: return null
        val t = parts[1].toIntOrNull() ?: return null
        if (g < 0 || t < 0) return null
        return g to t
    }


    fun mpv(prefix: Char, mpvId: Int): String = "$prefix$mpvId"


    fun parseMpv(id: String, prefix: Char): Int? {
        if (id.length < 2 || id[0] != prefix) return null
        return id.substring(1).toIntOrNull()?.takeIf { it >= 0 }
    }
}


object CodecNames {
    private val byMime = mapOf(
        "audio/ac3" to "ac3", "audio/eac3" to "eac3", "audio/eac3-joc" to "eac3", "audio/vnd.dts" to "dts", "audio/vnd.dts.hd" to "dtshd",
        "audio/vnd.dts.hd;profile=lbr" to "dtshd", "audio/vnd.dts.uhd;profile=p2" to "dtsx", "audio/true-hd" to "truehd", "audio/mp4a-latm" to "aac",
        "audio/mpeg" to "mp3", "audio/mpeg-l2" to "mp2", "audio/opus" to "opus", "audio/vorbis" to "vorbis", "audio/flac" to "flac",
        "audio/raw" to "pcm", "audio/alac" to "alac", "audio/av3a" to "av3a",
        "video/avc" to "h264", "video/hevc" to "hevc", "video/dolby-vision" to "dolby-vision", "video/av01" to "av1", "video/x-vnd.on2.vp9" to "vp9",
        "video/x-vnd.on2.vp8" to "vp8", "video/mp4v-es" to "mpeg4", "video/mpeg2" to "mpeg2", "video/wvc1" to "vc1", "video/x-ms-wmv" to "wmv",
        "text/vtt" to "vtt", "application/x-subrip" to "srt", "text/x-ssa" to "ass", "application/pgs" to "pgs", "application/dvbsubs" to "dvbsub",
        "application/vobsub" to "vobsub", "application/x-media3-cues" to "text",
    )

    fun fromMime(mime: String?): String? {
        if (mime.isNullOrEmpty()) return null
        val m = mime.lowercase(Locale.ROOT)
        return byMime[m] ?: m.substringAfter('/').removePrefix("x-").removePrefix("vnd.")
    }
}


fun normalizeLang(lang: String?): String? {
    val l = lang?.trim()?.lowercase(Locale.ROOT)
    return if (l.isNullOrEmpty() || l == "und" || l == "unk" || l == "zxx") null else l
}


fun channelLabel(channels: Int?): String? = when {
    channels == null || channels <= 0 -> null
    channels == 1 -> "1.0"
    channels == 2 -> "2.0"
    channels == 6 -> "5.1"
    channels == 8 -> "7.1"
    else -> "${channels}ch"
}


fun describeTrack(lang: String?, codec: String?, channels: Int?, displayLocale: Locale = Locale.getDefault()): String {
    val langName = lang?.let { l ->
        Locale.forLanguageTag(l).getDisplayLanguage(displayLocale).takeIf { it.isNotBlank() && !it.equals(l, ignoreCase = true) } ?: l
    }
    return listOfNotNull(langName, codec?.uppercase(Locale.ROOT), channelLabel(channels)).joinToString(" ").ifBlank { "Track" }
}





fun subtitleMime(format: String?, url: String): String? {
    val fromUrl = url.substringBefore('?').substringBefore('#').substringAfterLast('/').let { seg -> if ('.' in seg) seg.substringAfterLast('.') else "" }
    val ext = (format ?: fromUrl).lowercase(Locale.ROOT)
    return when (ext) {
        "srt", "subrip" -> "application/x-subrip"
        "vtt", "webvtt" -> "text/vtt"
        "ass", "ssa" -> "text/x-ssa"
        "ttml", "xml", "dfxp" -> "application/ttml+xml"
        "" -> "application/x-subrip"
        else -> null
    }
}


fun looksLikeHls(url: String): Boolean = url.substringBefore('?').substringBefore('#').lowercase(Locale.ROOT).endsWith(".m3u8")







class FirstFrameGate {
    var generation: Int = 0
        private set
    private var rendered = false
    private var pictureOnScreen = false
    private var switched = false
    private var loadedAtMs: Double = 0.0


    fun onLoad(startMs: Double, nowMs: Double): PlayerEvent.SourceSwitching? {
        generation++
        switched = pictureOnScreen
        rendered = false
        loadedAtMs = nowMs
        return if (switched) PlayerEvent.SourceSwitching(generation, startMs) else null
    }


    fun onRendered(positionMs: Double, width: Int?, height: Int?): PlayerEvent.FirstFrame? {
        if (generation == 0 || rendered) return null
        rendered = true
        pictureOnScreen = true
        return PlayerEvent.FirstFrame(generation, positionMs, width, height, switched)
    }


    fun sinceLoad(nowMs: Double): Long = (nowMs - loadedAtMs).toLong().coerceAtLeast(0)


    fun reset() {
        pictureOnScreen = false
        rendered = false
    }

    val hasRendered: Boolean get() = rendered
}


object SnapshotMath {

    fun scaled(width: Int, height: Int, maxWidth: Int): Pair<Int, Int> {
        if (width <= 0 || height <= 0) return 1 to 1
        if (width <= maxWidth) return width to height
        val h = Math.round(height.toDouble() * maxWidth / width).toInt().coerceAtLeast(1)
        return maxWidth to h
    }






    fun isBlank(argb: IntArray, maxLuma: Int = 10, minBrightShare: Double = 0.01): Boolean {
        if (argb.isEmpty()) return true
        var bright = 0
        for (p in argb) {
            val r = (p shr 16) and 0xFF
            val g = (p shr 8) and 0xFF
            val b = p and 0xFF
            val y = (r * 299 + g * 587 + b * 114) / 1000
            if (y > maxLuma) bright++
        }
        return bright.toDouble() / argb.size < minBrightShare
    }
}


data class PxRect(val x: Int, val y: Int, val w: Int, val h: Int)

object LayoutMath {

    fun viewportPx(x: Int, y: Int, w: Int, h: Int, density: Float): PxRect {
        val d = if (density > 0f) density else 1f
        return PxRect(Math.round(x * d), Math.round(y * d), Math.round(w * d).coerceAtLeast(1), Math.round(h * d).coerceAtLeast(1))
    }


    fun forcedRatio(mode: AspectMode): Double? = when (mode) {
        AspectMode.Ratio16x9 -> 16.0 / 9.0
        AspectMode.Ratio4x3 -> 4.0 / 3.0
        else -> null
    }


    fun fitRatio(w: Int, h: Int, ratio: Double): PxRect {
        if (w <= 0 || h <= 0 || ratio <= 0) return PxRect(0, 0, w.coerceAtLeast(0), h.coerceAtLeast(0))
        return if (w.toDouble() / h > ratio) {
            val bw = Math.round(h * ratio).toInt()
            PxRect((w - bw) / 2, 0, bw, h)
        } else {
            val bh = Math.round(w / ratio).toInt()
            PxRect(0, (h - bh) / 2, w, bh)
        }
    }


    fun pipRational(aspect: Float): Pair<Int, Int> {
        val a = if (aspect > 0f && !aspect.isNaN()) aspect else 16f / 9f
        val r = a.coerceIn(1f / 2.39f + 0.001f, 2.39f - 0.001f)
        return Math.round(r * 1000) to 1000
    }
}


fun mpvAspect(mode: AspectMode): Triple<Boolean, Double, String> = when (mode) {
    AspectMode.Contain -> Triple(true, 0.0, "no")
    AspectMode.Cover -> Triple(true, 1.0, "no")
    AspectMode.Fill -> Triple(false, 0.0, "no")
    AspectMode.Ratio16x9 -> Triple(true, 0.0, "16:9")
    AspectMode.Ratio4x3 -> Triple(true, 0.0, "4:3")
}


enum class VlcScale { BestFit, FitScreen, Fill, Ratio16x9, Ratio4x3 }







fun vlcScale(mode: AspectMode): VlcScale = when (mode) {
    AspectMode.Contain -> VlcScale.BestFit
    AspectMode.Cover -> VlcScale.FitScreen
    AspectMode.Fill -> VlcScale.Fill
    AspectMode.Ratio16x9 -> VlcScale.Ratio16x9
    AspectMode.Ratio4x3 -> VlcScale.Ratio4x3
}







fun vlcExternalSubtitleIds(spuIds: List<Int>, externalCount: Int): Set<Int> {
    if (externalCount <= 0 || spuIds.size < externalCount) return emptySet()
    return spuIds.takeLast(externalCount).toSet()
}










fun vlcSubtitleNeedsRefill(current: Int, wanted: Int, playing: Boolean): Boolean = playing && wanted >= 0 && wanted != current






fun vlcRefillPositionMs(reportedMs: Long, timeSeen: Boolean, loadStartMs: Long): Long =
    if (timeSeen || reportedMs > 0) reportedMs else maxOf(0L, loadStartMs)








fun vlcRebuildForStyle(built: List<String>?, wanted: List<String>, hasLoad: Boolean, started: Boolean): Boolean =
    built != null && built != wanted && hasLoad && !started






object KeyRemap {
    const val KEYCODE_HEADSETHOOK = 79
    const val KEYCODE_MEDIA_PLAY_PAUSE = 85
    const val KEYCODE_MEDIA_REWIND = 89
    const val KEYCODE_MEDIA_FAST_FORWARD = 90
    const val KEYCODE_MEDIA_STEP_FORWARD = 274
    const val KEYCODE_MEDIA_STEP_BACKWARD = 275

    fun normalize(keyCode: Int): Int = when (keyCode) {
        KEYCODE_HEADSETHOOK -> KEYCODE_MEDIA_PLAY_PAUSE
        KEYCODE_MEDIA_STEP_FORWARD -> KEYCODE_MEDIA_FAST_FORWARD
        KEYCODE_MEDIA_STEP_BACKWARD -> KEYCODE_MEDIA_REWIND
        else -> keyCode
    }
}


object ClockMath {

    fun exoMs(v: Long): Long = if (v < 0) 0 else v

    fun secondsToMs(s: Double?): Long = if (s == null || s.isNaN() || s < 0) 0 else (s * 1000.0).toLong()
}
























object ScrubSeek {
    const val KEYFRAME_JUMP_MS = 60_000L

    fun keyframe(fromMs: Long, toMs: Long): Boolean = kotlin.math.abs(toMs - fromMs) > KEYFRAME_JUMP_MS
}

object StartupSeek {

    const val MPV_KEYFRAME = "no"


    const val MPV_RESTORE = "default"

    sealed interface Step {

        data class MpvHrSeek(val value: String) : Step


        data object ExoClosestSync : Step


        data object PrepareAtPosition : Step


        data object RestoreAfterFirstFrame : Step
    }


    fun isOpeningSeek(startMs: Long?): Boolean = startMs != null && startMs > 0


    fun steps(engine: EngineId, startMs: Long?): List<Step> {
        if (!isOpeningSeek(startMs)) return listOf(Step.PrepareAtPosition)
        return when (engine) {
            EngineId.Mpv -> listOf(Step.MpvHrSeek(MPV_KEYFRAME), Step.PrepareAtPosition, Step.RestoreAfterFirstFrame)
            EngineId.Exoplayer -> listOf(Step.ExoClosestSync, Step.PrepareAtPosition, Step.RestoreAfterFirstFrame)
            EngineId.Vlc, EngineId.Web -> listOf(Step.PrepareAtPosition)
        }
    }


    fun mpvHrSeek(startMs: Long?): String? = steps(EngineId.Mpv, startMs).filterIsInstance<Step.MpvHrSeek>().firstOrNull()?.value


    fun keyframeOpening(engine: EngineId, startMs: Long?): Boolean = steps(engine, startMs).any { it is Step.RestoreAfterFirstFrame }
}
