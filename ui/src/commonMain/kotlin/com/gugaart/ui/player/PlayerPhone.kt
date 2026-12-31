package com.gugaart.ui.player

import com.gugaart.ui.subtitle.SubtitleSearchHost
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.gugaart.ui.components.TextLink
import com.gugaart.ui.components.drawCover
import com.gugaart.ui.components.holdTouches
import com.gugaart.ui.data.Art
import com.gugaart.ui.data.Framing
import com.gugaart.ui.data.artOf
import com.gugaart.ui.screens.LocalPreset
import com.gugaart.ui.theme.Guga
import com.gugaart.ui.theme.PressSpec
import com.gugugaga.app.nav.Route
import com.gugugaga.app.player.AutoNextState
import com.gugugaga.app.player.ControlsVisibility
import com.gugugaga.app.player.DanmakuHost
import com.gugugaga.app.player.PlayController
import com.gugugaga.app.player.PlayPhase
import com.gugugaga.app.player.PlayerDanmaku
import com.gugugaga.app.player.PlayerSlots
import com.gugugaga.app.player.SurfaceGestures
import com.gugugaga.app.player.VeilLayer
import com.gugugaga.app.player.playerGestures
import com.gugugaga.app.settings.playbackPrefs
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.ds.focus.LocalBackDispatcher
import com.gugugaga.ds.icons.GuguIcon
import com.gugugaga.ds.icons.Icon
import com.gugugaga.ds.physics.pressGraphics
import com.gugugaga.ds.physics.pressable
import com.gugugaga.ds.physics.rememberPressState
import com.gugugaga.ds.theme.UiMode
import kotlinx.coroutines.delay








