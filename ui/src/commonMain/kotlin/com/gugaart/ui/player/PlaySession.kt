package com.gugaart.ui.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import com.gugugaga.app.danmakuUserAgent
import com.gugugaga.app.AppGraph
import com.gugugaga.app.nav.Route
import com.gugugaga.app.net.detectSystemProxy
import com.gugugaga.app.player.EmbyPlayerClient
import com.gugugaga.app.player.Notice
import com.gugugaga.app.player.PlayController
import com.gugugaga.app.player.PlayRequest
import com.gugugaga.app.player.PlayerClient
import com.gugugaga.app.player.PlayerDanmaku
import com.gugugaga.app.player.PlayerDeps
import com.gugugaga.app.player.PlayerEvent
import com.gugugaga.app.player.PlayerPlatform
import com.gugugaga.app.player.PlayerPrefsStore
import com.gugugaga.app.player.StrmSettings
import com.gugugaga.app.session.AppSession
import com.gugugaga.app.settings.playbackPrefs
import com.gugugaga.app.settings.PerfPref
import com.gugugaga.app.settings.uiSettings
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.danmaku.heat.HeatFilter
import com.gugugaga.danmaku.match.embyLocalKey
import com.gugugaga.danmaku.render.Tier
import com.gugugaga.danmaku.settings.parseDanmakuPrefsFromBlob
import com.gugugaga.danmaku.ui.rememberDanmakuHeat
import com.gugugaga.ds.theme.GuguTheme
import com.gugugaga.ds.theme.UiMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext












