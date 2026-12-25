package com.gugugaga.app.player

import com.gugugaga.core.EngineId
import com.gugugaga.core.HlsCapsPatch
import com.gugugaga.core.PlaybackCapsPatch
import com.gugugaga.core.ResolvedPlayback
import com.gugugaga.core.SubtitleCapsPatch










data class HandOffClock(
    val positionMs: Double,

    val durationMs: Double = 0.0,
    val paused: Boolean,
    val buffering: Boolean = false,
)


interface HandOffTarget {
    fun clock(): HandOffClock
    fun play()
    fun pause()
    fun seekTo(ms: Double)
}


data class HandOffSource(val kind: String, val url: String, val headers: Map<String, String>)


data class HandOffStream(

    val sources: List<HandOffSource>,

    val startMs: Long,
    val title: String,
    val durationMs: Double,

    val transcode: Boolean,
)

object HandOff {




    val PROFILE_ENGINE: EngineId = EngineId.Web







    val AIRPLAY_CAPS: PlaybackCapsPatch = PlaybackCapsPatch(
        containers = listOf("mp4", "m4v", "mov"),
        videoCodecs = listOf("h264", "hevc"),
        audioCodecs = listOf("aac", "ac3", "eac3", "mp3", "alac"),
        maxAudioChannels = 6,
        transcodeAudioChannels = 6,
        maxVideoBitDepth = 10,
        h264Profiles = listOf("high", "main", "baseline", "constrained baseline"),
        hevcProfiles = listOf("main", "main 10"),
        subtitles = SubtitleCapsPatch(embed = emptyList(), external = emptyList()),
        hls = HlsCapsPatch(video = listOf("h264"), audio = listOf("aac", "ac3", "eac3"), container = "ts"),
    )


    fun sources(r: ResolvedPlayback, strm: StrmSettings): List<HandOffSource> =
        FirstAttempt.candidates(r, strm).map { c -> HandOffSource(c.kind, c.url, FirstAttempt.headers(r, c, strm)) }


    fun subtitleFor(requested: Int?, shown: Int?): Int = requested ?: shown ?: -1


    fun returnPosition(other: HandOffClock, durationMs: Double): Double {
        val pos = other.positionMs.takeIf { it.isFinite() && it > 0 } ?: 0.0
        val dur = durationMs.takeIf { it > 0 } ?: other.durationMs.takeIf { it > 0 }
        return if (dur != null) minOf(pos, dur) else pos
    }
}