@Composable
fun PlayerPhone(play: PlaySession, danmaku: PlayerDanmaku, slots: PlayerSlots) {
    val g = LocalGraph.current

    val coreVisible = remember(play) { coreWordVisible(coreOptionsFor(play, g)) }
    val controller = play.controller
    val colors = Guga.colors
    val preset = LocalPreset.current
    val scope = rememberCoroutineScope()
    val raw by androidx.compose.runtime.key(controller) { controller.snapshot.collectAsState() }
    val spiderWait = com.gugaart.ui.tvbox.rememberTvBoxSpiderWait(play, raw)

    val autoSwitch = com.gugaart.ui.tvbox.rememberTvBoxAutoSwitch(play, raw, spiderWait.waiting)

    val failover = raw.phase == PlayPhase.Error && !spiderWait.waiting && autoSwitch.needLogin == null && autoSwitch.switching
    val snap by rememberUpdatedState(play.withQueue(if (failover) raw.copy(phase = PlayPhase.Loading) else raw))


    val clock = controller.clock.collectAsState()
    val clockDuration = remember(clock) { derivedStateOf { clock.value.durationMs } }
    val engine by controller.engineFlow.collectAsState()
    RememberShaderApply(play)
    RememberSecondSubtitleApply(play)
    val settings by danmaku.settingsState.collectAsState()
    val appSettings by g.settings.state.collectAsState()
    val keyPrefs by com.gugaart.ui.screens.settings.rememberGugaStore().prefs.collectAsState()
    val seekStepSec = remember(appSettings) { appSettings.playbackPrefs.seekStepSec.coerceAtLeast(1) }
    val stepNow = rememberUpdatedState(seekStepSec * 1_000.0)
    val backStepSec = BackStep.of(seekStepSec)
    val backNow = rememberUpdatedState(backStepSec * 1_000.0)
    val danmakuConfigured = com.gugaart.ui.danmaku.rememberDanmakuConfigured()
    val danmakuUnconfigured = (danmaku.state.phase == com.gugugaga.danmaku.match.DanmakuPhase.Unconfigured || !danmakuConfigured) &&
        LocalDanmakuSlotOverride.current == null &&
        DanmakuPickerBoard.stateOverride == null
    val render = remember(settings) { danmaku.prefsNow().render }
    val controls = remember { ControlsVisibility(scope, 3_000) { controller.noteUserActivity() } }
    var opened by remember { mutableStateOf(PlayerPanel.of(preset.playerPanel)) }
    LocalPlayerPanelDriver.current?.let { driver -> LaunchedEffect(driver.value) { opened = PlayerPanel.of(driver.value) } }
    var dismissedNext by remember(snap.itemId) { mutableStateOf(false) }
    var locked by remember { mutableStateOf(preset.playerLocked) }

    var lockShown by remember { mutableStateOf(true) }
    var lockSeq by remember { mutableIntStateOf(0) }
    var lockHeld by remember { mutableStateOf(false) }
    val wakeLock: () -> Unit = {
        lockShown = true
        lockSeq++
    }
    LaunchedEffect(locked, lockSeq, lockHeld) {
        if (!locked) return@LaunchedEffect
        lockShown = true

        if (lockHeld || preset.playerLocked || preset.playerPin) return@LaunchedEffect
        delay(PhoneLock.SHOW_MS)
        lockShown = false
    }
    val playing = snap.phase == PlayPhase.Ready && !snap.paused
    val duration = clockDuration.value.takeIf { it > 0 } ?: snap.resolved?.durationMs?.toDouble() ?: 0.0

    val lockedNow = rememberUpdatedState(locked)
    val durationNow = rememberUpdatedState(duration)

    val edges = rememberSystemEdges()
    val edgesNow = rememberUpdatedState(edges)
    val leave: () -> Unit = { g.nav.handleBack() }
    val retryHold = remember(scope) { RetryHold(scope) }
    val gestures = remember(controller) {
        GugaGestures(controller, play.platform, play.prefs, controls, scope, seek = play::seekTo, toggle = play::togglePlay, locked = { lockedNow.value }, duration = { durationNow.value }, onSingleTap = {
            if (opened != null) opened = null else controls.toggle()
        }, stepMs = { stepNow.value }, onLockedTouch = wakeLock, edges = { edgesNow.value }, backMs = { backNow.value })
    }
    val gesturesSink = LocalPlayerGesturesSink.current
    androidx.compose.runtime.SideEffect { gesturesSink?.invoke(gestures) }


    var onTimeline by remember { mutableStateOf(false) }
    val onPicture by remember(gestures) { derivedStateOf { gestures.busy } }
    val fingerBusy = onTimeline || onPicture
    val chapters = rememberChapters(snap)
    WhenChaptersGone(chapters) { if (opened == PlayerPanel.Chapters) opened = null }
    val castFits = com.gugaart.ui.cast.castPanelFits(snap.itemId)
    LaunchedEffect(castFits, opened) { if (!castFits && opened == PlayerPanel.Cast) opened = null }

    val inWindow = play.platform.pictureInPicture?.active == true && !com.gugaart.ui.theme.LocalPhoneHost.current.pipInPage
    val wanted = effectivePanel(opened.takeIf { it != PlayerPanel.Chapters || chapters.isNotEmpty() }, snap.autoNext, snap.next != null, dismissedNext)
    val panelLive = if (inWindow) null else wanted
    val panel = if (fingerBusy) remember { panelLive } else panelLive
    val closePanel = {
        if (panel == PlayerPanel.Next) dismissedNext = true
        opened = null
    }

    val awake = playing || snap.phase == PlayPhase.Preparing || snap.phase == PlayPhase.Loading
    LaunchedEffect(awake) { play.platform.keepAwake(awake) }
    DisposableEffect(play) {
        play.platform.playerVisible(true)
        onDispose {
            play.platform.playerVisible(false)
            play.platform.keepAwake(false)
        }
    }

    var dragging by remember { mutableStateOf(false) }
    var dragTail by remember { mutableStateOf(false) }

    var dragRise by remember { mutableStateOf(0.dp) }
    LaunchedEffect(dragging) {
        if (dragging) dragTail = true else {
            delay(GugaGestures.SETTLE_MS)
            dragTail = false
        }
    }

    var keySeq by remember { mutableIntStateOf(0) }
    var keysHeld by remember { mutableStateOf(false) }
    LaunchedEffect(keySeq) {
        keysHeld = keySeq > 0
        delay(KEYS_HELD_MS)
        keysHeld = false
    }

    val waiting = rememberPlayWait(play, snap, scrubbing = fingerBusy || gestures.step != null)
    val wait = waiting.now
    val waitShown = if (preset.playerBuffer && waiting.shown.kind == WaitKind.None) PlayWait(WaitKind.Buffering, "缓冲中", null, canSkip = false)
        else if (failover) waiting.shown.copy(fact = "当前线路无法播放，正在切换", canSkip = false) else waiting.shown
    val waits = waitShown.kind != WaitKind.None && !fingerBusy && !keysHeld && gestures.step == null

    val changing = wait.kind == WaitKind.Opening || wait.kind == WaitKind.Moving || wait.kind == WaitKind.Recovering
    val another = wait.kind == WaitKind.Opening || changingItem(snap)

    val castingNow = com.gugaart.ui.cast.AirPlayVideo.host != null && com.gugaart.ui.cast.AirPlayVideo.castFor(controller) != null
    val runs = playing || changing && wait.kind != WaitKind.Opening
    val held = onTimeline || gestures.holdsControls
    LaunchedEffect(runs, panel, castingNow, held) {
        controls.canHide = runs && panel == null && !preset.playerPin && !castingNow && !held
        if (castingNow) controls.bump()
    }
    LaunchedEffect(preset.playerControls, snap.phase) { if (!preset.playerControls && snap.phase == PlayPhase.Ready) controls.hide() }
    val client = g.session.session.collectAsState().value?.client
    val shownItem = if (another) waitedItem(snap) ?: remember(snap.itemId) { g.queries.cachedItem(snap.itemId) } else snap.item
    val art = com.gugaart.ui.tvbox.rememberTvBoxPlayerArt(snap.itemId, remember(shownItem, client) { shownItem?.let { client?.artOf(it) } ?: Art() })
    val heat = LocalHeatPreview.current ?: remember(danmaku.heat) { heatDots(danmaku.heat?.model?.values) }
    val shown = shownMarkers(play, snap)
    val marks = remember(shown) { listOfNotNull(shown.intro?.endMs?.toDouble(), shown.credits?.startMs?.toDouble()) }

    val resumeMs = if (!another) 0L else remember(snap.itemId, shownItem, snap.phase, play.asked) {
        play.positionMs().takeIf { snap.switching == null && it > 1_000 } ?: resumeOf(shownItem, askedStart(snap, play.asked))
    }
    val position: () -> Double = if (another) { { resumeMs.toDouble() } } else { { clock.value.positionMs } }

    val railPosition: () -> Double = { gestures.aimMs ?: position() }

    val rowSnap = if (!changing) snap else remember(snap, another, shownItem) {
        if (another) snap.copy(paused = false, item = shownItem, resolved = snap.resolved?.takeIf { it.itemId == snap.itemId }) else snap.copy(paused = false)
    }

    val speed = rememberNetSpeed(play.controller)
    val showControls = controls.visible && !locked


    val side = Guga.dimens.sideInset
    val stripBottom = maxOf(10.dp, com.gugaart.ui.theme.LocalPhoneInsets.current.bottom - 8.dp)


    val win = com.gugugaga.ds.theme.LocalWindowDp.current
    val portrait = win.height > win.width
    val topInset = if (portrait) com.gugaart.ui.theme.LocalPhoneInsets.current.top else 0.dp

    if (com.gugaart.ui.cast.AirPlayVideo.host != null) LaunchedEffect(controller) {
        val t0 = kotlin.time.TimeSource.Monotonic.markNow()
        com.gugaart.ui.cast.AirPlayVideo.watch(controller) { t0.elapsedNow().inWholeMilliseconds }
    }
    val airCast = com.gugaart.ui.cast.AirPlayVideo.castFor(controller)
    LaunchedEffect(airCast != null) { if (airCast != null) opened = null }


    val formatFlash = rememberFormatFlash(rowSnap)
    val belowBadges = remember(rowSnap.resolved?.mediaSource, rowSnap.audioIndex) { if (formatNoteLine(formatBadges(rowSnap.resolved?.mediaSource, rowSnap.audioIndex, DeviceAv.caps)) == null) BELOW_BADGES else BELOW_BADGE_NOTE }

    val pip = play.platform.pictureInPicture?.takeIf { com.gugaart.ui.theme.LocalPhoneHost.current.pipInPage && it.active }

    val noted = airCast != null || pip != null
    val barBottom = phoneTopBarBottom(portrait, topInset)


    val lines = com.gugaart.ui.tv.player.rememberTvPanelLines(play, snap, wait, g, active = panel == PlayerPanel.Quality || snap.phase == PlayPhase.Error || retryHold.page != null)

    val retried = retryHold.page?.takeIf { snap.phase != PlayPhase.Ready }
    if (snap.phase == PlayPhase.Error || retried != null) {
        val ask = autoSwitch.needLogin
        Box(Modifier.fillMaxSize().systemEdgeBack(edges, leave)) {
            when {
                spiderWait.waiting -> SpiderWaitPage(play)
                ask != null && retried == null -> PanLoginPage(play, ask)
                else -> ErrorPage(play, retried ?: snap, lines, retrying = retried != null, onManualRetry = { retryHold.start(snap); spiderWait.onManualRetry() })
            }
        }
        return
    }

    val over = rememberEndedLook(play, snap.phase == PlayPhase.Ended && snap.autoNext == AutoNextState.Idle && snap.switching == null && !play.rollingOn, snap, art)
    if (over.up) {
        Box(Modifier.fillMaxSize().systemEdgeBack(edges, leave)) {
            ReopeningPicture(play)
            EndedPage(play, over.snap, over.art)
        }
        return
    }


    val thumbs = rememberSeekThumbs()


    val item = snap.itemId

    LaunchedEffect(item) { gestures.landStep() }

    val surface = remember(gestures, item) {
        object : SurfaceGestures by gestures {
            override fun onSeekCommit(target: Double) = if (controller.stillOn(item) && !lockedNow.value) gestures.onSeekCommit(target) else gestures.onSeekCancel()
        }
    }
    val strip: @Composable (Modifier) -> Unit = { m ->
        Column(m) {

            if (com.gugaart.ui.tvbox.TvBoxLives.isLive(snap.itemId)) Box(Modifier.fillMaxWidth().height(PlayerSpec.RAIL_BOX), contentAlignment = Alignment.CenterStart) {
                LiveWord(Guga.song(15.sp, FontWeight.Black, colors.ink))
            } else key(item) {
                Timeline(
                    railPosition, if (another) 0.0 else duration, if (another) NO_HEAT else heat, if (another) emptyList() else marks,
                    onScrubStart = { dragging = true; thumbs.prepare(play, g); controller.setScrubbing(true); controls.bump() },
                    onScrub = { controller.scrubTo(it) },
                    onScrubEnd = {

                        dragging = false
                        controller.setScrubbing(false)
                        if (controller.stillOn(item)) play.seekTo(it)
                        controls.bump()
                    },
                    thumbAt = thumbs::image,

                    onCancel = { dragging = false; if (controller.stillOn(item)) controller.scrubCancel() else controller.setScrubbing(false) },

                    onTouch = { if (it) gestures.landStep(); onTimeline = it },
                    chapters = chapters,
                    onRise = { dragRise = it },
                )
            }
            androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
            val hasEpisodes = LocalPlayerEpisodes.current != null || snap.episodes.isNotEmpty()
            val words = PlayerPanel.words(hasEpisodes, chapters.isNotEmpty(), com.gugaart.ui.tvbox.TvBoxLives.isLive(snap.itemId))
            val chapterNow by remember(chapters, clock) { derivedStateOf { chapterIndexAt(chapters, play.chapterMs(clock.value.positionMs)) } }
            val values = words.map { p ->
                when (p) {
                    PlayerPanel.Eps -> rowSnap.item?.let { e -> e.indexNumber?.let { episodeWord(it, e.name) } }
                    PlayerPanel.Channels -> com.gugaart.ui.tvbox.TvBoxLives.placeOf(snap.itemId)?.name
                    PlayerPanel.Chapters -> chapterCount(chapters, chapterNow)
                    PlayerPanel.Sub -> subtitleWordValue(snap)
                    PlayerPanel.Audio -> audioWordValue(snap)
                    PlayerPanel.Speed -> rateLabel(snap.rate)
                    PlayerPanel.Quality -> qualityWordValue(snap, lines)
                    PlayerPanel.Core -> if (coreVisible) engineShort(snap.engineId) else null
                    PlayerPanel.Dm -> if (danmakuUnconfigured) "未配置" else if (render.enabled) "开" else "关"
                    PlayerPanel.Next, PlayerPanel.Cast -> null
                }
            }

            fun most(p: PlayerPanel) = if (p == PlayerPanel.Quality && lines != null) 96f else Float.POSITIVE_INFINITY

            val dmWarns = danmakuUnconfigured || slots.danmakuWarns?.invoke() == true && !DanmakuFinder.showing(danmaku, snap.itemId)
            val measurer = androidx.compose.ui.text.rememberTextMeasurer(cacheSize = 16)
            val valueStyle = Guga.note(WordSpec.VALUE)
            val density = androidx.compose.ui.platform.LocalDensity.current

            fun wide(text: String) = with(density) { measurer.measure(text, valueStyle, softWrap = false, maxLines = 1).size.width.toDp().value } + 1f
            val row = wordRow(
                maxWidth.value, words.map { it.word.length }, words.zip(values).mapNotNull { (p, v) -> v?.let { minOf(wide(it), most(p)) } }, with(density) { WordSpec.SIZE.toDp().value },
                unset = if (danmakuUnconfigured) values.lastOrNull()?.let(::wide) else null, dot = dmWarns,
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                for ((i, p) in words.withIndex()) {
                    val value = values[i]
                    val unset = p == PlayerPanel.Dm && danmakuUnconfigured
                    FunctionWord(
                        p,
                        value.takeIf { row.valueMax != null || (unset && row.unset) },
                        panel == p,
                        warn = p == PlayerPanel.Dm && dmWarns,
                        onClick = {
                            if (p == PlayerPanel.Dm && danmakuUnconfigured) {
                                g.nav.navigate(Route.Settings("danmaku"))
                            } else {
                                opened = if (opened == p) null else p
                                controls.bump()
                            }
                        },
                        word = if (p == PlayerPanel.Core && !coreVisible) INFO_WORD else if (p == PlayerPanel.Quality && lines != null) LINE_WORD else p.word,
                        valueMax = minOf(most(p), row.valueMax ?: Float.POSITIVE_INFINITY).dp,
                        wordSize = with(density) { row.size.dp.toSp() },
                        spaced = row.spaced,
                        said = value,
                    )
                }
            }
            }
        }
    }

    val picture: @Composable BoxScope.(Boolean) -> Unit = { inset ->

        LocalPlayerStill.current?.let { still -> Canvas(Modifier.matchParentSize()) { drawCover(still, Framing(0.5f, 0.3f)) } }
        com.gugaart.ui.player.GugaVideoSurface(engine, Modifier.matchParentSize().reportPictureRect()) { VeilLayer(controller.veil) }


        val covering = rememberCovering(snap.itemId, snap.phase)
        PictureCover(snap.itemId, snap.phase, art, covering)
        AudioOnlyCover(art, caption = !showControls && !inset && !waits)


        (LocalDanmakuSlotOverride.current ?: slots.danmaku)?.let { dm ->
            val holding = rememberUpdatedState(snap.holding)
            val dur = rememberUpdatedState(duration)
            val top by androidx.compose.animation.core.animateDpAsState(phoneDanmakuTop(inset, showControls, barBottom + 2.dp), androidx.compose.animation.core.tween(220), label = "dm-top")

            PersonMaskBox(
                engine, snap.paused, danmakuDrawing(danmaku, render.enabled), Modifier.matchParentSize(),
                pixels = snap.videoSize?.let { it.width * it.height } ?: 0, onTooSlow = { play.flash(PEOPLE_TOO_SLOW_LINE) }, shape = rememberShownShape(play),
            ) {
                dm(DanmakuHost(snap.itemId, snap.item, controller.presentationClock, holding, render.enabled, dur, UiMode.Phone), Modifier.matchParentSize().padding(top = top).padding(horizontal = side))
            }
        }

        val dim = rememberDim(
            when {
                covering -> 0f
                waits -> PlayerSpec.BUFFER_DIM
                snap.paused && snap.phase == PlayPhase.Ready && !changing -> PlayerSpec.PAUSE_DIM
                else -> 0f
            },
        )
        key(surface) {
            Box(
                Modifier.matchParentSize().drawBehind { if (dim.value > 0f) drawRect(colors.paper, alpha = dim.value) }.playerGestures(surface, touchGestures = true).watchTouches(gestures).systemEdgeBack(edges, leave).testTag(if (snap.paused) "player-picture-paused" else "player-picture"),
            )
        }


        val edges = rememberFade(!inset && showControls, instant = locked)
        if (edges.on) PhoneEdgeScrim(barBottom, PlayerSpec.STRIP + stripBottom, Modifier.matchParentSize(), ink = { edges.value })

        if (pip != null) PhonePipNote(onBack = { pip.toggle() }, Modifier.matchParentSize(), waiting = if (waits) pipWaitLine(waitShown) else null)

        airCast?.let { cast ->
            PhoneAirPlayNote(cast, play, clock, duration, stepMs = stepNow.value, onStop = { com.gugaart.ui.cast.AirPlayVideo.stop(controller) }, Modifier.matchParentSize())
        }

        Fading(waits && !noted, Modifier.align(Alignment.TopCenter).fillMaxHeight(), instant = noted) {

            PhoneWaitBlock(
                waitShown, speed, center = if (inset || portrait) 0.5f else 0.45f, below = if (inset) phoneTopBarBottom(portrait = false, 0.dp) else barBottom,
                onSkip = if (waitShown.canSkip && !locked) { { com.gugaart.ui.tvbox.skipTvBoxLine(play) } } else null,
            )
        }



        val flashTop = 8.dp + if (inset) phoneTopBarBottom(portrait = false, 0.dp) else barBottom
        val flashStart = 16.dp + if (inset) 0.dp else side
        FormatFlash(rowSnap, 1f, Modifier.align(Alignment.TopStart).padding(start = flashStart, top = flashTop, end = 16.dp), state = formatFlash)
        Column(Modifier.align(Alignment.TopStart).padding(start = flashStart, top = flashTop + belowBadges), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (!locked) com.gugaart.ui.subtitle.AutoBestFlash(play, controls = showControls || inset, scale = 1f, maxWidth = 380.dp)
            PlayerNoticeFlash(play, 1f, maxWidth = 380.dp)
        }
        if (locked) {

            AnimatedVisibility(
                lockShown, Modifier.align(Alignment.BottomStart).padding(start = 12.dp + side, bottom = 96.dp),
                enter = fadeIn(tween(120)), exit = fadeOut(tween(PhoneLock.FADE_MS)),
            ) {
                PhoneLockChip(onHold = { lockHeld = it }, onUnlock = { locked = false; controls.bump() })
            }
        }

        Fading(!locked && (showControls || inset) && !gestures.barAway, Modifier.align(Alignment.TopStart).fillMaxWidth(), instant = locked) {
            PhoneTopBar(
                play, rowSnap, art, speed, position, inset, portrait, topInset, side, casting = airCast != null, inPip = pip != null,
                onCast = { opened = if (opened == PlayerPanel.Cast) null else PlayerPanel.Cast },
                onLock = { lockShown = true; locked = true; opened = null },
                onUse = { controls.bump() },
            )
        }

        Box(Modifier.matchParentSize().padding(horizontal = if (inset) 0.dp else side)) { EdgeHints(gestures, top = if (inset) 0.dp else topInset) }


        val skip = snap.skip.takeIf { !locked }
        var tall by remember { mutableStateOf(0.dp) }
        if (inset) Box(Modifier.matchParentSize().then(with(androidx.compose.ui.platform.LocalDensity.current) { Modifier.onSizeChanged { tall = it.height.toDp() } }))
        val reach = rememberSubtitleReach(play, snap)
        val low = if (inset) 12.dp else PlayerSpec.STRIP + stripBottom + 8.dp
        val area = if (inset) tall else win.height

        val roof = area - (if (inset) phoneTopBarBottom(portrait = false, 0.dp) else barBottom) - PlayerSpec.SKIP_TALL
        val above by androidx.compose.animation.core.animateDpAsState(
            reach.standing(low, PlayerSpec.SKIP_TALL, area, 6.dp).coerceAtMost(maxOf(low, roof)),
            androidx.compose.animation.core.tween(PressSpec.OSD_OUT_MS), label = "skip-above",
        )
        Fading(
            skip != null,
            Modifier.align(Alignment.BottomEnd).padding(end = 16.dp + if (inset) 0.dp else side, bottom = above),
            instant = locked,
        ) {
            if (skip == null) return@Fading
            val press = rememberPressState()
            Row(
                Modifier.pressGraphics(press).background(colors.inkWell)
                    .pressable(press, label = skip.label) { play.skip() }.padding(horizontal = 14.dp, vertical = 9.dp).testTag("player-skip"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                BasicText(skip.label, style = Guga.song(13.sp, FontWeight.Bold), maxLines = 1)
                Icon(GuguIcon.ChevronRight, colors.ink, 12.dp)
            }
        }
    }



    val back = LocalBackDispatcher.current
    val panelNow = rememberUpdatedState(panel)
    val closeNow = rememberUpdatedState(closePanel)
    DisposableEffect(back, play) {
        val un = back.push {
            if (panelNow.value != null) {
                closeNow.value()
                true
            } else {
                if (lockedNow.value) wakeLock()
                lockedNow.value
            }
        }
        onDispose { un() }
    }


    @Composable
    fun DragLift(gap: androidx.compose.ui.unit.Dp, tall: androidx.compose.ui.unit.Dp) =
        LingeringLift(play, if (dragging && tall > 0.dp) ((dragRise - gap) / tall).toDouble().coerceIn(0.0, PlayerSpec.LIFT_MOST) else 0.0)


    val panelSnap = if (fingerBusy) snap.copy(autoNext = AutoNextState.Idle) else snap

    val nextLeft = if ((if (inWindow) wanted else panel) == PlayerPanel.Next) rememberNextCount(play, panelSnap, position, panelSnap.resolved?.durationMs?.toDouble() ?: 0.0) else null
    Box(Modifier.fillMaxSize().systemEdgeBack(edges, leave).testTag(if (failover) "player-switching" else "player-phone")) {
        if (panel != null && portrait && LocalViewportMode.current == ViewportMode.Inset) {

            DragLift(4.dp, win.width * 9 / 16)
            Column(Modifier.fillMaxSize().testTag("player-portrait-panel")) {
                Box(Modifier.fillMaxWidth().height(topInset).background(colors.paper))
                Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clipToBounds()) { picture(true) }
                strip(Modifier.fillMaxWidth().background(colors.paper).padding(horizontal = 16.dp, vertical = 4.dp))
                Column(Modifier.weight(1f).fillMaxWidth().background(colors.paper).padding(start = 18.dp, end = 18.dp, top = 8.dp, bottom = stripBottom).testTag("player-margin")) {
                    Box(Modifier.weight(1f)) {
                        PanelBody(panel, play, panelSnap, danmaku, slots, art, position, close = closePanel, lines = lines, nextLeft = nextLeft)
                    }
                    if (panel != PlayerPanel.Next) TextLink("收起  ↓", { opened = null }, color = colors.dim)
                }
            }
        } else if (panel != null && LocalViewportMode.current == ViewportMode.Inset) {

            DragLift(6.dp, win.height - PlayerSpec.INSET_TOP - (PlayerSpec.STRIP + stripBottom - 4.dp))
            Column(Modifier.fillMaxSize()) {
                Box(Modifier.fillMaxWidth().height(PlayerSpec.INSET_TOP).background(colors.paper))
                Row(Modifier.weight(1f)) {
                    Box(Modifier.width(PlayerSpec.INSET + side).fillMaxHeight().background(colors.paper))
                    Column(Modifier.weight(1f)) {
                        Box(Modifier.weight(1f).fillMaxWidth().clipToBounds()) { picture(true) }

                        strip(Modifier.fillMaxWidth().height(PlayerSpec.STRIP + stripBottom - 4.dp).background(colors.paper).padding(top = 6.dp, bottom = stripBottom - 10.dp))
                    }
                    Column(Modifier.width(PlayerSpec.MARGIN + side).fillMaxHeight().background(colors.paper).padding(start = 18.dp, end = 20.dp + side, bottom = stripBottom).testTag("player-margin")) {
                        Box(Modifier.weight(1f)) {
                            PanelBody(panel, play, panelSnap, danmaku, slots, art, position, close = closePanel, lines = lines, nextLeft = nextLeft)
                        }

                        if (panel != PlayerPanel.Next) TextLink("收起  →", { opened = null }, color = colors.dim)
                    }
                }
            }
        } else {

            Box(Modifier.fillMaxSize()) { picture(false) }

            val under = PlayerSpec.STRIP + stripBottom + if (dragging) dragRise else 0.dp
            LingeringLift(play, if (showControls && !inWindow && airCast == null && (!portrait || engine?.id == com.gugugaga.core.EngineId.Mpv)) (under / win.height).toDouble().coerceAtMost(PlayerSpec.LIFT_MOST) else 0.0)
            Fading(showControls, Modifier.fillMaxSize(), instant = locked) {



                val episodic = rowSnap.item?.seriesName != null || snap.prev != null || snap.next != null

                val live = com.gugaart.ui.tvbox.TvBoxLives.isLive(snap.itemId)
                val centre = !waits && !changing && !noted && !gestures.keysAway && !dragging && !dragTail


                val apart by androidx.compose.animation.core.animateDpAsState(
                    if (portrait) ((win.width - PhoneTopBarSpec.EDGE * 2 - PlayerSpec.KEY * 5) / 4).coerceIn(2.dp, 10.dp)
                    else if (episodic && !live) keysApart(win.width / 2 - side, snap.skip?.label, androidx.compose.ui.platform.LocalDensity.current.fontScale) else 54.dp,
                    androidx.compose.animation.core.tween(PressSpec.OSD_OUT_MS), label = "keys-apart",
                )
                Fading(centre, Modifier.align(Alignment.Center), instant = noted) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(apart)) {
                        if (live) CenterKey(GuguIcon.SkipBack, "上一个频道", 26.dp) { stepChannel(g, play, snap.itemId, -1); controls.bump() }
                        else {
                            if (episodic && keyPrefs.stepKeys) CenterKey(GuguIcon.SkipBack, "上一${stepWord(snap.item)}", 22.dp, enabled = snap.prev != null) { play.prev(); controls.bump() }
                            if (keyPrefs.seekKeys) CenterKeyContent("快退 $backStepSec 秒", { play.seekBy(-backNow.value); keySeq++; controls.bump() }) {
                                SeekStepIcon(false, backStepSec, colors.ink, 26.dp)
                            }
                        }
                        CenterKey(if (snap.paused) GuguIcon.Play else GuguIcon.Pause, if (snap.paused) "播放" else "暂停", 34.dp) { controller.userGesture(); controller.togglePlay(); controls.bump() }
                        if (live) CenterKey(GuguIcon.SkipForward, "下一个频道", 26.dp) { stepChannel(g, play, snap.itemId, 1); controls.bump() }
                        else {
                            if (keyPrefs.seekKeys) CenterKeyContent("快进 $seekStepSec 秒", { play.seekBy(stepNow.value); keySeq++; controls.bump() }) {
                                SeekStepIcon(true, seekStepSec, colors.ink, 26.dp)
                            }
                            if (episodic && keyPrefs.stepKeys) CenterKey(GuguIcon.SkipForward, "下一${stepWord(snap.item)}", 22.dp, enabled = snap.next != null) { play.next(); controls.bump() }
                        }
                    }
                }
                if (airCast == null) strip(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = if (portrait) 16.dp else 28.dp + side).padding(bottom = stripBottom))
            }

            if (panel != null) {
                Column((if (portrait) Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(0.5f) else Modifier.align(Alignment.TopEnd).width(PlayerSpec.MARGIN + side).fillMaxHeight(0.66f)).background(colors.paper.copy(alpha = 0.92f)).padding(start = 16.dp, end = 16.dp + side, top = 8.dp, bottom = 8.dp)

                    .holdTouches().testTag("player-overlay-panel")) {
                    PanelBody(panel, play, panelSnap, danmaku, slots, art, position, close = closePanel, lines = lines, nextLeft = nextLeft)
                }
            }
        }

        DanmakuPickerHost(danmaku, snap.itemId, 360.dp)

        SubtitleSearchHost(play, 360.dp)
    }
}


