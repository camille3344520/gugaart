package com.gugugaga.core

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable


@Serializable
enum class EngineId(val id: String) {
    @SerialName("web")
    Web("web"),

    @SerialName("exoplayer")
    Exoplayer("exoplayer"),
    @SerialName("mpv")
    Mpv("mpv"),

    @SerialName("vlc")
    Vlc("vlc"),
    ;

    companion object {
        fun fromId(id: String): EngineId? = entries.firstOrNull { it.id == id }
    }
}

const val ANY = "*"





@Serializable
data class PlaybackCaps(

    val containers: List<String>,
    val videoCodecs: List<String>,
    val audioCodecs: List<String>,

    val maxAudioChannels: Int,

    val transcodeAudioChannels: Int,

    val maxVideoBitDepth: Int? = null,
    val maxWidth: Int? = null,
    val maxHeight: Int? = null,

    val h264MaxLevel: Int? = null,
    val h264Profiles: List<String>? = null,
    val hevcProfiles: List<String>? = null,
    val allowAnamorphic: Boolean,
    val allowInterlaced: Boolean,
    val subtitles: SubtitleCaps,

    val hls: HlsCaps,

    val hdr: HdrCaps,
)

@Serializable
data class SubtitleCaps(

    val embed: List<String>,

    val external: List<String>,
)

@Serializable
data class HlsCaps(val video: List<String>, val audio: List<String>, val container: String)
@Serializable
data class HdrCaps(val hdr10: Boolean, val hdr10Plus: Boolean, val hlg: Boolean, val dolbyVision: Boolean)


@Serializable
data class PlaybackCapsPatch(
    val containers: List<String>? = null,
    val videoCodecs: List<String>? = null,
    val audioCodecs: List<String>? = null,
    val maxAudioChannels: Int? = null,
    val transcodeAudioChannels: Int? = null,
    val maxVideoBitDepth: Int? = null,
    val maxWidth: Int? = null,
    val maxHeight: Int? = null,
    val h264MaxLevel: Int? = null,
    val h264Profiles: List<String>? = null,
    val hevcProfiles: List<String>? = null,
    val allowAnamorphic: Boolean? = null,
    val allowInterlaced: Boolean? = null,
    val subtitles: SubtitleCapsPatch? = null,
    val hls: HlsCapsPatch? = null,
    val hdr: HdrCapsPatch? = null,
)

@Serializable
data class SubtitleCapsPatch(val embed: List<String>? = null, val external: List<String>? = null)

@Serializable
data class HlsCapsPatch(val video: List<String>? = null, val audio: List<String>? = null, val container: String? = null)

@Serializable
data class HdrCapsPatch(val hdr10: Boolean? = null, val hdr10Plus: Boolean? = null, val hlg: Boolean? = null, val dolbyVision: Boolean? = null)

private val ALL_SUBTITLE_FORMATS = listOf(
    "srt", "subrip", "ass", "ssa", "vtt", "webvtt", "pgssub", "dvdsub", "dvbsub", "mov_text", "sub", "microdvd", "smi", "ttml",
)


