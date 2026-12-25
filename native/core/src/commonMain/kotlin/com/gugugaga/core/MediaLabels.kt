package com.gugugaga.core






fun resolutionLabel(width: Int?, height: Int?): String {
    val w = width ?: 0
    val h = height ?: 0
    if (w == 0 && h == 0) return ""
    if (w >= 7000 || h >= 4000) return "8K"
    if (w >= 3200 || h >= 2000) return "4K"
    if (w >= 2400 || h >= 1400) return "1440p"
    if (w >= 1800 || h >= 1000) return "1080p"
    if (w >= 1200 || h >= 700) return "720p"
    return "SD"
}

private val VIDEO_CODEC_LABELS: Map<String, String> = mapOf(
    "h264" to "H.264", "avc" to "H.264", "hevc" to "HEVC", "h265" to "HEVC", "av1" to "AV1", "vp9" to "VP9", "vp8" to "VP8",
    "mpeg2video" to "MPEG-2", "mpeg1video" to "MPEG-1", "mpeg4" to "MPEG-4", "msmpeg4v3" to "MPEG-4", "msmpeg4v2" to "MPEG-4",
    "vc1" to "VC-1", "wmv3" to "WMV", "wmv2" to "WMV", "theora" to "Theora", "prores" to "ProRes", "mjpeg" to "MJPEG",
)

fun videoCodecLabel(codec: String?): String {
    if (codec.isNullOrEmpty()) return ""
    return VIDEO_CODEC_LABELS[codec.lowercase()] ?: codec.uppercase()
}


fun hdrLabel(stream: MediaStream?): String? {
    if (stream == null) return null
    val ext = (stream.extendedVideoType ?: "").lowercase()
    val sub = (stream.extendedVideoSubType ?: "").lowercase()
    val title = "${stream.displayTitle ?: ""} ${stream.title ?: ""}".lowercase()
    if (ext == "dolbyvision" || sub.startsWith("dovi") || Regex("dolby\\s*vision|(?<![A-Za-z0-9_])dovi(?![A-Za-z0-9_])").containsMatchIn(title)) return "Dolby Vision"
    if (ext == "hdr10plus" || sub.startsWith("hdr10plus") || Regex("hdr10\\+|hdr10plus").containsMatchIn(title)) return "HDR10+"
    if (ext == "hdr10" || sub == "hdr10" || title.contains("hdr10")) return "HDR10"
    if (ext == "hyperloggamma" || sub == "hyperloggamma" || Regex("(?<![A-Za-z0-9_])hlg(?![A-Za-z0-9_])").containsMatchIn(title)) return "HLG"
    val transfer = (stream.colorTransfer ?: "").lowercase()
    if (transfer == "smpte2084") return "HDR10"
    if (transfer == "arib-std-b67") return "HLG"
    if ((stream.videoRange ?: "").uppercase() == "HDR") return "HDR"
    return null
}


fun describeVideoStream(stream: MediaStream?): String {
    if (stream == null) return ""
    return listOf(resolutionLabel(stream.width, stream.height), videoCodecLabel(stream.codec), hdrLabel(stream) ?: "")
        .filter { it.isNotEmpty() }
        .joinToString(" ")
}






fun channelLabel(stream: MediaStream): String {
    val layout = (stream.channelLayout ?: "").lowercase()
    Regex("^(\\d+)\\.(\\d)").find(layout)?.let { return "${it.groupValues[1]}.${it.groupValues[2]}" }
    if (layout.startsWith("stereo")) return "2.0"
    if (layout.startsWith("mono")) return "1.0"
    return when (stream.channels) {
        1 -> "1.0"
        2 -> "2.0"
        3 -> "2.1"
        4 -> "4.0"
        5 -> "5.0"
        6 -> "5.1"
        7 -> "6.1"
        8 -> "7.1"
        else -> if (stream.channels != null && stream.channels != 0) "${stream.channels}ch" else ""
    }
}

fun audioCodecLabel(stream: MediaStream): String {
    val codec = (stream.codec ?: "").lowercase()
    if (codec.isEmpty()) return ""
    val profile = (stream.profile ?: "").lowercase()
    val text = "${stream.title ?: ""} ${stream.displayTitle ?: ""} ${stream.profile ?: ""}".lowercase()
    val atmos = text.contains("atmos")
    return when (codec) {
        "truehd" -> if (atmos) "TrueHD Atmos" else "TrueHD"
        "eac3" -> if (atmos) "DD+ Atmos" else "DD+"
        "ac3" -> "AC3"
        "dts", "dca" -> when {
            Regex("dts:x|dts-x|dtsx").containsMatchIn(text) -> "DTS:X"
            profile.contains("ma") -> "DTS-HD MA"
            profile.contains("hra") || profile.contains("hi-res") || profile.contains("high res") -> "DTS-HD HRA"
            profile.contains("es") -> "DTS-ES"
            else -> "DTS"
        }
        "aac" -> "AAC"
        "mp3" -> "MP3"
        "mp2" -> "MP2"
        "flac" -> "FLAC"
        "opus" -> "Opus"
        "vorbis" -> "Vorbis"
        "alac" -> "ALAC"
        "wmapro", "wmav2" -> "WMA"
        else -> if (codec.startsWith("pcm")) "PCM" else codec.uppercase()
    }
}