private val GugaGestures.busy: Boolean get() = hintSeq > 0 && hint != null && hintHoldMs == 0L


internal fun keysApart(half: Dp, label: String?, fontScale: Float): Dp {
    val pill = 48.dp + 13.dp * fontScale * maxOf(4, label?.length ?: 0)
    return ((half - 16.dp - pill - 8.dp - PlayerSpec.KEY * 2.5f) / 2).coerceIn(2.dp, 40.dp)
}


private const val KEYS_HELD_MS = 900L


private val NO_HEAT = FloatArray(0)

@Composable
private fun CenterKey(icon: GuguIcon, label: String, size: androidx.compose.ui.unit.Dp, enabled: Boolean = true, plate: Boolean = true, onClick: () -> Unit) {
    CenterKeyContent(label, onClick, enabled, plate) {
        Icon(icon, if (enabled) Guga.colors.ink else Guga.colors.faint, size, filled = icon == GuguIcon.Play || icon == GuguIcon.Pause)
    }
}


@Composable
private fun CenterKeyContent(label: String, onClick: () -> Unit, enabled: Boolean = true, plate: Boolean = true, content: @Composable () -> Unit) {
    val press = rememberPressState()
    val ground = if (plate) Modifier.background(hintPlate()).border(1.dp, Guga.colors.ink.copy(alpha = 0.5f)) else Modifier
    Box(Modifier.size(PlayerSpec.KEY).pressGraphics(press).then(ground).pressable(press, enabled = enabled, label = label, onClick = onClick).testTag("center-$label"), contentAlignment = Alignment.Center) {
        content()
    }
}







