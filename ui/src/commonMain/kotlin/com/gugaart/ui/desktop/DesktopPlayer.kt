package com.gugaart.ui.desktop

import com.gugaart.ui.subtitle.SubtitleSearchHost
import com.gugaart.ui.player.listenAgain
import com.gugaart.ui.player.toggleSubtitle
import com.gugaart.ui.player.DanmakuPickerHost
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import com.gugaart.ui.components.holdTouches
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.em
import com.gugaart.ui.components.SealSlot
import com.gugaart.ui.components.TextLink
import com.gugaart.ui.components.TitleLogo
import com.gugaart.ui.components.drawCover
import com.gugaart.ui.components.verticalCells
import com.gugaart.ui.data.Art
import com.gugaart.ui.data.Framing
import com.gugaart.ui.data.Rules
import com.gugaart.ui.data.artOf
import com.gugaart.ui.desktop.detail.DButton
import com.gugaart.ui.desktop.detail.DKbd
import com.gugaart.ui.desktop.detail.hover
import com.gugaart.ui.desktop.detail.rememberHover
import com.gugaart.ui.desktop.detail.rsp
import com.gugaart.ui.lock.AppLock
import com.gugaart.ui.mascot.Byline
import com.gugaart.ui.mascot.LocalGugaPrefs
import com.gugaart.ui.mascot.MascotPose
import com.gugaart.ui.player.Fading
import com.gugaart.ui.player.LocalPlayerPanelDriver
import com.gugaart.ui.player.LocalPlayerStill
import com.gugaart.ui.player.LocalViewportMode
import com.gugaart.ui.player.PanelBody
import com.gugaart.ui.player.PlaySession
import com.gugaart.ui.player.PlayerPanel
import com.gugaart.ui.player.PlayerSpec
import com.gugaart.ui.player.chapterCount
import com.gugaart.ui.player.chapterIndexAt
import com.gugaart.ui.player.chapterJump
import com.gugaart.ui.player.chapterLine
import com.gugaart.ui.player.chapterName
import com.gugaart.ui.player.chapterTicks
import com.gugaart.ui.player.chaptersNamed
import com.gugaart.ui.player.WhenChaptersGone
import com.gugaart.ui.player.rememberChapters
import com.gugaart.ui.player.ViewportMode
import com.gugaart.ui.player.effectivePanel
import com.gugaart.ui.player.HeatSpec
import com.gugaart.ui.player.drawHeatColumns
import com.gugaart.ui.player.heatDots
import com.gugaart.ui.player.rateLabel
import com.gugaart.ui.player.rememberDim
import com.gugaart.ui.player.stillOn
import com.gugaart.ui.player.SeekStepIcon
import com.gugaart.ui.player.specOf
import com.gugaart.ui.screens.LocalChrome
import com.gugaart.ui.screens.LocalPreset
import com.gugaart.ui.screens.PageChrome
import com.gugaart.ui.theme.Guga
import com.gugugaga.app.AppGraph
import com.gugugaga.app.nav.Route
import com.gugugaga.app.player.AutoNextState
import com.gugugaga.app.player.ControlsVisibility
import com.gugugaga.app.player.DanmakuHost
import com.gugugaga.app.player.ErrorActionId
import com.gugugaga.app.player.KeyState
import com.gugugaga.app.player.KeyTarget
import com.gugugaga.app.player.PlayPhase
import com.gugugaga.app.player.PlaybackSettings
import com.gugugaga.app.player.PlayerDanmaku
import com.gugugaga.app.player.PlayerEngine
import com.gugugaga.app.player.PlayerFormat
import com.gugugaga.app.player.PlayerKeyCommand
import com.gugugaga.app.player.PlayerKeyRouter
import com.gugugaga.app.player.PlayerKeys
import com.gugugaga.app.player.PlayerSlots
import com.gugugaga.app.player.PlayController
import com.gugugaga.app.player.PlayerSnapshot
import com.gugugaga.app.player.VeilLayer
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.core.ChapterEntry
import com.gugugaga.ds.focus.LocalBackDispatcher
import com.gugugaga.ds.glass.GlassBackend
import com.gugugaga.ds.glass.GlassScene
import com.gugugaga.ds.glass.MaterialName
import com.gugugaga.ds.glass.glass
import com.gugugaga.ds.icons.GuguIcon
import com.gugugaga.ds.icons.Icon
import com.gugugaga.ds.physics.LocalInputMode
import com.gugugaga.ds.physics.pressGraphics
import com.gugugaga.ds.physics.pressable
import com.gugugaga.ds.physics.rememberPressState
import com.gugugaga.ds.theme.LocalWindowDp
import com.gugugaga.ds.theme.UiMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonPrimitive
import kotlin.math.roundToInt


object DesktopPlayerSpec {

    const val SEEK_THUMB_REM = 16f


    const val TOP = 6.4f
    const val BOTTOM = 11.8f
    const val EDGE = 5.6f

    const val UNDER_TOP = 0.8f


    const val BANNER_ROOM = 9f
    const val BANNER_NO = 7f
    const val BANNER_NAME = 44f

    const val SIDE = 40f
    const val SIDE_XL = 46f

    const val NARROW = 900f

    const val VOLUME_BAR = 1100f
    const val NARROW_TOP = 5.2f
    const val NARROW_BOTTOM = 9.6f
    const val NARROW_EDGE = 1.6f

    const val GIVE_WAY_MS = 450

    const val SKIP_LIFT_MS = 200

    val MARGIN = Color(0xFF0B0A08)

    val PIP_PAPER = Color(0xFF14110D)

    const val LINE_MAX = 9f

    const val VALUE_MAX = 11f

    const val VALUES_FROM = 2200f
    const val VALUES_WHOLE_FROM = 3000f
    const val LINE_FROM = 1800f

    const val SPEED_ROOM = 13f
    const val END_SLACK = 1f

    const val SLIP = 15f
    const val SLIP_CHAPTER = 24f

    const val HOVER_SAMPLE = 0.72f
}

private val WORD_ICONS = mapOf(
    PlayerPanel.Eps to GuguIcon.ListVideo,
    PlayerPanel.Channels to GuguIcon.ListVideo,
    PlayerPanel.Chapters to GuguIcon.List,
    PlayerPanel.Sub to GuguIcon.Captions,
    PlayerPanel.Audio to GuguIcon.AudioLines,
    PlayerPanel.Speed to GuguIcon.Gauge,
    PlayerPanel.Quality to GuguIcon.Monitor,
    PlayerPanel.Core to GuguIcon.Clapperboard,
    PlayerPanel.Dm to GuguIcon.MessageSquareText,
)


private const val FOCUS_RETRY_MS = 60L
private const val FOCUS_TRIES = 20


private const val ENTER_HELD_MS = 1_000L


private class EnterHold {
    private val opened = kotlin.time.TimeSource.Monotonic.markNow()
    private var down = false
    private var used = false


    fun on(type: KeyEventType, act: () -> Boolean): Boolean = when (type) {
        KeyEventType.KeyDown -> {
            if (!down) {
                down = true
                used = opened.elapsedNow().inWholeMilliseconds >= ENTER_HELD_MS && act()
            }
            used
        }
        KeyEventType.KeyUp -> used.also { release() }
        else -> false
    }


    fun release() {
        down = false
        used = false
    }
}


private fun plainKey(e: KeyEvent): Boolean =
    !e.isCtrlPressed && !e.isAltPressed && !e.isMetaPressed && e.key != Key.Escape && e.key != Key.Back && e.key != Key.Tab








private fun markPlayingPlayed(g: AppGraph, chrome: PageChrome, play: PlaySession) {
    val item = play.controller.value.item ?: return
    if (com.gugaart.ui.tvbox.TvBoxRef.isTvBox(item.id)) return
    val client = play.remote?.client ?: g.session.session.value?.client ?: return
    val before = chrome.played[item.id]
    if (chrome.isPlayed(item.id, item.userData?.played == true && (item.userData?.playbackPositionTicks ?: 0) <= 0)) {
        play.flash("已标记为已看")
        return
    }
    chrome.played[item.id] = true
    g.scope.launch {
        try {
            client.setPlayed(item.id, true)
            play.flash("已标记为已看")
            com.gugaart.ui.trakt.TraktService.markFromEmby(client, item.id, true)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            if (before == null) chrome.played.remove(item.id) else chrome.played[item.id] = before
            play.flash("标记失败 · 请稍后重试")
        }
    }
}


fun chapterAt(ms: Double, introEndMs: Double?, creditsStartMs: Double?): String? = when {
    introEndMs == null && creditsStartMs == null -> null
    introEndMs != null && ms < introEndMs -> "片头"
    creditsStartMs != null && ms >= creditsStartMs -> "片尾"
    else -> "正片"
}












