package com.gugugaga.nativeapp.player

import com.gugugaga.core.EngineId
import com.gugugaga.core.HdrCapsPatch
import com.gugugaga.core.PlaybackCapsPatch
import com.gugugaga.core.defaultCaps






data class DecoderFacts(
    val name: String,
    val mime: String,
    val hardware: Boolean,
    val secure: Boolean = false,
    val maxWidth: Int = 0,
    val maxHeight: Int = 0,
    val profiles: List<Int> = emptyList(),
)


object HdrTypes {
    const val DOLBY_VISION = 1
    const val HDR10 = 2
    const val HLG = 3
    const val HDR10_PLUS = 4
}








object DecoderCaps {

    fun isSoftwareDecoderName(name: String): Boolean {
        val n = name.lowercase()
        return n.startsWith("omx.google.") || n.startsWith("omx.ffmpeg.") || n.startsWith("c2.android.") || n.startsWith("c2.google.") ||
            n.contains(".sw.") || n.endsWith(".sw") || n.contains("software")
    }


    val VIDEO_MIMES = linkedMapOf(
        "h264" to "video/avc", "hevc" to "video/hevc", "dovi" to "video/dolby-vision", "av1" to "video/av01", "vp9" to "video/x-vnd.on2.vp9", "vp8" to "video/x-vnd.on2.vp8",
        "mpeg2video" to "video/mpeg2", "mpeg4" to "video/mp4v-es",
    )





    val PLATFORM_AUDIO_MIMES = linkedMapOf("ac3" to "audio/ac3", "eac3" to "audio/eac3", "dts" to "audio/vnd.dts", "truehd" to "audio/true-hd")

    val probedMimes: Set<String> get() = (VIDEO_MIMES.values + PLATFORM_AUDIO_MIMES.values).toSet()

    private fun usable(d: List<DecoderFacts>, mime: String) = d.filter { it.mime.equals(mime, ignoreCase = true) && !it.secure }

    private fun hasProfile(d: List<DecoderFacts>, mime: String, vararg profiles: Int) = usable(d, mime).any { f -> profiles.any { it in f.profiles } }








    fun exoPatch(
        decoders: List<DecoderFacts>,
        hdrDisplay: Collection<Int> = emptyList(),
        passthrough: Boolean = false,
        ffmpegAudio: Boolean = false,
    ): PlaybackCapsPatch? {
        if (decoders.isEmpty()) return null
        val base = defaultCaps(EngineId.Exoplayer)
        val video = base.videoCodecs.filter { c ->
            val mime = VIDEO_MIMES[c] ?: return@filter true
            usable(decoders, mime).isNotEmpty()
        }
        val audio = base.audioCodecs.filter { c ->
            val mime = PLATFORM_AUDIO_MIMES[c] ?: return@filter true
            ffmpegAudio || passthrough || usable(decoders, mime).isNotEmpty()
        }.toMutableList()

        for (c in listOf("dts", "truehd")) if (c !in audio && (ffmpegAudio || usable(decoders, PLATFORM_AUDIO_MIMES.getValue(c)).isNotEmpty())) audio += c
        val hevc10 = hasProfile(decoders, "video/hevc", 2, 0x1000, 0x2000)
        val av110 = hasProfile(decoders, "video/av01", 2, 0x1000, 0x2000)
        val tenBit = hevc10 || av110 || hasProfile(decoders, "video/x-vnd.on2.vp9", 4, 8, 0x1000, 0x2000)
        val hevcProfiles = if ("hevc" in video) (if (hevc10) listOf("main", "main 10") else listOf("main")) else base.hevcProfiles

        val dovi = usable(decoders, "video/dolby-vision").isNotEmpty() && HdrTypes.DOLBY_VISION in hdrDisplay




        val hdr = HdrCapsPatch(
            hdr10 = (hevc10 || av110) && HdrTypes.HDR10 in hdrDisplay,
            hdr10Plus = false,
            hlg = (hevc10 || av110) && HdrTypes.HLG in hdrDisplay,
            dolbyVision = dovi,
        )
        val hwVideo = decoders.filter { it.hardware && it.mime.startsWith("video/") && !it.secure }
        val maxW = hwVideo.map { it.maxWidth }.filter { it > 0 }.maxOrNull()
        val maxH = hwVideo.map { it.maxHeight }.filter { it > 0 }.maxOrNull()
        return PlaybackCapsPatch(
            videoCodecs = video,
            audioCodecs = audio,


            maxAudioChannels = if (ffmpegAudio) 8 else null,
            maxVideoBitDepth = if (tenBit) 10 else 8,
            maxWidth = maxW,
            maxHeight = maxH,
            hevcProfiles = hevcProfiles,
            hdr = hdr,
        )
    }
}
