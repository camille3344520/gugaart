package com.gugugaga.app.player

import com.gugugaga.core.BaseItemDto
import com.gugugaga.core.EmbyException
import com.gugugaga.core.EngineId
import com.gugugaga.core.MediaSourceInfo
import com.gugugaga.core.OnlineMarkerQuery
import com.gugugaga.core.OnlineSegments
import com.gugugaga.core.PlaybackCapsPatch
import com.gugugaga.core.PlaybackMode
import com.gugugaga.core.PlaybackPrefs
import com.gugugaga.core.PlaybackState
import com.gugugaga.core.PlayerLoadOptions
import com.gugugaga.core.ResolvedCandidate
import com.gugugaga.core.ResolvedPlayback
import com.gugugaga.core.SkipKind
import com.gugugaga.core.SkipMarkers
import com.gugugaga.core.activeSkip
import com.gugugaga.core.extractSkipMarkers
import com.gugugaga.core.skipLabel
import com.gugugaga.core.fillFrom
import com.gugugaga.core.onlineMarkerQuery
import com.gugugaga.core.pickMediaSource
import com.gugugaga.core.ticksToMs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs
import kotlin.math.roundToLong


data class PlayRequest(
    val itemId: String,
    val mediaSourceId: String? = null,

    val startMs: Long? = null,
    val audioIndex: Int? = null,

    val subtitleIndex: Int? = null,




    val engineChosen: Boolean = false,
)

enum class PlayPhase { Preparing, Loading, Ready, Ended, Error, External }

enum class AutoNextState { Idle, Card, Counting }

enum class NoticeTone { Info, Success, Warning, Danger }

data class Notice(val tone: NoticeTone, val title: String, val description: String? = null)

enum class SwitchStage { Negotiating, Loading, WaitingFrame }


data class SwitchInfo(val why: String, val stage: SwitchStage)

data class SourceInfo(val kind: String, val label: String)

data class SkipButtonInfo(val kind: SkipKind, val label: String)


data class PlayerSnapshot(
    val phase: PlayPhase = PlayPhase.Preparing,
    val error: String? = null,

    val failure: PlayerFailure? = null,
    val errorView: ErrorView? = null,

    val switching: SwitchInfo? = null,
    val engineId: EngineId? = null,

    val engineVersion: Int = 0,
    val stepLabel: String = "",
    val itemId: String = "",
    val item: BaseItemDto? = null,
    val title: String = "",
    val subtitle: String = "",
    val resolved: ResolvedPlayback? = null,
    val mode: PlaybackMode? = null,

    val source: SourceInfo? = null,
    val externalName: String? = null,

    val canExternal: Boolean = false,

    val nativeAvailable: Boolean = false,
    val paused: Boolean = true,

    val autoMuted: Boolean = false,

    val autoplayBlocked: Boolean = false,
    val buffering: Boolean = true,
    val videoSize: VideoSize? = null,
    val audio: List<TrackOption> = emptyList(),
    val subtitles: List<TrackOption> = emptyList(),
    val audioIndex: Int? = null,

    val subtitleIndex: Int? = null,
    val subtitleDelayMs: Long = 0,
    val markers: SkipMarkers = SkipMarkers(),
    val episodes: List<BaseItemDto> = emptyList(),
    val prev: BaseItemDto? = null,
    val next: BaseItemDto? = null,
    val versions: List<MediaSourceInfo> = emptyList(),
    val sourceId: String? = null,
    val maxBitrateMbps: Double = 0.0,
    val rate: Double = 1.0,
    val autoNext: AutoNextState = AutoNextState.Idle,

    val note: String? = null,

    val stalled: Boolean = false,
    val noReport: Boolean = false,

    val skip: SkipButtonInfo? = null,

    val favorite: Boolean? = null,

    val favoriteBusy: Boolean = false,

    val holding: Boolean = false,

    val firstFrameMs: Long? = null,





    val framedItemId: String? = null,

    val loads: Int = 0,

    val accelerated: Boolean = false,

    val sleep: SleepState? = null,

    val stillWatching: Boolean = false,
)


data class ClockSnapshot(
    val positionMs: Double = 0.0,
    val durationMs: Double = 0.0,
    val bufferedMs: Double = 0.0,
    val rate: Double = 1.0,
    val paused: Boolean = true,
    val buffering: Boolean = true,
)


data class PlayerDebug(
    val engine: EngineDebugInfo?,
    val proxy: String? = null,

    val stats: EngineStats? = null,

    val route: String? = null,
)





data class MultiConnection(val connections: Int, val bytesPerSecond: Double, val node: String? = null)


class PlayerDeps(
    val client: PlayerClient,
    val platform: PlayerPlatform,
    val playback: () -> PlaybackSettings,

    val strm: () -> StrmSettings,
    val prefs: PlayerPrefsStore,

    val scope: CoroutineScope,

    val appScope: CoroutineScope,
    val notify: (Notice) -> Unit = {},




    val systemProxy: suspend () -> com.gugugaga.app.net.SystemProxyInfo? = { null },




    val resolveRedirect: suspend (String, Map<String, String>, String?) -> String? = { _, _, _ -> null },

    val onNavigate: ((BaseItemDto) -> Unit)? = null,

    val noReport: Boolean = false,
    val now: () -> Double = PlayerTime::now,

    val stallMs: Long = 15_000,
    val veilFadeMs: Long = 160,
    val firstFrameTimeoutMs: Long = 3_000,
    val tickMs: Long = 250,

    val onStartup: (StartupReport) -> Unit = {},





    val cachedItem: (String) -> BaseItemDto? = { null },

    val parallelStart: Boolean = true,









    val prefetchedPlayback: suspend (prefs: PlaybackPrefs, caps: PlaybackCapsPatch?) -> ResolvedPlayback? = { _, _ -> null },

    val log: (String, String) -> Unit = { _, _ -> },





    val preloadNext: (BaseItemDto, EngineId?) -> (() -> Unit)? = { _, _ -> null },




    val scrubDwellMs: () -> Long = { SCRUB_DWELL_MS },





    val rewriter: UrlRewriter = platform.urlRewriter,




    val onlineMarkers: (suspend (OnlineMarkerQuery, Long) -> OnlineSegments)? = null,
)


const val SCRUB_DWELL_MS: Long = 300L















class PlayController(private val deps: PlayerDeps, req: PlayRequest) {
    private val scope = deps.scope
    private val now = deps.now





    private fun watchdogNow(eng: PlayerEngine? = engine): Double = eng?.watchdogClock?.invoke() ?: now()





    private var client: PlayerClient = deps.client


    val currentClient: PlayerClient get() = client

    private val _snap: MutableStateFlow<PlayerSnapshot>
    val snapshot: StateFlow<PlayerSnapshot>
    private val _clock = MutableStateFlow(ClockSnapshot())


    val clock: StateFlow<ClockSnapshot> = _clock.asStateFlow()
    private val _presentation = MutableStateFlow(PlayerClock.empty(now()))





    val presentationClock: StateFlow<PlayerClock> = _presentation.asStateFlow()
    private val _engine = MutableStateFlow<PlayerEngine?>(null)


    val engineFlow: StateFlow<PlayerEngine?> = _engine.asStateFlow()
    val engine: PlayerEngine? get() = _engine.value


    val veil = FrameVeil(scope, deps.veilFadeMs)






    val video = VideoBackdropController(
        source = { engine?.frameSource },
        scope = deps.appScope,
        log = { line -> deps.log("perf", line) },
    )

    private var disposed = false
    private var runId = 0
    private var engineJobs: List<Job> = emptyList()
    private var chain: List<EngineStep> = emptyList()
    private var chainIndex = 0
    private val tried = LinkedHashSet<String>()
    private val triedLabels = ArrayList<String>()
    private var resolved: ResolvedPlayback? = null
    private var item: BaseItemDto? = null







    private var fastAnswer: Prefetch? = null
    private var fastTried = false


    private var netRoute: String? = null


    private var accel: RewrittenUrl? = null





    private val accelDeadHosts = HashMap<String, String>()


    private var accelNoted = false


    private val strmOrigins = HashMap<String, String>()
    private var reporter: PlaybackReporting? = null
    private var tickJob: Job? = null
    private var itemId: String = req.itemId
    private var startMs: Long = req.startMs ?: -1
    private var mediaSourceId: String? = req.mediaSourceId
    private var audioIndex: Int? = req.audioIndex

    private var subtitleReq: Int? = req.subtitleIndex

    private val engineChosen: Boolean = req.engineChosen
    private var maxBitrateMbps: Double
    private var forceTranscode = false
    private val skipped = HashSet<SkipKind>()
    private var autoNextCancelled = false

    private var endedDuringSwap = false

    private var sleepJob: Job? = null

    private var autoAdvances = 0
    private var episodesLoaded = false
    private var lastPosition = 0.0






    private var loadFromMs = 0L

    private var loadSettled = false
    private var loadInFlight = false
    private var pendingError: PlayerEvent.Error? = null
    private var stallPos = 0.0
    private var stallAt = 0.0

    private var stallStepReloaded = false


    private var earlyEndReloaded = false

    private var healthyPlayStartedAt = -1.0

    private var pref: EnginePref
    private val settingsPref: EnginePref
    private var swap: Swap? = null
    private var hold: Hold? = null
    private var failState = FailureState.NONE
    private var favSeq = 0

    private var timeline: StartupTimeline? = null

    private var prefetch: Prefetch? = null

    private var rendered: CompletableDeferred<Unit>? = null


    private var nextPreload: (() -> Unit)? = null
    private var nextPreloadFor: String? = null


    private var onlineMarkersJob: Job? = null


    private var scrubbing = false
    private var scrubFrom = 0.0
    private var scrubJob: Job? = null


    private var dwellSeekMs: Double? = null
    private var scrubReleasedAt = Double.NEGATIVE_INFINITY





    private class Prefetch(val prefs: PlaybackPrefs, val result: Deferred<Result<ResolvedPlayback>>, val lookup: CompletableDeferred<Boolean>? = null)

    private class Hold(val pos: Double, val clock: PlayerClock)





    private class Swap(
        var why: String,

        var wasPaused: Boolean,

        var followPosition: Boolean,

        var oldResolved: ResolvedPlayback?,

        var oldClient: PlayerClient,

        var oldAccel: RewrittenUrl? = null,

        val oldItemId: String = "",
    ) {

        var held = false


        var engineReady = false


        var undo: Undo? = null
    }

    private data class Undo(val mediaSourceId: String?, val audioIndex: Int?, val subtitleReq: Int?, val maxBitrateMbps: Double, val server: ServerUndo? = null)


    private class ServerUndo(val client: PlayerClient, val itemId: String, val item: BaseItemDto?, val snap: PlayerSnapshot, val episodesLoaded: Boolean)

    private class Outcome(
        val ok: Boolean,

        val switchTo: Int? = null,
        val reason: String? = null,

        val code: String? = null,

        val terminal: String? = null,
        val stage: FailureStage? = null,
    )





    private class PlaySource(val kind: String, val url: String, val headers: Map<String, String>?, val session: RewrittenUrl? = null, val plain: PlaySource? = null)

    init {
        val s = deps.playback()
        pref = s.engine
        settingsPref = s.engine
        maxBitrateMbps = s.maxBitrateMbps
        val ctx = selectCtx()
        _snap = MutableStateFlow(
            PlayerSnapshot(
                itemId = itemId,
                noReport = deps.noReport,
                maxBitrateMbps = maxBitrateMbps,
                rate = s.defaultRate,
                sourceId = mediaSourceId,
                canExternal = ctx.external,
                nativeAvailable = ctx.native.isNotEmpty(),
            ),
        )
        snapshot = _snap.asStateFlow()
    }

    val value: PlayerSnapshot get() = _snap.value


    val currentItemId: String get() = itemId


    val isHolding: Boolean get() = hold != null

    private fun set(patch: (PlayerSnapshot) -> PlayerSnapshot) {
        if (disposed) return
        _snap.update(patch)
    }

    private fun notify(n: Notice) {
        if (!disposed) deps.notify(n)
    }








