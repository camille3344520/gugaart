package com.gugaart.ui.tv.player

import com.gugaart.ui.theme.Guga
import androidx.compose.foundation.background
import androidx.compose.foundation.text.BasicText
import androidx.compose.ui.unit.sp
import com.gugaart.ui.tv.isRepeatOrLongPress
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.gugaart.ui.components.drawCover
import com.gugaart.ui.data.Art
import com.gugaart.ui.data.Framing
import com.gugaart.ui.data.Rules
import com.gugaart.ui.data.artOf
import com.gugaart.ui.player.toggleSubtitle
import com.gugaart.ui.player.Fading
import com.gugaart.ui.player.LocalPlayerPanelDriver
import com.gugaart.ui.player.LocalPlayerStill
import com.gugaart.ui.player.NewItemCover
import com.gugaart.ui.player.PlaySession
import com.gugaart.ui.player.PlayWait
import com.gugaart.ui.player.WaitKind
import com.gugaart.ui.player.changingItem
import com.gugaart.ui.player.chapterReached
import com.gugaart.ui.player.playEpisode
import com.gugaart.ui.player.rememberChapters
import com.gugaart.ui.player.rememberDim
import com.gugaart.ui.player.rememberPlayWait
import com.gugaart.ui.player.resumeOf
import com.gugaart.ui.player.waitedItem
import com.gugaart.ui.player.PlayerSpec
import com.gugaart.ui.player.heatDots
import com.gugaart.ui.screens.LocalPreset
import com.gugaart.ui.tv.TvMenuKey
import com.gugaart.ui.tv.detail.TvDir
import com.gugaart.ui.tv.detail.TvGroups
import com.gugaart.ui.tv.detail.enterWhenReady
import com.gugaart.ui.tv.detail.LocalTvGroups
import com.gugugaga.app.player.AutoNextState
import com.gugugaga.app.player.ClockSnapshot
import com.gugugaga.app.player.ControlsVisibility
import com.gugugaga.app.player.DanmakuHost
import com.gugugaga.app.player.KeyState
import com.gugugaga.app.player.KeyTarget
import com.gugugaga.app.player.PlayPhase
import com.gugugaga.app.player.PlayerDanmaku
import com.gugugaga.app.player.PlayerKeyCommand
import com.gugugaga.app.player.PlayerKeys
import com.gugugaga.app.player.PlayerSlots
import com.gugugaga.app.player.PlayerSnapshot
import com.gugugaga.app.player.PlayerTime
import com.gugugaga.app.player.VeilLayer
import com.gugugaga.app.settings.playbackPrefs
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.core.SkipMarkers
import com.gugugaga.ds.focus.LocalBackDispatcher
import com.gugugaga.ds.theme.UiMode
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch


object TvPlayerSpec {

    val INSET = 48.dp
    val VIDEO_W = 1376.dp
    val VIDEO_H = 774.dp

    val PANEL_LEFT = 1476.dp

    const val HIDE_MS = 5_000L

    const val REST_AFTER_MS = 5 * 60_000L
    const val REST_FADE_MS = 1_500
    const val REST_DARK = 0.67f

    const val STEP_MS = 10_000.0
    const val HOLD_FIRST_MS = 400L
    const val HOLD_TICK_MS = 200L
    const val HOLD_X2_MS = 800L
    const val HOLD_X3_MS = 2_000L

    const val OK_HOLD_MS = 500L
    const val HOLD_RATE = 2.0

    val WINDOW_W = 480.dp
    val WINDOW_H = 270.dp

    val WINDOW_END = 96.dp
    val WINDOW_TOP = 60.dp

    val NEXT_TOP = 440.dp
    val NEXT_TALL = 420.dp

    val NEXT_STAND = Rect(1344f, 404f, 1824f, 1034f)
    val DARK = Color(0xFF050504)





    val SKIP_BOTTOM = 96.dp
    val SKIP_BOTTOM_SEEK = 528.dp
    val SKIP_GAP = 12.dp
    val SKIP_H = 100.dp


    val LIVE_NOTICE_TOP = 352.dp


    val LIVE_ENDED_LEFT = 1244.dp
    val SCREEN_H = 1080.dp
}


val LocalTvRestAfter = staticCompositionLocalOf { TvPlayerSpec.REST_AFTER_MS }


fun holdLevel(heldMs: Long): Int = when {
    heldMs >= TvPlayerSpec.HOLD_X3_MS -> 3
    heldMs >= TvPlayerSpec.HOLD_X2_MS -> 2
    else -> 1
}


val LocalTvPlayerFocus = staticCompositionLocalOf<String?> { null }

