fun defaultCaps(engine: EngineId, webHevc: Boolean = false): PlaybackCaps = when (engine) {
    EngineId.Web -> {
        val hevc = webHevc
        PlaybackCaps(
            containers = listOf("mp4", "m4v", "mov", "webm", "mkv"),
            videoCodecs = listOf("h264") + (if (hevc) listOf("hevc") else emptyList()) + listOf("vp8", "vp9", "av1"),
            audioCodecs = listOf("aac", "mp3", "opus", "flac", "vorbis"),
            maxAudioChannels = 6,
            transcodeAudioChannels = 2,
            maxVideoBitDepth = if (hevc) 10 else 8,
            h264MaxLevel = 51,
            h264Profiles = listOf("high", "main", "baseline", "constrained baseline"),
            hevcProfiles = listOf("main", "main 10"),
            allowAnamorphic = false,
            allowInterlaced = false,
            subtitles = SubtitleCaps(embed = emptyList(), external = listOf("vtt", "ass", "ssa")),
            hls = HlsCaps(video = listOf("h264"), audio = listOf("aac", "mp3"), container = "ts"),
            hdr = HdrCaps(hdr10 = hevc, hdr10Plus = false, hlg = hevc, dolbyVision = false),
        )
    }
    EngineId.Exoplayer -> PlaybackCaps(
        containers = listOf("mp4", "m4v", "mov", "mkv", "webm", "ts", "mpegts", "m2ts", "mpeg", "mpg", "flv"),
        videoCodecs = listOf("h264", "hevc", "vp8", "vp9", "av1", "mpeg2video", "mpeg4"),
        audioCodecs = listOf("aac", "mp3", "mp2", "ac3", "eac3", "opus", "flac", "vorbis", "alac", "pcm_s16le", "pcm_s24le"),
        maxAudioChannels = 6,
        transcodeAudioChannels = 6,
        maxVideoBitDepth = 10,
        h264MaxLevel = 51,
        h264Profiles = listOf("high", "main", "baseline", "constrained baseline", "high 10"),
        hevcProfiles = listOf("main", "main 10"),
        allowAnamorphic = true,
        allowInterlaced = true,
        subtitles = SubtitleCaps(
            embed = listOf("srt", "subrip", "ass", "ssa", "vtt", "webvtt", "ttml", "mov_text", "pgssub", "dvbsub"),
            external = listOf("srt", "vtt", "ass", "ssa", "ttml"),
        ),
        hls = HlsCaps(video = listOf("h264", "hevc"), audio = listOf("aac", "ac3", "eac3"), container = "ts"),
        hdr = HdrCaps(hdr10 = true, hdr10Plus = false, hlg = true, dolbyVision = false),
    )
    EngineId.Mpv, EngineId.Vlc -> PlaybackCaps(
        containers = listOf(ANY),
        videoCodecs = listOf(ANY),
        audioCodecs = listOf(ANY),
        maxAudioChannels = 8,
        transcodeAudioChannels = 6,
        allowAnamorphic = true,
        allowInterlaced = true,
        subtitles = SubtitleCaps(embed = ALL_SUBTITLE_FORMATS, external = listOf("srt", "subrip", "vtt", "ass", "ssa", "sub", "smi", "ttml")),
        hls = HlsCaps(video = listOf("h264", "hevc"), audio = listOf("aac", "ac3", "eac3"), container = "ts"),
        hdr = HdrCaps(hdr10 = true, hdr10Plus = true, hlg = true, dolbyVision = false),
    )
}


fun resolveCaps(engine: EngineId, overrides: PlaybackCapsPatch? = null, webHevc: Boolean? = null): PlaybackCaps {
    val base = defaultCaps(engine, webHevc ?: false)
    val o = overrides ?: return base
    return PlaybackCaps(
        containers = o.containers ?: base.containers,
        videoCodecs = o.videoCodecs ?: base.videoCodecs,
        audioCodecs = o.audioCodecs ?: base.audioCodecs,
        maxAudioChannels = o.maxAudioChannels ?: base.maxAudioChannels,
        transcodeAudioChannels = o.transcodeAudioChannels ?: base.transcodeAudioChannels,
        maxVideoBitDepth = o.maxVideoBitDepth ?: base.maxVideoBitDepth,
        maxWidth = o.maxWidth ?: base.maxWidth,
        maxHeight = o.maxHeight ?: base.maxHeight,
        h264MaxLevel = o.h264MaxLevel ?: base.h264MaxLevel,
        h264Profiles = o.h264Profiles ?: base.h264Profiles,
        hevcProfiles = o.hevcProfiles ?: base.hevcProfiles,
        allowAnamorphic = o.allowAnamorphic ?: base.allowAnamorphic,
        allowInterlaced = o.allowInterlaced ?: base.allowInterlaced,
        subtitles = SubtitleCaps(o.subtitles?.embed ?: base.subtitles.embed, o.subtitles?.external ?: base.subtitles.external),
        hls = HlsCaps(o.hls?.video ?: base.hls.video, o.hls?.audio ?: base.hls.audio, o.hls?.container ?: base.hls.container),
        hdr = HdrCaps(
            o.hdr?.hdr10 ?: base.hdr.hdr10,
            o.hdr?.hdr10Plus ?: base.hdr.hdr10Plus,
            o.hdr?.hlg ?: base.hdr.hlg,
            o.hdr?.dolbyVision ?: base.hdr.dolbyVision,
        ),
    )
}