@Stable
class PlaySession internal constructor(
    val controller: PlayController,
    val platform: PlayerPlatform,
    val prefs: PlayerPrefsStore,

    val exit: () -> Unit,

    val homeClient: PlayerClient = controller.currentClient,

    val homeItemId: String = controller.currentItemId,

    first: PlayRequest? = null,
) {

    private val remotes = HashMap<PlayerClient, RemoteSource>()

    internal fun register(client: PlayerClient, source: RemoteSource) {
        remotes[client] = source
    }





    val remote: RemoteSource? get() = remotes[controller.currentClient]


    var notice: Notice? by mutableStateOf(null)
        internal set


    var noticeSeq: Int by mutableIntStateOf(0)
        private set


    var noticeShowing: Boolean by mutableStateOf(false)
        internal set


    var sleepEnded: Boolean by mutableStateOf(false)
        private set

    fun clearSleepEnded() {
        sleepEnded = false

        if (sleepTimerLine(notice) == SLEEP_ENDED_LINE) {
            notice = null
            flashedSeq = noticeSeq
        }
    }


    internal var flashedSeq: Int = 0


    fun post(n: Notice) {
        notice = n
        noticeSeq++
        if (sleepTimerLine(n) == SLEEP_ENDED_LINE) sleepEnded = true

        if (sleepTimerLine(n) != null) {
            wantPlay = null
            onward = false
            if (between) halted = true
        }
    }


    var flashText: String? = null
        private set


    fun flash(text: String) {
        flashText = text
        post(Notice(com.gugugaga.app.player.NoticeTone.Info, text))
    }


    private class WantPlay(val itemId: String) {
        var stopped = false
        var resumed = false
    }


    private var wantPlay: WantPlay? = null





    var onward: Boolean by mutableStateOf(false)
        private set





    private val between: Boolean
        get() = controller.value.let { it.phase == com.gugugaga.app.player.PlayPhase.Ended && it.switching != null } && !controller.handingOff


    var halted: Boolean by mutableStateOf(false)
        private set


    val haltedNow: kotlinx.coroutines.flow.Flow<Boolean> = androidx.compose.runtime.snapshotFlow { halted }


    fun showsPaused(paused: Boolean): Boolean = if (between) halted else paused


    fun next() {
        halted = false
        if (controller.value.next != null) controller.playNext() else queueGo(1)
    }

    fun prev() {
        halted = false
        if (controller.value.prev != null) controller.playPrev() else queueGo(-1)
    }


    var queueLine: QueueLine? = null


    fun withQueue(s: com.gugugaga.app.player.PlayerSnapshot): com.gugugaga.app.player.PlayerSnapshot = queueLine?.fill(s) ?: s

    private fun queueGo(delta: Int) {
        val line = queueLine ?: return
        val item = line.neighbour(controller.value.itemId, delta) ?: return
        line.runs = 0
        line.jump(item)
    }


    val rollingOn: Boolean get() = !controller.handingOff && queueLine?.rollsOn(controller.value, sleepEnded) == true


    internal suspend fun followQueue() {
        controller.snapshot.collect { s ->
            val line = queueLine ?: return@collect
            if (s.phase == com.gugugaga.app.player.PlayPhase.Ready) line.rolledFrom = null
            if (line.rolledFrom == s.itemId || controller.handingOff || !line.rollsOn(s, sleepEnded)) return@collect
            val item = line.neighbour(s.itemId, 1) ?: return@collect
            line.rolledFrom = s.itemId
            line.runs++
            line.jump(item)
        }
    }


    var asked: PlayRequest? by mutableStateOf(first)
        private set







    internal fun changeItem(req: PlayRequest) {
        val before = controller.value
        val stopped = before.phase != com.gugugaga.app.player.PlayPhase.Ended && (before.paused || controller.engineFlow.value?.clock?.value?.paused == true)
        settleShape(req.itemId, seriesOf)
        controller.changeItem(req)
        val now = controller.value
        if (now.itemId == before.itemId) return
        asked = req
        owedSubtitle = null
        wantPlay = if (stopped && now.switching != null) WantPlay(req.itemId) else null
        onward = now.switching != null && (stopped || before.phase == com.gugugaga.app.player.PlayPhase.Ended)

        val stop = halted && now.switching != null
        halted = false
        if (stop) pause()

        noticeSeq++
        flashedSeq = noticeSeq
    }






    internal suspend fun followWantPlay() {
        controller.snapshot.collect { s ->
            if (s.switching == null) onward = false
            if (!between) halted = false
            val want = wantPlay ?: return@collect
            if (s.paused) want.stopped = true else if (want.stopped) want.resumed = true
            when {
                s.itemId != want.itemId || s.phase == com.gugugaga.app.player.PlayPhase.Error -> wantPlay = null
                want.resumed && s.paused -> wantPlay = null
                s.holding -> {
                    wantPlay = null
                    controller.play()
                }
                s.switching == null && s.phase == com.gugugaga.app.player.PlayPhase.Ready -> {
                    wantPlay = null
                    if (s.paused) controller.play()
                }
            }
        }
    }


    private var moved: String? = null
    private var seenAt: Pair<String, Double>? = null

    internal suspend fun followMoved() {
        controller.clock.collect {
            val s = controller.value
            if (s.phase != com.gugugaga.app.player.PlayPhase.Ready || s.switching != null || s.holding) return@collect
            val at = controller.engineFlow.value?.clock?.value?.positionMs ?: return@collect
            val last = seenAt
            if (last == null || last.first != s.itemId) seenAt = s.itemId to at else if (at != last.second) moved = s.itemId
        }
    }


    private val unplayed: Boolean
        get() = controller.value.itemId.let { id -> moved.let { it != null && it != id } && asked?.itemId == id }


    fun positionMs(): Long = if (unplayed) 0L else again?.startMs ?: controller.positionMs().toLong()


    private var again: PlayRequest? = null


    var reopening: Boolean by mutableStateOf(false)
        private set


    internal val comfort = Comfort()


    fun togglePlay() {
        if (reopen(0L)) return
        onward = false
        if (between) {
            halted = !halted
            return
        }
        controller.togglePlay()
    }


    fun play() {
        if (reopen(0L)) return
        onward = false
        if (between) {
            halted = false
            return
        }
        controller.play()
    }


    fun pause() {
        onward = false
        wantPlay = null
        if (between) halted = true
        controller.pause()
    }


    val asking: Boolean get() = parked && controller.value.let { it.stillWatching && it.next != null }


    fun carryOn() {
        if (asking) controller.answerStillWatching(true) else play()
    }


    private var away = false





    fun left() {
        if (AudioOnly.on || com.gugaart.ui.cast.Cast.active != null) return
        away = true
        if (controller.value.switching != null) pause()
    }


    fun back() {
        away = false
    }

    internal suspend fun followAway() {
        controller.snapshot.collect { s ->
            if (away && !s.paused && s.switching == null && s.phase == com.gugugaga.app.player.PlayPhase.Ready) controller.pause()
        }
    }


    fun seekTo(ms: Double) {
        goal = null
        if (!reopen(ms.toLong())) controller.seekTo(ms)
    }


    private var goal: ChapterGoal? by mutableStateOf(null)


    fun seekToChapter(startMs: Long) {
        val moves = !controller.isHolding
        seekTo(startMs.toDouble())
        if (moves) goal = ChapterGoal(controller.value.itemId, startMs.toDouble())
    }


    fun chapterMs(ms: Double): Double = goal?.takeIf { it.itemId == controller.value.itemId }?.at(ms) ?: ms


    internal suspend fun followGoal() {
        controller.clock.collect { c -> goal?.let { if (it.itemId != controller.value.itemId || !it.holds(c.positionMs)) goal = null } }
    }


    fun seekBy(deltaMs: Double) {
        if (parked && deltaMs >= 0) return
        goal = null
        if (!reopen((controller.positionMs() + deltaMs).toLong())) controller.seekBy(deltaMs)
    }


    fun skip() {
        goal = null
        controller.skip()
    }


    private val parked: Boolean
        get() = controller.value.let { it.phase == com.gugugaga.app.player.PlayPhase.Ended && it.switching == null } && !controller.handingOff






    private fun reopen(ms: Long): Boolean {
        if (reopening) return true
        if (!parked) return false
        val req = replayRequest(controller.value, ms, controller.clock.value.durationMs.toLong())
        reopening = true
        again = req
        asked = req
        owedSubtitle = owedAfter(req)
        controller.switchServer(controller.currentClient, req, why = "重新播放")
        onward = controller.value.switching != null
        return true
    }


    internal suspend fun followReopen() {
        controller.snapshot.collectLatest { s ->
            val req = again ?: return@collectLatest giveSubtitle(s)
            when {
                s.itemId != req.itemId -> settleReopen()
                s.phase == com.gugugaga.app.player.PlayPhase.Error -> reopening = false

                s.phase == com.gugugaga.app.player.PlayPhase.Ended && s.switching == null -> settleReopen()
                s.phase == com.gugugaga.app.player.PlayPhase.Ready && s.switching == null -> {
                    controller.engineFlow.value?.whenFirstFrame(REOPEN_PICTURE_MS)
                    settleReopen()
                    giveSubtitle(s)
                }
            }
        }
    }





    private var owedSubtitle: OwedSubtitle? = null

    private fun owedAfter(req: PlayRequest): OwedSubtitle? {
        val n = req.subtitleIndex?.takeIf { it >= 0 && controller.value.resolved?.mediaSource.hasNoSubtitleTable } ?: return null
        val track = controller.engineFlow.value?.tracks?.value?.subtitle?.filter { !it.external }?.getOrNull(n)
        return OwedSubtitle(req.itemId, n, track?.lang, track?.label)
    }

    private suspend fun giveSubtitle(s: com.gugugaga.app.player.PlayerSnapshot) {
        val want = owedSubtitle ?: return
        if (s.itemId != want.itemId) {
            owedSubtitle = null
            return
        }
        if (s.phase != com.gugugaga.app.player.PlayPhase.Ready || s.switching != null) return
        val source = s.resolved?.mediaSource
        val index = if (source.hasNoSubtitleTable) {
            val engine = controller.engineFlow.value ?: return
            engine.tracks.mapNotNull { t -> t?.subtitle?.filter { !it.external }?.let(want::among) }.first()
        } else {

            source?.mediaStreams.orEmpty().filter { it.type == "Subtitle" && it.isExternal != true }.getOrNull(want.ordinal)?.index
        }

        if (owedSubtitle !== want) return
        owedSubtitle = null
        if (index != null) controller.selectSubtitle(index)
    }

    private fun settleReopen() {
        again = null
        reopening = false
    }





    fun retry() {
        val req = asked

        val failed = again.takeIf { controller.value.phase == com.gugugaga.app.player.PlayPhase.Error }
        if (failed != null) return controller.switchServer(controller.currentClient, failed, why = "重试")
        if (req == null || !unplayed || controller.value.phase != com.gugugaga.app.player.PlayPhase.Error) return controller.retry()
        controller.switchServer(controller.currentClient, req.copy(startMs = req.startMs ?: -1L), why = "重试")
    }


    internal var seriesOf: (String) -> String? = { null }


    internal var ahead: com.gugaart.ui.subtitle.SubtitleAhead? = null


    var subtitleWhy: String? by mutableStateOf(null)
        internal set


    private val userChosenSources = HashSet<String>()

    internal fun markSubtitleChosen(itemId: String, sourceId: String?) {
        if (sourceId != null) userChosenSources += "$itemId|$sourceId"
    }

    internal fun hasUserChosenSubtitle(itemId: String, sourceId: String?): Boolean =
        sourceId != null && "$itemId|$sourceId" in userChosenSources


    internal var onSubtitleChosen: ((Int?) -> Unit)? = null


    internal var onSubtitleAdded: (() -> Unit)? = null


    fun chooseSubtitle(index: Int?) {
        val snap = controller.value
        owedSubtitle = null
        comfort.replay = null
        markSubtitleChosen(snap.itemId, snap.resolved?.mediaSource?.id)
        controller.selectSubtitle(index)
        subtitleWhy = "手动"
        onSubtitleChosen?.invoke(index)

        if (index != null && index == secondSubtitleIndex) secondSubtitleIndex = null
    }


    var secondSubtitleIndex: Int? by mutableStateOf(null)
        internal set


    internal var secondChosenFor: String? = null


    internal var onSecondSubtitleChosen: ((Int?) -> Unit)? = null


    fun chooseSecondSubtitle(index: Int?) {
        val s = controller.value
        secondChosenFor = s.itemId + "|" + s.resolved?.mediaSource?.id
        secondSubtitleIndex = index
        onSecondSubtitleChosen?.invoke(index)
    }


    internal var timing: SubtitleTimingSync? = null


    fun setSubtitleTiming(ms: Long) {
        val v = ms.coerceIn(-SUBTITLE_TIMING_LIMIT_MS, SUBTITLE_TIMING_LIMIT_MS)
        controller.setSubtitleDelay(v)
        val s = controller.value
        timing?.remember(s.itemId, s.sourceId, s.subtitleIndex, v)
    }


    fun stepSubtitleTiming(deltaMs: Long) = setSubtitleTiming(subtitleTimingNext(controller.value.subtitleDelayMs, deltaMs))
}