@Composable
fun TvPlayerScreen(play: PlaySession, danmaku: PlayerDanmaku, slots: PlayerSlots) {
    val g = LocalGraph.current
    val controller = play.controller
    val preset = LocalPreset.current
    val scope = rememberCoroutineScope()

    val rawSnap = androidx.compose.runtime.key(controller) { controller.snapshot.collectAsState() }
    val snapState = remember(rawSnap) { androidx.compose.runtime.derivedStateOf { play.withQueue(rawSnap.value) } }
    val snap by snapState

    com.gugaart.ui.player.RememberShaderApply(play)
    com.gugaart.ui.player.RememberSecondSubtitleApply(play)
    val clockDurationMs by remember(controller) { controller.clock.map { it.durationMs }.distinctUntilChanged() }.collectAsState(controller.clock.value.durationMs)
    val settings by danmaku.settingsState.collectAsState()
    val seekStepSec = remember(settings) { settings.playbackPrefs.seekStepSec.coerceAtLeast(1) }
    val stepNow by rememberUpdatedState(seekStepSec * 1_000.0)
    val backNow by rememberUpdatedState(com.gugaart.ui.player.BackStep.of(seekStepSec) * 1_000.0)
    val controls = remember { ControlsVisibility(scope, TvPlayerSpec.HIDE_MS) { controller.noteUserActivity() } }
    val groups = remember { TvGroups() }
    val back = LocalBackDispatcher.current
    val rootFocus = remember { FocusRequester() }


    val side = remember { TvSidePanel(TvPanelItem.of(preset.playerPanel), strip = preset.playerPanel == "eps-strip") }
    val panel = side.row
    var prevPanel by remember { mutableStateOf(panel) }
    LaunchedEffect(panel) { if (prevPanel != panel) { com.gugaart.ui.tv.TvPerfTiming.onPanelToggle(panel != null, (panel ?: prevPanel)?.id ?: "panel"); prevPanel = panel } }
    LaunchedEffect(play) { com.gugaart.ui.tv.TvPerfTiming.onPlayerContent(snap.itemId, ready = false) }
    LaunchedEffect(snap.phase, snap.itemId) { if (snap.phase == PlayPhase.Ready) com.gugaart.ui.tv.TvPerfTiming.onPlayerContent(snap.itemId, ready = true) }
    LocalPlayerPanelDriver.current?.let { driver -> LaunchedEffect(driver.value) { side.open(TvPanelItem.of(driver.value)) } }
    var osd by remember { mutableStateOf(preset.playerControls) }
    var dismissedSkip by remember(snap.itemId) { mutableStateOf<String?>(null) }
    var dismissedNext by remember(snap.itemId) { mutableStateOf(false) }

    var retried by remember(snap.itemId) { mutableStateOf(0) }
    LaunchedEffect(snap.phase) { if (snap.phase == PlayPhase.Ready) retried = 0 }

    val eps = com.gugaart.ui.player.LocalPlayerEpisodes.current

    var holdDir by remember { mutableIntStateOf(0) }
    var holdFrom by remember { mutableStateOf(0.0) }
    var holdTo by remember { mutableStateOf(0.0) }
    var holdLevel by remember { mutableIntStateOf(1) }
    var seekShown by remember { mutableStateOf(false) }

    val seekHeld = remember { booleanArrayOf(false) }
    val seekSpent = remember { booleanArrayOf(false) }

    var okHold by remember { mutableStateOf(false) }
    var boostFrom by remember { mutableStateOf<Double?>(null) }
    fun startBoost() {
        if (!okHold || boostFrom != null) return
        val rate = controller.value.rate
        boostFrom = rate
        controller.setRate(maxOf(TvPlayerSpec.HOLD_RATE, rate))
    }

    fun endHold(): Boolean {
        okHold = false
        val was = boostFrom ?: return false
        boostFrom = null
        controller.setRate(was)
        return true
    }
    LaunchedEffect(okHold) {
        if (!okHold) return@LaunchedEffect
        delay(TvPlayerSpec.OK_HOLD_MS)
        startBoost()
    }

    var landed by remember(snap.itemId) { mutableStateOf<Double?>(null) }


    val waiting = rememberPlayWait(play, snap, scrubbing = holdDir != 0)
    val wait = waiting.now
    val waitShown = if (preset.playerBuffer && waiting.shown.kind == WaitKind.None) PlayWait(WaitKind.Buffering, "缓冲中", null, canSkip = false) else waiting.shown
    val waitNow by rememberUpdatedState(wait)

    val changing = wait.kind == WaitKind.Opening || wait.kind == WaitKind.Moving || wait.kind == WaitKind.Recovering
    val another = wait.kind == WaitKind.Opening || changingItem(snap)

    val playing = snap.phase == PlayPhase.Ready && !snap.paused
    val duration = clockDurationMs.takeIf { it > 0 } ?: snap.resolved?.durationMs?.toDouble() ?: 0.0

    val speed = com.gugaart.ui.player.rememberNetSpeed(play.controller)
    val snapNow by rememberUpdatedState(snap)
    val durationNow by rememberUpdatedState(duration)

    val awake = playing || snap.phase == PlayPhase.Preparing || snap.phase == PlayPhase.Loading
    LaunchedEffect(awake) { play.platform.keepAwake(awake) }
    DisposableEffect(play) {
        play.platform.playerVisible(true)
        onDispose {
            play.platform.playerVisible(false)
            play.platform.keepAwake(false)
        }
    }

    LaunchedEffect(playing, changing, panel, osd) { controls.canHide = (playing || changing) && panel == null && osd && !preset.playerPin }
    LaunchedEffect(controls.visible) { if (!controls.visible) osd = false }

    LaunchedEffect(snap.paused, snap.phase, changing) { if (snap.paused && snap.phase == PlayPhase.Ready && !changing) osd = true }

    val reacted = remember(snap.itemId) { ArrayList<Triple<Boolean, Int?, Int?>>(1) }
    LaunchedEffect(snap.phase, snap.paused, snap.subtitleIndex, snap.audioIndex) {
        if (snap.phase != PlayPhase.Ready) return@LaunchedEffect
        val now = Triple(snap.paused, snap.subtitleIndex, snap.audioIndex)
        val was = reacted.firstOrNull()
        reacted.clear()
        reacted += now
        if (was == null) return@LaunchedEffect
        when {
            was.first != now.first -> com.gugaart.ui.tv.TvPerfTiming.onPlayerReaction(if (now.first) "pause" else "play")
            was.second != now.second -> com.gugaart.ui.tv.TvPerfTiming.onPlayerReaction("subtitle")
            was.third != now.third -> com.gugaart.ui.tv.TvPerfTiming.onPlayerReaction("audio")
        }
    }

    val client = g.session.session.collectAsState().value?.client

    val shownItem = if (another) waitedItem(snap) ?: remember(snap.itemId) { g.queries.cachedItem(snap.itemId) } else snap.item
    val art = com.gugaart.ui.tvbox.rememberTvBoxPlayerArt(snap.itemId, remember(shownItem, client) { shownItem?.let { client?.artOf(it) } ?: Art() })
    val heat = com.gugaart.ui.player.LocalHeatPreview.current ?: remember(danmaku.heat) { heatDots(danmaku.heat?.model?.values) }

    val resumeMs = if (!another) 0L else remember(snap.itemId, shownItem, snap.phase, play.asked) {
        play.positionMs().takeIf { snap.switching == null && it > 1_000 } ?: resumeOf(shownItem, com.gugaart.ui.player.askedStart(snap, play.asked))
    }

    val rowBase = if (!changing) snap else remember(snap, another, shownItem) { if (another) snap.copy(paused = false, item = shownItem, markers = SkipMarkers()) else snap.copy(paused = false) }

    val rowMarks = if (another) rowBase.markers else com.gugaart.ui.player.shownMarkers(play, rowBase)
    val rowSnap = remember(rowBase, rowMarks) { if (rowMarks == rowBase.markers) rowBase else rowBase.copy(markers = rowMarks) }

    val aimClock = remember(controller) { MutableStateFlow(ClockSnapshot()) }
    val rowClock = if (another) remember(resumeMs) { MutableStateFlow(ClockSnapshot(positionMs = resumeMs.toDouble(), paused = false)) }
        else if (holdDir != 0) aimClock else controller.clock
    val rowDuration = if (another) 0.0 else duration
    val rowHeat = if (another) NO_HEAT else heat

    val chapters = rememberChapters(rowSnap)
    val chapterPick = remember(snap.itemId) { TvChapterPick() }
    val picking by remember(chapterPick) { derivedStateOf { chapterPick.at != null } }



    val over = com.gugaart.ui.player.rememberEndedLook(play, snap.phase == PlayPhase.Ended && snap.switching == null && !com.gugaart.ui.tvbox.TvBoxLives.reconnects(snap.itemId) && !play.rollingOn, snap, art)
    val ended = over.up

    val sameItem = snap.switching == null || wait.kind == WaitKind.Recovering
    val credits = snap.autoNext != AutoNextState.Idle && snap.next != null && !dismissedNext && snap.phase == PlayPhase.Ready && sameItem && !ended
    val skip = snap.skip?.takeIf { snap.phase == PlayPhase.Ready && panel == null && dismissedSkip != it.kind.name && !changing && !credits && !ended }

    val stayInCredits = {
        dismissedNext = true
        dismissedSkip = snap.skip?.kind?.name ?: dismissedSkip
        controller.cancelAutoNext()
    }

    LaunchedEffect(danmaku.asksChoice, snap.itemId) { com.gugaart.ui.player.DanmakuPickerBoard.settle(danmaku, snap.itemId) }
    LaunchedEffect(danmaku.state.phase, danmaku.state.title, snap.itemId, com.gugaart.ui.player.DanmakuSeasonGuard.known(snap.itemId)) { com.gugaart.ui.player.DanmakuSeasonGuard.check(danmaku, snap.itemId) }
    DisposableEffect(Unit) { onDispose { com.gugaart.ui.player.DanmakuPickerBoard.open = false } }
    val pickOpen = com.gugaart.ui.player.DanmakuPickerBoard.open && snap.phase != PlayPhase.Error && !ended
    var pickEditing by remember { mutableStateOf(false) }
    val dmSearch = remember { com.gugaart.ui.player.DanmakuSearch() }

    val subSearch = com.gugaart.ui.subtitle.SubtitleSearchBoard.session?.takeIf { com.gugaart.ui.subtitle.SubtitleSearchBoard.play === play }
    val subOpen = subSearch != null && snap.phase != PlayPhase.Error && !ended
    var subEditing by remember { mutableStateOf(false) }

    var subExpanded by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(subSearch) { subExpanded = null }
    LaunchedEffect(snap.itemId, snap.phase) {
        if (com.gugaart.ui.subtitle.SubtitleSearchBoard.applyPending(play, snap.itemId, snap.phase)) return@LaunchedEffect
        if (com.gugaart.ui.subtitle.SubtitleSearchBoard.openOnPlay == snap.itemId && snap.phase == PlayPhase.Ready) {
            com.gugaart.ui.subtitle.SubtitleSearchBoard.openOnPlay = null
            com.gugaart.ui.subtitle.SubtitleSearchBoard.openInPlayer(play, g)
        }
    }
    DisposableEffect(play) { onDispose { if (com.gugaart.ui.subtitle.SubtitleSearchBoard.play === play) com.gugaart.ui.subtitle.SubtitleSearchBoard.close() } }
    val sleepLeft = com.gugaart.ui.player.rememberSleepLeft(play, snap)
    val spiderWait = com.gugaart.ui.tvbox.rememberTvBoxSpiderWait(play, snap)

    val autoSwitch = com.gugaart.ui.tvbox.rememberTvBoxAutoSwitch(play, snap, spiderWait.waiting)

    val errorPage = snap.phase == PlayPhase.Error && !spiderWait.waiting && autoSwitch.needLogin == null && !autoSwitch.switching

    fun closePanel() {
        side.close()

        if (!osd && snap.phase != PlayPhase.Error) runCatching { rootFocus.requestFocus() }
    }


    val panelRows = rememberTvPanelModel(play, snapState, danmaku, slots, side, waitShown, sleepLeft, close = ::closePanel) {
        spiderWait.onManualRetry()
        play.retry()
    }
    val rows = panelRows.rows
    val stripOpen = side.strip && (eps != null || panelRows.grid != null)
    val showOsd = osd && panel == null && !credits && skip == null && !stripOpen && !pickOpen && !subOpen && wait.kind != WaitKind.Opening

    val canSkipLine = waitShown.canSkip && !stripOpen && !pickOpen && !subOpen && !credits && !seekShown && snap.phase != PlayPhase.Error && !ended
    val skipLine: () -> Unit = { com.gugaart.ui.tvbox.skipTvBoxLine(play) }


    fun openPanel(row: TvPanelItem) {
        val from = groups.current?.takeIf { showOsd }
        groups.forget("panel")
        panelRows.fresh()
        side.open(row.takeIf { it in rows } ?: rows.first(), from)
    }

    fun landing(): TvPanelItem = tvPanelLanding(rows, lineTrouble = wait.kind != WaitKind.None || panelRows.lines?.justChanged == true)

    val openLines: (() -> Unit)? = if (panelRows.lines?.several == true) ({ side.openLines(from = groups.current) }) else null


    groups.edge = { from, dir ->
        if (pickOpen || subOpen) TvGroups.STAY else if (stripOpen) tvStripEdge(from, dir, groups::has) else when (from) {

            "wait" -> when {
                panel != null -> if (side.page == null && (dir == TvDir.Down || dir == TvDir.Right)) "panel" else TvGroups.STAY
                dir == TvDir.Down && showOsd -> if (chapters.isEmpty()) "bar" else TvChapterSpec.GROUP
                dir == TvDir.Down -> {
                    openPanel(landing())
                    TvGroups.STAY
                }
                else -> TvGroups.STAY
            }

            "panel" -> if (dir == TvDir.Up && canSkipLine) "wait" else {
                if (dir == TvDir.Up) g.focus.request(rows.last().key) else if (dir == TvDir.Down) g.focus.request(rows.first().key)
                TvGroups.STAY
            }
            "bar" -> if (dir == TvDir.Down) "brow" else if (dir != TvDir.Up) TvGroups.STAY else if (chapters.isNotEmpty()) TvChapterSpec.GROUP else if (canSkipLine) "wait" else TvGroups.STAY
            TvChapterSpec.GROUP -> if (dir == TvDir.Down) "bar" else if (dir == TvDir.Up && canSkipLine) "wait" else TvGroups.STAY
            "brow" -> when (dir) {
                TvDir.Up -> "bar"
                TvDir.Down -> {

                    openPanel(groups.current?.removePrefix("fn-")?.let(TvPanelItem::of)?.takeIf { it in rows } ?: landing())
                    TvGroups.STAY
                }
                else -> TvGroups.STAY
            }
            TvEndedSimilarSpec.KEYS, TvEndedSimilarSpec.ROW -> tvEndedEdge(from, dir, groups::has)
            else -> TvGroups.STAY
        }
    }
    val bump = { controls.bump() }

    fun showControls(focusKey: String) {
        chapterPick.at = null
        osd = true
        side.from = null
        controls.bump()
        scope.launchFocus(g.focus, focusKey)
    }


    LaunchedEffect(snap.phase, errorPage, autoSwitch.switching, ended) {
        if (ended || snap.phase == PlayPhase.Error && !autoSwitch.switching && !(errorPage && side.page == TvPanelItem.Line)) side.close()
    }

    TvMenuKey {
        when {
            snap.phase == PlayPhase.Error || ended || credits -> if (side.row != null) closePanel()
            subOpen || pickOpen -> return@TvMenuKey false
            stripOpen || panel != null -> closePanel()
            else -> {
                if (skip != null) dismissedSkip = skip.kind.name
                openPanel(landing())
            }
        }
        true
    }


    val bare = !showOsd && panel == null && side.page == null && !stripOpen && !subOpen && !pickOpen

    val zap = rememberLiveZap(
        snap.itemId, ended || snap.phase == PlayPhase.Ended && snap.switching == null, started = snap.phase == PlayPhase.Ready && wait.kind == WaitKind.None, opening = waitShown.kind == WaitKind.Opening, bare = bare,
        leaving = {

            if (snapNow.phase == PlayPhase.Error || snapNow.phase == PlayPhase.Ended || subOpen || pickOpen) runCatching { rootFocus.requestFocus() }

            if (subOpen) com.gugaart.ui.subtitle.SubtitleSearchBoard.close()
            com.gugaart.ui.player.DanmakuPickerBoard.open = false
        },
        again = { play.retry() },
    )
    val typing = zap?.typing == true



    val osdBack = showOsd && snap.phase != PlayPhase.Error && !ended && !(snap.paused && snap.phase == PlayPhase.Ready && !changing)
    DisposableEffect(typing, panel, side.page, osdBack, showOsd && picking, skip != null, credits, stripOpen, pickOpen, pickEditing, subOpen, subEditing, subExpanded) {
        val un = when {
            typing -> back.push {
                zap.clearDigits()
                true
            }

            credits -> back.push {
                stayInCredits()
                true
            }
            subOpen -> back.push {
                when {

                    subEditing -> {
                        subEditing = false
                        scope.launchFocus(g.focus, "sbs-query")
                    }
                    subExpanded != null -> subExpanded = null
                    else -> com.gugaart.ui.subtitle.SubtitleSearchBoard.close()
                }
                true
            }
            pickOpen -> back.push {
                if (pickEditing) {
                    pickEditing = false
                    scope.launchFocus(g.focus, "dmp-search")
                } else com.gugaart.ui.player.DanmakuPickerBoard.open = false
                true
            }
            stripOpen -> back.push {
                side.open(TvPanelItem.Eps, side.from)
                true
            }
            side.page != null -> back.push {

                if (side.page != TvPanelItem.Line || !side.lines.back()) side.backToRows()
                true
            }
            panel != null -> back.push {
                closePanel()
                true
            }
            skip != null -> back.push {
                dismissedSkip = skip.kind.name
                runCatching { rootFocus.requestFocus() }
                true
            }
            osdBack -> back.push {
                osd = false
                runCatching { rootFocus.requestFocus() }
                true
            }

            showOsd && picking -> back.push {
                chapterPick.at = null
                true
            }
            else -> null
        }
        onDispose { un?.invoke() }
    }

    val startKey = LocalTvPlayerFocus.current

    val skipOffered = remember { booleanArrayOf(false) }

    val stripTurned = remember { booleanArrayOf(false) }
    LaunchedEffect(panel != null, side.page, showOsd, skip != null, credits, snap.phase, ended, stripOpen, pickOpen, subOpen) {
        if (!stripOpen) stripTurned[0] = false
        when {

            snap.phase == PlayPhase.Error -> if (side.page == TvPanelItem.Line) side.lines.takeFocus() else side.from?.let {
                side.from = null

                if (!g.focus.request(it)) groups.enterWhenReady("error", g.focus)
            }
            ended || credits -> Unit
            subOpen -> {
                side.close()
                groups.enterWhenReady("sbs", g.focus)
            }
            pickOpen -> {
                side.close()
                groups.enterWhenReady("dmp", g.focus)
            }
            stripOpen -> {
                runCatching { rootFocus.requestFocus() }
                if (eps != null) {
                    if (!stripTurned[0]) {
                        groups.forget("ps-eps")
                        eps.turnToNext(snap.itemId)
                        stripTurned[0] = true
                    }
                    groups.enterWhenReady("ps-eps", g.focus) || groups.enterWhenReady("ps-seasons", g.focus)
                } else side.grid.focus()
            }
            side.page == TvPanelItem.Line -> {
                runCatching { rootFocus.requestFocus() }
                side.lines.focus()
            }
            side.page != null -> side.sheet.focus()

            panel != null -> if (groups.current != "wait-skip") g.focus.awaitRequest(groups.lastOf("panel")?.takeIf { k -> rows.any { it.key == k } } ?: panel.key)
            skip != null -> g.focus.awaitRequest("skip")
            showOsd -> if (groups.current == null || groups.currentGroup == "panel" || side.from != null) {

                val to = side.from?.takeIf { it.startsWith("fn-") || it.startsWith("osd-") }?.let { if (it == TvChapterSpec.KEY && chapters.isEmpty()) "osd-bar" else it }
                side.from = null
                if (!g.focus.awaitRequest(to ?: startKey ?: "osd-play")) g.focus.awaitRequest("osd-play")
            }

            canSkipLine && skipOffered[0] -> if (groups.current != "wait-skip") g.focus.awaitRequest("wait-skip")
            else -> runCatching { rootFocus.requestFocus() }
        }
    }

    LaunchedEffect(rows) {
        val at = groups.current ?: return@LaunchedEffect
        if (panel == null || side.page != null || !at.startsWith("pr-") || rows.any { it.key == at }) return@LaunchedEffect
        g.focus.awaitRequest((panel.takeIf { it in rows } ?: rows.first()).key)
    }

    val chapterCur = groups.current
    LaunchedEffect(chapterCur, showOsd) { if (!showOsd || chapterCur != TvChapterSpec.KEY) chapterPick.at = null }

    val hadChapters = remember { booleanArrayOf(false) }
    LaunchedEffect(chapters.isEmpty()) {
        if (chapters.isEmpty() && hadChapters[0] && showOsd && groups.currentGroup == TvChapterSpec.GROUP) g.focus.awaitRequest("osd-bar")
        hadChapters[0] = chapters.isNotEmpty()
    }


    val lastKeyAt = remember { doubleArrayOf(-1e9) }

    val (panelUp, osdUp) = remember(canSkipLine) { (panel != null) to osd }
    LaunchedEffect(canSkipLine) {
        if (canSkipLine) {
            while (true) {
                val rest = lastKeyAt[0] + QUIET_KEYS_MS - PlayerTime.now()
                if (rest <= 0) break
                delay(rest.toLong() + 1)
            }
            skipOffered[0] = true

            if ((panelUp || side.row == null) && (osdUp || !osd) && side.page == null) g.focus.awaitRequest("wait-skip")
        } else if (skipOffered[0]) {

            skipOffered[0] = false
            if (groups.current == null || groups.current == "wait-skip") when {
                side.page == TvPanelItem.Line -> side.lines.focus()
                side.page != null -> side.sheet.focus()
                panel != null -> groups.enterWhenReady("panel", g.focus)
                showOsd -> g.focus.awaitRequest("osd-play")
                else -> runCatching { rootFocus.requestFocus() }
            }
        }
    }

    val stripCur = groups.current
    LaunchedEffect(stripCur, stripOpen) {
        if (!stripOpen || eps == null || stripCur == null) return@LaunchedEffect
        when {
            stripCur.startsWith("ps-season-") -> {
                eps.pickSeason(stripCur.removePrefix("ps-season-"))
                groups.forget("ps-eps")
                groups.forget("ps-pages")
            }
            stripCur.startsWith("ps-page-") -> stripCur.removePrefix("ps-page-").toIntOrNull()?.let {
                eps.pickPage(it)
                groups.forget("ps-eps")
            }
        }
    }

    fun aim(ms: Double) {
        holdTo = ms.coerceIn(0.0, durationNow.takeIf { it > 0 } ?: Double.MAX_VALUE)
        aimClock.value = controller.clock.value.copy(positionMs = holdTo)
    }

    LaunchedEffect(holdDir) {
        if (holdDir == 0) return@LaunchedEffect
        delay(TvPlayerSpec.HOLD_FIRST_MS)
        var held = TvPlayerSpec.HOLD_FIRST_MS
        while (true) {
            holdLevel = holdLevel(held)
            aim(holdTo + holdDir * (if (holdDir < 0) backNow else stepNow) * holdLevel)
            delay(TvPlayerSpec.HOLD_TICK_MS)
            held += TvPlayerSpec.HOLD_TICK_MS
        }
    }

    LaunchedEffect(holdDir, bare) { if (holdDir != 0 && bare) seekShown = true }
    LaunchedEffect(seekShown, holdDir) {
        if (seekShown && holdDir == 0) {
            delay(900)
            landed = holdTo.takeIf { waitNow.kind == WaitKind.Buffering }
            seekShown = false
        }
    }
    LaunchedEffect(waitShown.kind) { if (waitShown.kind != WaitKind.Buffering) landed = null }

    val okSpent = remember { booleanArrayOf(false) }

    val heldItem = remember { arrayOf(snap.itemId) }
    LaunchedEffect(snap.itemId) {
        if (heldItem[0] == snap.itemId) return@LaunchedEffect
        heldItem[0] = snap.itemId
        if (okHold) { okSpent[0] = true; endHold() }
        if (seekHeld[0]) seekSpent[0] = true
        if (holdDir == 0) return@LaunchedEffect
        holdDir = 0
        seekShown = false
        controller.setScrubbing(false)
    }





    fun startSeek(cmd: PlayerKeyCommand.Seek) {
        if (holdDir != 0 || changing || seekSpent[0] || com.gugaart.ui.tvbox.TvBoxLives.isLive(snap.itemId)) return
        chapterPick.at = null
        holdDir = cmd.dir
        holdLevel = 1
        holdFrom = controller.positionMs()
        seekShown = bare
        controller.setScrubbing(true)
        aim(holdFrom + cmd.dir * (if (cmd.dir < 0) backNow else stepNow) * (if (cmd.big == true) 3 else 1))
    }

    fun mediaKey(e: androidx.compose.ui.input.key.KeyEvent): Boolean {
        val media = PlayerKeys.eventLike(e)?.let { PlayerKeys.resolve(it, KeyState(UiMode.Tv, controlsVisible = true, skipVisible = false, target = KeyTarget.Button)) }
        when (media) {
            PlayerKeyCommand.PlayPause -> {
                controller.userGesture()
                controller.togglePlay()

                if (skip != null && bare) {
                    dismissedSkip = skip.kind.name
                    showControls("osd-play")
                } else bump()
            }
            is PlayerKeyCommand.Seek -> { startSeek(media); bump() }
            PlayerKeyCommand.Next -> play.next()
            PlayerKeyCommand.Prev -> play.prev()
            PlayerKeyCommand.Stop -> play.exit()
            else -> return false
        }
        return true
    }
    val rest = remember { TvRest() }

    LaunchedEffect(bare, snap.phase, ended) {
        if (okHold && (!bare || snap.phase != PlayPhase.Ready || ended)) { okSpent[0] = true; endHold() }
    }

    var liveHold by remember { mutableStateOf(false) }
    LaunchedEffect(liveHold) {
        if (!liveHold) return@LaunchedEffect
        delay(TvPlayerSpec.OK_HOLD_MS)
        okSpent[0] = true
        liveHold = false
        zap?.back()
    }
    LaunchedEffect(bare, snap.phase) {
        if (liveHold && (!bare || snap.phase != PlayPhase.Ready)) { okSpent[0] = true; liveHold = false }
    }
    val onKey: (androidx.compose.ui.input.key.KeyEvent) -> Boolean = onKey@{ e ->
        val down = e.type == KeyEventType.KeyDown
        val ok = e.key == Key.Enter || e.key == Key.NumPadEnter || e.key == Key.DirectionCenter
        val dir = when (e.key) {
            Key.DirectionLeft -> TvDir.Left
            Key.DirectionRight -> TvDir.Right
            Key.DirectionUp -> TvDir.Up
            Key.DirectionDown -> TvDir.Down
            else -> null
        }
        val phase = snapNow.phase

        if (okHold) {
            if (ok) {
                if (!down) {

                    if (!endHold()) {
                        controller.userGesture()
                        controller.togglePlay()
                        showControls("osd-play")
                    }
                    return@onKey true
                }
                if (e.isRepeatOrLongPress() || PlayerTime.now() - lastKeyAt[0] <= OK_REPEAT_MS) {
                    if (e.isRepeatOrLongPress()) startBoost()
                    lastKeyAt[0] = PlayerTime.now()
                    rest.touch()
                    return@onKey true
                }

                endHold()
            } else if (down) endHold()
        }
        if (liveHold) {
            if (ok) {
                if (!down) {
                    liveHold = false
                    controller.userGesture()
                    controller.togglePlay()
                    showControls("osd-play")
                    return@onKey true
                }
                if (e.isRepeatOrLongPress() || PlayerTime.now() - lastKeyAt[0] <= OK_REPEAT_MS) {
                    lastKeyAt[0] = PlayerTime.now()
                    rest.touch()
                    return@onKey true
                }
                liveHold = false
            } else if (down) liveHold = false
        }

        if (down && (!ok || PlayerTime.now() - lastKeyAt[0] > OK_REPEAT_MS)) okSpent[0] = false
        if (down) {
            lastKeyAt[0] = PlayerTime.now()

            rest.touch()
        }

        if (ok && okSpent[0]) {
            okSpent[0] = down
            return@onKey true
        }
        if (zap != null && !(subOpen && subEditing) && !(pickOpen && pickEditing)) {
            if (zap.digit(e.key, down)) return@onKey true
            if (ok && down && zap.typing) {
                okSpent[0] = true
                zap.commit()
                return@onKey true
            }
        }
        if (e.key in SEEK_KEYS) {
            seekHeld[0] = down
            if (!down) seekSpent[0] = false
        }

        if (!down && (e.key == Key.DirectionLeft || e.key == Key.DirectionRight)) panelRows.releaseStep()

        if (!down && holdDir != 0 && e.key in SEEK_KEYS) {


            val same = heldItem[0] == controller.value.itemId
            val again = same && ended && holdDir < 0
            holdDir = 0
            if (again || same && !changing && phase == PlayPhase.Ready) play.seekTo(holdTo)
            controller.setScrubbing(false)
            if (showOsd) bump()
            return@onKey true
        }

        if (e.key == Key.Captions) {
            if (!down) play.toggleSubtitle()
            return@onKey true
        }

        if (down && zap != null && (phase == PlayPhase.Error && side.page == null || !credits && !subOpen && !pickOpen)) {
            val free = phase == PlayPhase.Error || ended || !showOsd && panel == null && side.page == null && !stripOpen && skip == null
            val across = e.key == Key.DirectionLeft || e.key == Key.DirectionRight
            if (!((phase == PlayPhase.Error || ended) && across) && zap.key(e.key, free)) return@onKey true
        }

        if (phase == PlayPhase.Error && side.page == TvPanelItem.Line) {

            if (dir != null && down) side.lines.move(dir)
            return@onKey dir != null
        }
        if (phase == PlayPhase.Error || ended || credits) {
            return@onKey if (dir != null && down) groups.move(dir, g.focus) || true else dir != null
        }
        if (down && dir == null && !ok && !changing && (subOpen && !subEditing || pickOpen && !pickEditing) && mediaKey(e)) return@onKey true

        if (subOpen) {
            return@onKey if (subEditing) false else if (dir != null && down) groups.move(dir, g.focus) || true else dir != null
        }

        if (pickOpen) {
            return@onKey if (pickEditing) false else if (dir != null && down) groups.move(dir, g.focus) || true else dir != null
        }
        val onSkipLine = canSkipLine && groups.current == "wait-skip"

        if (onSkipLine && ok) return@onKey false
        if (onSkipLine && dir != null) return@onKey if (down) groups.move(dir, g.focus) || true else true

        if (changing) {
            val toggles = e.key == Key.MediaPlayPause || e.key == Key.MediaPlay || e.key == Key.MediaPause || e.key == Key.Spacebar
            val here = groups.current
            if (toggles || ok && panel == null && !stripOpen && (!showOsd || here == null || here in STILL_KEYS)) return@onKey true
        }
        if (!down) return@onKey false
        if (dir == null && !ok && (showOsd || panel != null || side.page != null || stripOpen || skip != null) && mediaKey(e)) return@onKey true
        when {

            skip != null -> {
                if (dir != null) {
                    dismissedSkip = skip.kind.name
                    runCatching { rootFocus.requestFocus() }
                    true
                } else false
            }

            stripOpen -> if (dir == null) false else {
                if (eps != null) groups.move(dir, g.focus) else side.grid.move(dir)
                true
            }

            side.page != null -> if (dir == null) false else {
                when {
                    side.page == TvPanelItem.Line -> side.lines.move(dir)
                    dir == TvDir.Up || dir == TvDir.Down -> side.sheet.move(dir)
                    else -> panelRows.step(side.sheet.current, if (dir == TvDir.Right) 1 else -1)
                }
                true
            }

            panel != null -> when (dir) {
                TvDir.Up, TvDir.Down -> groups.move(dir, g.focus) || true
                TvDir.Left, TvDir.Right -> {
                    rows.firstOrNull { it.key == groups.current }?.let { panelRows.step(it, if (dir == TvDir.Right) 1 else -1) }
                    true
                }
                null -> false
            }

            showOsd -> {
                bump()
                if (dir == null) false
                else if (groups.current == "osd-bar" && (dir == TvDir.Left || dir == TvDir.Right)) {
                    if (!changing && !seekSpent[0] && !com.gugaart.ui.tvbox.TvBoxLives.isLive(snap.itemId)) play.seekBy(if (dir == TvDir.Right) stepNow else -backNow)
                    true
                } else if (groups.current == TvChapterSpec.KEY && (dir == TvDir.Left || dir == TvDir.Right)) {

                    if (chapters.isNotEmpty() && !seekSpent[0]) chapterPick.step(if (dir == TvDir.Right) 1 else -1, chapterReached(chapters, play.chapterMs(rowClock.value.positionMs)), chapters.size)
                    true
                } else {
                    groups.move(dir, g.focus)
                    if (groups.current != TvChapterSpec.KEY) chapterPick.at = null
                    true
                }
            }

            else -> {
                val cmd = PlayerKeys.eventLike(e)?.let { PlayerKeys.resolve(it, KeyState(UiMode.Tv, controlsVisible = false, skipVisible = false, target = KeyTarget.Other)) }
                when (cmd) {
                    is PlayerKeyCommand.Seek -> { startSeek(cmd); true }
                    PlayerKeyCommand.PlayPause -> {

                        if (ok && zap == null && !changing && phase == PlayPhase.Ready && !snapNow.paused && wait.kind == WaitKind.None) {
                            okHold = true
                        } else if (ok && zap != null && !changing && phase == PlayPhase.Ready && com.gugaart.ui.tvbox.TvBoxLives.isLive(snap.itemId)) {
                            liveHold = true
                        } else {
                            controller.userGesture()
                            controller.togglePlay()
                            showControls("osd-play")
                        }
                        true
                    }
                    is PlayerKeyCommand.ShowControls -> {
                        if (wait.kind != WaitKind.Opening) showControls("osd-bar")
                        true
                    }
                    PlayerKeyCommand.Episodes -> {
                        openPanel(landing())
                        true
                    }
                    PlayerKeyCommand.Next -> { play.next(); true }
                    PlayerKeyCommand.Prev -> { play.prev(); true }
                    PlayerKeyCommand.Stop -> { play.exit(); true }
                    else -> false
                }
            }
        }
    }

    androidx.compose.runtime.CompositionLocalProvider(LocalTvGroups provides groups) {
        Box(
            Modifier.fillMaxSize().focusRequester(rootFocus).onPreviewKeyEvent(onKey).focusable().testTag(
                when {
                    snap.phase == PlayPhase.Error && spiderWait.waiting -> "tv-player-spider-wait"
                    snap.phase == PlayPhase.Error && autoSwitch.needLogin != null -> "tv-player-pan-login"
                    snap.phase == PlayPhase.Error && autoSwitch.switching -> "tv-player-switching"
                    snap.phase == PlayPhase.Error -> "tv-player-error"
                    subOpen -> "tv-player-subsearch"
                    pickOpen -> "tv-player-dmpick"
                    stripOpen -> "tv-player-strip"
                    panel != null -> "tv-player-panel-${panel.id}"
                    showOsd -> "tv-player-osd"
                    else -> "tv-player"
                },
            ),
        ) {
            val waitDim = if (waitShown.kind != WaitKind.None) PlayerSpec.BUFFER_DIM else if (snap.paused && snap.phase == PlayPhase.Ready && !changing) PlayerSpec.PAUSE_DIM else 0f
            val waits = waitShown.kind != WaitKind.None
            when {
                snap.phase == PlayPhase.Error && spiderWait.waiting -> TvPlayerSpiderWait(play)
                snap.phase == PlayPhase.Error && autoSwitch.needLogin != null -> TvPlayerPanLogin(play, autoSwitch.needLogin)
                snap.phase == PlayPhase.Error && autoSwitch.switching -> TvPlayerSwitching(play, snap, openingArt(snap.itemId, art))
                snap.phase == PlayPhase.Error -> {
                    TvPlayerError(play, snap, onLines = openLines, retried = retried, onManualRetry = {
                        retried++
                        spiderWait.onManualRetry()
                    })
                    if (side.page == TvPanelItem.Line) TvErrorLines(panelRows, side)
                }
                ended || credits -> TvPlayerNext(play, if (ended) over.snap else snap, if (ended) over.art else art, live = credits, duration = duration, engine = { m -> if (credits) Picture(play, snap, danmaku, slots, m, dim = 0f, danmakuTop = 0.dp, duration = duration) }, onStay = stayInCredits)
                else -> {


                    val aside = panel != null && !subOpen && !pickOpen && !stripOpen
                    if (aside) TvPanelPaper()
                    Picture(
                        play, snap, danmaku, slots,
                        if (aside) Modifier.padding(start = TvPlayerSpec.INSET, top = TvPlayerSpec.INSET).size(TvPlayerSpec.VIDEO_W, TvPlayerSpec.VIDEO_H).clipToBounds() else Modifier.fillMaxSize(),
                        waitDim, danmakuTop = if (showOsd) 170.dp else 0.dp, duration = duration,
                    )
                    when {
                        subOpen -> {

                            if (waits) Box(Modifier.fillMaxSize().padding(start = TvSubtitleSearchSpec.WIDTH)) { TvWaitBlock(waitShown, speed, small = true) }
                            TvSubtitleSearch(subSearch!!, subEditing, { subEditing = it }, subExpanded, { subExpanded = it }) {
                                subEditing = false
                                subExpanded = null
                                com.gugaart.ui.subtitle.SubtitleSearchBoard.close()
                            }
                        }
                        pickOpen -> {

                            if (waits) Box(Modifier.fillMaxSize().padding(start = TvDanmakuPickerSpec.WIDTH)) { TvWaitBlock(waitShown, speed, small = true) }
                            TvDanmakuPicker(danmaku, dmSearch, snap.itemId, pickEditing, { pickEditing = it }) {
                                pickEditing = false
                                com.gugaart.ui.player.DanmakuPickerBoard.open = false
                            }
                        }
                        stripOpen -> {

                            if (waits) Box(Modifier.fillMaxWidth().height(STRIP_CLEAR)) { TvWaitBlock(waitShown, speed, small = true) }
                            if (eps != null) TvEpisodeStrip(eps, snap) { id ->
                                closePanel()
                                g.playEpisode(id)
                            } else panelRows.grid?.let { grid ->
                                TvEpisodeGridStrip(grid, side.grid) { n ->

                                    closePanel()
                                    if (n != grid.current) grid.play(n)
                                }
                            }
                        }
                        aside -> {

                            TvPanelPage(play, rowSnap, panelRows, side, rowClock, rowDuration, rowHeat, speed, waitShown) {
                                if (waits) TvWaitBlock(waitShown, speed, small = true, onSkip = skipLine.takeIf { canSkipLine })
                            }
                        }
                        else -> {

                            Fading(waits && !seekShown && waitShown.kind != WaitKind.Opening, Modifier.matchParentSize()) {
                                TvWaitBlock(landed?.let { waitShown.copy(headline = "跳转到 ${Rules.clock(it.toLong())}") } ?: waitShown, speed, small = false, onSkip = skipLine.takeIf { canSkipLine })
                            }
                            TvPlayerControls(
                                play, rowSnap, art, rowClock, rowDuration, rowHeat,
                                osd = showOsd, seek = if (seekShown) TvSeek(holdFrom, holdTo, holdDir, holdLevel) else null,
                                rows = panelRows.osdRows(::openPanel), seekStepSec = seekStepSec, speed = speed, sleepLeft = sleepLeft,
                                chapters = chapters, pick = chapterPick, quiet = !waits, bump = bump,
                            )

                            Fading(skip != null, Modifier.align(Alignment.BottomEnd)) { if (skip != null) TvSkipPill(skip.label, raised = seekShown, reach = com.gugaart.ui.player.rememberSubtitleReach(play, snap)) { play.skip() } }

                            TvPlayerOpening(play, snap, openingArt(snap.itemId, art), waitShown, resumeMs, speed, onSkip = skipLine, onLines = openLines, up = waitShown.kind == WaitKind.Opening)
                        }
                    }
                }
            }
            Fading(boostFrom != null, Modifier.align(Alignment.TopStart).padding(TvPlayerSpec.INSET)) {
                BasicText(
                    "${com.gugaart.ui.player.rateLabel(maxOf(TvPlayerSpec.HOLD_RATE, boostFrom ?: 1.0))} 播放中",
                    Modifier.background(TvPlayerSpec.DARK.copy(alpha = 0.8f)).padding(horizontal = 24.dp, vertical = 12.dp).testTag("tv-hold-rate"),
                    style = Guga.song(28.sp, androidx.compose.ui.text.font.FontWeight.Bold, Guga.colors.ink),
                )
            }
            Fading(holdDir != 0 && (subOpen || pickOpen || stripOpen) && snap.phase == PlayPhase.Ready && !credits, Modifier.align(Alignment.TopEnd)) { TvSeekNote(holdFrom) { holdTo } }
            val noteLeft = if (subOpen) TvSubtitleSearchSpec.WIDTH + 48.dp else if (pickOpen) TvDanmakuPickerSpec.WIDTH + 48.dp else if (panel != null) TvPlayerSpec.INSET + 96.dp else 96.dp

            if (zap != null) TvLiveBanner(zap, bare, if (ended) TvPlayerSpec.LIVE_ENDED_LEFT else noteLeft, if (ended) 60.dp else if (showOsd) 200.dp else if (panel != null) TvPlayerSpec.INSET + 60.dp else 60.dp, Modifier.align(Alignment.TopStart))


            TvPlayerNotice(
                play, controls = showOsd, on = !seekShown && snap.phase != PlayPhase.Error && !ended && !credits,
                opening = waitShown.kind == WaitKind.Opening,
                left = noteLeft,

                top = if (panel != null) TvPlayerSpec.INSET + 272.dp else if (zap != null) TvPlayerSpec.LIVE_NOTICE_TOP else 272.dp,
            )

            TvRestLayer(rest, still = snap.paused && snap.phase == PlayPhase.Ready && !changing && !credits && panel == null && side.page == null && !stripOpen && !subOpen && !pickOpen, picking = picking)
        }
    }
}