fun phoneDanmakuTop(inset: Boolean, controlsShown: Boolean, bar: androidx.compose.ui.unit.Dp = PlayerSpec.TOP): androidx.compose.ui.unit.Dp =
    if (!inset && controlsShown) bar else androidx.compose.ui.unit.Dp(0f)


private val BELOW_BADGES = 52.dp
private val BELOW_BADGE_NOTE = 90.dp






@Composable
private fun PhoneAirPlayNote(
    cast: com.gugaart.ui.cast.AirPlayCast,
    play: PlaySession,
    clock: androidx.compose.runtime.State<com.gugugaga.app.player.ClockSnapshot>,
    duration: Double,
    stepMs: Double,
    onStop: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = Guga.colors
    val controller = play.controller
    val connecting = cast.phase == com.gugaart.ui.cast.AirPlayPhase.Connecting
    Box(modifier.background(colors.paper).testTag("player-airplay-note"), contentAlignment = Alignment.Center) {
        Column(Modifier.widthIn(max = 520.dp).padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            BasicText("AIRPLAY · 投屏", style = Guga.song(10.sp, FontWeight.SemiBold, colors.spot, letterSpacing = 0.24.em), maxLines = 1)
            BasicText(cast.title, Modifier.padding(top = 8.dp), style = Guga.song(24.sp, FontWeight.Black, letterSpacing = 0.08.em), maxLines = 1, overflow = TextOverflow.Ellipsis)
            BasicText(
                com.gugaart.ui.cast.airPlayWord(cast) + " · " + cast.device,
                Modifier.padding(top = 6.dp).testTag("airplay-state"),
                style = Guga.song(13.sp, color = colors.dim, letterSpacing = 0.1.em),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!connecting) {
                val paused = clock.value.paused
                Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(36.dp)) {
                    BackStep.of((stepMs / 1000).toInt()).let { back -> CenterKeyContent("快退 $back 秒", { play.seekBy(-back * 1_000.0) }, plate = false) { SeekStepIcon(false, back, colors.ink, 24.dp) } }
                    CenterKey(if (paused) GuguIcon.Play else GuguIcon.Pause, if (paused) "播放" else "暂停", 30.dp, plate = false) { controller.togglePlay() }
                    CenterKeyContent("快进 ${(stepMs / 1000).toInt()} 秒", { play.seekBy(stepMs) }, plate = false) { SeekStepIcon(true, (stepMs / 1000).toInt(), colors.ink, 24.dp) }
                }
                Timeline(
                    { clock.value.positionMs }, duration, FloatArray(0), emptyList(),
                    onScrubStart = {}, onScrub = {}, onScrubEnd = { play.seekTo(it) },
                    modifier = Modifier.widthIn(max = 460.dp),
                )
            }
            val press = rememberPressState()
            Box(
                Modifier.padding(top = 14.dp).pressGraphics(press).border(1.dp, colors.ink.copy(alpha = 0.6f)).pressable(press, label = "停止投屏", onClick = onStop)
                    .padding(horizontal = 18.dp, vertical = 9.dp).testTag("player-airplay-stop"),
            ) {
                BasicText("停止投屏", style = Guga.song(13.sp, FontWeight.Bold, letterSpacing = 0.2.em), maxLines = 1)
            }
        }
    }
}