@Composable
fun DesktopPlayer(play: PlaySession, danmaku: PlayerDanmaku, slots: PlayerSlots) {
    val g = LocalGraph.current

    val coreVisible = remember(play) { com.gugaart.ui.player.coreWordVisible(com.gugaart.ui.player.coreOptionsFor(play, g)) }
    val controller = play.controller
    val colors = Guga.colors
    val preset = LocalPreset.current
    val scope = rememberCoroutineScope()
    val raw by androidx.compose.runtime.key(controller) { controller.snapshot.collectAsState() }

    val spiderWait = com.gugaart.ui.tvbox.rememberTvBoxSpiderWait(play, raw)
    val autoSwitch = com.gugaart.ui.tvbox.rememberTvBoxAutoSwitch(play, raw, spiderWait.waiting)
    val failover = raw.phase == PlayPhase.Error && !spiderWait.waiting && autoSwitch.needLogin == null && autoSwitch.switching
    val snap by rememberUpdatedState(play.withQueue(if (failover) raw.copy(phase = PlayPhase.Loading) else raw))
    val waiting = com.gugaart.ui.player.rememberPlayWait(play, snap, scrubbing = false)

    val clock = controller.clock.collectAsState()
    val clockDuration = remember(clock) { androidx.compose.runtime.derivedStateOf { clock.value.durationMs } }
    val engine by controller.engineFlow.collectAsState()
    com.gugaart.ui.player.RememberShaderApply(play)
    com.gugaart.ui.player.RememberSecondSubtitleApply(play)
    val settings by danmaku.settingsState.collectAsState()
    val appSettings by g.settings.state.collectAsState()
    val prefs by play.prefs.state.collectAsState()
    val danmakuConfigured = com.gugaart.ui.danmaku.rememberDanmakuConfigured()
    val danmakuUnconfigured = (danmaku.state.phase == com.gugugaga.danmaku.match.DanmakuPhase.Unconfigured || !danmakuConfigured) &&
        com.gugaart.ui.player.LocalDanmakuSlotOverride.current == null &&
        com.gugaart.ui.player.DanmakuPickerBoard.stateOverride == null
    val render = remember(settings) { danmaku.prefsNow().render }
    val controls = remember { ControlsVisibility(scope, 3_000) { controller.noteUserActivity() } }
    val window = g.deps.windowControls

    val pip = play.platform.pictureInPicture
    val inPip = pip?.active == true
    var opened by remember { mutableStateOf(PlayerPanel.of(preset.playerPanel)) }

    val castAsked = PlayerCommandSink.castPanelRequested
    val castFits = com.gugaart.ui.cast.castPanelFits(snap.itemId)
    LaunchedEffect(castAsked) {
        if (castAsked) {
            PlayerCommandSink.castPanelRequested = false
            if (com.gugaart.ui.cast.Cast.host != null && castFits) opened = PlayerPanel.Cast
        }
    }
    LocalPlayerPanelDriver.current?.let { driver -> LaunchedEffect(driver.value) { opened = PlayerPanel.of(driver.value) } }
    var dismissedNext by remember(snap.itemId) { mutableStateOf(false) }
    val playing = snap.phase == PlayPhase.Ready && !snap.paused

    var onRail by remember { mutableStateOf(false) }
    val chapters = rememberChapters(snap)
    WhenChaptersGone(chapters) { if (opened == PlayerPanel.Chapters) opened = null }
    LaunchedEffect(castFits, opened) { if (!castFits && opened == PlayerPanel.Cast) opened = null }
    val panelLive = effectivePanel(opened.takeIf { it != PlayerPanel.Chapters || chapters.isNotEmpty() }, snap.autoNext, snap.next != null, dismissedNext)
    val panel = if (onRail) remember { panelLive } else panelLive

    val nextUp by rememberUpdatedState(panel == PlayerPanel.Next && snap.phase != PlayPhase.Error)
    val cancelNext by rememberUpdatedState {
        dismissedNext = true
        controller.cancelAutoNext()
    }

    val lines = com.gugaart.ui.tv.player.rememberTvPanelLines(play, snap, waiting.now, g, active = panel == PlayerPanel.Quality || snap.phase == PlayPhase.Error)

    var errorLines by remember(snap.itemId) { mutableStateOf(false) }
    LaunchedEffect(snap.phase) { if (snap.phase != PlayPhase.Error) errorLines = false }
    val errorLinesNow by rememberUpdatedState(errorLines && snap.phase == PlayPhase.Error)
    val awake = playing || snap.phase == PlayPhase.Preparing || snap.phase == PlayPhase.Loading
    LaunchedEffect(awake) { play.platform.keepAwake(awake) }
    DisposableEffect(play) {
        play.platform.playerVisible(true)
        onDispose {
            play.platform.playerVisible(false)
            play.platform.keepAwake(false)
        }
    }


    val drawnKeys by rememberUpdatedState(LocalDesktopHost.current.windowKeys == WindowKeysStyle.DrawnRight)
    DisposableEffect(Unit) {
        onDispose { if (drawnKeys && window?.fullscreen == true) window.setFullscreen(false) }
    }
    val leave = rememberLeave(play)
    LaunchedEffect(playing, panel, onRail) { controls.canHide = playing && panel == null && !preset.playerPin && !onRail }
    LaunchedEffect(preset.playerControls, snap.phase) { if (!preset.playerControls && snap.phase == PlayPhase.Ready) controls.hide() }
    var showBuffer by remember { mutableStateOf(false) }
    LaunchedEffect(snap.buffering, snap.phase) {
        showBuffer = preset.playerBuffer
        if (snap.buffering || snap.phase == PlayPhase.Loading || snap.phase == PlayPhase.Preparing) {
            delay(150)
            showBuffer = true
        }
    }
    val client = g.session.session.collectAsState().value?.client
    val art = com.gugaart.ui.tvbox.rememberTvBoxPlayerArt(snap.itemId, remember(snap.item, client) { snap.item?.let { client?.artOf(it) } ?: Art() })
    val heat = com.gugaart.ui.player.LocalHeatPreview.current ?: remember(danmaku.heat) { heatDots(danmaku.heat?.model?.values, 140) }
    val shown = com.gugaart.ui.player.shownMarkers(play, snap)
    val introEnd = shown.intro?.endMs?.toDouble()
    val creditsStart = shown.credits?.startMs?.toDouble()
    val position: () -> Double = { clock.value.positionMs }
    val duration = clockDuration.value.takeIf { it > 0 } ?: snap.resolved?.durationMs?.toDouble() ?: 0.0

    val speed = com.gugaart.ui.player.rememberNetSpeed(play.controller)
    val show = controls.visible || panel != null


    val zap = com.gugaart.ui.tv.player.rememberLiveZap(
        snap.itemId, ended = false, started = snap.phase == PlayPhase.Ready && waiting.now.kind == com.gugaart.ui.player.WaitKind.None,
        opening = waiting.shown.kind == com.gugaart.ui.player.WaitKind.Opening, bare = !show,
        leaving = {
            opened = null
            com.gugaart.ui.subtitle.SubtitleSearchBoard.close()
            com.gugaart.ui.player.DanmakuPickerBoard.open = false
        },
        again = { play.retry() },
    )
    val zapNow by rememberUpdatedState(zap)

    val channels = remember(zap) { zap?.now()?.let { com.gugaart.ui.tvbox.TvBoxLives.step(it, 1).no != it.no } == true }
    val zapBy = { by: Int -> zapNow?.key(if (by > 0) Key.ChannelUp else Key.ChannelDown, false) }


    val snapNow by rememberUpdatedState(snap)
    val episodesNow by rememberUpdatedState(com.gugaart.ui.player.LocalPlayerEpisodes.current)
    val prefsNow by rememberUpdatedState(prefs)
    val durationNow by rememberUpdatedState(duration)
    val stepSec = maxOf(1, PlaybackSettings.of(appSettings).seekStepSec.toInt())
    val keyPrefs by com.gugaart.ui.screens.settings.rememberGugaStore().prefs.collectAsState()
    val stepNow by rememberUpdatedState(stepSec * 1_000.0)
    val backSec = com.gugaart.ui.player.BackStep.of(stepSec)
    val backNow by rememberUpdatedState(backSec * 1_000.0)
    val openedNow by rememberUpdatedState(opened)
    val chaptersNow by rememberUpdatedState(chapters)
    val run: (PlayerKeyCommand) -> Unit = remember(controller, leave) {
        { cmd ->
            controls.bump()
            controller.userGesture()
            when (cmd) {
                PlayerKeyCommand.PlayPause -> play.togglePlay()
                is PlayerKeyCommand.Seek -> play.seekBy(cmd.dir * (if (cmd.dir < 0) backNow else stepNow) * (if (cmd.big == true) 3 else 1))
                is PlayerKeyCommand.Volume -> controller.setVolume(((if (prefsNow.muted) 0.0 else prefsNow.volume) + cmd.delta).coerceIn(0.0, 1.0))
                PlayerKeyCommand.Mute -> controller.toggleMute()
                PlayerKeyCommand.Fullscreen -> window?.let { it.setFullscreen(!it.fullscreen) }
                PlayerKeyCommand.Danmaku -> danmaku.updateRender("enabled" to JsonPrimitive(!danmaku.prefsNow().render.enabled))
                is PlayerKeyCommand.Rate -> controller.setRate(com.gugaart.ui.player.nextRate(controller.value.rate, cmd.dir))
                PlayerKeyCommand.Next -> if (zapNow != null) zapBy(1) else if (snapNow.next != null) play.next()
                PlayerKeyCommand.Prev -> if (zapNow != null) zapBy(-1) else if (snapNow.prev != null) play.prev()
                PlayerKeyCommand.Episodes -> if (episodesNow != null || snapNow.episodes.isNotEmpty()) opened = PlayerPanel.Eps
                PlayerKeyCommand.Skip -> play.skip()
                PlayerKeyCommand.Stop -> leave()
                is PlayerKeyCommand.Fraction -> if (durationNow > 0) play.seekTo(durationNow * cmd.f)
                PlayerKeyCommand.NextPeak -> slots.nextPeakAfter?.invoke(controller.positionMs())?.let { play.seekTo(it) }
                PlayerKeyCommand.Subtitles -> opened = PlayerPanel.Sub
                PlayerKeyCommand.Favorite -> controller.toggleFavorite()
                else -> {}
            }
        }
    }

    var keysHint by remember { mutableStateOf(false) }

    val timingDown = remember { arrayOfNulls<kotlin.time.TimeSource.Monotonic.ValueTimeMark>(1) }

    val inputMode = LocalInputMode.current
    var onControl by remember { mutableStateOf(false) }
    val enterFree = { !(onControl && inputMode.keyboard) }

    val enter = remember { EnterHold() }

    val shotKey = remember { EnterHold() }

    val againKey = remember { EnterHold() }
    val subKey = remember { EnterHold() }
    val shotNow by rememberUpdatedState(com.gugaart.ui.player.rememberPictureShot(play))
    val handleKey: (KeyEvent) -> Boolean = remember(run) {
        keys@{ e ->
            if (e.key == Key.Enter || e.key == Key.NumPadEnter) {
                val free = !e.isCtrlPressed && !e.isAltPressed && !e.isMetaPressed && !g.isTyping && enterFree()
                return@keys enter.on(e.type) {

                    val z = zapNow
                    if (z?.typing == true && !g.isTyping) {
                        z.commit()
                        true
                    } else {
                        (free && snapNow.skip != null && snapNow.phase == PlayPhase.Ready).also { if (it) run(PlayerKeyCommand.Skip) }
                    }
                }
            }

            if (e.key == Key.Spacebar && (snapNow.phase == PlayPhase.Ended || snapNow.phase == PlayPhase.Error) && !enterFree()) return@keys false
            if (e.key == Key.S) {
                val free = !e.isCtrlPressed && !e.isAltPressed && !e.isMetaPressed && !g.isTyping && openedNow == null
                return@keys shotKey.on(e.type) { shotNow?.takeIf { free }?.invoke() != null }
            }
            if ((e.key == Key.R || e.key == Key.B) && !e.isCtrlPressed && !e.isAltPressed && !e.isMetaPressed && !g.isTyping && openedNow == null) {
                return@keys (if (e.key == Key.R) againKey else subKey).on(e.type) {
                    controls.bump()
                    if (e.key == Key.R) play.listenAgain() else play.toggleSubtitle()
                    true
                }
            }
            val st = KeyState(UiMode.Desktop, controls.visible, snapNow.skip != null && snapNow.phase == PlayPhase.Ready, KeyTarget.Other)
            if (e.type == KeyEventType.KeyUp && (e.key == Key.LeftBracket || e.key == Key.RightBracket)) timingDown[0] = null

            if (g.isTyping) return@keys false

            zapNow?.let { z ->
                if (openedNow != null || e.isCtrlPressed || e.isAltPressed || e.isMetaPressed || e.isShiftPressed) return@let
                if (z.digit(e.key, e.type == KeyEventType.KeyDown)) return@keys true
                val by = when (e.key) {
                    Key.PageDown, Key.ChannelUp -> 1
                    Key.PageUp, Key.ChannelDown -> -1
                    else -> return@let
                }
                if (e.type == KeyEventType.KeyDown) zapBy(by)
                return@keys true
            }
            if (e.type == KeyEventType.KeyDown && e.key == Key.Slash && openedNow == null && !e.isCtrlPressed && !e.isAltPressed && !e.isMetaPressed) {
                keysHint = !keysHint
                controls.bump()
                return@keys true
            }

            val faster = if (e.key == Key.Comma) -1 else if (e.key == Key.Period) 1 else 0
            if (faster != 0 && e.type == KeyEventType.KeyDown && openedNow == null && !e.isCtrlPressed && !e.isAltPressed && !e.isMetaPressed &&
                snapNow.phase == PlayPhase.Ready && !com.gugaart.ui.tvbox.TvBoxLives.isChannel(snapNow.itemId) && com.gugaart.ui.cast.Cast.active == null
            ) {
                run(PlayerKeyCommand.Rate(faster))
                play.flash("倍速 ${rateLabel(controller.value.rate)}")
                return@keys true
            }

            val page = if (e.key == Key.PageUp) -1 else if (e.key == Key.PageDown) 1 else 0
            if (page != 0 && e.type == KeyEventType.KeyDown && openedNow == null && !e.isCtrlPressed && !e.isAltPressed && !e.isMetaPressed && chaptersNow.isNotEmpty() && snapNow.phase == PlayPhase.Ready) {
                controls.bump()
                controller.userGesture()
                if (!controller.isHolding && controller.value.switching == null) chapterJump(chaptersNow, play.chapterMs(controller.positionMs()), page)?.let {
                    play.seekToChapter(chaptersNow[it].startMs)
                    play.flash(chapterLine(chaptersNow, it))
                }
                return@keys true
            }
            val like = if (e.type == KeyEventType.KeyDown && openedNow == null && !e.isCtrlPressed && !e.isAltPressed && !e.isMetaPressed) PlayerKeys.eventLike(e) else null
            val timing = like?.let { com.gugaart.ui.player.subtitleTimingKey(it.key) }
            if (timing != null) {
                val at = timingDown[0] ?: kotlin.time.TimeSource.Monotonic.markNow().also { timingDown[0] = it }
                if (snapNow.subtitleIndex != null) {
                    play.stepSubtitleTiming(timing * com.gugaart.ui.player.subtitleTimingStep(at.elapsedNow().inWholeMilliseconds))
                    controls.bump()
                }
                return@keys true
            }
            val cmd = like?.let { PlayerKeys.resolve(it, st) }
            if (cmd != null) run(cmd)
            cmd != null && cmd != PlayerKeyCommand.Bump
        }
    }

    val back = LocalBackDispatcher.current
    DisposableEffect(back, play) {
        val un = back.push {
            when {
                zapNow?.typing == true -> zapNow?.clearDigits()
                openedNow != null -> opened = null
                nextUp -> cancelNext()
                else -> return@push false
            }
            true
        }
        onDispose { un() }
    }

    val handleBack: (KeyEvent) -> Boolean = remember(window, back) {
        { e ->
            if (e.key != Key.Escape && e.key != Key.Back) false
            else when {
                zapNow?.typing == true || openedNow != null || nextUp || errorLinesNow -> {
                    if (e.type == KeyEventType.KeyUp) back.dispatch()
                    true
                }
                window?.fullscreen == true -> {
                    if (e.type == KeyEventType.KeyUp) window.setFullscreen(false)
                    true
                }
                else -> false
            }
        }
    }
    val chrome = LocalChrome.current
    DisposableEffect(handleKey, handleBack) {

        val detach = PlayerKeyRouter.attach { e -> !AppLock.shown && (handleKey(e) || handleBack(e)) }

        PlayerCommandSink.sink = { cmd -> run(cmd) }
        PlayerCommandSink.mark = { cmd -> if (cmd == DesktopCommand.Favorite) run(PlayerKeyCommand.Favorite) else markPlayingPlayed(g, chrome, play) }
        onDispose {
            detach()
            PlayerCommandSink.sink = null
            PlayerCommandSink.mark = null
        }
    }


    val focus = remember { FocusRequester() }
    var focusInside by remember { mutableStateOf(false) }
    val locked = AppLock.shown
    val windowFocused = LocalWindowInfo.current.isWindowFocused

    LaunchedEffect(windowFocused) {
        if (!windowFocused) {
            enter.release()
            shotKey.release()
        }
    }
    LaunchedEffect(focusInside, snap.phase, locked, windowFocused) {
        withFrameNanos { }

        repeat(FOCUS_TRIES) {
            if (focusInside || AppLock.shown) return@LaunchedEffect
            runCatching { focus.requestFocus() }
            delay(FOCUS_RETRY_MS)
        }
    }



    val done = snap.phase == PlayPhase.Ended && snap.autoNext == AutoNextState.Idle && snap.switching == null && !play.rollingOn
    val endedSnap = remember { arrayOf(snap) }
    if (done) endedSnap[0] = snap
    val pageOver = snap.phase == PlayPhase.Error || done || play.reopening
    LaunchedEffect(pageOver) { if (pageOver) opened = null }

    val canDrop by rememberUpdatedState(snap.phase == PlayPhase.Ready && snap.switching == null && !pageOver && !locked && com.gugaart.ui.cast.Cast.active == null)
    val drop = remember(play) { SubtitleDrop(play, scope) { canDrop } }
    val dropArea = LocalFileDrop.current.let { host -> remember(host, drop) { host?.invoke(drop) ?: Modifier } }


    val win = LocalWindowDp.current
    val narrow = win.width.value <= DesktopPlayerSpec.NARROW
    val insetMode = LocalViewportMode.current == ViewportMode.Inset
    val topH = Guga.rem(if (narrow) DesktopPlayerSpec.NARROW_TOP else DesktopPlayerSpec.TOP)
    val bottomH = Guga.rem(if (narrow) DesktopPlayerSpec.NARROW_BOTTOM else DesktopPlayerSpec.BOTTOM)
    val edgeW = Guga.rem(if (narrow) DesktopPlayerSpec.NARROW_EDGE else DesktopPlayerSpec.EDGE)
    val sideW = if (narrow) win.width / 2 else Guga.rem(if (win.width.value >= 2200f) DesktopPlayerSpec.SIDE_XL else DesktopPlayerSpec.SIDE)
    val spec = tween<Dp>(DesktopPlayerSpec.GIVE_WAY_MS)

    val giveWay = panel != null && insetMode
    val pt by animateDpAsState(if (giveWay) topH else 0.dp, spec, label = "pt")
    val pb by animateDpAsState(if (giveWay) bottomH else 0.dp, spec, label = "pb")
    val px by animateDpAsState(if (giveWay) edgeW else 0.dp, spec, label = "px")
    val side by animateDpAsState(if (panel != null && insetMode) sideW else 0.dp, spec, label = "side")

    val away = (px / edgeW).coerceIn(0f, 1f)


    val deskHost = LocalDesktopHost.current
    val macFull = window?.fullscreen == true && deskHost.windowKeys == WindowKeysStyle.SystemLeft
    val safe = if (macFull) deskHost.safeTop else 0.dp
    val bg = if (macFull) DesktopSpec.FULLSCREEN_BLACK else DesktopPlayerSpec.MARGIN
    val chromeBg = if (insetMode) bg else bg.copy(alpha = 0.9f)



    val topBg = Brush.verticalGradient(listOf(bg.copy(alpha = 0.78f), bg.copy(alpha = 0.56f), Color.Transparent))
    val dockBg = Brush.verticalGradient(listOf(Color.Transparent, bg.copy(alpha = 0.6f), bg.copy(alpha = 0.9f)))

    Box(
        Modifier
            .fillMaxSize()
            .onPreviewKeyEvent { handleKey(it) }

            .onKeyEvent { e -> handleBack(e) || (!g.isTyping && plainKey(e)) }
            .onFocusChanged {
                focusInside = it.hasFocus
                onControl = it.hasFocus && !it.isFocused
            }
            .focusRequester(focus)
            .focusable()

            .drawBehind {

                val top = (pt + safe).roundToPx().toFloat()
                val bottom = (pb + safe).roundToPx().toFloat()
                val left = px.roundToPx().toFloat()
                val right = (px + side).roundToPx().toFloat()
                if (top > 0f) drawRect(bg, Offset.Zero, Size(size.width, top))
                if (bottom > 0f) drawRect(bg, Offset(0f, size.height - bottom), Size(size.width, bottom))
                if (left > 0f) drawRect(bg, Offset(0f, top), Size(left, size.height - top - bottom))
                if (right > 0f) drawRect(bg, Offset(size.width - right, top), Size(right, size.height - top - bottom))
            }

            .pointerInput(Unit) {
                awaitPointerEventScope {
                    var last = Offset.Unspecified
                    while (true) {
                        val e = awaitPointerEvent(PointerEventPass.Initial)
                        val p = e.changes.firstOrNull()?.position ?: continue
                        if (e.type == PointerEventType.Move && p != last) controls.bump()
                        last = p
                    }
                }
            }
            .then(dropArea)
            .testTag("player-desktop"),
    ) {
        if (pageOver) {
            if (snap.phase == PlayPhase.Error) DesktopPlayerError(play, snap, lines, errorLines, { errorLines = it }, spiderWait::onManualRetry) else DesktopEndedPage(play, endedSnap[0], art)
            if (zap != null) DesktopLiveBanner(zap, bare = false, top = topH, Modifier.align(Alignment.TopStart))
            return@Box
        }

        BoxWithConstraints(
            Modifier.fillMaxSize().padding(start = px, top = pt + safe, end = px + side, bottom = pb + safe)

                .volumeWheel { controller.userGesture(); controller.setVolume(volumeAfter(prefsNow.volume, prefsNow.muted, it)) },
        ) {
            val v = snap.resolved?.mediaSource?.mediaStreams?.firstOrNull { it.type == "Video" }
            val vw = v?.width ?: 0
            val vh = v?.height ?: 0
            val ratio = if (vw > 0 && vh > 0) vw.toFloat() / vh else 16f / 9f

            val shape = com.gugaart.ui.player.rememberShownShape(play)
            val boxRatio = com.gugaart.ui.player.shapeRatio(shape, ratio)
            val fw = if (boxRatio == null) maxWidth else minOf(maxWidth, maxHeight * boxRatio)
            val fh = if (boxRatio == null) maxHeight else fw / boxRatio


            val channel = remember(snap.itemId) { com.gugaart.ui.tvbox.TvBoxLives.isChannel(snap.itemId) }
            val gapTop = pictureTopGap(maxHeight.value, fh.value, if (render.enabled && !channel) render.area.toFloat() else 0f).dp
            val gapBelow = maxHeight - gapTop - fh
            Canvas(Modifier.fillMaxSize()) {
                val w = fw.toPx()
                val h = fh.toPx()
                val l = (size.width - w) / 2
                val t = gapTop.toPx()
                if (l > 0.5f) {
                    drawRect(bg, Offset.Zero, Size(l, size.height))
                    drawRect(bg, Offset(l + w, 0f), Size(size.width - l - w, size.height))
                }
                if (t > 0.5f) {
                    drawRect(bg, Offset(l, 0f), Size(w, t))
                    drawRect(bg, Offset(l, t + h), Size(w, size.height - t - h))
                }
            }
            Box(Modifier.align(Alignment.TopCenter).padding(top = gapTop).size(fw, fh).clipToBounds().then(if (px > 0.dp) Modifier.border(1.dp, colors.ink.copy(alpha = 0.14f * away)) else Modifier).testTag("player-frame")) {
                Picture(play, snap, engine, slots, render.enabled, duration, showBuffer || failover || waiting.shown.kind == com.gugaart.ui.player.WaitKind.Moving, wait = waiting.now.let { if (failover) it.copy(fact = com.gugaart.ui.tvbox.tvboxSeeking(snap.itemId) ?: "当前线路无法播放，正在切换", canSkip = false) else it }, controls = show, enterFree = enterFree, dock = if (show && !giveWay) (bottomH - gapBelow).coerceAtLeast(0.dp) else 0.dp, bar = (topH - pt - gapTop + if (zap?.showing(bare = !show) == true) Guga.rem(DesktopPlayerSpec.BANNER_ROOM) else 0.dp).coerceAtLeast(0.dp), tall = fh, dropLine = drop.line, onClick = {

                    if (opened != null) {
                        opened = null
                    } else {
                        controller.userGesture()
                        play.togglePlay()
                    }
                    controls.bump()
                }, onDoubleClick = { window?.let { it.setFullscreen(!it.fullscreen) } })
                if (inPip && pip != null) DesktopPipNote(onBack = { pip.toggle() })
            }


            (com.gugaart.ui.player.LocalDanmakuSlotOverride.current ?: slots.danmaku)?.takeIf { !inPip }?.let { dm ->
                val holding = rememberUpdatedState(snap.holding)
                val dur = rememberUpdatedState(duration)
                Box(Modifier.align(Alignment.TopCenter).size(fw, gapTop + fh).clipToBounds().testTag("player-danmaku")) {

                    val gapPx = with(androidx.compose.ui.platform.LocalDensity.current) { gapTop.toPx() }
                    com.gugaart.ui.player.PersonMaskBox(engine, snap.paused, com.gugaart.ui.player.danmakuDrawing(danmaku, render.enabled), Modifier.matchParentSize(), picture = { s -> androidx.compose.ui.geometry.Rect(0f, gapPx.coerceAtMost(s.height), s.width, s.height) }, shape = shape) {
                        dm(DanmakuHost(snap.itemId, snap.item, controller.presentationClock, holding, render.enabled, dur, UiMode.Desktop), Modifier.matchParentSize())
                    }
                }
            }
        }


        com.gugaart.ui.player.LingeringLift(play, if (show && !giveWay && !inPip) (bottomH / win.height).toDouble() else 0.0)

        Fading(show, Modifier.fillMaxSize()) {
            val host = LocalDesktopHost.current

            val macInset = host.windowKeys == WindowKeysStyle.SystemLeft && window?.fullscreen != true

            Row(Modifier.align(Alignment.TopStart).padding(top = safe).fillMaxWidth().height(topH).background(topBg).padding(start = if (macInset) maxOf(Guga.rem(2f), host.leadingInsetPx.dp) else Guga.rem(2f)).testTag("player-top"), verticalAlignment = Alignment.CenterVertically) {
                EdgeButton(GuguIcon.ChevronLeft, "返回", leave, tag = "player-back")
                Spacer(Modifier.width(Guga.rem(1.6f)))
                val title: @Composable () -> Unit = {
                    Row(Modifier.fillMaxHeight(), verticalAlignment = Alignment.CenterVertically) {
                        val showLogo = snap.item?.seriesName != null || (art.logo != null && !preset.textTitles)
                        if (showLogo) TitleLogo(snap.item?.seriesName ?: snap.title, art.logo, Guga.rem(11f), Guga.rem(3.8f), Modifier.padding(end = Guga.rem(1.4f)), textOnly = preset.textTitles, baseSize = rsp(2.2f))
                        val place = play.queueLine?.label(snap.itemId)
                        val named = snap.item?.name ?: snap.title
                        val ep = snap.item?.indexNumber?.takeIf { snap.item?.seriesName != null }

                        if (!showLogo || snap.item?.seriesName != null) BasicText(if (ep == null) named else com.gugaart.ui.player.episodeHeadline(ep, named).replace("　", " · "), style = Guga.song(Guga.player.headline, FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        place?.let { BasicText(it, Modifier.padding(start = Guga.rem(1f)), style = Guga.note(Guga.player.spec, colors.ink), maxLines = 1) }
                        if (!narrow) specOf(snap, play).takeIf { it.isNotEmpty() }?.let { BasicText(it, Modifier.weight(1f, fill = false).padding(start = Guga.rem(1.4f)), style = Guga.note(Guga.player.spec, colors.ink), maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    }
                }

                Box(Modifier.weight(1f).fillMaxHeight()) { if (window != null) window.DragArea(Modifier.fillMaxSize()) { title() } else title() }
                if (!narrow) DesktopPauseSeat(snap.paused && snap.phase == PlayPhase.Ready, remember(snap.itemId) { com.gugaart.ui.tvbox.TvBoxLives.isLive(snap.itemId) }, position)
                SealSlot(snap.favorite == true, Modifier.padding(start = Guga.rem(1f)), size = Guga.rem(3.6f))
                Spacer(Modifier.width(Guga.rem(1f)))

                if (com.gugaart.ui.cast.Cast.host != null && com.gugaart.ui.cast.castPanelFits(snap.itemId)) {
                    EdgeButton(GuguIcon.Tv, "投屏", { opened = if (opened == PlayerPanel.Cast) null else PlayerPanel.Cast }, selected = com.gugaart.ui.cast.Cast.active != null, tag = "player-cast")
                    Spacer(Modifier.width(Guga.rem(1f)))
                }
                EdgeButton(GuguIcon.Heart, if (snap.favorite == true) "取消收藏" else "收藏", { controller.toggleFavorite() }, selected = snap.favorite == true, tag = "player-fav")

                com.gugaart.ui.player.rememberPictureShot(play)?.let { shot ->
                    Spacer(Modifier.width(Guga.rem(1.6f)))
                    EdgeButton(GuguIcon.Camera, com.gugaart.ui.player.PictureShot.WORD, shot, tag = "player-shot")
                }

                if (pip != null) {
                    Spacer(Modifier.width(Guga.rem(1.6f)))
                    EdgeFrame(if (inPip) "退出画中画" else "画中画", { pip.toggle() }, tag = "player-pip") { hover ->
                        PipGlyph(if (inPip) colors.seal else if (hover) colors.onInk else colors.ink, Guga.rem(2f))
                    }
                }

                if (window != null) {
                    Spacer(Modifier.width(Guga.rem(1.6f)))
                    EdgeButton(if (window.alwaysOnTop) GuguIcon.PinOff else GuguIcon.Pin, if (window.alwaysOnTop) "取消置顶" else "窗口置顶", { window.setAlwaysOnTop(!window.alwaysOnTop) }, tag = "player-pin")
                }
                Spacer(Modifier.width(Guga.rem(1.6f)))
                if (host.windowKeys != WindowKeysStyle.SystemLeft && window?.fullscreen != true) Box(Modifier.fillMaxHeight(), contentAlignment = Alignment.TopEnd) { WindowKeys() }
            }

            if (px > 0.dp && !narrow) {
                Box(Modifier.align(Alignment.TopStart).padding(top = pt + safe, bottom = pb + safe).width(px).fillMaxHeight(), contentAlignment = Alignment.Center) {
                    val caption = com.gugaart.ui.player.episodeCaption(snap.item, snap.title)
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        for (cell in verticalCells(caption).take(26)) BasicText(cell, style = Guga.song(rsp(1.15f), color = colors.faint.copy(alpha = colors.faint.alpha * away), lineHeight = rsp(1.75f)), maxLines = 1)
                    }
                }
            }


            val live = remember(snap.itemId) { com.gugaart.ui.tvbox.TvBoxLives.isLive(snap.itemId) }
            val endShown = remember { booleanArrayOf(false) }
            val endSlack = Guga.rem(DesktopPlayerSpec.END_SLACK)
            val speedRoom = Guga.rem(DesktopPlayerSpec.SPEED_ROOM)
            Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(bottomH).background(dockBg).padding(horizontal = edgeW).padding(bottom = Guga.rem(1f)).testTag("player-dock"), verticalArrangement = Arrangement.Bottom) {
                Layout(
                    modifier = Modifier.fillMaxWidth().height(Guga.rem(5.2f)),
                    content = {

                        Row(Modifier.layoutId(DockSlot.Left).testTag("player-dock-left"), verticalAlignment = Alignment.CenterVertically) {
                            if (!live) {
                                PlayerTimeText(position, Guga.numeral(Guga.player.clock))
                                BasicText(" / ${Rules.clock(duration.toLong())}", style = Guga.numeral(Guga.player.clock, colors.dim), maxLines = 1)
                            }
                        }

                        DockVolume(
                            prefs.volume, prefs.muted, slider = win.width.value >= DesktopPlayerSpec.VOLUME_BAR,
                            onSet = { controller.setVolume(it); controls.bump() },
                            onToggle = { controller.userGesture(); controller.toggleMute(); controls.bump() },
                            Modifier.layoutId(DockSlot.Volume).padding(start = Guga.rem(if (narrow) 0.4f else 1.2f)),
                        )

                        if (!narrow && !live && duration > 0 && com.gugaart.ui.cast.Cast.active == null) DockEndTime(position, duration, snap.rate, Modifier.layoutId(DockSlot.End).padding(start = Guga.rem(1.6f)))

                        if (!narrow) Box(Modifier.layoutId(DockSlot.Speed)) { com.gugaart.ui.player.NetSpeedText(speed, Modifier.padding(start = Guga.rem(1.6f)).testTag("player-speed"), Guga.note(Guga.player.hint, colors.ink, letterSpacing = 0.04.em)) }

                        com.gugaart.ui.player.rememberSleepLeft(play, snap)?.let { BasicText(com.gugaart.ui.player.sleepBadgeText(it), Modifier.layoutId(DockSlot.Sleep).padding(start = Guga.rem(1.6f)).testTag("player-sleep"), style = Guga.note(Guga.player.hint, colors.spot, letterSpacing = 0.04.em), maxLines = 1) }

                        if (keysHint && !narrow) {
                            val two = "空格 暂停 · ← → " + (if (backNow == stepNow) "" else "${(backNow / 1000).toInt()} / ") + "${(stepNow / 1000).toInt()} 秒"
                            val four = "$two · ↑ ↓ 音量 · [ ] 字幕时间"
                            val zapping = "PgUp PgDn 换台 · 数字键选台"
                            val all = when {
                                zap != null -> "$four · $zapping"
                                !live && com.gugaart.ui.cast.Cast.active == null -> "$four · 逗号 句号 倍速"
                                else -> null
                            }
                            for ((slot, text) in listOfNotNull(all?.let { DockSlot.HintAll to it }, DockSlot.HintMost to if (zap != null) "$two · $zapping" else four, DockSlot.Hint to two)) BasicText(
                                text,
                                Modifier.layoutId(slot).padding(start = Guga.rem(1.6f)).testTag("player-keys-hint").border(1.dp, colors.line).padding(horizontal = Guga.rem(0.8f), vertical = Guga.rem(0.2f)),
                                style = Guga.note(Guga.player.hint, colors.dim, letterSpacing = 0.04.em),
                                maxLines = 1,
                            )
                        }

                        Row(Modifier.layoutId(DockSlot.Mid).testTag("player-dock-mid"), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Guga.rem(0.6f))) {
                            if (zap != null || keyPrefs.stepKeys) DockKey(GuguIcon.SkipBack, if (zap != null) "上一个频道" else "上一${com.gugaart.ui.player.stepWord(snap.item)}", enabled = if (zap != null) channels else snap.prev != null) { if (zap != null) zapBy(-1) else play.prev(); controls.bump() }
                            if (keyPrefs.seekKeys && !live) DockKey("快退 $backSec 秒", onClick = { play.seekBy(-backNow); controls.bump() }) { ink -> SeekStepIcon(false, backSec, ink, Guga.rem(2f)) }
                            val stopped = play.showsPaused(snap.paused)
                            DockKey(if (stopped) GuguIcon.Play else GuguIcon.Pause, if (stopped) "播放" else "暂停", big = true, tag = "player-play") { controller.userGesture(); play.togglePlay(); controls.bump() }
                            if (keyPrefs.seekKeys && !live) DockKey("快进 $stepSec 秒", onClick = { play.seekBy(stepNow); controls.bump() }) { ink -> SeekStepIcon(true, stepSec, ink, Guga.rem(2f)) }
                            if (zap != null || keyPrefs.stepKeys) DockKey(GuguIcon.SkipForward, if (zap != null) "下一个频道" else "下一${com.gugaart.ui.player.stepWord(snap.item)}", enabled = if (zap != null) channels else snap.next != null) { if (zap != null) zapBy(1) else play.next(); controls.bump() }
                        }

                        Row(Modifier.layoutId(DockSlot.Right).testTag("player-dock-right"), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.End) {
                            val hasEpisodes = com.gugaart.ui.player.LocalPlayerEpisodes.current != null || snap.episodes.isNotEmpty()
                            val chapterNow by remember(chapters, clock) { derivedStateOf { chapterIndexAt(chapters, play.chapterMs(clock.value.positionMs)) } }
                            for (p in PlayerPanel.words(hasEpisodes, chapters.isNotEmpty(), live)) {
                                val value = when (p) {
                                    PlayerPanel.Chapters -> chapterCount(chapters, chapterNow)
                                    PlayerPanel.Eps -> snap.item?.let { e -> e.indexNumber?.let { n -> com.gugaart.ui.player.episodeWord(n, e.name) } }?.let { n -> com.gugaart.ui.player.LocalPlayerEpisodes.current?.season?.number?.let { s -> "第 $s 季 · $n" } ?: n }
                                    PlayerPanel.Sub -> com.gugaart.ui.player.subtitleWordValue(snap)
                                    PlayerPanel.Audio -> com.gugaart.ui.player.audioWordValue(snap)
                                    PlayerPanel.Speed -> rateLabel(snap.rate)
                                    PlayerPanel.Quality -> com.gugaart.ui.player.qualityWordValue(snap, lines)
                                    PlayerPanel.Core -> if (coreVisible) com.gugaart.ui.player.engineShort(snap.engineId) else null
                                    PlayerPanel.Dm -> if (danmakuUnconfigured) "未配置" else if (render.enabled) "开" else "关"
                                    PlayerPanel.Channels -> com.gugaart.ui.tvbox.TvBoxLives.placeOf(snap.itemId)?.name
                                    PlayerPanel.Next, PlayerPanel.Cast -> null
                                }
                                val line = p == PlayerPanel.Quality && lines != null
                                DockWord(
                                    p,
                                    value,
                                    panel == p,
                                    compact = win.width.value < if (line) DesktopPlayerSpec.LINE_FROM else DesktopPlayerSpec.VALUES_FROM,
                                    short = !line && win.width.value < DesktopPlayerSpec.VALUES_WHOLE_FROM,
                                    iconOnly = win.width.value < 1280f,
                                    warn = p == PlayerPanel.Dm && (danmakuUnconfigured || slots.danmakuWarns?.invoke() == true && !com.gugaart.ui.player.DanmakuFinder.showing(danmaku, snap.itemId)),
                                    forceValue = p == PlayerPanel.Dm && danmakuUnconfigured,
                                    word = if (p == PlayerPanel.Core && !coreVisible) com.gugaart.ui.player.INFO_WORD else if (line) com.gugaart.ui.player.LINE_WORD else p.word,
                                    valueMax = Guga.rem(if (line) DesktopPlayerSpec.LINE_MAX else DesktopPlayerSpec.VALUE_MAX),
                                ) {
                                    if (p == PlayerPanel.Dm && danmakuUnconfigured) {
                                        g.nav.navigate(Route.Settings("danmaku"))
                                    } else {
                                        opened = if (opened == p) null else p
                                        controls.bump()
                                    }
                                }
                            }
                            if (window != null) DockKey(if (window.fullscreen) GuguIcon.Minimize else GuguIcon.Maximize, if (window.fullscreen) "退出全屏" else "全屏", tag = "player-full") { window.setFullscreen(!window.fullscreen) }
                        }
                    },
                ) { measurables, constraints ->
                    val w = constraints.maxWidth
                    val h = constraints.maxHeight
                    val loose = constraints.copy(minWidth = 0, minHeight = 0)
                    val free = loose.copy(maxWidth = Constraints.Infinity)
                    fun of(slot: DockSlot, c: Constraints) = measurables.firstOrNull { it.layoutId == slot }?.measure(c)
                    val mid = of(DockSlot.Mid, loose)!!
                    val right = of(DockSlot.Right, loose.copy(maxWidth = (w - mid.width).coerceAtLeast(0)))!!
                    val room = (w - mid.width - right.width).coerceAtLeast(0)
                    val left = of(DockSlot.Left, loose.copy(maxWidth = room))!!
                    val volume = of(DockSlot.Volume, loose.copy(maxWidth = (room - left.width).coerceAtLeast(0)))!!
                    val end = of(DockSlot.End, free)
                    val rate = of(DockSlot.Speed, free)
                    val sleep = of(DockSlot.Sleep, free)
                    val hints = listOfNotNull(of(DockSlot.HintAll, free), of(DockSlot.HintMost, free), of(DockSlot.Hint, free))
                    val idealMidX = (w - mid.width) / 2
                    val fixed = left.width + volume.width + (sleep?.width ?: 0)

                    val slack = if (endShown[0]) 0 else endSlack.roundToPx()
                    val plan = dockLeftPlan(
                        minOf(idealMidX, room), room, fixed, rate?.width ?: 0, hints.map { it.width },
                        end = end?.let { it.width + slack } ?: 0, speedRoom = if (rate == null) 0 else speedRoom.roundToPx(),
                    )
                    endShown[0] = plan.end
                    val row = listOfNotNull(left, volume, end.takeIf { plan.end }, rate.takeIf { plan.speed }, sleep, hints.getOrNull(plan.hint))
                    val minMidX = row.sumOf { it.width }
                    val maxMidX = room.coerceAtLeast(minMidX)
                    val midX = idealMidX.coerceIn(minMidX, maxMidX)
                    layout(w, h) {
                        var x = 0
                        for (p in row) {
                            p.placeRelative(x, (h - p.height) / 2)
                            x += p.width
                        }
                        mid.placeRelative(midX, (h - mid.height) / 2)
                        right.placeRelative(w - right.width, (h - right.height) / 2)
                    }
                }

                val seekThumbs = com.gugaart.ui.player.rememberSeekThumbs()

                val item = snap.itemId

                if (live) Box(Modifier.fillMaxWidth().height(Guga.rem(4.4f)), contentAlignment = Alignment.CenterStart) {
                    com.gugaart.ui.player.LiveWord(Guga.song(rsp(1.6f), FontWeight.Black, colors.ink))
                } else androidx.compose.runtime.key(item) { DesktopTimeline(
                    position, duration, heat, introEnd, creditsStart, chapters,
                    onHold = { onRail = it },
                    sampleHover = if (preset.state == "hover") DesktopPlayerSpec.HOVER_SAMPLE else null,
                    onScrubStart = { controller.setScrubbing(true); controls.bump() },
                    onScrub = { controller.scrubTo(it) },


                    onScrubEnd = { controller.setScrubbing(false); if (controller.stillOn(item)) play.seekTo(it); controls.bump() },
                    onScrubCancel = { if (controller.stillOn(item)) controller.scrubCancel() else controller.setScrubbing(false); controls.bump() },
                    onSeek = { play.seekTo(it); controls.bump() },
                    thumbAt = seekThumbs::image,
                    onPreview = { seekThumbs.prepare(play, g) },
                )

                DisposableEffect(controller) { onDispose { controller.setScrubbing(false); onRail = false } } }
            }
        }

        if (zap != null && !inPip) DesktopLiveBanner(zap, bare = !show, top = topH + safe, Modifier.align(Alignment.TopStart))

        if (!inPip) VolumeFlash(prefs.volume, prefs.muted, dockShown = show, Modifier.align(Alignment.CenterEnd).padding(end = Guga.rem(3f)))


        Fading(panel != null, Modifier.align(Alignment.TopEnd).padding(top = topH, bottom = bottomH).width(sideW).fillMaxHeight()) {
            if (panel != null) Column(
                Modifier.fillMaxSize().background(chromeBg)
                    .drawBehind { drawLine(colors.line, Offset(0f, 0f), Offset(0f, size.height), 1.dp.toPx()) }
                    .padding(horizontal = Guga.rem(if (narrow) 1.4f else 2.4f))

                    .holdTouches().testTag("player-side"),
            ) {
                Box(Modifier.weight(1f)) {
                    Column {
                        PanelBody(panel, play, if (onRail) snap.copy(autoNext = AutoNextState.Idle) else snap, danmaku, slots, art, position, close = {
                            if (panel == PlayerPanel.Next) dismissedNext = true
                            opened = null
                        }, lines = lines)
                    }
                }

                val closePress = rememberPressState()
                if (panel != PlayerPanel.Next) BasicText(
                    "收起  →",
                    Modifier.padding(vertical = Guga.rem(1f)).deskFocusRing(closePress).pressable(closePress, label = "收起面板") {
                        opened = null
                    }.testTag("player-side-close"),
                    style = Guga.song(Guga.player.body, FontWeight.Bold, colors.dim),
                    maxLines = 1,
                )
            }
        }

        DanmakuPickerHost(danmaku, snap.itemId, Guga.rem(48f))

        SubtitleSearchHost(play, Guga.rem(48f))
    }
}







fun pictureTopGap(available: Float, picture: Float, area: Float): Float {
    val spare = (available - picture).coerceAtLeast(0f)
    val half = spare / 2f
    if (area <= 0f || area >= 1f) return half
    val need = area * picture / (1f - area)
    return minOf(spare, maxOf(half, need))
}


@Composable
private fun BoxScope.Picture(play: PlaySession, snap: PlayerSnapshot, engine: PlayerEngine?, slots: PlayerSlots, danmakuOn: Boolean, duration: Double, showBuffer: Boolean, wait: com.gugaart.ui.player.PlayWait, controls: Boolean, enterFree: () -> Boolean, dock: Dp, bar: Dp, tall: Dp, dropLine: String?, onClick: () -> Unit, onDoubleClick: () -> Unit) {
    val controller = play.controller
    val colors = Guga.colors
    LocalPlayerStill.current?.let { still -> Canvas(Modifier.matchParentSize()) { drawCover(still, Framing(0.5f, 0.3f)) } }
    com.gugaart.ui.player.GugaVideoSurface(engine, Modifier.matchParentSize()) { VeilLayer(controller.veil) }
    val dim = rememberDim(
        when {
            showBuffer -> PlayerSpec.BUFFER_DIM
            snap.paused && snap.phase == PlayPhase.Ready -> PlayerSpec.PAUSE_DIM
            else -> 0f
        },
    )
    Box(
        Modifier.matchParentSize().drawBehind { if (dim.value > 0f) drawRect(colors.paper, alpha = dim.value) }
            .pointerInput(Unit) { detectTapGestures(onDoubleTap = { onDoubleClick() }, onTap = { onClick() }) }
            .testTag(if (snap.paused) "player-picture-paused" else "player-picture"),
    )
    Fading(showBuffer, Modifier.align(Alignment.Center)) {
        Column(Modifier.background(colors.inkWell).padding(horizontal = Guga.rem(2.8f), vertical = Guga.rem(1.6f)).testTag("player-buffer"), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.width(Guga.rem(12f)).height(1.dp).background(colors.ink))
            BasicText("缓冲中", Modifier.padding(top = Guga.rem(1.1f)), style = Guga.song(rsp(1.6f), FontWeight.Bold, letterSpacing = 0.2.em), maxLines = 1)


            val line = (if (wait.kind == com.gugaart.ui.player.WaitKind.Moving) listOfNotNull(wait.headline, wait.fact).joinToString(" · ") else wait.fact)?.takeIf { it.isNotEmpty() } ?: play.notice?.title?.takeIf { it != play.flashText } ?: snap.switching?.why
            if (line != null) BasicText(line, Modifier.padding(top = Guga.rem(0.6f)).widthIn(max = Guga.rem(44f)).testTag("player-buffer-line"), style = Guga.note(rsp(1.3f), colors.dim), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (wait.canSkip) com.gugaart.ui.components.TextLink("下一条线路", { com.gugaart.ui.tvbox.skipTvBoxLine(play) }, Modifier.padding(top = Guga.rem(0.8f)).testTag("player-skip-line"))
        }
    }

    val inset = Guga.rem(2f)
    val down = (bar + Guga.rem(DesktopPlayerSpec.UNDER_TOP) - inset).coerceAtLeast(0.dp)
    val barFade = com.gugaart.ui.player.rememberFade(controls)
    val underBar = Modifier.align(Alignment.TopStart).offset { IntOffset(0, (down.toPx() * barFade.value).roundToInt()) }

    com.gugaart.ui.player.FormatFlash(snap, 1.15f, underBar.padding(start = inset, top = inset))


    Column(underBar.padding(start = inset, top = inset + 56.dp), verticalArrangement = Arrangement.spacedBy(Guga.rem(0.6f))) {
        com.gugaart.ui.subtitle.AutoBestFlash(play, controls, scale = 1.15f, maxWidth = Guga.rem(56f))

        com.gugaart.ui.player.PlayerNoticeFlash(play, 1.15f, maxWidth = Guga.rem(56f), held = dropLine)
    }


    val skip = snap.skip
    Fading(skip != null, Modifier.matchParentSize()) {
        if (skip == null) return@Fading
        val none = remember { ImageBitmap(1, 1) }

        val reach = com.gugaart.ui.player.rememberSubtitleReach(play, snap)
        val overDock = if (dock > 0.dp) (dock - Guga.rem(2f)).coerceAtLeast(0.dp) else 0.dp
        val overWords = reach.standing(Guga.rem(3.2f), Guga.rem(4.4f), tall, Guga.rem(0.8f)) - Guga.rem(3.2f)
        val lift = animateDpAsState(maxOf(overDock, overWords), tween(DesktopPlayerSpec.SKIP_LIFT_MS), label = "skip-lift")
        GlassScene(backend = GlassBackend.Plates, backdrop = none, modifier = Modifier.matchParentSize(), backdropVisible = false) {
            val press = rememberPressState()
            Row(
                Modifier.align(Alignment.BottomEnd).offset { IntOffset(0, -lift.value.roundToPx()) }.padding(end = Guga.rem(3.2f), bottom = Guga.rem(3.2f)).height(Guga.rem(4.4f)).glass(MaterialName.Bar, Guga.rem(2.2f), press)
                    .deskFocusRing(press).pressable(press, label = skip.label) { play.skip() }.padding(horizontal = Guga.rem(2f)).testTag("player-skip"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Guga.rem(0.8f)),
            ) {
                Icon(GuguIcon.FastForward, colors.ink, Guga.rem(1.8f))
                BasicText(skip.label, style = Guga.song(rsp(1.45f), FontWeight.Bold, letterSpacing = 0.08.em), maxLines = 1)
                if (enterFree() || press.focused) BasicText("Enter", style = Guga.numeral(rsp(1.2f), colors.ink.copy(alpha = 0.7f)), maxLines = 1)
            }
        }
    }
}


@Composable
internal fun EdgeButton(icon: GuguIcon, label: String, onClick: () -> Unit, selected: Boolean = false, tag: String = "player-edge-button") {
    val colors = Guga.colors
    EdgeFrame(label, onClick, tag) { hover -> Icon(icon, if (selected) colors.seal else if (hover) colors.onInk else colors.ink, Guga.rem(2f), filled = selected) }
}


@Composable
private fun EdgeFrame(label: String, onClick: () -> Unit, tag: String, content: @Composable (Boolean) -> Unit) {
    val colors = Guga.colors
    val press = rememberPressState()
    val hover = rememberHover()
    Box(
        Modifier.size(Guga.rem(4f)).hover(hover).pressGraphics(press).then(if (hover.value) Modifier.background(colors.ink) else Modifier).border(1.dp, colors.faint).deskFocusRing(press).pressable(press, label = label, onClick = onClick).testTag(tag),
        contentAlignment = Alignment.Center,
    ) { content(hover.value) }
}


@Composable
private fun DockKey(icon: GuguIcon, label: String, big: Boolean = false, enabled: Boolean = true, tag: String = "player-key", onClick: () -> Unit) {
    DockKey(label, big, enabled, tag, onClick) { ink ->
        Icon(icon, ink, Guga.rem(if (big) 2.8f else 2f), filled = icon == GuguIcon.Play || icon == GuguIcon.Pause)
    }
}

@Composable
private fun DockKey(label: String, big: Boolean = false, enabled: Boolean = true, tag: String = "player-key", onClick: () -> Unit, iconContent: @Composable (Color) -> Unit) {
    val colors = Guga.colors
    val press = rememberPressState()
    val hover = rememberHover()
    val on = hover.value && enabled
    val ink = if (on) colors.onInk else if (enabled) colors.ink else colors.faint
    Box(
        Modifier.height(Guga.rem(4f)).width(Guga.rem(if (big) 5.2f else 4.4f)).hover(hover).pressGraphics(press).then(if (on) Modifier.background(colors.ink) else Modifier).deskFocusRing(press).pressable(press, enabled = enabled, label = label, onClick = onClick).testTag(tag),
        contentAlignment = Alignment.Center,
    ) { iconContent(ink) }
}


private enum class DockSlot { Left, Volume, End, Speed, Sleep, HintAll, HintMost, Hint, Mid, Right }


internal data class DockLeft(val speed: Boolean, val hint: Int, val end: Boolean = false)







internal fun dockLeftPlan(center: Int, room: Int, fixed: Int, speed: Int, hints: List<Int>, end: Int = 0, speedRoom: Int = 0): DockLeft {
    fun plan(): DockLeft {
        for (withSpeed in listOf(true, false)) {
            val i = hints.indexOfFirst { fixed + (if (withSpeed) speed else 0) + it <= center }
            if (i >= 0) return DockLeft(withSpeed, i)
        }
        return DockLeft(fixed + speed <= room, -1)
    }
    val rest = plan()
    val used = fixed + maxOf(speed, speedRoom) + (hints.getOrNull(rest.hint) ?: 0)
    return rest.copy(end = end > 0 && rest.speed && used + end <= center)
}





internal fun dockValue(value: String, last: Boolean, fits: (String) -> Boolean): String {
    if (fits(value)) return value
    val parts = value.split("·").map { it.trim() }.filter { it.isNotEmpty() }
    for (n in parts.size - 1 downTo 1) {
        val cut = (if (last) parts.takeLast(n) else parts.take(n)).joinToString(" · ")
        if (n == 1 || fits(cut)) return cut
    }
    return value
}


@Composable
private fun DockWord(panel: PlayerPanel, value: String?, active: Boolean, compact: Boolean, short: Boolean, iconOnly: Boolean, warn: Boolean, forceValue: Boolean = false, word: String = panel.word, valueMax: Dp, onClick: () -> Unit) {
    val colors = Guga.colors
    val press = rememberPressState()
    val hover = rememberHover()
    val on = active || hover.value
    val ink = if (on) colors.onInk else colors.ink
    Row(
        Modifier.height(Guga.rem(4f)).hover(hover).pressGraphics(press).then(if (on) Modifier.background(colors.ink) else Modifier)
            .deskFocusRing(press).pressable(press, label = word + (value?.let { " $it" } ?: ""), onClick = onClick).padding(horizontal = Guga.rem(if (iconOnly) 0.55f else if (compact) 0.55f else 1.2f)).testTag(if (active) "word-on" else "word"),
        verticalAlignment = Alignment.CenterVertically,

        horizontalArrangement = Arrangement.spacedBy(Guga.rem(if (compact) 0.35f else 0.7f)),
    ) {
        Icon(WORD_ICONS.getValue(panel), ink, Guga.rem(2f))
        if (!iconOnly) BasicText(word, style = Guga.song(Guga.player.dock, FontWeight.SemiBold, ink), maxLines = 1)
        if (!iconOnly && (!compact || forceValue) && value != null) {
            val style = Guga.note(Guga.player.dockValue, if (on) colors.onInk else colors.dim)
            val measurer = rememberTextMeasurer()
            val maxPx = with(LocalDensity.current) { valueMax.toPx() }
            val shown = remember(value, short, maxPx, style, measurer) { dockValue(value, last = panel == PlayerPanel.Eps) { !short && measurer.measure(it, style, softWrap = false, maxLines = 1).size.width <= maxPx } }
            BasicText(shown, Modifier.widthIn(max = valueMax).testTag("word-value"), style = style, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (warn) Box(Modifier.size(Guga.rem(0.5f)).background(colors.seal, CircleShape))
    }
}


@Composable
private fun PlayerTimeText(position: () -> Double, style: androidx.compose.ui.text.TextStyle) {
    BasicText(Rules.clock(position().toLong()), style = style, maxLines = 1, modifier = Modifier.testTag("player-time"))
}


@Composable
private fun DesktopPauseSeat(paused: Boolean, live: Boolean, positionMs: () -> Double) {
    val colors = Guga.colors
    Row(Modifier.height(Guga.rem(4.4f)).widthIn(min = Guga.rem(17f)).testTag(if (paused) "pause-seat" else "pause-seat-empty"), verticalAlignment = Alignment.CenterVertically) {
        if (!paused) return@Row
        if (LocalGugaPrefs.current.showMascot) Byline(Guga.rem(4.4f), live = false)
        Column(Modifier.padding(start = Guga.rem(1f))) {
            BasicText("PAUSED · 暂停", style = Guga.note(rsp(1.05f), colors.spot, letterSpacing = 0.24.em), maxLines = 1)

            if (!live) BasicText("进度 ${Rules.clock(positionMs().toLong())}", style = Guga.note(rsp(1.25f), colors.dim), maxLines = 1)
        }
    }
}







@Composable
private fun DesktopTimeline(
    positionMs: () -> Double,
    durationMs: Double,
    heat: FloatArray,
    introEndMs: Double?,
    creditsStartMs: Double?,

    chapters: List<ChapterEntry>,
    sampleHover: Float?,
    onScrubStart: () -> Unit,
    onScrub: (Double) -> Unit,
    onScrubEnd: (Double) -> Unit,

    onScrubCancel: () -> Unit,
    onSeek: (Double) -> Unit,

    thumbAt: ((Double) -> androidx.compose.ui.graphics.ImageBitmap?)? = null,

    onPreview: () -> Unit = {},

    onHold: (Boolean) -> Unit = {},
) {
    val colors = Guga.colors
    var drag by remember { mutableStateOf<Double?>(null) }
    var hoverX by remember { mutableStateOf(sampleHover) }
    val previewing = hoverX != null || drag != null
    androidx.compose.runtime.LaunchedEffect(previewing) { if (previewing) onPreview() }
    val shown = drag ?: positionMs()
    val dur = rememberUpdatedState(durationMs)
    val ticks = remember(chapters, durationMs) { chapterTicks(chapters, durationMs) }
    val named = remember(chapters) { chaptersNamed(chapters) }
    BoxWithConstraints(Modifier.fillMaxWidth().height(Guga.rem(4.4f)).testTag("player-timeline")) {
        val width = maxWidth
        Canvas(
            Modifier.fillMaxSize()
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            val e = awaitPointerEvent(PointerEventPass.Initial)
                            when (e.type) {
                                PointerEventType.Move, PointerEventType.Enter -> hoverX = (e.changes.first().position.x / size.width).coerceIn(0f, 1f)
                                PointerEventType.Exit -> hoverX = sampleHover
                            }
                            onHold(e.changes.any { it.pressed })
                        }
                    }
                }
                .pointerInput(Unit) { detectTapGestures { p -> if (dur.value > 0) onSeek((p.x / size.width).coerceIn(0f, 1f) * dur.value) } }
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragStart = { p ->
                            if (dur.value > 0) {
                                drag = (p.x / size.width).coerceIn(0f, 1f) * dur.value
                                onScrubStart()
                            }
                        },
                        onDragEnd = { drag?.let(onScrubEnd); drag = null },
                        onDragCancel = {
                            if (drag != null) onScrubCancel()
                            drag = null
                        },
                    ) { change, _ ->
                        if (dur.value > 0) {
                            val ms = (change.position.x / size.width).coerceIn(0f, 1f) * dur.value
                            drag = ms
                            onScrub(ms)
                        }
                    }
                },
        ) {
            val rem = size.height / 4.4f
            val frac = if (durationMs > 0) (shown / durationMs).toFloat().coerceIn(0f, 1f) else 0f
            val railY = size.height - 1.75f * rem

            drawHeatColumns(heat, frac, railY - 0.3f * rem, minOf(HeatSpec.DESKTOP_MAX.toPx(), 2.2f * rem), colors.spot, colors.ink)
            drawLine(colors.ink.copy(alpha = 0.24f), Offset(0f, railY), Offset(size.width, railY), 0.3f * rem)
            drawLine(colors.ink, Offset(0f, railY), Offset(size.width * frac, railY), 0.3f * rem)
            drawRect(colors.ink, Offset(size.width * frac - 0.2f * rem, railY - 0.75f * rem), Size(0.4f * rem, 1.5f * rem))
            if (durationMs > 0) for (m in listOfNotNull(introEndMs, creditsStartMs)) {
                val x = size.width * (m / durationMs).toFloat().coerceIn(0f, 1f)
                drawLine(colors.faint, Offset(x, railY + 0.3f * rem), Offset(x, size.height), 1.dp.toPx())
            }
            for (t in ticks) drawLine(colors.faint, Offset(size.width * t, railY + 0.3f * rem), Offset(size.width * t, railY + 0.75f * rem), 1.dp.toPx())
            hoverX?.let { h -> drawLine(colors.spot, Offset(size.width * h, railY - 1.6f * rem), Offset(size.width * h, railY + rem), 1.dp.toPx()) }
        }

        if (durationMs > 0) {
            if (introEndMs != null) {
                BasicText("片头", Modifier.align(Alignment.BottomStart).padding(start = Guga.rem(0.5f)), style = Guga.note(rsp(1.05f), colors.faint), maxLines = 1)
                BasicText("正片", Modifier.align(Alignment.BottomStart).offset(x = width * (introEndMs / durationMs).toFloat().coerceIn(0f, 0.9f) + Guga.rem(0.5f)), style = Guga.note(rsp(1.05f), colors.faint), maxLines = 1)
            }
            if (creditsStartMs != null) BasicText("片尾", Modifier.align(Alignment.BottomStart).offset(x = width * (creditsStartMs / durationMs).toFloat().coerceIn(0f, 0.96f) + Guga.rem(0.5f)), style = Guga.note(rsp(1.05f), colors.faint), maxLines = 1)
        }

        val h = hoverX
        if (h != null && durationMs > 0) {
            val ms = h * durationMs

            val slip = Guga.rem(DesktopPlayerSpec.SLIP)
            Row(
                Modifier.align(Alignment.TopStart).overPoint(h).offset(y = -Guga.rem(3.4f)).widthIn(min = slip, max = if (named) Guga.rem(DesktopPlayerSpec.SLIP_CHAPTER) else slip).height(Guga.rem(3.6f))
                    .background(Color(0xFF171410)).border(1.dp, colors.ink).padding(horizontal = Guga.rem(1.2f)).testTag("player-hover-preview"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Guga.rem(1f)),
            ) {
                BasicText(Rules.clock(ms.toLong()), style = Guga.numeral(rsp(1.7f)), maxLines = 1)
                if (named) BasicText(chapterName(chapters, chapterIndexAt(chapters, ms)), style = Guga.song(rsp(1.3f), FontWeight.Normal, colors.dim), maxLines = 1, overflow = TextOverflow.Ellipsis)
                else chapterAt(ms, introEndMs, creditsStartMs)?.let { BasicText(it, style = Guga.note(rsp(1.1f), colors.faint), maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }

            thumbAt?.invoke(drag ?: ms)?.let { img ->
                val tw = Guga.rem(DesktopPlayerSpec.SEEK_THUMB_REM)
                val th = tw * img.height.toFloat() / img.width.coerceAtLeast(1)
                androidx.compose.foundation.Image(
                    img, "预览",
                    Modifier.align(Alignment.TopStart).offset(x = (width * h - tw / 2).coerceIn(0.dp, (width - tw).coerceAtLeast(0.dp)), y = -Guga.rem(3.4f) - th - Guga.rem(0.4f))
                        .wrapContentSize(Alignment.TopStart, unbounded = true).size(tw, th).border(1.dp, colors.ink).testTag("player-seek-thumb"),
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                )
            }
        }
    }
}


