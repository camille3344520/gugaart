package com.gugugaga.app.player

import com.gugugaga.core.ANY
import com.gugugaga.core.BaseItemDto
import com.gugugaga.core.EngineId
import com.gugugaga.core.MediaSourceInfo
import com.gugugaga.core.MediaStream
import com.gugugaga.core.PlayMethod
import com.gugugaga.core.PlaybackCapsPatch
import com.gugugaga.core.PlaybackMode
import com.gugugaga.core.isH264HighBitDepth
import com.gugugaga.core.ResolvedPlayback
import com.gugugaga.core.pickMediaSource
import com.gugugaga.core.selectAudioStream























sealed interface EngineStep {
    data class Engine(val engine: EngineId, val transcode: Boolean = false, val retry: Boolean = false) : EngineStep
    data object External : EngineStep
}


enum class EnginePref(val id: String) {
    Auto("auto"), Web("web"), Exoplayer("exoplayer"), Vlc("vlc"), Mpv("mpv"), External("external");

    companion object {

        fun of(id: String?): EnginePref = entries.firstOrNull { it.id == id } ?: Auto
    }
}


enum class PlatformKind(val id: String) {
    Web("web"), Windows("windows"), Android("android"), AndroidTv("android-tv"),


    MacOS("macos"),


    Ios("ios");


    val inProcessMpvOnly: Boolean get() = this == MacOS || this == Ios

    companion object {
        fun of(id: String): PlatformKind = entries.firstOrNull { it.id == id } ?: Web
    }
}

data class SelectContext(
    val kind: PlatformKind,

    val native: List<EngineId>,

    val external: Boolean,

    val mpvDegraded: Boolean = false,

    val web: Boolean = true,
)


data class PlatformFacts(
    val kind: PlatformKind,

    val listed: List<EngineId>,

    val present: List<EngineId>,

    val mpvMode: String? = null,

    val externalBridge: Boolean = false,

    val externalCapability: Boolean = false,
    val web: Boolean = true,
)


data class ResolvedFacts(
    val mode: PlaybackMode,
    val transcodeReasons: List<String> = emptyList(),

    val subtitleCodec: String? = null,
    val subtitleDelivery: String? = null,
)

object EngineSelect {

    private val NATIVE_ORDER = listOf(EngineId.Exoplayer, EngineId.Mpv, EngineId.Vlc)


    fun selectContext(f: PlatformFacts?): SelectContext {
        if (f == null) return SelectContext(PlatformKind.Web, emptyList(), external = false)
        val reachable = NATIVE_ORDER.filter { it in f.listed && it in f.present }

        val degraded = EngineId.Mpv in reachable && (f.mpvMode == "external" || f.mpvMode == "unavailable")
        val native = reachable.filter { !(it == EngineId.Mpv && degraded) }
        return SelectContext(f.kind, native, external = f.externalBridge && f.externalCapability, mpvDegraded = degraded, web = f.web)
    }

    private fun eng(e: EngineId, transcode: Boolean = false, retry: Boolean = false) = EngineStep.Engine(e, transcode, retry)


    fun autoChain(ctx: SelectContext): List<EngineStep> {
        val steps = webChain(ctx)
        return if (ctx.web) steps else withoutWeb(steps, ctx)
    }


    private fun webChain(ctx: SelectContext): List<EngineStep> {
        fun has(id: EngineId) = id in ctx.native
        val steps = ArrayList<EngineStep>()
        if (ctx.kind == PlatformKind.Android || ctx.kind == PlatformKind.AndroidTv) {

            if (has(EngineId.Exoplayer)) steps += eng(EngineId.Exoplayer)
            if (has(EngineId.Mpv)) steps += eng(EngineId.Mpv)
            if (has(EngineId.Vlc)) steps += eng(EngineId.Vlc)
            val first = steps.firstOrNull() as EngineStep.Engine?
            if (first != null) {
                steps += eng(first.engine, transcode = true)
                steps += eng(EngineId.Web, transcode = true)
            } else {
                steps += eng(EngineId.Web)
                steps += eng(EngineId.Web, transcode = true)
            }
            return steps
        }
        if (ctx.kind.inProcessMpvOnly) {


            if (has(EngineId.Mpv)) {
                steps += eng(EngineId.Mpv)
                steps += eng(EngineId.Mpv, transcode = true)
            }
            steps += eng(EngineId.Web)
            steps += eng(EngineId.Web, transcode = true)
            return steps
        }

        if (has(EngineId.Mpv)) {
            steps += eng(EngineId.Mpv)
            if (has(EngineId.Vlc)) steps += eng(EngineId.Vlc)
            steps += eng(EngineId.Mpv, retry = true)
        } else if (has(EngineId.Vlc)) {
            steps += eng(EngineId.Vlc)
        } else if (has(EngineId.Exoplayer)) steps += eng(EngineId.Exoplayer)
        steps += eng(EngineId.Web)
        steps += eng(EngineId.Web, transcode = true)
        return steps
    }