private const val QUIET_KEYS_MS = 1_500.0


private const val OK_REPEAT_MS = 1_000.0


private val STILL_KEYS = setOf("osd-bar", TvChapterSpec.KEY, "osd-play")


private val SEEK_KEYS = setOf(Key.DirectionLeft, Key.DirectionRight, Key.MediaFastForward, Key.MediaRewind)
private val NO_HEAT = FloatArray(0)


private val STRIP_CLEAR = 420.dp


private suspend fun com.gugaart.ui.tvbox.TvLineListState.takeFocus() {
    repeat(12) {
        if (!hasFocus) focus()
        delay(25)
    }
}


@Composable
private fun openingArt(itemId: String, art: Art): Art =
    if (art.backdrop != null || art.poster != null) art else remember(itemId, art) { com.gugaart.ui.tvbox.TvBoxRef.parse(itemId)?.let(com.gugaart.ui.tvbox.TvBoxDetails::get)?.pic?.let { art.copy(poster = it) } ?: art }

internal fun kotlinx.coroutines.CoroutineScope.launchFocus(registry: com.gugugaga.ds.focus.FocusRegistry, key: String) {
    launch { registry.awaitRequest(key) }
}


internal suspend fun com.gugugaga.ds.focus.FocusRegistry.awaitRequest(key: String): Boolean {
    repeat(40) {
        if (isAttached(key) && request(key)) return true
        delay(25)
    }
    return false
}