private fun Modifier.overPoint(at: Float): Modifier = layout { measurable, limits ->
    val p = measurable.measure(limits.copy(minWidth = 0))
    layout(limits.maxWidth, p.height) { p.place((limits.maxWidth * at - p.width / 2f).roundToInt().coerceIn(0, (limits.maxWidth - p.width).coerceAtLeast(0)), 0) }
}


private const val LEAVE_WAIT_MS = 400L





@Composable
internal fun rememberLeave(play: PlaySession): () -> Unit {
    val leaveTo = rememberLeaveTo(play)
    return remember(leaveTo, play) { { leaveTo(play.exit) } }
}


@Composable
internal fun rememberLeaveTo(play: PlaySession): (go: () -> Unit) -> Unit {
    val window = LocalGraph.current.deps.windowControls
    val drawnKeys = LocalDesktopHost.current.windowKeys == WindowKeysStyle.DrawnRight
    val size = rememberUpdatedState(LocalWindowDp.current)
    val scope = rememberCoroutineScope()
    return remember(play, window, drawnKeys) {
        var leaving = false
        { go ->
            if (!drawnKeys || window?.fullscreen != true) {
                if (!leaving) go()
            } else if (!leaving) {
                leaving = true
                scope.launch {
                    val full = size.value
                    window.setFullscreen(false)
                    withTimeoutOrNull(LEAVE_WAIT_MS) { snapshotFlow { size.value }.first { it != full } }
                    withFrameNanos { }
                    go()
                }
            }
        }
    }
}