@Composable
private fun PhonePipNote(onBack: () -> Unit, modifier: Modifier = Modifier, waiting: String? = null) {
    val colors = Guga.colors
    Box(modifier.background(colors.paper).testTag("player-pip-note"), contentAlignment = Alignment.Center) {
        Column(Modifier.widthIn(max = 420.dp).padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            BasicText("PICTURE IN PICTURE · 画中画", style = Guga.song(10.sp, FontWeight.SemiBold, colors.spot, letterSpacing = 0.24.em), maxLines = 1)
            BasicText("画中画播放中", Modifier.padding(top = 8.dp), style = Guga.song(26.sp, FontWeight.Black, letterSpacing = 0.1.em), maxLines = 1)
            val press = rememberPressState()
            Box(
                Modifier.padding(top = 16.dp).pressGraphics(press).border(1.dp, colors.ink.copy(alpha = 0.6f)).pressable(press, label = "退出画中画", onClick = onBack)
                    .padding(horizontal = 18.dp, vertical = 9.dp).testTag("player-pip-back"),
            ) {
                BasicText("退出画中画", style = Guga.song(13.sp, FontWeight.Bold, letterSpacing = 0.2.em), maxLines = 1)
            }
            if (waiting != null) BasicText(
                waiting,
                Modifier.height(0.dp).wrapContentHeight(Alignment.Top, unbounded = true).padding(top = 10.dp).testTag("player-buffer"),
                style = Guga.song(12.sp, color = colors.dim, letterSpacing = 0.1.em),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