    private fun withoutWeb(steps: List<EngineStep>, @Suppress("UNUSED_PARAMETER") ctx: SelectContext): List<EngineStep> =
        steps.filter { it !is EngineStep.Engine || (it.engine != EngineId.Web && !it.transcode) }

    fun planEngines(pref: EnginePref, ctx: SelectContext): List<EngineStep> {
        if (pref == EnginePref.External) {

            return if (ctx.external) listOf(EngineStep.External) + autoChain(ctx) else autoChain(ctx)
        }
        if (pref == EnginePref.Auto) return autoChain(ctx)
        val engine = when (pref) {
            EnginePref.Web -> EngineId.Web
            EnginePref.Exoplayer -> EngineId.Exoplayer
            EnginePref.Vlc -> EngineId.Vlc
            else -> EngineId.Mpv
        }
        val available = if (engine == EngineId.Web) ctx.web else engine in ctx.native
        if (!available) return autoChain(ctx)
        val plan = if (engine == EngineId.Mpv && !ctx.kind.inProcessMpvOnly) listOf(eng(EngineId.Mpv), eng(EngineId.Mpv, retry = true), eng(EngineId.Mpv, transcode = true))
        else listOf(eng(engine), eng(engine, transcode = true))

        return if (ctx.web) plan else plan.filter { it !is EngineStep.Engine || !it.transcode }
    }









    fun mpvTooLargeOnTv(kind: PlatformKind, source: MediaSourceInfo?): Boolean {
        if (kind != PlatformKind.AndroidTv) return false
        val video = source?.mediaStreams?.firstOrNull { it.type == "Video" } ?: return false
        return (video.width ?: 0) > 1920 || (video.height ?: 0) > 1080
    }







    fun planForSource(pref: EnginePref, ctx: SelectContext, source: MediaSourceInfo?, chosenInPlayer: Boolean = false): List<EngineStep> {
        val plan = planEngines(pref, ctx)
        if (chosenInPlayer || EngineId.Exoplayer !in ctx.native || !mpvTooLargeOnTv(ctx.kind, source)) return plan
        val first = plan.firstOrNull() as? EngineStep.Engine ?: return plan
        if (first.engine != EngineId.Mpv || first.transcode) return plan
        return listOf(eng(EngineId.Exoplayer)) + plan
    }






    fun requestBitrateBps(maxBitrateMbps: Double): Long =
        if (maxBitrateMbps > 0) kotlin.math.round(maxBitrateMbps * 1_000_000).toLong() else UNCAPPED_BITRATE_BPS


    const val UNCAPPED_BITRATE_BPS = 1_000_000_000L


    private val CODEC_REASON = Regex(
        "(CodecNotSupported|ContainerNotSupported|ProfileNotSupported|LevelNotSupported|BitDepthNotSupported|RefFrames|Anamorphic|Interlaced|AudioChannelsNotSupported|ResolutionNotSupported|FramerateNotSupported|SampleRateNotSupported|UnknownVideoStreamInfo|UnknownAudioStreamInfo)",
    )


    fun transcodeIsEngineLimited(r: ResolvedFacts, forcedTranscode: Boolean = false): Boolean {
        if (forcedTranscode || r.mode != PlaybackMode.Transcode) return false
        if (r.transcodeReasons.isEmpty()) return true
        return r.transcodeReasons.any { CODEC_REASON.containsMatchIn(it) }
    }


    fun subtitleNeedsNative(r: ResolvedFacts): Boolean {
        val c = (r.subtitleCodec ?: "").lowercase()
        return c == "ass" || c == "ssa" || c == "pgssub" || c == "pgs" || c == "dvdsub" || c == "dvbsub"
    }