    private fun logStep(what: String, from: EngineStep, to: EngineStep?, reason: String?, code: String?, startedAt: Double) {
        val ms = (now() - startedAt).roundToLong().coerceAtLeast(0)
        val cleanReason = reason?.takeIf { it.isNotEmpty() }?.let(ErrorState::redactMessage)
        val cleanCode = code?.takeIf { it.isNotEmpty() }?.let(ErrorState::redactMessage)
        val why = listOfNotNull(cleanCode, cleanReason).joinToString("：")
        val arrow = if (to != null) "${EngineSelect.describeStep(from)} → ${EngineSelect.describeStep(to)}" else EngineSelect.describeStep(from)
        deps.log("warn", "$what：$arrow${if (why.isEmpty()) "" else "，原因 $why"}，用时 $ms ms")
    }


    private fun logSourceFallback(from: String, to: String, reason: String?, code: String?, startedAt: Double) {
        val ms = (now() - startedAt).roundToLong().coerceAtLeast(0)
        val cleanReason = reason?.takeIf { it.isNotEmpty() }?.let(ErrorState::redactMessage)
        val cleanCode = code?.takeIf { it.isNotEmpty() }?.let(ErrorState::redactMessage)
        val why = listOfNotNull(cleanCode, cleanReason).joinToString("：")
        deps.log("warn", "播放源降级：$from → $to${if (why.isEmpty()) "" else "，原因 $why"}，用时 $ms ms")
    }

    private fun selectCtx(): SelectContext = EngineSelect.selectContext(deps.platform.platformFacts())

    private fun updatePresentation() {
        _presentation.value = hold?.clock ?: engine?.clock?.value ?: PlayerClock(lastPosition, 0.0, 1.0, paused = true, buffering = true, sampledAt = now())
    }


    private fun go(block: suspend CoroutineScope.() -> Unit): Job = scope.launch(block = block)




    fun start() {
        newTimeline("首播")
        set { it.copy(phase = PlayPhase.Preparing, error = null) }
        go { openItem(false) }
    }

    private fun newTimeline(kind: String) {
        timeline = StartupTimeline(now, itemId, kind)
    }






