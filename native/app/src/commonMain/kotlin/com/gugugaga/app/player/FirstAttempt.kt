package com.gugugaga.app.player

import com.gugugaga.app.net.SystemProxyInfo
import com.gugugaga.core.BaseItemDto
import com.gugugaga.core.EngineId
import com.gugugaga.core.PlaybackPrefs
import com.gugugaga.core.PlayerLoadOptions
import com.gugugaga.core.ResolvedCandidate
import com.gugugaga.core.ResolvedPlayback
import com.gugugaga.core.msToTicks
import com.gugugaga.core.ticksToMs
import com.gugugaga.core.toPlayerLoadOptions







internal object FirstAttempt {

    fun resumeFrom(item: BaseItemDto, start: Long): Long {
        val dur = ticksToMs(item.runTimeTicks)
        return if (start < 0) {
            val resume = ticksToMs(item.userData?.playbackPositionTicks)
            if (resume > 1000 && (dur == 0L || resume < dur - PlayController.RESUME_END_GUARD_MS)) resume else 0
        } else if (dur > 0 && start >= dur - PlayController.RESUME_END_GUARD_MS) {
            0
        } else {
            start
        }
    }


    fun prefs(
        itemId: String,
        step: EngineStep,
        mediaSourceId: String?,
        audioIndex: Int?,
        subtitleReq: Int?,
        startMs: Long,
        maxBitrateMbps: Double,
        forceTranscode: Boolean,
        playback: PlaybackSettings,
        strm: StrmSettings,
    ): PlaybackPrefs {
        val engine: EngineId = if (step is EngineStep.Engine) step.engine else EngineId.Mpv
        val transcode = step is EngineStep.Engine && step.transcode
        return PlaybackPrefs(
            itemId = itemId,
            engine = engine,
            mediaSourceId = mediaSourceId,
            audioStreamIndex = audioIndex,
            subtitleStreamIndex = subtitleReq,
            preferredAudioLanguages = playback.audioLangs,
            preferredSubtitleLanguages = playback.subtitleLangs,
            subtitleMode = playback.subtitleMode,
            startTimeTicks = if (startMs > 0) msToTicks(startMs) else null,
            maxBitrate = EngineSelect.requestBitrateBps(maxBitrateMbps),
            forceTranscode = transcode || forceTranscode,
            preferStrmTarget = strm.preferStrmTarget,

            remoteDirectWithoutReason = maxBitrateMbps <= 0.0,

            switchesAudioTracks = engine != EngineId.Web,
        )
    }


    fun candidates(r: ResolvedPlayback, strm: StrmSettings): List<ResolvedCandidate> =
        (if (r.accelerate) Candidates.order(Candidates.of(r), strm.preferStrmTarget) else listOf(Candidates.emby(r)))


            .map { if (it.kind == "strm-target") it.copy(url = com.gugugaga.app.net.encodeForRequest(it.url)) else it }






    fun headers(r: ResolvedPlayback, c: ResolvedCandidate, strm: StrmSettings): Map<String, String> =
        if (c.kind == "emby") r.headers else c.headers + strmCdnHeaders(r.remoteHeaders, strm)





    fun strmCandidateHeaders(r: ResolvedPlayback, c: ResolvedCandidate, strm: StrmSettings): Map<String, String> {
        val ua = headers(r, c, strm).entries.firstOrNull { it.key.equals("User-Agent", ignoreCase = true) }?.value ?: com.gugugaga.app.net.STRM_DEFAULT_UA
        return c.headers.filterKeys { !it.equals("User-Agent", ignoreCase = true) } + ("User-Agent" to ua)
    }






    suspend fun route(kind: String, url: String, strm: StrmSettings, systemProxy: suspend () -> SystemProxyInfo?): Pair<String?, String?> {
        if (kind == "emby") return null to null
        if (strm.strmProxyMode == com.gugugaga.app.net.PROXY_MODE_DIRECT) return null to "直连"
        val host = Regex("""^https?://(\[[^]]+]|[^/:?#]+)""", RegexOption.IGNORE_CASE).find(url)?.groupValues?.get(1) ?: return null to "直连"
        val proxy = systemProxy() ?: return null to "直连"
        if (proxy.bypasses(host)) return null to "直连"
        val p = proxy.mpvUrl ?: return null to "直连"
        return p to "代理"
    }












    fun loadOptions(r: ResolvedPlayback, url: String, headers: Map<String, String>?, title: String?, subtitleReq: Int?, startMs: Long): PlayerLoadOptions {
        val o = toPlayerLoadOptions(r, title = title, url = url)
        return o.copy(startMs = maxOf(0L, startMs), headers = headers?.takeIf { it.isNotEmpty() })
    }
}