    fun shouldSwitchEngine(pref: EnginePref, chain: List<EngineStep>, index: Int, r: ResolvedFacts, forcedTranscode: Boolean = false): Int? {
        if (pref != EnginePref.Auto && pref != EnginePref.External) return null
        val cur = chain.getOrNull(index) as? EngineStep.Engine ?: return null
        if (cur.transcode) return null
        val wantsOther = transcodeIsEngineLimited(r, forcedTranscode) || (cur.engine == EngineId.Web && r.mode != PlaybackMode.Transcode && subtitleNeedsNative(r))
        if (!wantsOther) return null
        for (j in index + 1 until chain.size) {
            val s = chain[j]
            if (s is EngineStep.Engine && !s.transcode && s.engine != cur.engine) return j
        }
        return null
    }


    fun selectEngine(pref: EnginePref, ctx: SelectContext, resolved: ResolvedFacts? = null, forcedTranscode: Boolean = false): EngineStep? {
        val chain = planEngines(pref, ctx)
        val first = chain.firstOrNull() ?: return null
        if (resolved != null) {
            shouldSwitchEngine(pref, chain, 0, resolved, forcedTranscode)?.let { return chain[it] }
        }
        return first
    }


    fun isFallbackFailure(code: String, fatal: Boolean? = null): Boolean {
        if (code == "aborted") return false
        return code == "unsupported_codec" || fatal != false
    }


    private val CRASH_CODES = setOf("mpv_exited", "internal", "ipc_closed")
    fun isCrashFailure(code: String?): Boolean = !code.isNullOrEmpty() && code in CRASH_CODES


    private val UNAVAILABLE_CODES = setOf("mpv_not_found", "spawn_failed", "no_window", "engine_unavailable", "player_not_found")
    fun isEngineUnavailable(code: String?): Boolean = !code.isNullOrEmpty() && code in UNAVAILABLE_CODES





    fun nextStep(chain: List<EngineStep>, from: Int, tried: Set<String> = emptySet(), failCode: String? = null): Int? {
        for (i in (from + 1) until chain.size) {
            val s = chain[i]
            if (s is EngineStep.Engine && s.retry && !isCrashFailure(failCode)) continue
            if (stepKey(s) !in tried) return i
        }
        return null
    }

    fun stepKey(s: EngineStep): String = when (s) {
        EngineStep.External -> "external"
        is EngineStep.Engine -> s.engine.id + (if (s.transcode) "+transcode" else "") + (if (s.retry) "#retry" else "")
    }


    fun parseStepKey(key: String): EngineStep? {
        if (key == "external") return EngineStep.External
        val m = Regex("^(web|exoplayer|mpv|vlc)(\\+transcode)?(#retry)?$").find(key) ?: return null
        return EngineStep.Engine(EngineId.fromId(m.groupValues[1])!!, transcode = m.groupValues[2].isNotEmpty(), retry = m.groupValues[3].isNotEmpty())
    }

    fun describeStep(s: EngineStep): String {
        if (s !is EngineStep.Engine) return "外部播放器"
        val name = when (s.engine) {
            EngineId.Web -> "内置网页播放器"
            EngineId.Mpv -> "mpv"
            EngineId.Vlc -> "VLC"
            EngineId.Exoplayer -> "ExoPlayer"
        }
        return if (s.transcode) "$name（服务器转码）" else if (s.retry) "$name（重试）" else name
    }


    fun chainHasEngine(chain: List<EngineStep>, engine: EngineId): Boolean = chain.any { it is EngineStep.Engine && it.engine == engine }








    private fun exoLacksCodec(codec: String?, caps: List<String>?): Boolean {
        val c = codec?.trim()?.lowercase()?.takeIf { it.isNotEmpty() } ?: return false
        val list = caps ?: return false
        if (list.any { it == ANY }) return false
        return list.none { it.lowercase() == c }
    }

