private val CONTAINER_VIDEO: Map<String, List<String>> = mapOf(
    "mp4" to listOf("h264", "hevc", "av1", "vp9", "mpeg4", "mpeg2video"),
    "m4v" to listOf("h264", "hevc", "mpeg4"),
    "mov" to listOf("h264", "hevc", "mpeg4", "prores", "mjpeg"),
    "webm" to listOf("vp8", "vp9", "av1"),
    "mkv" to listOf(ANY),
    "ts" to listOf("h264", "hevc", "mpeg2video", "vc1"),
    "mpegts" to listOf("h264", "hevc", "mpeg2video", "vc1"),
    "m2ts" to listOf("h264", "hevc", "mpeg2video", "vc1"),
    "avi" to listOf("mpeg4", "h264", "msmpeg4v3", "mpeg2video", "mjpeg", "vc1", "wmv3"),
    "mpeg" to listOf("mpeg2video", "mpeg1video"),
    "mpg" to listOf("mpeg2video", "mpeg1video"),
    "flv" to listOf("h264", "flv", "vp6"),
    "wmv" to listOf("wmv3", "vc1", "wmv2"),
    "asf" to listOf("wmv3", "vc1", "wmv2", "h264"),
    "ogv" to listOf("theora", "vp8"),
    "3gp" to listOf("h264", "mpeg4"),
)

private val CONTAINER_AUDIO: Map<String, List<String>> = mapOf(
    "mp4" to listOf("aac", "mp3", "ac3", "eac3", "opus", "flac", "alac", "mp2"),
    "m4v" to listOf("aac", "mp3", "ac3", "eac3"),
    "mov" to listOf("aac", "mp3", "ac3", "alac", "pcm_s16le", "pcm_s24le"),
    "webm" to listOf("vorbis", "opus"),
    "mkv" to listOf(ANY),
    "ts" to listOf("aac", "mp3", "mp2", "ac3", "eac3", "dts", "truehd"),
    "mpegts" to listOf("aac", "mp3", "mp2", "ac3", "eac3", "dts", "truehd"),
    "m2ts" to listOf("aac", "mp3", "mp2", "ac3", "eac3", "dts", "truehd", "pcm_bluray"),
    "avi" to listOf("mp3", "ac3", "aac", "mp2", "pcm_s16le", "dts"),
    "mpeg" to listOf("mp2", "mp3", "ac3"),
    "mpg" to listOf("mp2", "mp3", "ac3"),
    "flv" to listOf("aac", "mp3"),
    "wmv" to listOf("wmav2", "wmapro"),
    "asf" to listOf("wmav2", "wmapro", "mp3"),
    "ogv" to listOf("vorbis", "opus"),
    "3gp" to listOf("aac", "amr_nb"),
)

private val AUDIO_CONTAINERS = listOf("mp3", "aac", "m4a", "flac", "ogg", "oga", "opus", "wav", "webma", "webm")

private fun isAny(xs: List<String>): Boolean = ANY in xs

private fun intersect(caps: List<String>, allowed: List<String>?): List<String>? {
    if (allowed == null || isAny(allowed)) return if (isAny(caps)) null else caps.toList()
    if (isAny(caps)) return allowed.toList()
    return caps.filter { it in allowed }
}