fun describeAudioStream(stream: MediaStream?): String {
    if (stream == null) return ""
    return listOf(audioCodecLabel(stream), channelLabel(stream)).filter { it.isNotEmpty() }.joinToString(" ")
}





private val SUBTITLE_CODEC_LABELS: Map<String, String> = mapOf(
    "subrip" to "SRT", "srt" to "SRT", "ass" to "ASS", "ssa" to "SSA", "webvtt" to "VTT", "vtt" to "VTT", "mov_text" to "TX3G",
    "pgssub" to "PGS", "hdmv_pgs_subtitle" to "PGS", "dvdsub" to "VobSub", "dvd_subtitle" to "VobSub", "vobsub" to "VobSub",
    "dvbsub" to "DVB", "dvb_subtitle" to "DVB", "sub" to "SUB", "microdvd" to "SUB", "ttml" to "TTML", "smi" to "SMI",
    "eia_608" to "CC", "cc_dec" to "CC",
)

fun subtitleCodecLabel(codec: String?): String {
    if (codec.isNullOrEmpty()) return ""
    return SUBTITLE_CODEC_LABELS[codec.lowercase()] ?: codec.uppercase()
}


fun isImageSubtitleCodec(codec: String?): Boolean =
    (codec ?: "").lowercase() in setOf("pgssub", "hdmv_pgs_subtitle", "dvdsub", "dvd_subtitle", "vobsub", "dvbsub", "dvb_subtitle", "xsub")

enum class LabelLocale { Zh, En }

private class Words(val default: String, val forced: String, val external: String, val sdh: String, val track: String)

private val WORDS_ZH = Words("默认", "强制", "外挂", "听障", "轨道")
private val WORDS_EN = Words("Default", "Forced", "External", "SDH", "Track")

private fun words(locale: LabelLocale) = if (locale == LabelLocale.Zh) WORDS_ZH else WORDS_EN


fun describeSubtitleStream(stream: MediaStream, locale: LabelLocale = LabelLocale.Zh): String {
    val w = words(locale)
    val lang = stream.displayLanguage?.takeIf { it.isNotEmpty() } ?: stream.language?.takeIf { it.isNotEmpty() } ?: ""
    val title = if (!stream.title.isNullOrEmpty() && stream.title != lang) stream.title else ""
    val parts = ArrayList<String>()
    parts.add(lang.ifEmpty { title.ifEmpty { "${w.track} ${stream.index}" } })
    if (lang.isNotEmpty() && title.isNotEmpty()) parts[0] = "$lang ($title)"
    val codec = subtitleCodecLabel(stream.codec)
    if (codec.isNotEmpty()) parts.add(codec)
    if (stream.isExternal == true) parts.add(w.external)
    if (stream.isForced == true) parts.add(w.forced)
    if (stream.isHearingImpaired == true) parts.add(w.sdh)
    if (stream.isDefault == true) parts.add(w.default)
    return parts.joinToString(" · ")
}


fun describeAudioTrack(stream: MediaStream, locale: LabelLocale = LabelLocale.Zh): String {
    val w = words(locale)
    val lang = stream.displayLanguage?.takeIf { it.isNotEmpty() } ?: stream.language?.takeIf { it.isNotEmpty() } ?: ""
    val title = if (!stream.title.isNullOrEmpty() && stream.title != lang) stream.title else ""
    val head = if (lang.isNotEmpty() && title.isNotEmpty()) "$lang ($title)" else lang.ifEmpty { title.ifEmpty { "${w.track} ${stream.index}" } }
    val parts = arrayListOf(head, describeAudioStream(stream))
    if (stream.isForced == true) parts.add(w.forced)
    if (stream.isDefault == true) parts.add(w.default)
    return parts.filter { it.isNotEmpty() }.joinToString(" · ")
}





fun defaultVideoStream(streams: List<MediaStream>?): MediaStream? = streams?.firstOrNull { it.type == "Video" }
fun audioStreams(streams: List<MediaStream>?): List<MediaStream> = (streams ?: emptyList()).filter { it.type == "Audio" }
fun subtitleStreams(streams: List<MediaStream>?): List<MediaStream> = (streams ?: emptyList()).filter { it.type == "Subtitle" }





fun describeMediaStreams(streams: List<MediaStream>?, audioStreamIndex: Int? = null, defaultAudioStreamIndex: Int? = null): String {
    if (streams.isNullOrEmpty()) return ""
    val video = defaultVideoStream(streams)
    val audios = audioStreams(streams)
    val wanted = audioStreamIndex ?: defaultAudioStreamIndex
    val audio = (if (wanted != null) audios.firstOrNull { it.index == wanted } else null) ?: audios.firstOrNull { it.isDefault == true } ?: audios.firstOrNull()
    return listOf(describeVideoStream(video), describeAudioStream(audio)).filter { it.isNotEmpty() }.joinToString(" · ")
}

fun describeMediaSource(source: MediaSourceInfo, audioStreamIndex: Int? = null): String =
    describeMediaStreams(source.mediaStreams, audioStreamIndex, source.defaultAudioStreamIndex)


fun describeVersion(source: MediaSourceInfo): String = listOf(
    source.name ?: "",
    describeMediaSource(source),
    formatFileSize(source.size),
    formatBitrate(source.bitrate),
).filter { it.isNotEmpty() }.joinToString(" · ")