internal class OwedSubtitle(val itemId: String, val ordinal: Int, val lang: String?, val label: String?) {

    fun among(tracks: List<com.gugugaga.app.player.PlayerTrack>): Int? {
        fun same(t: com.gugugaga.app.player.PlayerTrack) = t.lang == lang && t.label == label
        if (tracks.getOrNull(ordinal)?.let { label == null || same(it) } == true) return ordinal
        return tracks.indexOfFirst(::same).takeIf { it >= 0 }
    }
}


private val com.gugugaga.core.MediaSourceInfo?.hasNoSubtitleTable: Boolean get() = this?.mediaStreams.orEmpty().none { it.type == "Subtitle" }





fun showsPaused(snap: com.gugugaga.app.player.PlayerSnapshot, clock: com.gugugaga.app.player.ClockSnapshot): Boolean =
    clock.paused || snap.phase == com.gugugaga.app.player.PlayPhase.Ended && snap.switching == null


private const val REOPEN_PICTURE_MS = 10_000L


private const val REOPEN_TAIL_MS = 5_100L


internal fun replayRequest(s: com.gugugaga.app.player.PlayerSnapshot, ms: Long, durationMs: Long): PlayRequest = PlayRequest(
    s.itemId, s.sourceId?.takeIf { it.isNotEmpty() }, ms.coerceAtMost(durationMs - REOPEN_TAIL_MS).coerceAtLeast(0L), s.audioIndex, s.subtitleIndex ?: -1,
)