fun normalizeSubtitleFormat(codec: String?): String = when (val c = jsTrim((codec ?: "").lowercase())) {
    "subrip" -> "srt"
    "webvtt" -> "vtt"
    "hdmv_pgs_subtitle", "pgs" -> "pgssub"
    "dvd_subtitle", "vobsub" -> "dvdsub"
    "dvb_subtitle" -> "dvbsub"
    "microdvd" -> "sub"
    else -> c
}





private fun cond(condition: String, property: String, value: String, isRequired: Boolean = false) =
    ProfileCondition(condition, property, value, isRequired)

private fun csv(xs: List<String>?): String? = if (xs.isNullOrEmpty()) null else xs.joinToString(",")

const val DEFAULT_MAX_BITRATE = 120_000_000L















fun buildDeviceProfile(
    engine: EngineId,
    caps: PlaybackCapsPatch? = null,
    webHevc: Boolean? = null,
    maxBitrate: Long? = null,
    name: String? = null,






    switchesAudioTracks: Boolean = false,
): DeviceProfile {
    val resolved = resolveCaps(engine, caps, webHevc)
    val max = if (maxBitrate != null && maxBitrate > 0) maxBitrate else DEFAULT_MAX_BITRATE
    return DeviceProfile(
        name = name ?: "GuguGaga (${engine.id})",
        maxStreamingBitrate = max,
        maxStaticBitrate = max,
        musicStreamingTranscodingBitrate = 192_000,
        maxStaticMusicBitrate = 320_000_000,
        directPlayProfiles = buildDirectPlayProfiles(resolved),
        transcodingProfiles = buildTranscodingProfiles(resolved),
        containerProfiles = emptyList(),
        codecProfiles = buildCodecProfiles(resolved, switchesAudioTracks),
        responseProfiles = if (engine == EngineId.Web) listOf(ResponseProfile(type = "Video", container = "m4v", mimeType = "video/mp4")) else emptyList(),
        subtitleProfiles = buildSubtitleProfiles(resolved),
    )
}

private fun buildDirectPlayProfiles(caps: PlaybackCaps): List<DirectPlayProfile> {
    val out = ArrayList<DirectPlayProfile>()

    if (isAny(caps.containers)) {
        val video = if (isAny(caps.videoCodecs)) null else csv(caps.videoCodecs)
        val audio = if (isAny(caps.audioCodecs)) null else csv(caps.audioCodecs)
        out.add(
            DirectPlayProfile(
                container = "mkv,mp4,m4v,mov,avi,ts,m2ts,mpegts,mpeg,mpg,wmv,asf,flv,webm,ogv,3gp,vob,iso",
                type = "Video",
                videoCodec = video,
                audioCodec = audio,
            ),
        )
    } else {
        for (container in caps.containers) {
            val video = intersect(caps.videoCodecs, CONTAINER_VIDEO[container])
            val audio = intersect(caps.audioCodecs, CONTAINER_AUDIO[container])

            if ((video != null && video.isEmpty()) || (audio != null && audio.isEmpty())) continue
            out.add(DirectPlayProfile(container = container, type = "Video", videoCodec = video?.joinToString(","), audioCodec = audio?.joinToString(",")))
        }
    }


    val audioCodecs = if (isAny(caps.audioCodecs)) null else caps.audioCodecs
    out.add(DirectPlayProfile(container = AUDIO_CONTAINERS.joinToString(","), type = "Audio", audioCodec = audioCodecs?.joinToString(",")))
    return out
}

private fun buildTranscodingProfiles(caps: PlaybackCaps): List<TranscodingProfile> {
    val channels = caps.transcodeAudioChannels.toString()
    val hlsVideo = caps.hls.video.ifEmpty { listOf("h264") }
    val hlsAudio = caps.hls.audio.ifEmpty { listOf("aac") }
    return listOf(
        TranscodingProfile(
            container = caps.hls.container,
            type = "Video",
            videoCodec = hlsVideo.joinToString(","),
            audioCodec = hlsAudio.joinToString(","),
            protocol = "hls",
            context = "Streaming",
            maxAudioChannels = channels,
            minSegments = 1,
            breakOnNonKeyFrames = true,
        ),
        TranscodingProfile(
            container = "mp3",
            type = "Audio",
            audioCodec = "mp3",
            protocol = "http",
            context = "Streaming",
            maxAudioChannels = "2",
        ),
    )
}