    fun preferredFirstEngine(
        source: MediaSourceInfo?,
        audioIndex: Int? = null,
        preferredAudioLanguages: List<String> = emptyList(),
        exoCaps: PlaybackCapsPatch? = null,
    ): EngineId? {
        if (source == null || exoCaps == null) return null
        val audio = selectAudioStream(source, audioIndex, preferredAudioLanguages)
        if (exoLacksCodec(audio?.codec, exoCaps.audioCodecs)) return EngineId.Mpv
        val video = source.mediaStreams.firstOrNull { it.type == "Video" } ?: return null
        if (exoLacksCodec(video.codec, exoCaps.videoCodecs)) return EngineId.Mpv



        if (isH264HighBitDepth(video)) return EngineId.Mpv
        exoCaps.maxVideoBitDepth?.let { max -> video.bitDepth?.let { if (it > max) return EngineId.Mpv } }
        if (hdrBeyondDisplay(video, exoCaps)) return EngineId.Mpv
        return null
    }


    enum class DoviBase { Hdr10, Hlg, Sdr }


    fun doviProfile(video: MediaStream): Int? = com.gugugaga.core.doviProfileOf(video.extendedVideoSubType)







    fun doviBase(video: MediaStream): DoviBase? = when (doviProfile(video)) {
        81 -> DoviBase.Hdr10
        84 -> DoviBase.Hlg
        82, 90, 91, 92 -> DoviBase.Sdr
        else -> null
    }


    private fun hdrBeyondDisplay(video: MediaStream, caps: PlaybackCapsPatch): Boolean {
        val hdr = caps.hdr ?: return false
        val kind = (video.extendedVideoType ?: "").lowercase()
        val range = (video.videoRange ?: "").lowercase()
        if (kind.isEmpty() && range != "hdr") return false
        return when {



            kind.contains("dolbyvision") || kind.contains("dovi") -> hdr.dolbyVision == false && when (doviBase(video)) {
                DoviBase.Hdr10 -> hdr.hdr10 == false
                DoviBase.Hlg -> hdr.hlg == false
                DoviBase.Sdr -> false
                null -> true
            }
            kind.contains("hdr10plus") || kind.contains("hdr10+") -> hdr.hdr10Plus == false && hdr.hdr10 == false
            kind.contains("hdr10") || range == "hdr" -> hdr.hdr10 == false && hdr.hlg == false
            kind.contains("hyperloggamma") || kind.contains("hlg") -> hdr.hlg == false
            else -> false
        }
    }









    fun startIndex(
        plan: List<EngineStep>,
        pref: EnginePref,
        source: MediaSourceInfo?,
        audioIndex: Int? = null,
        preferredAudioLanguages: List<String> = emptyList(),
        exoCaps: PlaybackCapsPatch? = null,
        kind: PlatformKind? = null,
    ): Int {
        if (pref != EnginePref.Auto) return 0
        if (kind != null && mpvTooLargeOnTv(kind, source)) return 0
        if (preferredFirstEngine(source, audioIndex, preferredAudioLanguages, exoCaps) != EngineId.Mpv) return 0
        val i = plan.indexOfFirst { it is EngineStep.Engine && it.engine == EngineId.Mpv && !it.transcode && !it.retry }
        return if (i > 0) i else 0
    }













    fun prefetchIndex(plan: List<EngineStep>, pref: EnginePref = EnginePref.Auto): Int {
        if (pref != EnginePref.Auto) return 0
        val i = plan.indexOfFirst { it is EngineStep.Engine && it.engine == EngineId.Mpv && !it.transcode && !it.retry }
        return if (i > 0) i else 0
    }












    fun knowsStreams(item: BaseItemDto?, mediaSourceId: String? = null): Boolean {
        val sources = item?.mediaSources ?: return false
        if (sources.isEmpty()) return false
        val source = pickMediaSource(sources, mediaSourceId) ?: return false
        return source.mediaStreams.any { it.type == "Audio" }
    }











    fun mayReusePlaybackInfo(
        answer: ResolvedPlayback,
        askedEngine: EngineId,
        attemptEngine: EngineId,
        source: MediaSourceInfo?,
        audioIndex: Int? = null,
        preferredAudioLanguages: List<String> = emptyList(),
        attemptCaps: PlaybackCapsPatch? = null,
    ): Boolean {
        if (askedEngine == attemptEngine) return true
        if (answer.mode == PlaybackMode.Transcode || answer.playMethod == PlayMethod.Transcode) return false
        if (attemptEngine == EngineId.Mpv) return true
        if (attemptEngine != EngineId.Exoplayer) return false
        if (attemptCaps == null) return false
        return preferredFirstEngine(source, audioIndex, preferredAudioLanguages, attemptCaps) == null
    }
}