val LocalPlayerClientOverride = staticCompositionLocalOf<((AppSession) -> PlayerClient)?> { null }





val LocalDanmakuSlotOverride = staticCompositionLocalOf<(@Composable (com.gugugaga.app.player.DanmakuHost, androidx.compose.ui.Modifier) -> Unit)?> { null }





val LocalPlaySessionSink = staticCompositionLocalOf<((PlaySession) -> Unit)?> { null }


val LocalPlayerDanmakuSink = staticCompositionLocalOf<((com.gugugaga.app.player.PlayerDanmaku) -> Unit)?> { null }






@Composable
fun rememberPlaySession(route: Route.Play): PlaySession? {
    val g = LocalGraph.current
    val platform = g.deps.player ?: return null
    val session by g.session.session.collectAsState()

    val tvboxRoute = com.gugaart.ui.tvbox.TvBoxRef.isTvBox(route.id)
    val s = session
    if (s == null && !tvboxRoute) return null
    val scope = rememberCoroutineScope()
    val prefs = remember { PlayerPrefsStore(g.deps.local) }
    val clientOverride = LocalPlayerClientOverride.current

    val restartTick = PlayerRestart.tick
    val play = remember(s?.client, restartTick) {
        var holder: PlaySession? = null
        val restart = if (restartTick > 0) PlayerRestart.take() else null


        var inUse: PlayerClient? = null

        val ahead = if (clientOverride != null || com.gugaart.ui.subtitle.SubtitleAhead.off) null else com.gugaart.ui.subtitle.SubtitleAhead(scope) { id ->

            if (com.gugaart.ui.tvbox.TvBoxRef.isTvBox(id) && PrivatePlay.covers(id) || !com.gugaart.ui.tvbox.TvBoxRef.isTvBox(id) && (holder?.remote?.client ?: s?.client)?.let { com.gugaart.ui.data.Privacy.settledSecret(it, id) } == true) null
            else inUse?.let { c -> com.gugaart.ui.subtitle.findAhead(g, holder?.controller?.currentClient ?: c, holder?.remote?.client ?: s?.client, id) }
        }
        val android = platform.platformFacts().kind.let { it == com.gugugaga.app.player.PlatformKind.Android || it == com.gugugaga.app.player.PlatformKind.AndroidTv }
        val emby: PlayerClient = if (s == null) com.gugaart.ui.tvbox.TvBoxPlayerClient(anyAddress = android) else clientOverride?.invoke(s) ?: JellyfinPlayerClient(EmbyPlayerClient(s.client), s.client)
        val home: PlayerClient = if (s == null) emby else com.gugaart.ui.subtitle.SubtitleAwareClient(


            QueueClient(HandMarksClient(if (com.gugaart.ui.download.Downloads.available) com.gugaart.ui.download.DownloadedPlayerClient(emby, s.serverId, s.userId) else emby, s.serverId)) { com.gugaart.ui.data.PlayQueues.active(g) },
            ahead, SUBTITLE_WAIT_MS,
        )


        val handoff = RemotePlay.take(route.id) ?: com.gugaart.ui.data.RemoteRef.parse(route.id)?.let { ref ->
            RemoteHandoff(route.id, ref.serverId, com.gugaart.ui.data.RemoteBrowse.nameOf(ref.serverId), ref.itemId, route.mediaSourceId, route.startMs)
        }
        val remoteClient = handoff?.let { com.gugaart.ui.data.OtherServers.poolFor(g).clientNow(it.serverId) }
        val remote = if (handoff != null && remoteClient != null) RemoteSource(handoff.serverId, handoff.serverName, handoff.itemId, route.id, remoteClient) else null
        val remotePlayer = remote?.let { RemotePlay.playerClientOf(it.client, it.serverId) }

        val tvbox = if (com.gugaart.tvbox.TvBoxFeature.enabled && tvboxRoute) {
            com.gugaart.ui.tvbox.TvBoxHub.bind(g)
            com.gugaart.ui.tvbox.TvBoxHistory.playerOpened()
            com.gugaart.ui.subtitle.SubtitleAwareClient(HandMarksClient(com.gugaart.ui.tvbox.TvBoxPlayerClient(anyAddress = android), null), ahead, TVBOX_SUBTITLE_WAIT_MS)
        } else null
        inUse = tvbox ?: remotePlayer ?: home
        val filmItem = if (remote != null) route.id else restart?.itemId ?: route.id
        val filmEngine = EngineMemory(g.deps.local).get(filmItem, g.queries.cachedItem(filmItem)?.seriesId)
        val first = restart ?: (if (remote != null && handoff != null) PlayRequest(remote.itemId, handoff.mediaSourceId, handoff.startMs) else null)
            ?: PlayRequest(route.id, route.mediaSourceId, route.startMs, route.audio, route.subtitle)
        val controller = PlayController(
            PlayerDeps(
                client = inUse,
                platform = platform,
                playback = { playbackFor(g.settings.value, filmEngine) },
                strm = { StrmSettings.of(g.settings.value) },
                prefs = prefs,
                scope = scope,
                appScope = g.scope,
                notify = { n -> holder?.post(n) },

                systemProxy = { withContext(Dispatchers.Default) { detectSystemProxy() } },
                resolveRedirect = { u, h, p -> g.strmRedirects.resolve(u, h, p) },

                rewriter = platform.urlRewriter.takeIf { it.active } ?: com.gugugaga.app.accel.AcceleratorUrlRewriter(g.accelerator, g.log),

                onNavigate = { item ->
                    g.queue.nowPlaying(item.id)
                    g.nav.replace(Route.Play(com.gugaart.ui.data.RemoteBrowse.wrap(g.nav, item.id)))


                    if (AudioOnly.on) holder?.changeItem(PlayRequest(item.id))
                },
                onStartup = { r ->
                    g.startupLog.add(r)
                    g.log.add("perf", r.line())
                    g.log.add("perf", r.timingLine())
                },

                cachedItem = { id -> if (holder?.remote != null) null else g.queries.cachedItem(id) },
                parallelStart = g.playerParallelStart,

                prefetchedPlayback = { o, caps ->
                    if (s == null || tvbox != null) null
                    else if (com.gugaart.ui.download.Downloads.playable(s.serverId, s.userId, o.itemId) != null) null
                    else g.playbackPrefetch.consume("${s.serverId}|${s.userId}", o, caps)?.let(s.client::jellyfinPlayable)?.let { r -> (home as? com.gugaart.ui.subtitle.SubtitleAwareClient)?.withAhead(r, o.itemId) ?: r }
                },
                log = { level, message -> g.log.add(level, message) },
                scrubDwellMs = { g.scrubDwellMs },


                onlineMarkers = if (tvbox != null) null else com.gugaart.ui.servers.onlineMarkers({ holder?.controller?.currentItemId }, { holder?.remote?.client ?: s?.client }) { q, ms ->
                    if (holder?.controller?.let { PrivatePlay.settled(it.currentItemId) } == true) com.gugugaga.core.OnlineSegments() else com.gugugaga.app.player.OnlineMarkersSource.fetch(q, ms)
                },
            ),
            first,
        )
        var session: PlaySession? = null

        val jump: (com.gugugaga.core.BaseItemDto) -> Unit = { item ->
            g.queue.nowPlaying(item.id)
            g.nav.replace(Route.Play(com.gugaart.ui.data.RemoteBrowse.wrap(g.nav, item.id)))
            if (AudioOnly.on) holder?.changeItem(PlayRequest(item.id))
        }
        PlaySession(controller, platform, prefs, exit = {


            val onRemote = session?.remote != null
            val t = playerBackTarget(g.nav.routes(), if (onRemote) null else controller.value.item, if (onRemote) route.id else controller.currentItemId)
            if (t != null) g.nav.replace(t) else if (!g.nav.pop()) g.nav.replace(Route.Item(if (onRemote) route.id else controller.currentItemId))
        }, homeClient = home, homeItemId = route.id, first = first).also {
            session = it
            it.ahead = ahead
            if (tvbox == null) it.queueLine = QueueLine(
                { com.gugaart.ui.data.PlayQueues.active(g) }, jump,
                { playbackFor(g.settings.value, filmEngine).autoPlayNext }, { playbackFor(g.settings.value, filmEngine).stillWatchingAfter },
            )
            if (remote != null && remotePlayer != null) it.register(remotePlayer, remote)
            holder = it
            it.seriesOf = { id -> g.queries.cachedItem(id)?.seriesId }

            if (restart == null) shapeForNext(prefs.state.value.aspect, same = false).let { shape -> if (shape != prefs.state.value.aspect) controller.setAspect(shape) }
            controller.start()
        }
    }

    val chrome = com.gugaart.ui.screens.LocalChrome.current
    LaunchedEffect(play) {

        var wasEnded = false
        play.controller.snapshot.collect { snap ->
            if (chrome.resumeHidden.containsKey(snap.itemId)) chrome.resumeHidden.remove(snap.itemId)
            val ended = snap.phase == com.gugugaga.app.player.PlayPhase.Ended
            if (wasEnded && !ended) play.clearSleepEnded()
            wasEnded = ended
        }
    }
    LaunchedEffect(play) { play.followWantPlay() }
    LaunchedEffect(play) { play.followMoved() }
    LaunchedEffect(play) { play.followGoal() }
    LaunchedEffect(play) { play.followReopen() }
    LaunchedEffect(play) { play.followQueue() }
    LaunchedEffect(play) { play.followAway() }
    LaunchedEffect(play) { play.followShape() }
    DisposableEffect(play) {
        onDispose {

            com.gugaart.ui.cast.Cast.stop(g.scope, play, resume = false)
            play.controller.dispose()
        }
    }


    if (clientOverride == null) LaunchedEffect(play) {
        com.gugaart.ui.trakt.TraktService.bind(g)
        com.gugaart.ui.trakt.TraktService.follow(play.controller) { id, item ->

            if (com.gugaart.ui.tvbox.TvBoxRef.parse(id) != null) com.gugaart.ui.trakt.tvboxScrobbleTarget(com.gugaart.ui.tvbox.tvboxIdentified(id, item)).takeUnless { PrivatePlay.covers(id) }

            else (play.remote?.client ?: s?.client)?.takeUnless { com.gugaart.ui.data.Privacy.settledSecret(it, id) }?.let { com.gugaart.ui.trakt.resolveScrobbleTarget(it, id, item) }
        }
    }

    val gugaPrefs = rememberUpdatedState(com.gugaart.ui.mascot.LocalGugaPrefs.current)
    val memory = remember { SubtitleMemory(g.deps.local) }
    val explicit = rememberUpdatedState(route.subtitle != null)
    val backStep = gugaPrefs.value.backStepSec
    SideEffect { BackStep.sec = backStep }
    LaunchedEffect(play) { play.followPauseBack({ gugaPrefs.value.pauseBackSec }) }
    LaunchedEffect(play) { play.followReplay() }
    LaunchedEffect(play) {
        fun tracksOf(snap: com.gugugaga.app.player.PlayerSnapshot): List<SubTrack> {
            val emby = snap.resolved?.mediaSource?.mediaStreams.orEmpty().filter { it.type == "Subtitle" }
            if (emby.isNotEmpty()) {
                return emby.map { SubTrack(it.index, it.language, it.title ?: it.displayTitle, it.isExternal == true, it.isDefault == true) }
            }

            return knownTracks(play.controller.engineFlow.value?.tracks?.value)?.subtitle.orEmpty().filter { !it.external }
                .mapIndexed { i, t -> SubTrack(i, t.lang, t.label, false, t.isDefault) }
        }
        fun keyOf(snap: com.gugugaga.app.player.PlayerSnapshot): String = snap.item?.seriesId ?: snap.itemId
        play.onSubtitleAdded = { memory.forgetOff(keyOf(play.controller.value)) }
        play.onSubtitleChosen = { index ->
            val snap = play.controller.value
            memory.put(keyOf(snap), SubChoice.of(tracksOf(snap).firstOrNull { it.index == index } ?: quietTrack(snap, index)))
        }

        fun found(snap: com.gugugaga.app.player.PlayerSnapshot): Int? {
            val r = snap.resolved ?: return null
            val item = snap.item ?: return null
            val a = play.ahead?.now(snap.itemId) ?: return null
            if (com.gugaart.ui.subtitle.quietSubtitles(r).none { it.index == a.quietIndex }) return null
            if (!com.gugaart.ui.subtitle.missingAllowed(g, item)) return null
            if (com.gugaart.ui.subtitle.missingSkipWhy(com.gugaart.ui.subtitle.missingFactsNow(g, item, r.mediaSource)) != null) return null
            return a.quietIndex.takeIf { com.gugaart.ui.subtitle.subtitleFits(a.found.cues, com.gugaart.ui.subtitle.durationOf(play)) }
        }
        val pickedNonEmpty = HashSet<String>()
        val pickedAny = HashSet<String>()

        val reported = play.controller.engineFlow.flatMapLatest { it?.tracks ?: flowOf(null) }
        combine(play.controller.snapshot, reported) { snap, _ -> snap }.collect { snap ->
            val resolved = snap.resolved ?: return@collect
            snap.item ?: return@collect
            if (snap.phase != com.gugugaga.app.player.PlayPhase.Ready) return@collect
            val sourceKey = snap.itemId + "|" + com.gugaart.ui.subtitle.subtitleSourceKey(resolved)
            if (play.hasUserChosenSubtitle(snap.itemId, resolved.mediaSource.id)) return@collect
            if (com.gugaart.ui.subtitle.SubtitleSearchBoard.pinned == snap.itemId) return@collect
            if (sourceKey in pickedNonEmpty) return@collect
            val tracks = tracksOf(snap)
            val embyHasSubs = resolved.mediaSource.mediaStreams.any { it.type == "Subtitle" }
            val engineTracksReported = knownTracks(play.controller.engineFlow.value?.tracks?.value) != null

            if (!embyHasSubs && !engineTracksReported && (snap.framedItemId != snap.itemId || sourceKey in pickedAny)) return@collect
            pickedAny += sourceKey
            if (embyHasSubs || tracks.isNotEmpty() || engineTracksReported) pickedNonEmpty += sourceKey
            if (explicit.value) {
                play.subtitleWhy = null
                return@collect
            }
            val langs = com.gugaart.ui.data.effectiveSubtitleLangs(
                g.settings.value.playbackPrefs.subtitleLangs,
                gugaPrefs.value.subLangsSeeded,
            )
            val pick = pickSubtitle(
                gugaPrefs.value.subtitleDefault,
                langs,
                memory.get(keyOf(snap)),
                tracks,
            )
            val own = if (pick.index == null && tracks.isEmpty()) found(snap) else null
            play.subtitleWhy = if (own != null) "自动" else pick.why
            val to = own ?: pick.index
            if (snap.subtitleIndex != to) play.controller.selectSubtitle(to)
        }
    }


    LaunchedEffect(play) {
        val reported = play.controller.engineFlow.flatMapLatest { it?.tracks ?: flowOf(null) }
        combine(play.controller.snapshot, reported) { snap, t -> lostSubtitle(snap, t) }.distinctUntilChanged().collectLatest { lost ->
            if (lost == null) return@collectLatest
            for (wait in LOST_WAIT_MS) {
                delay(wait)
                play.controller.selectSubtitle(lost.index)
            }
            g.log.add("perf", "字幕选了 ${LOST_WAIT_MS.size} 次，内核还是没说选上了")
        }
    }

    val timingMemory = remember { SubtitleTimingMemory(g.deps.local) }
    LaunchedEffect(play) {
        val sync = SubtitleTimingSync(timingMemory)
        play.timing = sync
        play.controller.snapshot.collect { snap ->
            if (snap.phase != com.gugugaga.app.player.PlayPhase.Ready) return@collect
            sync.restore(snap.itemId, snap.sourceId, snap.subtitleIndex, snap.subtitleDelayMs)?.let(play.controller::setSubtitleDelay)
        }
    }


    if (clientOverride == null) com.gugaart.ui.subtitle.RememberAutoBest(play, explicit = route.subtitle != null)
    if (clientOverride == null) DrawPackedSubtitles(play)
    RememberPrivatePlay(play)
    val sink = LocalPlaySessionSink.current
    SideEffect { sink?.invoke(play) }
    LaunchedEffect(play, route) {

        if (play.remote?.homeItemId == route.id) return@LaunchedEffect


        if (play.controller.value.phase == com.gugugaga.app.player.PlayPhase.Error && play.controller.currentItemId != com.gugaart.ui.data.RemoteRef.plain(route.id)) {
            PlayerRestart.renew()
            return@LaunchedEffect
        }

        play.changeItem(PlayRequest(com.gugaart.ui.data.RemoteRef.plain(route.id), route.mediaSourceId, route.startMs, route.audio, route.subtitle))
    }

    LaunchedEffect(route.id) {
        val id = com.gugaart.ui.data.RemoteRef.plain(route.id)

        if (g.queue.current != null && (g.queue.playingId != id || com.gugaart.ui.data.PlayQueues.items.none { it.id == id })) g.queue.clear()
    }
    return play
}