private fun buildCodecProfiles(caps: PlaybackCaps, switchesAudioTracks: Boolean = false): List<CodecProfile> {
    val out = ArrayList<CodecProfile>()
    fun decodes(codec: String) = isAny(caps.videoCodecs) || codec in caps.videoCodecs

    if (decodes("h264")) {
        val conditions = ArrayList<ProfileCondition>()
        if (!caps.allowAnamorphic) conditions.add(cond("NotEquals", "IsAnamorphic", "true"))
        if (!caps.allowInterlaced) conditions.add(cond("NotEquals", "IsInterlaced", "true"))
        if (!caps.h264Profiles.isNullOrEmpty()) conditions.add(cond("EqualsAny", "VideoProfile", caps.h264Profiles.joinToString("|")))
        if (caps.h264MaxLevel != null && caps.h264MaxLevel != 0) conditions.add(cond("LessThanEqual", "VideoLevel", caps.h264MaxLevel.toString()))
        if (caps.maxVideoBitDepth != null && caps.maxVideoBitDepth != 0) conditions.add(cond("LessThanEqual", "VideoBitDepth", caps.maxVideoBitDepth.toString()))
        if (conditions.isNotEmpty()) out.add(CodecProfile(type = "Video", codec = "h264", conditions = conditions))
    }

    if (decodes("hevc")) {
        val conditions = ArrayList<ProfileCondition>()
        if (!caps.allowInterlaced) conditions.add(cond("NotEquals", "IsInterlaced", "true"))
        if (!caps.hevcProfiles.isNullOrEmpty()) conditions.add(cond("EqualsAny", "VideoProfile", caps.hevcProfiles.joinToString("|")))
        if (caps.maxVideoBitDepth != null && caps.maxVideoBitDepth != 0) conditions.add(cond("LessThanEqual", "VideoBitDepth", caps.maxVideoBitDepth.toString()))
        if (conditions.isNotEmpty()) out.add(CodecProfile(type = "Video", codec = "hevc", conditions = conditions))
    }


    val generic = ArrayList<ProfileCondition>()
    if (caps.maxWidth != null && caps.maxWidth != 0) generic.add(cond("LessThanEqual", "Width", caps.maxWidth.toString()))
    if (caps.maxHeight != null && caps.maxHeight != 0) generic.add(cond("LessThanEqual", "Height", caps.maxHeight.toString()))
    if (!caps.allowInterlaced && !decodes("h264") && !decodes("hevc")) generic.add(cond("NotEquals", "IsInterlaced", "true"))
    if (generic.isNotEmpty()) out.add(CodecProfile(type = "Video", conditions = generic))

    out.add(
        CodecProfile(
            type = "VideoAudio",
            conditions = listOfNotNull(
                cond("Equals", "IsSecondaryAudio", "false").takeUnless { switchesAudioTracks },
                cond("LessThanEqual", "AudioChannels", caps.maxAudioChannels.toString()),
            ),
        ),
    )
    return out
}

private fun buildSubtitleProfiles(caps: PlaybackCaps): List<SubtitleProfile> {
    val seen = HashSet<String>()
    val out = ArrayList<SubtitleProfile>()
    fun add(format: String, method: String) {
        if (!seen.add("$format:$method")) return
        out.add(SubtitleProfile(format = format, method = method))
    }

    for (f in caps.subtitles.external) add(f, "External")
    for (f in caps.subtitles.embed) add(f, "Embed")
    return out
}