    private fun startAhead(live: EngineId?) {
        cancelPrefetch()
        if (!deps.parallelStart) return
        val hint = deps.cachedItem(itemId)
        val plan = planFor(hint)



        val knownStreams = EngineSelect.knowsStreams(hint, mediaSourceId)


        val liveFits = live != null && !(live == EngineId.Exoplayer && knownStreams && startIndex(plan, hint) > 0) && !(live == EngineId.Mpv && mpvTooLarge(hint))
        val keep = if (liveFits) plan.indexOfFirst { s -> s is EngineStep.Engine && s.engine == live && !s.transcode && !s.retry } else -1
        val index = when {
            keep >= 0 -> keep

            knownStreams -> startIndex(plan, hint)

            else -> EngineSelect.prefetchIndex(plan, pref)
        }
        val step = plan.getOrNull(index) as? EngineStep.Engine ?: return
        if (live == null) {
            runCatching { deps.platform.prewarm(step.engine) }
            timeline?.mark("engine", "预热 ${step.engine.id}")
        }
        val guess = if (hint != null) resumeFrom(hint, startMs) else if (startMs >= 0) startMs else 0L
        val o = prepareOptions(step, guess)
        val caps = deps.platform.caps(o.engine)
        timeline?.begin("playbackInfo", "与条目并行")




        val canUseDetailPrefetch = live == null && o.audioStreamIndex == null && o.subtitleStreamIndex == null && !o.forceTranscode && !o.directOnly
        val lookup = if (canUseDetailPrefetch) CompletableDeferred<Boolean>() else null
        val d = scope.async {
            if (lookup != null) {
                val hit: ResolvedPlayback? = try {
                    deps.prefetchedPlayback(o, caps)
                } catch (e: CancellationException) {
                    lookup.complete(false)
                    throw e
                } catch (_: Exception) {
                    null
                }
                lookup.complete(hit != null)
                if (hit != null) return@async Result.success(hit)
            }
            try {
                Result.success(client.preparePlayback(o, caps))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
        prefetch = Prefetch(o, d, lookup)
    }

    private fun cancelPrefetch() {
        prefetch?.result?.cancel()
        prefetch = null
        fastAnswer?.result?.cancel()
        fastAnswer = null
    }













    private suspend fun takePrefetch(o: PlaybackPrefs): ResolvedPlayback? {
        val p = prefetch ?: return null
        prefetch = null
        val crossEngine = p.prefs.engine != o.engine

        if (p.prefs.copy(startTimeTicks = o.startTimeTicks, engine = o.engine) != o) {
            p.result.cancel()
            timeline?.end("playbackInfo", "预取作废（选项不同）")
            return null
        }
        val fromDetail = p.lookup?.await() == true

        if (!fromDetail && p.prefs.copy(engine = o.engine) != o) {
            p.result.cancel()
            timeline?.end("playbackInfo", "预取作废（选项不同）")
            return null
        }
        val resolved = p.result.await().getOrThrow()
        if (crossEngine && !mayReuseAcrossEngines(resolved, p.prefs, o)) {
            timeline?.end("playbackInfo", "预取作废（引擎不同）")
            return null
        }
        if (!fromDetail) {
            timeline?.end("playbackInfo", if (crossEngine) "并行预取（跨引擎）" else "并行预取")
            return resolved
        }
        if (resolved.mode != PlaybackMode.Direct && o.startTimeTicks != null) {
            timeline?.end("playbackInfo", "预取作废（续播位置）")
            return null
        }
        timeline?.end("playbackInfo", "详情页预取")
        return resolved.copy(startPositionMs = ticksToMs(o.startTimeTicks))
    }


    private fun mayReuseAcrossEngines(answer: ResolvedPlayback, asked: PlaybackPrefs, attempt: PlaybackPrefs): Boolean {
        val s = deps.playback()
        return EngineSelect.mayReusePlaybackInfo(
            answer = answer,
            askedEngine = asked.engine,
            attemptEngine = attempt.engine,
            source = answer.mediaSource,
            audioIndex = attempt.audioStreamIndex ?: answer.audioStreamIndex,
            preferredAudioLanguages = s.audioLangs,
            attemptCaps = deps.platform.caps(attempt.engine),
        )
    }


    private fun resumeFrom(it: BaseItemDto, start: Long): Long = FirstAttempt.resumeFrom(it, start)


    private suspend fun openItem(seamless: Boolean) {
        val run = ++runId
        startAhead(engine?.id)
        fastTried = false
        earlyEndReloaded = false
        timeline?.begin("item")
        val it: BaseItemDto = try {
            client.getItem(itemId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (disposed || run != runId) return
            cancelPrefetch()

            val sw = swap
            if (sw != null && !sw.held && sw.undo?.server != null && sw.oldResolved != null) {
                cancelSwap(sw, describe(e))
                return
            }
            if (seamless) abortSwap()
            fail("无法获取媒体信息：${describe(e)}", FailureStage.Prepare, null)
            return
        }
        if (disposed || run != runId) return
        timeline?.end("item")
        item = it
        startMs = resumeFrom(it, startMs)
        val lines = PlayerFormat.titleLines(it)
        set { s ->
            s.copy(
                item = it,
                title = lines.title,
                subtitle = lines.subtitle,
                markers = extractSkipMarkers(it.chapters, it.runTimeTicks),
                versions = it.mediaSources,
                favorite = it.userData?.isFavorite ?: false,
                favoriteBusy = false,
            )
        }
        syncEpisodes(it)
        lookupOnlineMarkers(it)
        chain = planFor(it)
        chainIndex = 0
        tried.clear()
        triedLabels.clear()




        val live = engine?.id
        val pre = startIndex(chain, it)
        val liveFits = live != null && !(live == EngineId.Exoplayer && pre > 0) && !(live == EngineId.Mpv && mpvTooLarge(it))
        val keep = if (liveFits) chain.indexOfFirst { s -> s is EngineStep.Engine && s.engine == live && !s.transcode && !s.retry } else -1
        runChain(if (keep >= 0) keep else pre)
    }







    private fun lookupOnlineMarkers(it: BaseItemDto) {
        onlineMarkersJob?.cancel()
        onlineMarkersJob = null
        val fetch = deps.onlineMarkers ?: return
        val have = _snap.value.markers

        if (have.intro != null && have.credits != null && (it.type == "Movie" || (have.recap != null && have.preview != null))) return
        val s = deps.playback()
        if (s.skipMarkers == SkipMarkersPref.Off || !s.onlineMarkers) return
        if (it.type != "Movie" && it.type != "Episode") return
        val via = client
        onlineMarkersJob = deps.scope.launch {
            val got = try {
                val series = if (it.type == "Episode") it.seriesId?.let { id -> deps.cachedItem(id) ?: via.getItem(id) } else null
                val q = onlineMarkerQuery(it, series) ?: return@launch
                fetch(q, ticksToMs(it.runTimeTicks))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                return@launch
            }
            if (disposed || itemId != it.id || got.isEmpty) return@launch
            val before = _snap.value.markers
            val after = before.fillFrom(got)
            if (after == before) return@launch
            set { st -> st.copy(markers = st.markers.fillFrom(got)) }
            val parts = listOfNotNull(
                "前情提要".takeIf { before.recap == null && after.recap != null },
                "片头".takeIf { before.intro == null && after.intro != null },
                "片尾".takeIf { before.credits == null && after.credits != null },
                "预告".takeIf { before.preview == null && after.preview != null },
            )
            deps.log("info", "${parts.joinToString("、")}用在线数据")
        }
    }






    private fun startIndex(plan: List<EngineStep>, item: BaseItemDto?): Int {
        val source = pickMediaSource(item?.mediaSources.orEmpty(), mediaSourceId) ?: return 0
        val s = deps.playback()
        val kind = if (engineChosen) null else selectCtx().kind
        return EngineSelect.startIndex(plan, pref, source, audioIndex, s.audioLangs, deps.platform.caps(EngineId.Exoplayer), kind)
    }






    private fun planFor(item: BaseItemDto?): List<EngineStep> =
        EngineSelect.planForSource(pref, selectCtx(), pickMediaSource(item?.mediaSources.orEmpty(), mediaSourceId), engineChosen)


    private fun mpvTooLarge(item: BaseItemDto?): Boolean =
        !engineChosen && EngineSelect.mpvTooLargeOnTv(selectCtx().kind, pickMediaSource(item?.mediaSources.orEmpty(), mediaSourceId))


    private fun syncEpisodes(item: BaseItemDto) {
        val eps = _snap.value.episodes
        val i = eps.indexOfFirst { it.id == item.id }
        if (i >= 0) {
            set { it.copy(prev = eps.getOrNull(i - 1), next = eps.getOrNull(i + 1)) }
        } else {
            episodesLoaded = false
            set { it.copy(episodes = emptyList(), prev = null, next = null) }
        }
    }





    fun changeItem(req: PlayRequest) {
        if (disposed) return
        if (req.itemId == itemId) {
            if (req.mediaSourceId != null && req.mediaSourceId != _snap.value.sourceId && req.mediaSourceId != mediaSourceId) setSource(req.mediaSourceId)
            return
        }
        val phase = _snap.value.phase
        val seamless = engine != null && (phase == PlayPhase.Ready || phase == PlayPhase.Ended)
        val oldPos = positionMs()
        runId++
        cancelPrefetch()

        releaseNextPreload()
        dwellSeekMs = null
        val prevItemId = itemId
        itemId = req.itemId
        newTimeline("换集")
        mediaSourceId = req.mediaSourceId
        audioIndex = req.audioIndex
        subtitleReq = req.subtitleIndex
        startMs = req.startMs ?: -1
        skipped.clear()
        autoNextCancelled = false
        pendingError = null
        forceTranscode = false
        lastPosition = 0.0
        failState = FailureState.NONE
        favSeq++
        stallStepReloaded = false
        healthyPlayStartedAt = -1.0
        stopTick()

        if (seamless) detachReporter(false, oldPos)
        set {
            it.copy(
                itemId = req.itemId,
                sourceId = mediaSourceId,
                skip = null,
                autoNext = AutoNextState.Idle,
                stillWatching = false,
                stalled = false,
                subtitleDelayMs = 0,
                failure = null,
                errorView = null,
                error = null,
                favorite = null,
                favoriteBusy = false,
            )
        }
        if (seamless) {
            beginSwap("切换剧集", followPosition = false, oldItemId = prevItemId)


            swap?.undo = null
        } else set { it.copy(phase = PlayPhase.Preparing) }
        go { openItem(seamless) }
    }



    private suspend fun runChain(from: Int, firstReason: String? = null) {
        var idx: Int? = from
        var reason = firstReason
        while (idx != null && !disposed) {


            val step = chain.getOrNull(idx)
            if (step == null) {
                giveUp(NO_ENGINE_MESSAGE, FailureStage.Engine, "engine_unavailable")
                return
            }
            chainIndex = idx
            tried += EngineSelect.stepKey(step)
            triedLabels += EngineSelect.describeStep(step)
            if (reason != null) set { it.copy(note = reason) }
            val run = ++runId
            val startedAt = now()
            val out = attempt(step, run)
            if (disposed || run != runId) return
            if (out.ok) {
                finishSwap()
                recovered()
                flushEarlyError()
                return
            }
            if (out.terminal != null) {
                logStep("播放内核失败", step, null, out.reason, out.code, startedAt)
                giveUp(out.terminal, out.stage ?: FailureStage.Prepare, out.code)
                return
            }

            if (step is EngineStep.Engine && EngineSelect.isEngineUnavailable(out.code)) {
                for (s in chain) if (s is EngineStep.Engine && s.engine == step.engine) tried += EngineSelect.stepKey(s)
            }
            val sw = out.switchTo
            val next: Int? = if (sw != null && EngineSelect.stepKey(chain[sw]) !in tried) sw else EngineSelect.nextStep(chain, idx, tried, out.code)
            if (next == null) {
                logStep("播放内核失败", step, null, out.reason, out.code, startedAt)
                giveUp(out.reason ?: "播放失败", FailureStage.Engine, out.code)
                return
            }

            logStep("播放内核降级", step, chain[next], out.reason, out.code, startedAt)
            reason = out.reason ?: "播放失败"
            idx = next
        }
    }





    private suspend fun giveUp(message: String, stage: FailureStage, code: String?) {
        val sw = swap
        if (sw != null && !sw.held && sw.undo != null && sw.oldResolved != null) {
            cancelSwap(sw, message)
            return
        }
        abortSwap()
        fail(message, stage, code)
    }

    private fun prepareOptions(step: EngineStep, startMs: Long = this.startMs): PlaybackPrefs =
        FirstAttempt.prefs(itemId, step, mediaSourceId, audioIndex, subtitleReq, startMs, maxBitrateMbps, forceTranscode, deps.playback(), deps.strm())

    private suspend fun prepare(step: EngineStep): ResolvedPlayback {
        val o = prepareOptions(step)
        fastStart(o)?.let { return it }

        fastAnswer?.let { f ->
            fastAnswer = null
            if (f.prefs.copy(startTimeTicks = o.startTimeTicks) == o) {
                timeline?.begin("playbackInfo", "快速开播未成，等服务器")
                val r = f.result.await().getOrThrow()
                timeline?.end("playbackInfo")
                return r
            }
            f.result.cancel()
        }
        takePrefetch(o)?.let { return it }
        timeline?.begin("playbackInfo")
        val r = client.preparePlayback(o, deps.platform.caps(o.engine))
        timeline?.end("playbackInfo")
        return r
    }











    private suspend fun fastStart(o: PlaybackPrefs): ResolvedPlayback? {
        if (fastTried || swap != null) return null
        fastTried = true
        val it = item?.takeIf { i -> i.id == itemId } ?: return null
        val p = prefetch
        if (p != null && p.result.isCompleted) return null
        val caps = deps.platform.caps(o.engine)
        val fast = client.resolveUnprobedStrm(it, o, caps) ?: return slowServerStart(it, o, caps, p)
        prefetch = null
        fastAnswer = p?.let { x -> Prefetch(x.prefs, x.result) } ?: Prefetch(o, scope.async { askServer(o, caps) })
        if (p != null) timeline?.end("playbackInfo", "不等服务器分析（未分析的 strm）") else timeline?.mark("playbackInfo", "不等服务器分析（未分析的 strm）")
        return fast
    }









    private suspend fun slowServerStart(it: BaseItemDto, o: PlaybackPrefs, caps: PlaybackCapsPatch?, p: Prefetch?): ResolvedPlayback? {
        val fromRecord = client.resolveStrmFromRecord(it, o, caps) ?: return null

        val ask = p ?: Prefetch(o, scope.async { askServer(o, caps) }).also { a ->
            prefetch = a
            timeline?.begin("playbackInfo")
        }
        if (withTimeoutOrNull(STRM_SERVER_WAIT_MS) { ask.result.await() } != null || disposed) return null
        if (prefetch === ask) prefetch = null
        fastAnswer = Prefetch(ask.prefs, ask.result)
        timeline?.end("playbackInfo", "服务器 ${STRM_SERVER_WAIT_MS / 1000} 秒未答，按条目开播（已分析的 strm）")
        deps.log("warn", "strm：服务器 ${STRM_SERVER_WAIT_MS / 1000} 秒内没给出播放信息，按条目里的信息先开播")
        return fromRecord
    }

    private suspend fun askServer(o: PlaybackPrefs, caps: PlaybackCapsPatch?): Result<ResolvedPlayback> = try {
        Result.success(client.preparePlayback(o, caps))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }






    private suspend fun joinFastAnswer(pending: Prefetch, fast: ResolvedPlayback, run: Int) {


        val got = withTimeoutOrNull(FAST_ANSWER_WAIT_MS) { pending.result.await() }
        if (disposed || run != runId || resolved !== fast) return
        val answer = got?.getOrNull()
        if (answer == null) {
            deps.log("warn", if (got == null) "strm 先开播：服务器 ${FAST_ANSWER_WAIT_MS / 1000} 秒内没给出播放信息，先不带会话上报播放" else "strm 先开播：服务器播放信息请求失败，先不带会话上报播放")
            if (fastAnswer === pending) fastAnswer = null
            startReporter(fast)
            if (got != null) return


            val late = pending.result.await().getOrNull() ?: return
            if (disposed || run != runId || resolved !== fast) return
            joinAnswer(fast, late, report = late.playSessionId != null)
            return
        }
        joinAnswer(fast, answer, report = true)
    }


    private suspend fun joinAnswer(fast: ResolvedPlayback, answer: ResolvedPlayback, report: Boolean) {
        if (fastAnswer?.result?.isCompleted == true) fastAnswer = null
        deps.log("perf", "strm 先开播：服务器播放信息已到（后台），${answer.mediaSource.mediaStreams.size} 条流")
        val merged = if (answer.mediaSource.id == fast.mediaSource.id) {
            fast.copy(
                playSessionId = answer.playSessionId,
                mediaSource = answer.mediaSource.takeIf { s -> s.mediaStreams.isNotEmpty() } ?: fast.mediaSource,
                durationMs = if (fast.durationMs > 0) fast.durationMs else answer.durationMs,
            )
        } else {
            fast
        }
        resolved = merged
        val subs = subtitleSelection(merged)
        set { it.copy(resolved = merged, audio = Tracks.audioOptions(merged.mediaSource, merged.audioStreamIndex), subtitles = subs, subtitleIndex = subs.firstOrNull { o -> o.selected }?.index) }
        if (report) startReporter(merged)
    }

    private suspend fun attempt(step: EngineStep, run: Int): Outcome {
        val sw = swap
        timeline?.attemptStarted()

        if (sw == null) releaseSession()
        if (disposed || run != runId) return CANCELLED
        if (sw != null) {
            set { it.copy(stepLabel = EngineSelect.describeStep(step), switching = SwitchInfo(sw.why, SwitchStage.Negotiating)) }
        } else {
            set { it.copy(phase = PlayPhase.Preparing, stepLabel = EngineSelect.describeStep(step), source = null, buffering = true, stalled = false, error = null, failure = null, errorView = null) }
        }


        var r: ResolvedPlayback = try {
            prepare(step)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (disposed || run != runId) return CANCELLED
            return Outcome(false, terminal = describe(e), stage = FailureStage.Prepare, code = (e as? EmbyException)?.code)
        }
        if (disposed || run != runId) return CANCELLED



        if (!client.retriesRemoteTranscode && step is EngineStep.Engine && !step.transcode && step.engine != EngineId.Web && r.isRemote && r.mode == PlaybackMode.Transcode && !forceTranscode) {
            try {
                r = prepare(step)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {

            }
        }


        if (step is EngineStep.Engine) {
            val facts = ResolvedFacts(r.mode, r.transcodeReasons, r.subtitleDelivery.stream?.codec, r.subtitleDelivery.method)
            val j = EngineSelect.shouldSwitchEngine(pref, chain, chainIndex, facts, forceTranscode)
            if (j != null && EngineSelect.stepKey(chain[j]) !in tried) {
                stopRemoteTranscode(r)
                return Outcome(false, switchTo = j, reason = if (r.mode == PlaybackMode.Transcode) "该媒体的编码当前播放器无法直接解码" else "带样式字幕改用原生播放器渲染")
            }
        }
        resolved = r
        timeline?.mark("decide", "${MODE_LABEL[r.mode] ?: r.mode.name}${if (r.isRemote) " · 远程源" else ""}")
        set {
            it.copy(
                resolved = r,
                mode = r.mode,
                sourceId = r.mediaSource.id,
                audioIndex = r.audioStreamIndex,


                subtitleIndex = subtitleSelection(r).firstOrNull { o -> o.selected }?.index,
                audio = Tracks.audioOptions(r.mediaSource, r.audioStreamIndex),
                subtitles = subtitleSelection(r),
            )
        }
        audioIndex = r.audioStreamIndex ?: audioIndex



        var last = Outcome(false, reason = "没有可用的播放源")
        var failedLabel: String? = null
        var lastStartedAt = 0.0
        val strm = deps.strm()
        val cands = withResolvedStrm(FirstAttempt.candidates(r, strm), r, strm, step)

        val rewriter = deps.rewriter.takeIf { it.active && strm.multiConnection && step is EngineStep.Engine && r.accelerate }
        var lastWasPlainEmby = false
        var i = 0
        var tail = false
        var retryPlain: PlaySource? = null
        while (true) {

            val again = retryPlain
            retryPlain = null
            val src: PlaySource = if (again != null) {

                again
            } else if (i < cands.size) {
                val c = cands[i++]
                if (disposed) break
                lastWasPlainEmby = c.kind == "emby"
                val plain = PlaySource(c.kind, c.url, sourceHeaders(r, c, strm))
                (if (rewriter != null) accelSource(rewriter, r, c, plain, strm) else null) ?: plain
            } else if (!tail && !lastWasPlainEmby && !disposed) {
                tail = true
                PlaySource("emby", r.url, r.headers)
            } else {
                break
            }
            if (disposed || run != runId) {
                closeAccel()
                return CANCELLED
            }
            val label = Candidates.label(src.kind, src.session != null)

            if (failedLabel != null) logSourceFallback(failedLabel, label, last.reason, last.code, lastStartedAt)
            val (httpProxy, net) = remoteRoute(src)
            netRoute = net
            val loadOpts = buildLoadOptions(r, src).copy(httpProxy = httpProxy)
            val info = SourceInfo(src.kind, label)
            if (sw != null) set { it.copy(source = info, accelerated = src.session != null, switching = SwitchInfo(sw.why, SwitchStage.Loading)) }
            else set { it.copy(phase = PlayPhase.Loading, source = info, accelerated = src.session != null) }
            val startedAt = now()
            val out = if (step is EngineStep.Engine) startEngine(step, r, loadOpts, run) else launchExternal(loadOpts)
            if (out.ok) return out
            last = out
            if (disposed || run != runId) return out
            failedLabel = label
            lastStartedAt = startedAt
            set { it.copy(note = "${label}失败：${out.reason ?: ""}", accelerated = false) }
            if (src.session != null) {
                closeAccel()

                accelFailedOn(src, out.reason ?: "播放失败")
                retryPlain = src.plain
            }
            if (EngineSelect.isEngineUnavailable(out.code)) break
        }
        closeAccel()
        stopRemoteTranscode(r)
        return last
    }









    private suspend fun accelSource(rewriter: UrlRewriter, r: ResolvedPlayback, c: ResolvedCandidate, plain: PlaySource, strm: StrmSettings): PlaySource? {
        if (!multiConnectionCandidate(c.kind, c.url, r.isHls || isPlaylistContainer(r.mediaSource.container))) return null
        val origin = strmOrigins[c.url] ?: c.url
        val key = hostKeyOf(origin) ?: return null
        if (key in accelDeadHosts) return null
        val headers = plain.headers.orEmpty()
        timeline?.begin("accel", "多连接下载")
        return try {
            val hints = RewriteOptions(firstUrl = c.url.takeIf { it != origin }, bitrateBps = r.mediaSource.bitrate?.takeIf { it > 0 })
            val s = rewriter.open(origin, headers, headers, hints)
            timeline?.end("accel", s.detail)
            if (s.id.isEmpty()) return null
            if (disposed) {
                deps.appScope.launch { runCatching { rewriter.close(s.id) } }
                return null
            }
            accel = s
            PlaySource(c.kind, s.url, null, s, plain)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            timeline?.end("accel", "失败")
            accelDeadHosts[key] = describe(e)
            noteAccelOnce(describe(e))
            null
        }
    }


    private fun accelFailedOn(src: PlaySource, why: String) {
        val plainUrl = src.plain?.url ?: return
        val key = hostKeyOf(strmOrigins[plainUrl] ?: plainUrl) ?: return
        accelDeadHosts[key] = why
        noteAccelOnce(why)
    }


    private fun noteAccelOnce(detail: String) {
        if (accelNoted) return
        accelNoted = true
        deps.log("warn", "多连接下载不可用，改用普通连接：${ErrorState.redactMessage(detail)}")
    }


    private suspend fun closeAccel() {
        val s = accel ?: return
        accel = null
        try {
            deps.rewriter.close(s.id)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {

        }
    }


    suspend fun multiConnection(): MultiConnection? {
        val s = accel ?: return null
        if (!_snap.value.accelerated) return null
        return runCatching { deps.rewriter.live(s.id) }.getOrNull()
    }









    private suspend fun withResolvedStrm(cands: List<ResolvedCandidate>, r: ResolvedPlayback, strm: StrmSettings, step: EngineStep): List<ResolvedCandidate> {
        if (step !is EngineStep.Engine) return cands
        val c = cands.firstOrNull { it.kind == "strm-target" } ?: return cands

        val withUa = FirstAttempt.strmCandidateHeaders(r, c, strm)
        val headers = sourceHeaders(r, c.copy(headers = withUa), strm)
        val (proxy, _) = remoteRoute(PlaySource(c.kind, c.url, headers))
        val t0 = now()
        val final = deps.resolveRedirect(c.url, headers, proxy)
        val ms = (now() - t0).roundToLong()
        if (final == null || final == c.url) {
            timeline?.mark("strm", "未跳转（${ms} ms）")
            return cands
        }
        strmOrigins[final] = c.url
        timeline?.mark("strm", "已跳转一次（${ms} ms），直接交给内核")
        return cands.flatMap { x -> if (x === c) listOf(x.copy(url = final, headers = withUa), x) else listOf(x) }
    }






    private fun sourceHeaders(r: ResolvedPlayback, c: ResolvedCandidate, strm: StrmSettings): Map<String, String> = FirstAttempt.headers(r, c, strm)


    private fun buildLoadOptions(r: ResolvedPlayback, src: PlaySource): PlayerLoadOptions =
        FirstAttempt.loadOptions(r, src.url, src.headers, _snap.value.title, subtitleReq, startMs).copy(cacheMiB = deps.playback().cacheMiB, prebufferSec = deps.playback().prebufferSec)


    private suspend fun remoteRoute(src: PlaySource): Pair<String?, String?> {

        src.session?.let { return null to (it.route ?: "直连") }
        return FirstAttempt.route(src.kind, src.url, deps.strm(), deps.systemProxy)
    }


    private suspend fun startEngine(step: EngineStep.Engine, r: ResolvedPlayback, opts: PlayerLoadOptions, run: Int): Outcome {
        val sw = swap
        var e = engine
        var loadOpts = opts


        if (sw != null && !sw.held) {
            val live = positionMs()
            sw.held = true
            veil.hold(e)
            if (disposed || run != runId) return CANCELLED
            val at = if (sw.followPosition) live else maxOf(0L, startMs).toDouble()
            if (sw.followPosition) {
                startMs = at.toLong()
                loadOpts = loadOpts.copy(startMs = maxOf(0L, at.toLong()))
            }
            val c = e?.clock?.value
            hold = Hold(at, PlayerClock(at, c?.durationMs ?: 0.0, c?.rate ?: _snap.value.rate, paused = true, buffering = true, sampledAt = now()))
            set { it.copy(holding = true) }
            updatePresentation()

            detachReporter(false, live)
        } else if (sw != null && sw.followPosition) {
            loadOpts = loadOpts.copy(startMs = maxOf(0L, startMs))
        }

        if (e == null || e.id != step.engine || step.retry) {
            destroyEngine()
            timeline?.begin("engine", "新建 ${step.engine.id}")
            val created = try {
                deps.platform.createEngine(step.engine)
            } catch (x: CancellationException) {
                throw x
            } catch (x: Exception) {
                return Outcome(false, reason = "无法创建播放引擎：${describe(x)}", code = nativeErrorCode(x) ?: "engine_unavailable", stage = FailureStage.Engine)
            } ?: return Outcome(false, reason = "无法创建播放引擎：${EngineSelect.describeStep(step)} 不可用", code = "engine_unavailable", stage = FailureStage.Engine)
            e = created
            _engine.value = created
            bindEngine(created)
            set { it.copy(engineId = created.id, engineVersion = it.engineVersion + 1, videoSize = null) }
            updatePresentation()
            timeline?.end("engine")
        }
        val eng: PlayerEngine = e
        eng.setAspect(deps.prefs.value.aspect)
        loadSettled = false
        loadInFlight = true
        pendingError = null
        val loadAt = now()
        val forItem = itemId
        val shown = CompletableDeferred<Unit>().also { rendered = it }
        val from = loadOpts.startMs ?: 0L
        loadFromMs = maxOf(0L, from)
        timeline?.begin("load", if (from > 0) "起点 ${from / 1000} s" else null)
        try {
            withTimeout(LOAD_TIMEOUT_MS) { eng.load(loadOpts) }
            timeline?.end("load")
            watchStartupFrame(eng, shown)
        } catch (x: TimeoutCancellationException) {
            if (disposed || run != runId) return CANCELLED
            return Outcome(false, reason = "${eng.id.id} 无法播放：加载媒体超时", code = "load_timeout", stage = FailureStage.Engine)
        } catch (x: CancellationException) {
            throw x
        } catch (x: Exception) {
            loadInFlight = false
            if (disposed || run != runId) return CANCELLED
            return Outcome(false, reason = "${eng.id.id} 无法播放：${x.message ?: x::class.simpleName}", code = nativeErrorCode(x) ?: "internal", stage = FailureStage.Engine)
        }
        loadInFlight = false
        if (disposed || run != runId) return CANCELLED
        loadSettled = true


        val p = deps.prefs.value
        eng.setVolume(p.volume)
        eng.setMuted(p.muted)
        eng.setRate(_snap.value.rate)
        if (_snap.value.subtitleDelayMs != 0L) eng.setSubtitleDelay(_snap.value.subtitleDelayMs)
        val sel = Tracks.initialEngineSelection(r.mediaSource, r, eng.id, userOff = subtitleReq == -1)
        sel.audio?.let(eng::selectAudio)
        if (sel.subtitleSet) eng.selectSubtitle(sel.subtitle)
        val startAt = maxOf(0L, startMs)




        val reported = eng.clock.value.positionMs
        if (startAt > 0 && reported > 0 && abs(reported - startAt) > 2000) {
            try {
                eng.seek(startAt)
            } catch (x: CancellationException) {
                throw x
            } catch (_: Exception) {
            }
        }
        if (sw != null) sw.engineReady = true
        if (sw?.wasPaused == true) {
            eng.pause()
            set { it.copy(paused = true) }
        } else {
            startPlayback(eng)
        }
        stallPos = eng.clock.value.positionMs
        stallAt = watchdogNow(eng)
        healthyPlayStartedAt = watchdogNow(eng)
        if (sw != null) {

            set { it.copy(phase = PlayPhase.Ready, error = null, switching = SwitchInfo(sw.why, SwitchStage.WaitingFrame)) }
            if (disposed || run != runId) return CANCELLED
            val painted = try {
                eng.whenFirstFrame(deps.firstFrameTimeoutMs)
            } catch (x: CancellationException) {
                throw x
            } catch (_: Exception) {
                false
            }
            if (disposed || run != runId) return CANCELLED
            set { it.copy(firstFrameMs = if (painted) (now() - loadAt).toLong() else it.firstFrameMs, loads = it.loads + 1) }
            if (painted) markFramed(forItem)
        } else {
            set { it.copy(phase = PlayPhase.Ready, error = null, buffering = eng.clock.value.buffering, loads = it.loads + 1) }
            go {
                val painted = eng.whenFirstFrame(10_000)
                if (painted && engine === eng) set { it.copy(firstFrameMs = (now() - loadAt).toLong()) }
                if (painted && engine === eng) markFramed(forItem)
            }
        }

        val pendingAnswer = fastAnswer
        if (pendingAnswer != null && resolved === r && r.playSessionId == null) go { joinFastAnswer(pendingAnswer, r, run) } else go { startReporter(r) }
        startTick()
        go { loadEpisodes() }
        return Outcome(true)
    }


    private fun markFramed(id: String) {
        if (disposed || id != itemId || _snap.value.framedItemId == id) return
        set { it.copy(framedItemId = id) }
    }






    private fun watchStartupFrame(eng: PlayerEngine, shown: CompletableDeferred<Unit>) {
        val tl = timeline ?: return
        go {
            val real = withTimeoutOrNull(STARTUP_FRAME_WAIT_MS) { shown.await() } != null
            val painted = real || eng.whenFirstFrame(0)
            if (timeline === tl) reportStartup(painted, if (painted && !real) "引擎未报告画面事件" else null)
        }
    }


    private fun reportStartup(painted: Boolean, why: String? = null) {
        val tl = timeline ?: return
        timeline = null
        tl.mark("firstFrame", why ?: if (painted) null else "未出画面")
        val s = _snap.value
        val route = listOfNotNull(s.mode?.let { MODE_LABEL[it] ?: it.name }, s.source?.label).joinToString(" · ").ifEmpty { null }
        deps.onStartup(tl.report(painted, s.engineId?.id, route, net = netRoute))
    }





    private suspend fun startPlayback(e: PlayerEngine) {
        try {
            e.play()
            set { it.copy(paused = false, autoplayBlocked = false) }
            return
        } catch (x: CancellationException) {
            throw x
        } catch (x: Exception) {
            if (!isAutoplayBlocked(x)) {
                set { it.copy(paused = true) }
                return
            }
        }
        val p = deps.prefs.value
        if (!p.muted) {
            e.setMuted(true)
            try {
                e.play()
                set { it.copy(paused = false, autoMuted = true, autoplayBlocked = false) }
                return
            } catch (x: CancellationException) {
                throw x
            } catch (_: Exception) {
                e.setMuted(p.muted)
            }
        }
        set { it.copy(paused = true, autoplayBlocked = true) }
    }





    fun userGesture(): Boolean {
        if (!_snap.value.autoMuted) return false
        set { it.copy(autoMuted = false) }
        engine?.setMuted(deps.prefs.value.muted)
        return true
    }


    private fun flushEarlyError() {
        val early = pendingError ?: return
        pendingError = null
        go { onEngineError(early) }
    }

    private fun bindEngine(e: PlayerEngine) {

        engineJobs = listOf(
            scope.launch(start = CoroutineStart.UNDISPATCHED) {
                e.events.collect { ev ->
                    when (ev) {
                        PlayerEvent.Play -> if (hold == null) {
                            set { it.copy(paused = false, autoplayBlocked = false) }
                            reporter?.let { r -> go { runCatching { r.resume() } } }
                        }
                        PlayerEvent.Pause -> if (hold == null) {
                            set { it.copy(paused = true) }
                            reporter?.let { r -> go { runCatching { r.pause() } } }
                        }

                        is PlayerEvent.Ready -> timeline?.markOnce("bytes")
                        is PlayerEvent.Buffering -> {
                            if (!ev.buffering) timeline?.markOnce("bytes")
                            if (hold == null) set { it.copy(buffering = ev.buffering) }
                        }
                        is PlayerEvent.Seeked -> timeline?.markOnce("seeked")
                        is PlayerEvent.VideoSizeChanged -> set { it.copy(videoSize = ev.size) }

                        is PlayerEvent.FirstFrame -> if (rendered?.complete(Unit) == true && engine === e) markFramed(itemId)
                        PlayerEvent.Ended -> go { onEnded() }
                        is PlayerEvent.Error -> go { onEngineError(ev) }



                        is PlayerEvent.Tracks -> resolved?.let { r ->
                            val sel = if (subtitleReq == -1) -1 else (_snap.value.subtitleIndex ?: -1)
                            set { it.copy(subtitles = Tracks.subtitleOptions(r.mediaSource, r, sel, engine?.tracks?.value?.subtitle.orEmpty())) }
                        }
                        else -> Unit
                    }
                }
            },
            scope.launch(start = CoroutineStart.UNDISPATCHED) {
                e.clock.collect { if (hold == null && engine === e) updatePresentation() }
            },
        )
    }

    private suspend fun destroyEngine() {
        engineJobs.forEach { it.cancel() }
        engineJobs = emptyList()
        val e = engine ?: return
        _engine.value = null
        try {
            e.destroy()
        } catch (x: CancellationException) {
            throw x
        } catch (_: Exception) {
        }
    }

    private suspend fun onEngineError(e: PlayerEvent.Error) {
        if (disposed) return

        if (handingOff) {
            deps.log("warn", "投屏期间本机内核报错（不处理）：${ErrorState.redactMessage(e.code)}")
            return
        }


        val attempting = _snap.value.phase == PlayPhase.Loading || swap != null
        if (attempting && loadInFlight) return
        if (attempting && loadSettled) {
            if (pendingError == null) pendingError = e
            return
        }
        val phase = _snap.value.phase
        if (phase != PlayPhase.Ready && phase != PlayPhase.Ended) return
        if (!e.fatal && e.code != "unsupported_codec") return
        if (!EngineSelect.isFallbackFailure(e.code, e.fatal)) return
        val pos = positionMs()
        if (pos > 0) startMs = pos.toLong()
        val next = EngineSelect.nextStep(chain, chainIndex, tried, e.code)
        if (next == null) {
            fail("播放出错：${e.message}", FailureStage.Runtime, e.code)
            return
        }

        val cleanCode = e.code.takeIf { it.isNotEmpty() }?.let(ErrorState::redactMessage)
        val cleanMsg = e.message.takeIf { it.isNotEmpty() }?.let(ErrorState::redactMessage)
        val why = listOfNotNull(cleanCode, cleanMsg).joinToString("：")
        deps.log("warn", "播放中途出错，降级重载：${EngineSelect.describeStep(chain[chainIndex])} → ${EngineSelect.describeStep(chain[next])}${if (why.isEmpty()) "" else "，原因 $why"}")
        stopReporter(false)
        beginSwap(QUIET_SWITCH_LABEL, followPosition = false)
        runChain(next, "${e.code}: ${e.message}")
    }

    private suspend fun onEnded() {
        if (disposed || hold != null || handingOff) return




        val sw = swap
        if (sw != null && sw.oldItemId != itemId) {
            endedDuringSwap = true
            return
        }





        val endDur = _clock.value.durationMs.takeIf { it > 0 } ?: resolved?.durationMs?.toDouble() ?: 0.0
        val endPos = positionMs()
        if (!earlyEndReloaded && endDur > 0 && endPos < endDur - maxOf(EARLY_END_MARGIN_MS, endDur * 0.02)) {
            earlyEndReloaded = true
            startMs = endPos.toLong()
            deps.log("warn", "播放在 ${(endPos / 1000).roundToLong()} 秒提前结束（片长 ${(endDur / 1000).roundToLong()} 秒），重新取直链并从原位置接着播")
            detachReporter(false)
            beginSwap(QUIET_SWITCH_LABEL, followPosition = false)
            go { runChain(chainIndex, "提前结束：重新取直链") }
            return
        }
        stopTick()
        val next = _snap.value.next
        val wanted = next != null && deps.onNavigate != null && deps.playback().autoPlayNext && !autoNextCancelled
        val endOfItemTimer = _snap.value.sleep?.choice == SleepChoice.EndOfItem
        val auto = wanted && mayAutoAdvance()
        if (endOfItemTimer) {
            set { it.copy(sleep = null) }
            deps.notify(Notice(NoticeTone.Info, "定时关闭", "这一集放完了"))
        }
        if (auto) autoAdvances++


        set {
            it.copy(
                phase = PlayPhase.Ended, paused = true, switching = if (auto) SwitchInfo("正在播放下一集", SwitchStage.Negotiating) else null,
                autoNext = if (auto) it.autoNext else AutoNextState.Idle,
            )
        }
        val dur = _clock.value.durationMs.takeIf { it > 0 } ?: resolved?.durationMs?.toDouble() ?: 0.0
        stopReporter(false, if (dur > 0) dur else null)
        if (auto && next != null) deps.onNavigate?.invoke(next)
    }

    private fun fail(message: String, stage: FailureStage, code: String?) {
        stopTick()
        val pos = positionMs()
        if (pos > 0) startMs = pos.toLong()
        try {
            engine?.pause()
        } catch (_: Exception) {
        }
        detachReporter(true)
        val failure = PlayerFailure(stage, code, message, triedLabels.toList())


        val tag = stage.id + (if (code != null) " · $code" else "")
        val steps = if (triedLabels.isEmpty()) "" else "；已尝试：" + triedLabels.joinToString(" → ")
        deps.log("error", "播放失败（$tag）：${ErrorState.redactMessage(message)}$steps")
        reportStartup(false, "失败：${code ?: stage.name}")
        failState = failureReducer(failState, FailureEvent.Fail(failure))
        val view = errorViewFor(failure)
        set { it.copy(phase = PlayPhase.Error, error = message, buffering = false, switching = null, holding = false, failure = failure, errorView = view) }
    }





    private fun errorViewFor(failure: PlayerFailure): ErrorView {
        val ctx = selectCtx()
        if (!ctx.web) return quietErrorView()
        val lastEngine = lastEngineId()
        return ErrorState.buildErrorView(
            failure,
            ErrorContext(
                engineId = lastEngine?.id,
                versions = _snap.value.versions.size,
                canUseWeb = lastEngine != EngineId.Web,
                canExternal = ctx.external,
                attempts = failState.attempts,
            ),
        )
    }

    private fun lastEngineId(): EngineId? = (chain.getOrNull(chainIndex) as? EngineStep.Engine)?.engine ?: _snap.value.engineId





    private fun alternativeStep(): EngineStep.Engine? {


        val plan = EngineSelect.autoChain(selectCtx()).filterIsInstance<EngineStep.Engine>()
            .filter { it.engine != EngineId.Web && !it.retry && EngineSelect.stepKey(it) !in tried }
        val cur = chain.getOrNull(chainIndex) as? EngineStep.Engine ?: return plan.firstOrNull()
        plan.firstOrNull { it.engine != cur.engine && !it.transcode }?.let { return it }
        if (cur.transcode) return null
        return plan.firstOrNull { it.transcode && it.engine == cur.engine } ?: plan.firstOrNull { it.transcode }
    }

    private fun recovered() {
        if (failState.failure != null || _snap.value.failure != null) {
            failState = failureReducer(failState, FailureEvent.Recovered)
            set { it.copy(failure = null, errorView = null) }
        }
    }


    private fun manualAttempt() {
        failState = failureReducer(failState, FailureEvent.ManualAttempt)
    }







    private fun beginSwap(why: String, followPosition: Boolean, oldItemId: String = itemId) {
        val cur = swap
        if (cur != null) {
            cur.why = why
            cur.followPosition = cur.followPosition && followPosition
            set { it.copy(switching = SwitchInfo(why, SwitchStage.Negotiating)) }
            return
        }
        endedDuringSwap = false
        val c = engine?.clock?.value


        val paused = _snap.value.phase != PlayPhase.Ended && c?.paused == true
        swap = Swap(why, wasPaused = paused, followPosition = followPosition, oldResolved = resolved, oldClient = client, oldAccel = accel, oldItemId = oldItemId)
        accel = null
        set { it.copy(switching = SwitchInfo(why, SwitchStage.Negotiating), phase = if (it.phase == PlayPhase.Ended) PlayPhase.Ready else it.phase) }
    }


    private suspend fun finishSwap() {
        val sw = swap ?: return
        swap = null
        endedDuringSwap = false
        hold = null
        veil.release()
        val c = engine?.clock?.value
        stallPos = c?.positionMs ?: 0.0
        stallAt = watchdogNow()
        healthyPlayStartedAt = watchdogNow()
        set { if (c != null) it.copy(switching = null, holding = false, paused = c.paused, buffering = c.buffering) else it.copy(switching = null, holding = false) }
        updatePresentation()
        tick()
        releaseOld(sw)
    }


    private suspend fun abortSwap() {
        val sw = swap
        swap = null
        endedDuringSwap = false
        hold = null
        veil.release()
        set { it.copy(switching = null, holding = false) }
        updatePresentation()
        if (sw != null) releaseOld(sw)
    }


    private fun cancelSwap(sw: Swap, message: String) {
        swap = null
        val endedMeanwhile = endedDuringSwap
        endedDuringSwap = false
        val old = sw.oldResolved
        val u = sw.undo
        resolved = old
        accel = sw.oldAccel
        val back = u?.server
        if (back != null) {
            client = back.client
            itemId = back.itemId
            item = back.item
            episodesLoaded = back.episodesLoaded
            runId++
            set {
                it.copy(
                    itemId = back.itemId, item = back.snap.item, title = back.snap.title, subtitle = back.snap.subtitle, markers = back.snap.markers,
                    versions = back.snap.versions, favorite = back.snap.favorite, favoriteBusy = false, episodes = back.snap.episodes,
                    prev = back.snap.prev, next = back.snap.next,
                )
            }
        }
        if (u != null) {
            mediaSourceId = u.mediaSourceId
            audioIndex = u.audioIndex
            subtitleReq = u.subtitleReq
            maxBitrateMbps = u.maxBitrateMbps
        }
        set {
            val base = it.copy(switching = null, maxBitrateMbps = maxBitrateMbps, note = "${sw.why}失败：$message")
            if (old == null) base else base.copy(
                resolved = old,
                mode = old.mode,
                sourceId = old.mediaSource.id,
                audioIndex = old.audioStreamIndex,
                subtitleIndex = subtitleSelection(old).firstOrNull { o -> o.selected }?.index,
                audio = Tracks.audioOptions(old.mediaSource, old.audioStreamIndex),
                subtitles = subtitleSelection(old),
            )
        }

        deps.log("warn", "${sw.why}失败，继续当前播放：${ErrorState.redactMessage(message)}")

        if (back != null) notify(Notice(NoticeTone.Warning, "${sw.why}失败", "继续播放原来的源：${ErrorState.redactMessage(message)}"))


        if (endedMeanwhile && itemId == sw.oldItemId) go { onEnded() }
    }

    private suspend fun releaseOld(sw: Swap) {
        val a = sw.oldAccel
        sw.oldAccel = null
        if (a != null && a !== accel) runCatching { deps.rewriter.close(a.id) }
        val res = sw.oldResolved
        sw.oldResolved = null
        if (res != null && res !== resolved) stopRemoteTranscode(res, sw.oldClient)
    }



    private suspend fun openExternal(url: String, headers: Map<String, String>?): String {
        val ext = deps.platform.externalPlayers ?: throw IllegalStateException("当前环境没有外部播放器支持")
        val list = ext.list()
        val preferred = deps.playback().externalPlayerId
        val player = (if (preferred != null) list.firstOrNull { it.id == preferred } else null) ?: list.firstOrNull()
            ?: throw IllegalStateException("未检测到可用的外部播放器")
        ext.open(player.id, url, _snap.value.title.ifEmpty { null }, if (startMs > 0) startMs else null, headers?.takeIf { it.isNotEmpty() })
        return player.name
    }

    private suspend fun launchExternal(opts: PlayerLoadOptions): Outcome = try {
        val name = openExternal(opts.url, opts.headers)
        set { it.copy(phase = PlayPhase.External, externalName = name, buffering = false, paused = true, switching = null) }
        Outcome(true)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Outcome(false, reason = "外部播放器启动失败：${describe(e)}")
    }





    fun openExternalNow() {
        if (disposed || !selectCtx().external) return
        go {
            manualAttempt()
            val pos = positionMs()
            if (pos > 0) startMs = pos.toLong()
            try {
                val cur = resolved
                val r = if (cur != null && cur.mode != PlaybackMode.Transcode) cur else prepare(EngineStep.External)
                val cand = Candidates.order(Candidates.of(r), true).firstOrNull() ?: Candidates.emby(r)
                val name = openExternal(cand.url, sourceHeaders(r, cand, deps.strm()))
                stopPlaybackForExternal()
                failState = failureReducer(failState, FailureEvent.ExternalOpened)
                set { it.copy(phase = PlayPhase.External, externalName = name, buffering = false, paused = true, switching = null, holding = false, failure = null, errorView = null) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {

                deps.log("warn", "无法用外部播放器打开：${ErrorState.redactMessage(describe(e))}")
                notify(Notice(NoticeTone.Warning, "无法用外部播放器打开"))
            }
        }
    }

    private suspend fun stopPlaybackForExternal() {
        runId++
        stopTick()
        veil.drop()
        swap = null
        hold = null
        stopReporter(false)
        destroyEngine()
        set { it.copy(engineId = null, accelerated = false) }
        closeAccel()
    }


    fun useEmbedded() {
        if (disposed) return
        pref = if (settingsPref == EnginePref.External) EnginePref.Auto else settingsPref
        failState = FailureState.NONE
        val pos = positionMs()
        if (pos > 0) startMs = pos.toLong()
        chain = planFor(item)
        chainIndex = 0
        tried.clear()
        triedLabels.clear()
        set { it.copy(error = null, failure = null, errorView = null) }
        beginUserSwap("切换回内置播放核心")
        go { runChain(0, "切换回内置播放核心") }
    }


    fun coreAlternative(): String? = if (selectCtx().web) null else alternativeStep()?.let(EngineSelect::describeStep)


    fun switchCore() {
        if (disposed) return
        val alt = alternativeStep() ?: return

        val auto = EngineSelect.planEngines(EnginePref.Auto, selectCtx())
        val idx = auto.indexOf(alt).takeIf { it >= 0 } ?: return
        manualAttempt()
        pref = EnginePref.Auto
        chain = auto
        chainIndex = idx
        tried.clear()
        triedLabels.clear()
        forceTranscode = false
        val why = "切换到${EngineSelect.describeStep(alt)}"
        set { it.copy(error = null, failure = null, errorView = null) }
        beginUserSwap(why)
        go { runChain(idx, why) }
    }




    private var handOff: HandOffTarget? = null


    private var handOffResolved: ResolvedPlayback? = null
    private var handOffReporter: PlaybackReporting? = null
    private var handOffVia: PlayerClient? = null
    private var handOffLast: HandOffClock? = null


    private var handOffSeenPaused: Boolean? = null


    val handingOff: Boolean get() = handOff != null || handOffResolved != null







    suspend fun prepareHandOff(caps: PlaybackCapsPatch = HandOff.AIRPLAY_CAPS): HandOffStream {
        check(!disposed && handOff == null && handOffResolved == null) { "already handing off" }
        val e = engine
        check(e != null && resolved != null && _snap.value.phase in setOf(PlayPhase.Ready, PlayPhase.Ended) && swap == null) { "nothing is playing" }
        val pos = positionMs()
        val wasPlaying = !e.clock.value.paused
        e.pause()
        set { it.copy(paused = true) }
        val o = FirstAttempt.prefs(
            itemId, EngineStep.Engine(HandOff.PROFILE_ENGINE), mediaSourceId ?: resolved?.mediaSource?.id, audioIndex,
            HandOff.subtitleFor(subtitleReq, _snap.value.subtitleIndex), pos.toLong(), maxBitrateMbps, false, deps.playback(), deps.strm(),
        )
        val via = client
        val r = try {
            via.preparePlayback(o, caps)
        } catch (x: CancellationException) {
            throw x
        } catch (x: Exception) {

            if (wasPlaying && !disposed) go { playNow() }
            throw x
        }
        if (disposed) {
            stopRemoteTranscode(r, via)
            throw CancellationException("page closed")
        }
        handOffResolved = r
        handOffVia = via
        deps.log("info", "投屏：${MODE_LABEL[r.mode] ?: r.mode.name}，从 ${(pos / 1000).roundToLong()} 秒接着放")
        return HandOffStream(HandOff.sources(r, deps.strm()), pos.toLong(), _snap.value.title, r.durationMs.toDouble().takeIf { it > 0 } ?: _clock.value.durationMs, r.mode == PlaybackMode.Transcode)
    }






    fun beginHandOff(target: HandOffTarget) {
        val r = handOffResolved
        if (disposed || r == null || handOff != null) return
        val pos = positionMs()
        handOff = target
        handOffLast = target.clock()
        handOffSeenPaused = handOffLast?.paused
        val local = reporter
        reporter = null
        val via = handOffVia ?: client
        val rep = if (deps.noReport) null else via.createReporter(scope, r, ::handOffState)
        handOffReporter = rep
        go {
            if (local != null) stopReporting(local, false, pos)
            if (rep != null) runCatching { rep.start() }
        }
        startTick()
    }






    fun endHandOff(play: Boolean? = null) {
        val target = handOff
        val r = handOffResolved
        if (target == null && r == null) return
        val last = target?.let { runCatching { it.clock() }.getOrNull() } ?: handOffLast
        val e = engine
        val dur = _clock.value.durationMs.takeIf { it > 0 } ?: resolved?.durationMs?.toDouble() ?: 0.0
        val back = last?.let { HandOff.returnPosition(it, dur) } ?: positionMs()
        val resume = play ?: (last?.paused == false)
        val rep = handOffReporter
        val via = handOffVia ?: client
        handOff = null
        handOffResolved = null
        handOffReporter = null
        handOffVia = null
        handOffLast = null
        handOffSeenPaused = null
        if (disposed) return
        lastPosition = back
        loadFromMs = 0
        _clock.value = _clock.value.copy(positionMs = back, paused = !resume, buffering = false)
        set { it.copy(paused = !resume, buffering = false) }
        go {
            if (rep != null) stopReporting(rep, false, back) else if (r != null) stopRemoteTranscode(r, via)
            if (target != null) {
                if (e != null && engine === e) {
                    runCatching { e.seek(back.toLong()) }

                    withTimeoutOrNull(HAND_BACK_CLOCK_WAIT_MS) { while (abs(e.clock.value.positionMs - back) > 2_000) delay(50) }
                    lastPosition = back
                }

                resolved?.let { startReporter(it) }
            }
            if (resume) playNow()
        }
    }


    private fun handOffClock(): HandOffClock? {
        val t = handOff ?: return handOffLast
        return runCatching { t.clock() }.getOrNull()?.also { handOffLast = it } ?: handOffLast
    }

    private fun handOffState(): PlaybackState {
        val c = handOffClock()
        val r = handOffResolved
        return PlaybackState(
            positionMs = (c?.positionMs ?: 0.0).toLong(),
            paused = c?.paused ?: true,
            muted = false,
            volume01 = deps.prefs.value.volume,
            rate = 1.0,
            audioStreamIndex = r?.audioStreamIndex,
            subtitleStreamIndex = r?.subtitleStreamIndex ?: -1,
        )
    }


    private fun tickHandOff() {
        val c = handOffClock() ?: return
        val dur = c.durationMs.takeIf { it > 0 } ?: _clock.value.durationMs.takeIf { it > 0 } ?: resolved?.durationMs?.toDouble() ?: 0.0
        lastPosition = c.positionMs
        val next = ClockSnapshot(c.positionMs, dur, 0.0, 1.0, c.paused, c.buffering)
        if (next != _clock.value) _clock.value = next
        if (_snap.value.paused != c.paused || _snap.value.buffering != c.buffering) set { it.copy(paused = c.paused, buffering = c.buffering) }
        val rep = handOffReporter
        val seen = handOffSeenPaused
        handOffSeenPaused = c.paused
        if (rep != null && seen != null && seen != c.paused) go { runCatching { if (c.paused) rep.pause() else rep.resume() } }
    }



    private fun reportState(): PlaybackState {
        val p = deps.prefs.value
        val c = engine?.clock?.value
        return PlaybackState(
            positionMs = positionMs().toLong(),
            paused = c?.paused ?: true,
            muted = p.muted,
            volume01 = p.volume,
            rate = c?.rate ?: 1.0,
            audioStreamIndex = audioIndex,
            subtitleStreamIndex = subtitleReq ?: (_snap.value.subtitleIndex ?: -1),
        )
    }

    private suspend fun startReporter(r: ResolvedPlayback) {
        if (deps.noReport || disposed) return
        stopReporter(false)
        val rep = client.createReporter(scope, r, ::reportState)
        reporter = rep
        go {
            try {
                rep.start()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {

            }
        }
    }

    private suspend fun stopReporter(failed: Boolean, positionMs: Double? = null) {
        val r = reporter ?: return
        reporter = null
        stopReporting(r, failed, positionMs ?: positionMs())
    }


    private fun detachReporter(failed: Boolean, positionMs: Double = positionMs()) {
        val r = reporter ?: return
        reporter = null
        go { stopReporting(r, failed, positionMs) }
    }

    private suspend fun stopReporting(r: PlaybackReporting, failed: Boolean, positionMs: Double) {
        try {
            r.stop(failed, positionMs.toLong())
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {

        }
    }


    private suspend fun stopRemoteTranscode(r: ResolvedPlayback, via: PlayerClient = client) {
        val ps = r.playSessionId
        if (r.mode == PlaybackMode.Direct || ps.isNullOrEmpty()) return
        try {
            via.stopTranscoding(ps)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
        }
    }


    private suspend fun releaseSession() {
        stopReporter(false)
        closeAccel()
        val r = resolved
        resolved = null
        if (r != null) stopRemoteTranscode(r)
    }




    fun positionMs(): Double {
        if (handOff != null) handOffClock()?.let { return it.positionMs }
        hold?.let { return it.pos }
        val e = engine ?: return lastPosition
        val p = enginePosition(e)
        if (p.isFinite() && (p > 0 || lastPosition == 0.0)) lastPosition = p
        return lastPosition
    }


    private fun enginePosition(e: PlayerEngine): Double {
        val c = e.clock.value
        if (loadFromMs > 0) {
            if (c.positionMs > 0) loadFromMs = 0 else return loadFromMs.toDouble()
        }
        return extrapolate(c, now())
    }

    private fun startTick() {
        if (tickJob != null) return
        tickJob = scope.launch {
            while (true) {
                tick()
                delay(deps.tickMs)
            }
        }
    }

    private fun stopTick() {
        tickJob?.cancel()
        tickJob = null
    }

    private fun tick() {
        if (handOff != null) {
            if (!disposed) tickHandOff()
            return
        }
        val e = engine

        if (e == null || disposed || _snap.value.phase != PlayPhase.Ready || hold != null) return
        val c = e.clock.value
        val pos = enginePosition(e)
        lastPosition = pos
        val dur = c.durationMs.takeIf { it > 0 } ?: resolved?.durationMs?.toDouble() ?: 0.0
        val prev = _clock.value
        val next = ClockSnapshot(pos, dur, e.bufferedMs().toDouble(), c.rate, c.paused, c.buffering)
        val changed = abs(next.positionMs - prev.positionMs) >= 100 || next.durationMs != prev.durationMs || abs(next.bufferedMs - prev.bufferedMs) >= 500 ||
            next.paused != prev.paused || next.buffering != prev.buffering || next.rate != prev.rate
        if (changed) _clock.value = next


        if (_snap.value.buffering != c.buffering) set { it.copy(buffering = c.buffering) }
        watchStall(c.positionMs, c.paused || c.buffering || _snap.value.buffering)
        updateSkipAndNext(pos, dur)
        maybePreloadNext(pos, dur)
    }






    private fun maybePreloadNext(pos: Double, dur: Double) {
        val next = _snap.value.next ?: return
        if (next.id == nextPreloadFor || dur <= 0 || deps.onNavigate == null || autoNextCancelled || !deps.playback().autoPlayNext) return
        val credits = _snap.value.markers.credits?.startMs?.toDouble()?.takeIf { it > 0 && it < dur }
        if ((credits ?: dur) - pos > NEXT_EPISODE_PRELOAD_LEAD_MS) return
        releaseNextPreload()
        nextPreloadFor = next.id
        nextPreload = deps.preloadNext(next, engine?.id)
    }

    private fun releaseNextPreload() {
        val r = nextPreload
        nextPreload = null
        nextPreloadFor = null
        r?.invoke()
    }





    private fun watchStall(rawPositionMs: Double, idle: Boolean) {
        val t = watchdogNow()
        if (idle || swap != null) {
            stallAt = t
            return
        }
        if (abs(rawPositionMs - stallPos) >= 200) {
            stallPos = rawPositionMs
            stallAt = t
            if (_snap.value.stalled) set { it.copy(stalled = false) }
            return
        }
        if (t - stallAt >= deps.stallMs) {
            stallAt = t
            stallPos = rawPositionMs
            onStalled()
        }
    }

    private fun onStalled() {
        if (disposed || _snap.value.phase != PlayPhase.Ready) return
        val pos = positionMs()
        if (pos > 0) startMs = pos.toLong()
        set { it.copy(stalled = false) }
        val t = watchdogNow()
        if (healthyPlayStartedAt >= 0 && t - healthyPlayStartedAt >= 60_000) {
            stallStepReloaded = false
        }
        val curStep = EngineSelect.describeStep(chain[chainIndex])
        if (!stallStepReloaded) {
            stallStepReloaded = true
            healthyPlayStartedAt = -1.0
            deps.log("warn", "播放卡住（${(deps.stallMs / 1000.0).roundToLong()} 秒没有进度）：$curStep，自动重载")
            detachReporter(false)
            beginSwap(QUIET_SWITCH_LABEL, followPosition = false)
            go { runChain(chainIndex, "播放卡住：自动重载") }
            return
        }
        fallbackNow("播放卡住")
    }


    fun fallbackNow(reason: String) {
        if (disposed) return
        val next = EngineSelect.nextStep(chain, chainIndex, tried)
        if (next == null) {
            fail("播放卡住：所有播放方式已尝试", FailureStage.Engine, "stalled")
            return
        }
        val pos = positionMs()
        if (pos > 0) startMs = pos.toLong()
        set { it.copy(stalled = false) }
        stallStepReloaded = false
        healthyPlayStartedAt = -1.0
        val fromStep = EngineSelect.describeStep(chain[chainIndex])
        val toStep = EngineSelect.describeStep(chain[next])
        val cleanReason = ErrorState.redactMessage(reason)
        deps.log("warn", "播放卡住，换播放方式：$fromStep → $toStep")
        detachReporter(false)
        beginSwap(QUIET_SWITCH_LABEL, followPosition = false)
        go { runChain(next, cleanReason) }
    }

    private fun updateSkipAndNext(pos: Double, dur: Double) {
        val s = deps.playback()
        val cur = _snap.value
        val autoNextOn = s.autoPlayNext && cur.sleep?.choice != SleepChoice.EndOfItem
        val d = decideSkipAndNext(cur.markers, pos, dur, s.skipMarkers, skipped, cur.next != null, autoNextOn, autoNextCancelled)
        if (d.autoSkip != null) {
            skipped += d.autoSkip
            if (d.seekTo != null) {
                seekTo(d.seekTo.toDouble())
                return
            }
        }
        if (cur.skip?.kind != d.skip?.kind || cur.autoNext != d.autoNext) set { it.copy(skip = d.skip, autoNext = d.autoNext) }
    }



    private suspend fun loadEpisodes() {
        val it = item
        val seriesId = it?.seriesId
        if (episodesLoaded || it == null || it.type != "Episode" || seriesId.isNullOrEmpty()) return
        episodesLoaded = true
        try {
            val res = client.getEpisodes(seriesId)
            if (disposed || item?.id != it.id) return
            val episodes = res.filter { e -> e.locationType != "Virtual" }
            val i = episodes.indexOfFirst { e -> e.id == it.id }
            set { s -> s.copy(episodes = episodes, prev = if (i > 0) episodes[i - 1] else null, next = if (i >= 0) episodes.getOrNull(i + 1) else null) }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            episodesLoaded = false
        }
    }



    fun play() {
        handOff?.let { it.play(); return }

        if (handOffResolved != null) return
        go { playNow() }
    }

    private suspend fun playNow() {
        if (handingOff) return
        val sw = swap
        if (sw != null) {

            sw.wasPaused = false
            if (sw.held && !sw.engineReady) {
                set { it.copy(paused = false) }
                return
            }
        }
        if (_snap.value.phase == PlayPhase.Ended) seekTo(0.0)
        try {
            engine?.play()
            if (sw != null || _snap.value.autoplayBlocked) set { it.copy(paused = false, autoplayBlocked = false) }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {

        }
    }

    fun pause() {
        handOff?.let { it.pause(); return }
        val sw = swap
        if (sw != null) {
            sw.wasPaused = true
            set { it.copy(paused = true) }
            if (sw.held && !sw.engineReady) return
        }
        engine?.pause()
    }

    fun togglePlay() {
        autoAdvances = 0
        handOff?.let { t ->
            if (handOffClock()?.paused != false) t.play() else t.pause()
            return
        }
        val sw = swap
        if (sw != null) {
            if (sw.wasPaused) play() else pause()
            return
        }
        val c = engine?.clock?.value
        val ended = _snap.value.phase == PlayPhase.Ended
        if (c == null || c.paused || ended) {
            if (c != null && !c.paused && !ended) return
            play()
        } else {
            pause()
        }
    }

    fun seekTo(ms: Double) {
        handOff?.let { t ->
            val dur = _clock.value.durationMs.takeIf { it > 0 } ?: resolved?.durationMs?.toDouble() ?: 0.0
            val target = maxOf(0.0, if (dur > 0) minOf(ms, dur) else ms)
            t.seekTo(target)
            lastPosition = target
            _clock.value = _clock.value.copy(positionMs = target)
            return
        }
        val e = engine ?: return
        if (hold != null) return
        val dur = _clock.value.durationMs.takeIf { it > 0 } ?: resolved?.durationMs?.toDouble() ?: 0.0
        val target = maxOf(0.0, if (dur > 0) minOf(ms, dur) else ms)
        lastPosition = target
        loadFromMs = 0
        _clock.value = _clock.value.copy(positionMs = target)
        if (_snap.value.phase == PlayPhase.Ended) {
            set { it.copy(phase = PlayPhase.Ready) }
            startTick()
        }


        val dwell = dwellSeekMs
        dwellSeekMs = null
        if (dwell != null && !scrubbing && now() - scrubReleasedAt <= SCRUB_RELEASE_WINDOW_MS && abs(target - dwell) <= SCRUB_SAME_PLACE_MS) return
        go {
            try {
                e.seek(target.toLong())
            } catch (x: CancellationException) {
                throw x
            } catch (_: Exception) {
            }
        }
    }

    fun seekBy(deltaMs: Double) {
        autoAdvances = 0
        seekTo(positionMs() + deltaMs)
    }






    fun setScrubbing(on: Boolean) {
        if (disposed || on == scrubbing) return
        scrubbing = on
        scrubJob?.cancel()
        scrubJob = null
        if (on) {
            scrubFrom = positionMs()
            dwellSeekMs = null
        } else {
            scrubReleasedAt = now()
        }
        engine?.setScrubbing(on)
    }






    fun scrubTo(ms: Double) {
        val dwellMs = deps.scrubDwellMs()
        if (disposed || !scrubbing || dwellMs <= 0 || engine?.id != EngineId.Exoplayer) return
        scrubJob?.cancel()
        scrubJob = scope.launch {
            delay(dwellMs)
            val e = engine
            if (!scrubbing || disposed || e == null || hold != null) return@launch
            val dur = _clock.value.durationMs.takeIf { it > 0 } ?: resolved?.durationMs?.toDouble() ?: 0.0
            val target = maxOf(0.0, if (dur > 0) minOf(ms, dur) else ms)
            if (abs(target - (dwellSeekMs ?: scrubFrom)) < SCRUB_DWELL_MIN_MOVE_MS) return@launch
            dwellSeekMs = target
            try {
                e.seek(target.toLong())
            } catch (x: CancellationException) {
                throw x
            } catch (_: Exception) {
            }
        }
    }


    fun scrubCancel() {
        val moved = dwellSeekMs != null
        setScrubbing(false)
        dwellSeekMs = null
        if (moved) seekTo(scrubFrom)
    }

    fun setRate(rate: Double) {
        set { it.copy(rate = rate) }
        engine?.setRate(rate)
    }

    fun setVolume(v: Double) {
        val volume = v.coerceIn(0.0, 1.0)
        if (_snap.value.autoMuted) set { it.copy(autoMuted = false) }
        deps.prefs.set { it.copy(volume = volume, muted = volume == 0.0) }
        engine?.setVolume(volume)
        engine?.setMuted(volume == 0.0)
    }

    fun setMuted(muted: Boolean) {
        if (_snap.value.autoMuted) set { it.copy(autoMuted = false) }
        val restore = !muted && deps.prefs.value.volume == 0.0
        if (restore) deps.prefs.set { it.copy(volume = 0.5, muted = false) } else deps.prefs.set { it.copy(muted = muted) }
        engine?.setMuted(muted)
        if (restore) engine?.setVolume(0.5)
    }

    fun toggleMute() {

        if (userGesture()) {
            if (deps.prefs.value.muted) setMuted(false)
            return
        }
        setMuted(!deps.prefs.value.muted)
    }

    fun setSubtitleDelay(ms: Long) {
        set { it.copy(subtitleDelayMs = ms) }
        engine?.setSubtitleDelay(ms)
    }


    fun setAspect(mode: AspectMode) {
        deps.prefs.set { it.copy(aspect = mode) }
        engine?.setAspect(mode)
    }

    fun selectAudio(index: Int) {
        val r = resolved
        val e = engine
        if (r == null || e == null || index == _snap.value.audioIndex) return
        val id = Tracks.engineAudioId(r.mediaSource, index)
        val switchable = e.id != EngineId.Web || e.canSwitchAudio
        if (id != null && switchable && r.mode != PlaybackMode.Transcode) {
            e.selectAudio(id)
            audioIndex = index
            set { it.copy(audioIndex = index, audio = Tracks.audioOptions(r.mediaSource, index)) }
            return
        }

        reload(ReloadPatch(audio = Box(index)), "切换音轨")
    }


    private fun subtitleSelection(r: ResolvedPlayback): List<TrackOption> =
        Tracks.subtitleOptions(r.mediaSource, r, if (subtitleReq == -1) -1 else r.subtitleStreamIndex, engine?.tracks?.value?.subtitle.orEmpty())


    fun selectSubtitle(index: Int?) {
        val r = resolved
        val e = engine
        if (r == null || e == null) return
        val plan = Tracks.planSubtitleSwitch(r.mediaSource, r, e.id, index)
        if (!plan.reload) {
            e.selectSubtitle(plan.engineId)
            subtitleReq = index ?: -1
            set { it.copy(subtitleIndex = index, subtitles = Tracks.subtitleOptions(r.mediaSource, r, index ?: -1, e.tracks.value?.subtitle.orEmpty())) }
            return
        }
        reload(ReloadPatch(subtitle = Box(index ?: -1)), "切换字幕")
    }

    fun setSource(mediaSourceId: String) {
        if (mediaSourceId == _snap.value.sourceId) return
        reload(ReloadPatch(mediaSource = Box(mediaSourceId), audio = Box(null), subtitle = Box(null)), "切换版本")
    }
















    fun switchServer(newClient: PlayerClient, req: PlayRequest, why: String = "切换服务器") {
        if (disposed) return
        val pos = positionMs()
        val snapNow = _snap.value
        val before = Undo(
            mediaSourceId, audioIndex, subtitleReq, maxBitrateMbps,
            server = ServerUndo(client, itemId, item, snapNow, episodesLoaded),
        )
        cancelPrefetch()
        releaseNextPreload()
        dwellSeekMs = null
        itemId = req.itemId
        mediaSourceId = req.mediaSourceId
        audioIndex = req.audioIndex
        subtitleReq = req.subtitleIndex
        startMs = req.startMs ?: pos.toLong().coerceAtLeast(0L)
        skipped.clear()
        tried.clear()
        triedLabels.clear()
        failState = FailureState.NONE
        favSeq++
        set { it.copy(itemId = req.itemId, sourceId = req.mediaSourceId, favorite = null, favoriteBusy = false) }

        beginUserSwap(why)
        client = newClient
        swap?.let { if (it.undo == null || it.undo?.server == null) it.undo = before }
        go { openItem(swap != null) }
    }

    fun setMaxBitrate(mbps: Double) {
        if (mbps == maxBitrateMbps) return
        reload(ReloadPatch(maxBitrateMbps = mbps), "切换画质")
    }


    data class Box<T>(val value: T)


    data class ReloadPatch(
        val audio: Box<Int?>? = null,
        val subtitle: Box<Int?>? = null,
        val mediaSource: Box<String?>? = null,
        val maxBitrateMbps: Double? = null,
    )





    fun reload(patch: ReloadPatch, why: String) {
        if (disposed) return
        val pos = positionMs()
        val before = Undo(mediaSourceId, audioIndex, subtitleReq, maxBitrateMbps)
        patch.audio?.let { audioIndex = it.value }
        patch.subtitle?.let { subtitleReq = it.value }
        patch.mediaSource?.let { mediaSourceId = it.value }
        patch.maxBitrateMbps?.let { m ->
            maxBitrateMbps = m
            set { it.copy(maxBitrateMbps = m) }
        }
        startMs = pos.toLong()
        skipped.clear()
        tried.clear()
        triedLabels.clear()
        beginUserSwap(why)
        swap?.let { if (it.undo == null) it.undo = before }
        val from = chainIndex
        go { runChain(from, why) }
    }


    private fun beginUserSwap(why: String) {
        newTimeline("换源")
        if (engine != null && (_snap.value.phase == PlayPhase.Ready || swap != null)) beginSwap(why, followPosition = true)
        else set { it.copy(phase = PlayPhase.Loading, note = why) }
    }


    fun retry() {
        if (disposed) return
        manualAttempt()
        newTimeline("重试")
        tried.clear()
        triedLabels.clear()
        autoNextCancelled = false
        set { it.copy(error = null, failure = null, errorView = null) }
        chain = planFor(item)
        if (item == null) {

            set { it.copy(phase = PlayPhase.Preparing) }
            go { openItem(false) }
            return
        }
        go { runChain(0) }
    }

    fun skip() {
        val a = activeSkip(_snap.value.markers, positionMs().toLong(), leadMs = 0) ?: return
        val to = a.seekToMs
        if (to != null) seekTo(to.toDouble()) else if (_snap.value.next != null) playNext()
    }





    fun playNext(auto: Boolean = false) {
        if (handingOff) return
        if (_snap.value.next == null) return
        if (auto) {
            if (!mayAutoAdvance()) {
                autoNextCancelled = true
                set { it.copy(autoNext = AutoNextState.Idle) }
                return
            }
            autoAdvances++
        } else {
            autoAdvances = 0
        }
        _snap.value.next?.let { deps.onNavigate?.invoke(it) }
    }





    private fun mayAutoAdvance(): Boolean {
        if (_snap.value.sleep?.choice == SleepChoice.EndOfItem) return false
        val n = deps.playback().stillWatchingAfter
        if (n > 0 && autoAdvances >= n) {
            if (!_snap.value.stillWatching) set { it.copy(stillWatching = true) }
            return false
        }
        return true
    }


    fun answerStillWatching(keepWatching: Boolean) {
        autoAdvances = 0
        set { it.copy(stillWatching = false) }
        if (!keepWatching) {
            pause()
            return
        }
        autoNextCancelled = false
        if (_snap.value.phase == PlayPhase.Ended && _snap.value.next != null) playNext()
    }


    fun noteUserActivity() {
        autoAdvances = 0
    }


    fun setSleepTimer(choice: SleepChoice) {
        sleepJob?.cancel()
        sleepJob = null
        when (choice) {
            SleepChoice.Off -> set { it.copy(sleep = null) }
            SleepChoice.EndOfItem -> set { it.copy(sleep = SleepState(choice, null)) }
            is SleepChoice.Minutes -> {
                val ms = choice.minutes * 60_000L
                set { it.copy(sleep = SleepState(choice, now() + ms)) }
                sleepJob = deps.scope.launch {
                    delay(ms)
                    sleepFire()
                }
            }
        }
    }


    fun sleepLeftMs(): Double? = _snap.value.sleep?.deadlineMs?.let { (it - now()).coerceAtLeast(0.0) }

    private fun sleepFire() {
        sleepJob = null
        if (disposed) return
        set { it.copy(sleep = null) }
        pause()
        deps.notify(Notice(NoticeTone.Info, "定时关闭", "已暂停"))
    }

    fun playPrev() {
        if (handingOff) return
        autoAdvances = 0
        _snap.value.prev?.let { deps.onNavigate?.invoke(it) }
    }

    fun cancelAutoNext() {
        autoNextCancelled = true
        set { it.copy(autoNext = AutoNextState.Idle) }
    }







    fun toggleFavorite() {
        val s = _snap.value
        val it = item ?: return
        if (it.id != itemId) return
        val cur = s.favorite ?: return
        val want = !cur
        val seq = ++favSeq
        set { x -> x.copy(favorite = want, favoriteBusy = true) }
        go {
            try {
                val d = client.setFavorite(it.id, want)
                if (seq == favSeq && itemId == it.id) set { x -> x.copy(favorite = d.isFavorite ?: want, favoriteBusy = false) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (seq == favSeq && itemId == it.id) set { x -> x.copy(favorite = cur, favoriteBusy = false) }
                notify(Notice(NoticeTone.Danger, if (want) "收藏失败" else "取消收藏失败", describe(e)))
            }
        }
    }

    suspend fun debug(): PlayerDebug {
        val s = accel
        val proxy = if (s != null) runCatching { deps.rewriter.stats(s.id) }.getOrNull() else null
        val e = engine
        val stats = e?.let { runCatching { it.stats() }.getOrNull() }
        return PlayerDebug(e?.debugInfo(), proxy, stats, netRoute)
    }




    fun dispose() {
        if (disposed) return
        val pos = positionMs()
        val failed = _snap.value.phase == PlayPhase.Error
        disposed = true
        cancelPrefetch()
        releaseNextPreload()
        onlineMarkersJob?.cancel()
        sleepJob?.cancel()
        scrubJob?.cancel()
        timeline = null
        stopTick()
        veil.drop()
        video.dispose()
        val sw = swap
        swap = null
        hold = null
        engineJobs.forEach { it.cancel() }
        engineJobs = emptyList()
        val e = engine
        _engine.value = null
        val r = reporter
        reporter = null
        val res = resolved
        resolved = null
        val acc = accel
        accel = null
        val rewriter = deps.rewriter
        val cur = client
        val oldVia = sw?.oldClient ?: cur

        val ho = handOffReporter
        val hoResolved = handOffResolved.takeIf { ho == null }
        val hoVia = handOffVia ?: cur
        handOff = null
        handOffReporter = null
        handOffResolved = null
        handOffVia = null
        deps.appScope.launch {
            withContext(NonCancellable) {
                runCatching { e?.destroy() }
                runCatching { r?.stop(failed, pos.toLong()) }
                if (acc != null) runCatching { rewriter.close(acc.id) }
                sw?.oldAccel?.let { a -> runCatching { rewriter.close(a.id) } }
                runCatching { ho?.stop(false, pos.toLong()) }
                val hps = hoResolved?.playSessionId
                if (hoResolved != null && hoResolved.mode != PlaybackMode.Direct && !hps.isNullOrEmpty()) runCatching { hoVia.stopTranscoding(hps) }
                val ps = res?.playSessionId
                if (res != null && res.mode != PlaybackMode.Direct && !ps.isNullOrEmpty()) runCatching { cur.stopTranscoding(ps) }
                val old = sw?.oldResolved
                val ops = old?.playSessionId
                if (old != null && old !== res && old.mode != PlaybackMode.Direct && !ops.isNullOrEmpty()) runCatching { oldVia.stopTranscoding(ops) }
            }
        }
    }

    companion object {

        const val NO_ENGINE_MESSAGE = "这台设备上没有可用的播放内核"





        const val LOAD_TIMEOUT_MS = 55_000L


        const val SCRUB_DWELL_MIN_MOVE_MS = 2_000.0


        const val SCRUB_SAME_PLACE_MS = 1_500.0


        const val SCRUB_RELEASE_WINDOW_MS = 1_000.0
        const val RESUME_END_GUARD_MS = 5_000L


        const val HAND_BACK_CLOCK_WAIT_MS = 1_500L
        private val CANCELLED = Outcome(false, terminal = "已取消")

        const val STARTUP_FRAME_WAIT_MS = 15_000L


        const val FAST_ANSWER_WAIT_MS = 8_000L





        const val STRM_SERVER_WAIT_MS = 5_000L


        const val EARLY_END_MARGIN_MS = 15_000.0





        const val QUIET_SWITCH_LABEL = "正在加载"
        private val MODE_LABEL = mapOf(PlaybackMode.Direct to "直连", PlaybackMode.Remux to "直通", PlaybackMode.Transcode to "转码")

        fun describe(e: Throwable): String = e.message?.takeIf { it.isNotEmpty() } ?: e::class.simpleName ?: "未知错误"

        private val AUTOPLAY = Regex("user (gesture|interaction)|autoplay|interact with the document", RegexOption.IGNORE_CASE)


        fun isAutoplayBlocked(e: Throwable): Boolean = nativeErrorCode(e) == "autoplay_blocked" || AUTOPLAY.containsMatchIn(e.message ?: "")
    }
}


data class SkipDecision(

    val autoSkip: SkipKind?,

    val seekTo: Long?,
    val skip: SkipButtonInfo?,
    val autoNext: AutoNextState,
)

fun decideSkipAndNext(
    markers: SkipMarkers,
    posMs: Double,
    durMs: Double,
    pref: SkipMarkersPref,
    skipped: Set<SkipKind>,
    hasNext: Boolean,
    autoPlayNext: Boolean,
    autoNextCancelled: Boolean,
): SkipDecision {
    val a = if (pref == SkipMarkersPref.Off) null else activeSkip(markers, posMs.toLong(), leadMs = 0)
    if (a != null && pref == SkipMarkersPref.Auto && a.kind !in skipped && a.seekToMs != null) {
        return SkipDecision(a.kind, a.seekToMs, null, AutoNextState.Idle)
    }
    val auto = if (a != null && pref == SkipMarkersPref.Auto && a.kind !in skipped) a.kind else null

    val toEnd = a != null && (a.kind == SkipKind.Credits || a.kind == SkipKind.Preview) && a.seekToMs == null
    val skip = if (a != null && !(toEnd && !hasNext)) SkipButtonInfo(a.kind, skipLabel(a.kind)) else null
    var autoNext = AutoNextState.Idle
    if (hasNext && autoPlayNext && !autoNextCancelled && durMs > 30_000) {
        val credits = markers.credits
        val preview = markers.preview
        val remaining = durMs - posMs
        val inCredits = (credits != null && posMs >= credits.startMs) || (preview != null && posMs >= preview.startMs)
        if (inCredits || remaining <= 20_000) autoNext = if (remaining <= 10_000) AutoNextState.Counting else AutoNextState.Card
    }
    return SkipDecision(auto, null, skip, autoNext)
}