private const val SUBTITLE_WAIT_MS = 1_800L
private const val TVBOX_SUBTITLE_WAIT_MS = 6_000L





internal fun knownTracks(t: com.gugugaga.app.player.PlayerTracks?): com.gugugaga.app.player.PlayerTracks? =
    t?.takeIf { it.audio.isNotEmpty() || it.video.isNotEmpty() || it.subtitle.any { s -> !s.external } }


fun gugaDanmakuTier(perf: PerfPref, mode: UiMode): Tier = when (perf) {
    PerfPref.Low -> Tier.Low
    PerfPref.Mid -> Tier.Mid
    PerfPref.High -> Tier.High
    PerfPref.Auto -> if (mode == UiMode.Desktop) Tier.High else Tier.Mid
}






@Composable
fun rememberGugaDanmaku(play: PlaySession): PlayerDanmaku {
    val g = LocalGraph.current
    val controller = play.controller
    val scope = rememberCoroutineScope()
    val mode = GuguTheme.dimens.mode

    val matchInput = remember(controller) {
        val asked = HashMap<String, com.gugugaga.core.DanmakuMatchInput>()
        val ask: suspend (String) -> com.gugugaga.core.DanmakuMatchInput = ask@{ id ->
            asked[id]?.let { return@ask it }
            val input =
                if (com.gugaart.ui.tvbox.TvBoxRef.isTvBox(id)) {



                    com.gugaart.ui.tvbox.tvboxDanmakuMatchInput(play.controller.currentClient, id).also { DanmakuSeasonGuard.record(id, it, com.gugaart.ui.tvbox.tvboxSeasonFacts(id)) }
                } else {

                    val client = play.remote?.client ?: g.session.session.value?.client ?: error("没有会话")
                    val input = client.getDanmakuMatchInputWithSeasons(id)

                    DanmakuSeasonGuard.record(id, input, runCatching { DanmakuSeasonFacts.of(client, input) }.getOrNull())
                    input
                }
            input.also { asked[id] = it }
        }
        ask
    }
    val localKey: (String) -> String? = { id ->

        val server = if (com.gugaart.ui.tvbox.TvBoxRef.isTvBox(id)) "tvbox" else g.session.session.value?.serverId.orEmpty()
        embyLocalKey(server, id).takeIf { it.isNotEmpty() }
    }
    val d = remember(controller) {

        var self: PlayerDanmaku? = null
        PlayerDanmaku(
            scope, g.settings, play.prefs, g.danmaku,
            matchInput = matchInput,
            mode = mode,
            tier = gugaDanmakuTier(g.settings.value.uiSettings.perf, mode),
            dprCap = if (mode == UiMode.Tv) 1.0 else 3.0,
            openSettings = { g.nav.navigate(Route.Settings("danmaku")) },
            localKey = localKey,
            log = { level, message ->
                g.log.add(level, message)

                self?.let { DanmakuFinder.heard(it, controller.value.itemId, message) }
            },
            perf = { message -> g.log.add("perf", message) },
        ).also { self = it }
    }
    DisposableEffect(d) { onDispose { d.dispose() } }
    DisposableEffect(d) {
        val session = DanmakuFinderSession(
            matcher = { g.danmaku.matcher(d.prefsNow().sourcePriority) },
            book = { serverDanmakuBook(g) },
            input = matchInput,
            localKey = localKey,
            log = { g.log.add("info", it) },
            scope = scope,
            trace = { g.log.add("perf", "弹幕：$it") },
            playing = { controller.value.itemId },
        )
        DanmakuFinder.session = session
        onDispose { if (DanmakuFinder.session === session) DanmakuFinder.session = null }
    }

    DisposableEffect(d) {
        val session = DanmakuLinkSession(
            server = { g.secrets.load().danmakuApiUrl },
            userAgent = danmakuUserAgent(g.deps),
            input = matchInput,
            localKey = localKey,
            log = { g.log.add("info", it) },
            scope = scope,
            playing = { controller.value.itemId },
        )
        DanmakuLinks.session = session
        onDispose { if (DanmakuLinks.session === session) DanmakuLinks.session = null }
    }
    LocalPlayerDanmakuSink.current?.let { sink -> androidx.compose.runtime.LaunchedEffect(d) { sink(d) } }
    val settings by g.settings.state.collectAsState()
    val prefs = remember(settings) { parseDanmakuPrefsFromBlob(settings) }
    val pp by play.prefs.state.collectAsState()
    SideEffect { d.playerPrefs = pp }


    if (mode == UiMode.Tv) RememberDanmakuBudget(controller, d, prefs.render.enabled) { g.log.add("perf", it) }

    val itemId by remember(controller) { controller.snapshot.map { it.itemId }.distinctUntilChanged() }.collectAsState(controller.value.itemId)
    LaunchedEffect(d, itemId) { d.onItem(itemId) }
    LaunchedEffect(d, itemId, prefs.render.enabled, prefs.autoMatch) {



        val auto = prefs.autoMatch && !com.gugaart.ui.tvbox.TvBoxLives.isChannel(itemId) && itemId?.let { PrivatePlay.settled(it) } != true

        if (itemId?.takeIf { prefs.render.enabled }?.let { DanmakuLinks.before(d, it, auto) } == true) return@LaunchedEffect
        val shown = itemId?.takeIf { prefs.render.enabled && auto }?.let { DanmakuFinder.before(d, it) } ?: false
        if (!shown) d.autoStart(prefs.render.enabled, auto)
    }
    LaunchedEffect(d, itemId) { itemId?.let { DanmakuLinks.hold(d, it) } }

    val engine by controller.engineFlow.collectAsState()
    LaunchedEffect(engine) {
        engine?.events?.collect { e -> if (e is PlayerEvent.Seeked && !controller.isHolding) d.layer.seeked(e.positionMs) }
    }

    val clockDuration by remember(controller) { controller.clock.map { it.durationMs }.distinctUntilChanged() }.collectAsState(controller.clock.value.durationMs)
    val duration = clockDuration.takeIf { it > 0 } ?: controller.value.resolved?.durationMs?.toDouble() ?: 0.0
    val render = prefs.render
    val heat = rememberDanmakuHeat(
        items = d.items,
        active = render.enabled && pp.heatmap,
        filter = HeatFilter(render.modes, render.blockWords),
        offsetMs = render.offsetMs,
        durationMs = duration,
        buckets = d.heatBuckets,
    )
    SideEffect { d.heat = heat }
    return d
}

private val LOST_WAIT_MS = longArrayOf(500, 1_500, 4_000)


internal data class LostSubtitle(val itemId: String, val index: Int)





internal fun lostSubtitle(snap: com.gugugaga.app.player.PlayerSnapshot, tracks: com.gugugaga.app.player.PlayerTracks?): LostSubtitle? {
    val index = snap.subtitleIndex ?: return null
    val engine = snap.engineId?.takeIf { it == com.gugugaga.core.EngineId.Exoplayer || it == com.gugugaga.core.EngineId.Mpv } ?: return null
    if (snap.phase != com.gugugaga.app.player.PlayPhase.Ready) return null
    if (snap.switching != null || snap.framedItemId != snap.itemId) return null
    val subs = tracks?.subtitle.orEmpty()
    if (subs.isEmpty() || subs.any { it.selected }) return null
    val r = snap.resolved ?: return null
    val plan = com.gugugaga.app.player.Tracks.planSubtitleSwitch(r.mediaSource, r, engine, index)
    return if (plan.reload || plan.engineId == null) null else LostSubtitle(snap.itemId, index)
}