private fun isImageFormat(format: String): Boolean = format == "pgssub" || format == "dvdsub" || format == "dvbsub" || format == "xsub"





fun chooseSubtitleMethod(stream: MediaStream, profiles: List<SubtitleProfile>): String {
    val format = normalizeSubtitleFormat(stream.codec)
    val matching = profiles.filter { normalizeSubtitleFormat(it.format) == format }
    val external = matching.firstOrNull { it.method == "External" }
    val embed = matching.firstOrNull { it.method == "Embed" }
    val hls = matching.firstOrNull { it.method == "Hls" }

    val textConvertible =
        stream.isTextSubtitleStream != false &&
            !isImageFormat(format) &&
            profiles.any { it.method == "External" && normalizeSubtitleFormat(it.format) in listOf("vtt", "srt", "ass", "ssa") }
    if (stream.isExternal == true) return if (external != null) "External" else if (hls != null) "Hls" else if (textConvertible) "External" else "Encode"
    if (embed != null) return "Embed"
    if (external != null) return "External"
    if (hls != null) return "Hls"
    return if (textConvertible) "External" else "Encode"
}






interface MediaProbe {
    fun canPlayType(type: String): String
    fun isTypeSupported(type: String): Boolean? = null
}






fun detectWebCaps(probe: MediaProbe): PlaybackCapsPatch {
    fun can(type: String): Boolean {
        val r = probe.canPlayType(type)
        if (r == "probably" || r == "maybe") return true
        return probe.isTypeSupported(type) ?: false
    }
    fun supported(mime: String, codecs: String) = can("$mime; codecs=\"$codecs\"")

    val h264 = supported("video/mp4", "avc1.640029")
    val hevc = supported("video/mp4", "hvc1.1.6.L120.B0") || supported("video/mp4", "hev1.1.6.L120.90")
    val hevc10 = supported("video/mp4", "hvc1.2.4.L120.B0")
    val vp9 = supported("video/webm", "vp9") || supported("video/webm", "vp09.00.10.08")
    val vp8 = supported("video/webm", "vp8")
    val av1 = supported("video/mp4", "av01.0.05M.08")
    val aac = supported("video/mp4", "mp4a.40.2")
    val mp3 = supported("audio/mpeg", "mp3") || can("audio/mpeg")
    val ac3 = supported("video/mp4", "ac-3")
    val eac3 = supported("video/mp4", "ec-3")
    val opus = supported("audio/webm", "opus") || supported("video/webm", "opus")
    val flac = supported("audio/mp4", "flac") || can("audio/flac")
    val vorbis = supported("audio/webm", "vorbis")
    val mkv = can("video/x-matroska") || can("video/x-matroska; codecs=\"avc1.640029, mp4a.40.2\"")

    val videoCodecs = listOfNotNull("h264".takeIf { h264 }, "hevc".takeIf { hevc }, "vp8".takeIf { vp8 }, "vp9".takeIf { vp9 }, "av1".takeIf { av1 })
    val audioCodecs = listOfNotNull(
        "aac".takeIf { aac }, "mp3".takeIf { mp3 }, "ac3".takeIf { ac3 }, "eac3".takeIf { eac3 }, "opus".takeIf { opus },
        "flac".takeIf { flac }, "vorbis".takeIf { vorbis },
    )
    val containers = listOf("mp4", "m4v", "mov") + (if (vp8 || vp9 || av1) listOf("webm") else emptyList()) + (if (mkv) listOf("mkv") else emptyList())
    return PlaybackCapsPatch(
        containers = containers,
        videoCodecs = videoCodecs,
        audioCodecs = audioCodecs,
        maxVideoBitDepth = if (hevc10) 10 else 8,
        hls = HlsCapsPatch(video = listOf("h264"), audio = listOf(if (aac) "aac" else "mp3"), container = "ts"),
        hdr = HdrCapsPatch(hdr10 = hevc10, hdr10Plus = false, hlg = hevc10, dolbyVision = false),
    )
}