private fun com.gugaart.ui.tv.player.TvLiveZap.showing(bare: Boolean): Boolean = typing || to != null || hello && bare





@Composable
private fun DesktopLiveBanner(zap: com.gugaart.ui.tv.player.TvLiveZap, bare: Boolean, top: Dp, modifier: Modifier = Modifier) {
    val colors = Guga.colors
    val typing = zap.typing
    val to = zap.to
    Fading(zap.showing(bare), modifier.padding(start = Guga.rem(2f), top = top + Guga.rem(DesktopPlayerSpec.UNDER_TOP))) {
        val p = if (typing) zap.typed else to ?: zap.now()
        Row(
            Modifier.background(colors.paper.copy(alpha = 0.86f)).padding(horizontal = Guga.rem(1.8f), vertical = Guga.rem(1.1f)).testTag("player-live-banner"),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Guga.rem(1.6f)),
        ) {
            BasicText(if (typing) zap.digits else p?.no?.toString()?.padStart(3, '0').orEmpty(), Modifier.widthIn(min = Guga.rem(DesktopPlayerSpec.BANNER_NO)), style = Guga.numeral(rsp(3.8f), colors.ink), maxLines = 1)
            Box(contentAlignment = Alignment.CenterStart) {
                Column {
                    BasicText(p?.name.orEmpty(), Modifier.widthIn(max = Guga.rem(DesktopPlayerSpec.BANNER_NAME)), style = Guga.song(rsp(2.2f), FontWeight.Black, colors.ink), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    BasicText(
                        listOfNotNull(p?.group?.ifBlank { null }, p?.takeIf { it.lines > 1 }?.let { "线路 ${it.line + 1} / ${it.lines}" }).joinToString(" · "),
                        Modifier.padding(top = Guga.rem(0.3f)), style = Guga.song(rsp(1.4f), color = colors.dim), maxLines = 1,
                    )
                    p?.let { com.gugaart.ui.tvbox.TvBoxGuideText(it, Guga.song(rsp(1.4f), color = colors.dim), Modifier.widthIn(max = Guga.rem(DesktopPlayerSpec.BANNER_NAME)).padding(top = Guga.rem(0.3f))) }
                }

                if (p == null && !zap.onlyZeros) BasicText("无此频道", style = Guga.song(rsp(2.2f), FontWeight.Black, colors.dim), maxLines = 1)
            }
        }
    }
}