@Composable
private fun Picture(play: PlaySession, snap: PlayerSnapshot, danmaku: PlayerDanmaku, slots: PlayerSlots, modifier: Modifier, dim: Float, danmakuTop: Dp, duration: Double) {
    val controller = play.controller
    val engine by controller.engineFlow.collectAsState()
    val settings by danmaku.settingsState.collectAsState()
    val render = remember(settings) { danmaku.prefsNow().render }
    val paper = TvPlayerSpec.DARK
    val dark = rememberDim(dim)
    val darker by remember(dark) { androidx.compose.runtime.derivedStateOf { dark.value > 0f } }
    Box(modifier.testTag(if (snap.paused) "tv-player-picture-paused" else "tv-player-picture")) {
        LocalPlayerStill.current?.let { still -> Canvas(Modifier.matchParentSize()) { drawCover(still, Framing(0.5f, 0.12f)) } }
        com.gugaart.ui.player.GugaVideoSurface(engine, Modifier.matchParentSize()) { VeilLayer(controller.veil) }

        val tvClient = LocalGraph.current.session.session.collectAsState().value?.client
        val coverArt = remember(snap.item, tvClient) { snap.item?.let { tvClient?.artOf(it) } ?: Art() }
        NewItemCover(snap.itemId, snap.phase, coverArt)
        (com.gugaart.ui.player.LocalDanmakuSlotOverride.current ?: slots.danmaku)?.let { dm ->
            val holding = rememberUpdatedState(snap.holding)
            val dur = rememberUpdatedState(duration)

            com.gugaart.ui.player.PersonMaskBox(
                engine, snap.paused, com.gugaart.ui.player.danmakuDrawing(danmaku, render.enabled), Modifier.matchParentSize(),
                pixels = snap.videoSize?.let { it.width * it.height } ?: 0, onTooSlow = { play.flash(com.gugaart.ui.player.PEOPLE_TOO_SLOW_LINE) }, shape = com.gugaart.ui.player.rememberShownShape(play),
            ) {
                dm(DanmakuHost(snap.itemId, snap.item, controller.presentationClock, holding, render.enabled, dur, UiMode.Tv), Modifier.matchParentSize().padding(top = danmakuTop))
            }
        }
        if (darker) Box(Modifier.matchParentSize().drawBehind { drawRect(paper, alpha = dark.value) })


        com.gugaart.ui.player.FormatFlash(snap, 1.6f, Modifier.align(Alignment.TopStart).padding(start = 96.dp, top = 200.dp), notes = !play.noticeShowing)
    }
}