@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DesktopPlayerError(
    play: PlaySession,
    snap: PlayerSnapshot,
    lines: com.gugaart.ui.tv.player.TvPanelLines?,
    picking: Boolean,
    onPick: (Boolean) -> Unit,
    onManualRetry: () -> Unit,
) {
    val g = LocalGraph.current
    val colors = Guga.colors
    val view = snap.errorView

    val noEngine = snap.error == PlayController.NO_ENGINE_MESSAGE
    val controller = play.controller
    val leave = rememberLeave(play)
    val retry = {
        onManualRetry()
        play.retry()
    }

    val several = lines != null && lines.several
    val next = if (several) com.gugaart.ui.tvbox.tvboxLineAfter(lines.table, com.gugaart.ui.tvbox.TvBoxTries.lines.lastOrNull()?.key) else null
    val tableRoom = LocalWindowDp.current.height - Guga.rem(16f)
    com.gugaart.ui.tvbox.PhoneBackCloses(picking && lines != null) { onPick(false) }
    Box(Modifier.fillMaxSize().background(Color(0xFF14110D)).testTag("player-error")) {
        Row(Modifier.align(Alignment.Center).widthIn(max = Guga.rem(96f)).padding(horizontal = Guga.rem(6f)), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {

                BasicText(com.gugaart.ui.player.PLAY_ERROR_TITLE, Modifier.padding(bottom = Guga.rem(1.6f)), style = Guga.song(rsp(4f), FontWeight.Black, lineHeight = rsp(5.2f), letterSpacing = 0.1.em), maxLines = 1)
                BasicText(com.gugaart.ui.player.playErrorReason(snap), Modifier.testTag("player-error-reason"), style = Guga.song(rsp(1.5f), color = colors.dim, lineHeight = rsp(2.8f)), maxLines = 2)
                FlowRow(Modifier.padding(top = Guga.rem(2.8f)), horizontalArrangement = Arrangement.spacedBy(Guga.rem(1.4f)), verticalArrangement = Arrangement.spacedBy(Guga.rem(1.2f))) {
                    if (several) DButton(if (picking) "收起线路" else "切换线路", { onPick(!picking) }, icon = null, small = true, tag = "player-error-lines")
                    if (next != null) DButton("下一条线路", { onManualRetry(); com.gugaart.ui.tvbox.tryTvBoxLine(play, next) }, icon = null, small = true, line = true, tag = "player-error-next-line")
                    for ((i, a) in com.gugaart.ui.player.playErrorActions(snap).withIndex()) {
                        val act: () -> Unit = {
                            when (a) {
                                ErrorActionId.Retry -> retry()
                                ErrorActionId.SwitchVersion -> snap.versions.firstOrNull { it.id != snap.sourceId }?.id?.let { controller.setSource(it) }
                                ErrorActionId.SwitchCore -> controller.switchCore()
                                ErrorActionId.UseEmbedded -> controller.useEmbedded()
                                ErrorActionId.External -> controller.openExternalNow()
                                ErrorActionId.Exit -> leave()
                                ErrorActionId.UseWeb -> {}
                            }
                        }
                        DButton(a.label, act, icon = if (i == 0) GuguIcon.RotateCcw else null, small = true, line = i > 0 || several, tag = "player-error-action")
                    }
                    g.deps.copyText?.let { copy ->
                        snap.error?.let { raw ->
                            Box(Modifier.height(Guga.rem(3.8f)), contentAlignment = Alignment.Center) { TextLink("复制错误信息", { copy(raw) }, color = colors.dim) }
                        }
                    }
                }
            }
            if (picking && lines != null) {

                Column(Modifier.padding(start = Guga.rem(4f)).width(Guga.rem(DesktopPlayerSpec.SIDE)).heightIn(max = tableRoom).verticalScroll(rememberScrollState())) {
                    com.gugaart.ui.player.PhoneLinePanel(lines, { onPick(false) }, onAuto = retry)
                }
            } else {

                Box(Modifier.width(Guga.rem(28f)), contentAlignment = Alignment.Center) { MascotPose("G21", Guga.rem(16f), label = "看印花稿纸") }
            }
        }
        DesktopStatusTop(play)
    }
}
