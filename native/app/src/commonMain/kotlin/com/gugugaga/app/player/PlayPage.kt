package com.gugugaga.app.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.gugugaga.ds.physics.PressConfig
import com.gugugaga.app.AppGraph
import com.gugugaga.app.nav.Route
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.app.ui.Placeholder
import com.gugugaga.app.ui.Splash
import com.gugugaga.app.ui.identity
import com.gugugaga.app.ui.mediaPreloadPlanner
import com.gugugaga.core.BaseItemDto
import com.gugugaga.core.PlaybackMode
import com.gugugaga.core.SkipKind
import com.gugugaga.ds.components.Slider
import com.gugugaga.ds.components.Text
import com.gugugaga.ds.components.ToastHost
import com.gugugaga.ds.components.ToastState
import com.gugugaga.ds.components.ToastTone
import com.gugugaga.ds.glass.sceneAnchor
import com.gugugaga.ds.icons.GuguIcon
import com.gugugaga.app.model.deskPlayerScale
import com.gugugaga.ds.theme.GuguTheme
import com.gugugaga.ds.theme.LocalWindowDp
import com.gugugaga.ds.theme.ThemeName
import com.gugugaga.ds.theme.ThemeScope
import com.gugugaga.ds.theme.UiMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull










@Composable
fun PlayPage(route: Route.Play) {
    val g = LocalGraph.current
    val platform = g.deps.player
    if (platform == null) {
        Placeholder("播放", "这个平台的播放器还没有接入（条目 ${route.id}）", "后续版本")
        return
    }
    val session by g.session.session.collectAsState()
    val s = session ?: return Splash()
    val scope = rememberCoroutineScope()
    val toasts = remember { ToastState() }
    val prefs = remember { PlayerPrefsStore(g.deps.local) }
    val controller = remember(s.client) {
        PlayController(
            PlayerDeps(
                client = EmbyPlayerClient(s.client),
                platform = platform,
                playback = { PlaybackSettings.of(g.settings.value) },
                strm = { StrmSettings.of(g.settings.value) },
                prefs = prefs,
                scope = scope,
                appScope = g.scope,
                notify = { n -> toasts.show(n.title, n.description, toastTone(n.tone)) },

                systemProxy = { kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { com.gugugaga.app.net.detectSystemProxy() } },


                resolveRedirect = { u, h, p -> g.strmRedirects.resolve(u, h, p) },

                rewriter = platform.urlRewriter.takeIf { it.active } ?: com.gugugaga.app.accel.AcceleratorUrlRewriter(g.accelerator, g.log),


                onNavigate = { item -> g.queue.nowPlaying(item.id); g.nav.replace(Route.Play(item.id)) },

                onStartup = { r ->
                    g.startupLog.add(r)
                    g.log.add("perf", r.line())

                    g.log.add("perf", r.timingLine())
                },

                cachedItem = { id -> g.queries.cachedItem(id) },

                onlineMarkers = OnlineMarkersSource::fetch,
                parallelStart = g.playerParallelStart,

                prefetchedPlayback = { o, caps -> g.playbackPrefetch.consume(s.identity, o, caps) },

                log = { level, message -> g.log.add(level, message) },

                preloadNext = { item, live ->
                    val planner = g.mediaPreloadPlanner(s.client, s.identity)
                    val lease = planner?.let { p -> g.mediaPreloads.hold(g.mediaPreloads.keyOf(item.id, null, -1), 0) { p.plan(item.id, null, -1, live) } }
                    lease?.let { l -> { l.release() } }
                },
                scrubDwellMs = { g.scrubDwellMs },
            ),
            PlayRequest(route.id, route.mediaSourceId, route.startMs, route.audio, route.subtitle),
        ).also { it.start() }
    }
    DisposableEffect(controller) { onDispose { controller.dispose() } }
    LaunchedEffect(controller, route) { controller.changeItem(PlayRequest(route.id, route.mediaSourceId, route.startMs, route.audio, route.subtitle)) }

    LaunchedEffect(route.id) { if (g.queue.current != null && g.queue.playingId != route.id) g.queue.clear() }
    val exit: () -> Unit = remember(controller) {
        { if (!g.nav.pop()) g.nav.replace(Route.Item(controller.currentItemId)) }
    }
    ThemeScope(ThemeName.Dark) {

        val danmaku = rememberPlayerDanmaku(g, controller, scope, prefs) { id -> s.client.getDanmakuMatchInputWithSeasons(id) }

        val onDanmaku = LocalPlayerPreview.current?.onDanmaku
        androidx.compose.runtime.SideEffect { onDanmaku?.invoke(danmaku) }
        val slots = remember(danmaku) { danmaku.slots() }



        CompositionLocalProvider(
            LocalPlayerFocus provides remember { PlayerFocus() },
            LocalPlayerSlots provides slots,
        ) {
            PlayerGlassScene(controller, Modifier.fillMaxSize(), glLayer = g.deps.glLayer) { PlayerScreen(controller, platform, prefs, toasts, onExit = exit) }
        }
    }
}

private fun toastTone(t: NoticeTone) = when (t) {
    NoticeTone.Info -> ToastTone.Info
    NoticeTone.Success -> ToastTone.Success
    NoticeTone.Warning -> ToastTone.Warning
    NoticeTone.Danger -> ToastTone.Danger
}





@Stable
class ControlsVisibility(
    private val scope: CoroutineScope,
    private val hideAfterMs: Long,

    private val onActivity: () -> Unit = {},
) {
    var visible by mutableStateOf(true)
        private set
    private var job: Job? = null
    var canHide: Boolean = false
        set(v) {
            field = v
            if (v) arm() else {
                job?.cancel()
                visible = true
            }
        }

    private fun arm() {
        job?.cancel()
        if (!canHide) return
        job = scope.launch {
            delay(hideAfterMs)
            if (canHide) visible = false
        }
    }

    fun bump() {
        visible = true
        arm()
        onActivity()
    }
    fun hide() {
        job?.cancel()
        visible = false
    }

    fun toggle() {
        if (visible) {
            hide()
        } else {
            bump()
        }
    }
}






internal class PlayerPreview(
    val openPanel: PanelId? = null,
    val hideControls: Boolean = false,
    val pinControls: Boolean = false,
    val hoverSeek: Double? = null,
    val noFrameLoop: Boolean = false,
    val lock: Boolean = false,
    val noLogo: Boolean = false,
    val nextCard: Boolean = false,

    val onDanmaku: ((PlayerDanmaku) -> Unit)? = null,

    val onGlassHost: ((com.gugugaga.ds.glass.GlassHost) -> Unit)? = null,

    val danmakuPanelMore: Boolean = false,

    val danmakuPanelScrollPx: Int = 0,




    val volume: Double? = null,
)

internal val LocalPlayerPreview = androidx.compose.runtime.staticCompositionLocalOf<PlayerPreview?> { null }



@Stable
internal class PlayerUi(val scope: CoroutineScope, hideAfterMs: Long) {
    val controls = ControlsVisibility(scope, hideAfterMs)
    val hud = PlayerHud(scope)
    val panels = PanelState()
    var debug by mutableStateOf(false)
    var scrubbing by mutableStateOf(false)
    var pendingSeek: Triple<Double, Double, Job>? = null

    var locked by mutableStateOf(false)
}

@Composable
internal fun PlayerScreen(controller: PlayController, platform: PlayerPlatform, prefsStore: PlayerPrefsStore, toasts: ToastState, onExit: () -> Unit) {
    val g = LocalGraph.current
    val d = GuguTheme.dimens
    val uiMode = d.mode
    val windowControls = g.deps.windowControls
    val fullscreen = windowControls?.fullscreen == true
    val scope = rememberCoroutineScope()
    val ui = remember { PlayerUi(scope, if (uiMode == UiMode.Tv) 5_000 else 3_000) }

    val seekPreviewState = remember { SeekPreviewState() }
    val slots = LocalPlayerSlots.current

    val onGlassHost = LocalPlayerPreview.current?.onGlassHost
    if (onGlassHost != null) {
        val host = com.gugugaga.ds.glass.LocalGlassHost.current
        androidx.compose.runtime.SideEffect { if (host != null) onGlassHost(host) }
    }


    val coverRect = ui.panels.coverRect
    val coverDensity = LocalDensity.current.density
    LaunchedEffect(coverRect, uiMode, coverDensity) {
        val apply = slots.applyDanmakuHole ?: return@LaunchedEffect
        if (coverRect == null) {
            apply(null)
        } else {
            apply(androidx.compose.ui.geometry.Rect(coverRect.left / coverDensity, coverRect.top / coverDensity, coverRect.right / coverDensity, coverRect.bottom / coverDensity))
        }
    }
    val focus = LocalPlayerFocus.current
    val snap by controller.snapshot.collectAsState()
    val engine by controller.engineFlow.collectAsState()
    val prefs by prefsStore.state.collectAsState()
    val settings by g.settings.state.collectAsState()
    val danmakuOn = danmakuEnabled(settings)
    val stepMs = maxOf(1.0, PlaybackSettings.of(settings).seekStepSec) * 1000
    val playing = snap.phase == PlayPhase.Ready && !snap.paused
    val pinned = LocalPlayerPreview.current?.pinControls == true

    val canHide = playing && ui.panels.open == null && !ui.scrubbing && !pinned && !ui.locked
    LaunchedEffect(canHide) { ui.controls.canHide = canHide }
    val controlsVisible = ui.controls.visible




    val sampleOnce = uiMode == UiMode.Tv
    LaunchedEffect(controlsVisible, snap.phase, snap.paused) {
        controller.video.update(active = controlsVisible && snap.phase == PlayPhase.Ready, paused = sampleOnce || snap.paused)
    }
    val rootFocus = remember { FocusRequester() }
    val primary = remember { FocusRequester() }
    val optionsRequester = remember { FocusRequester() }
    val backRequester = remember { FocusRequester() }
    val seekRequester = remember { FocusRequester() }

    val awake = playing || snap.phase == PlayPhase.Preparing || snap.phase == PlayPhase.Loading
    LaunchedEffect(awake) { platform.keepAwake(awake) }
    DisposableEffect(Unit) {
        platform.playerVisible(true)
        onDispose {
            platform.playerVisible(false)
            platform.shortcutKeys(false)
            platform.keepAwake(false)
            if (windowControls?.fullscreen == true) windowControls.setFullscreen(false)
        }
    }


    LaunchedEffect(Unit) { runCatching { rootFocus.requestFocus() } }

    val shortcuts = ui.panels.open == null
    LaunchedEffect(shortcuts) { platform.shortcutKeys(shortcuts) }

    LaunchedEffect(snap.itemId) {
        ui.panels.close()
        ui.hud.clear()
        ui.scrubbing = false
        ui.pendingSeek?.third?.cancel()
        ui.pendingSeek = null
    }






    val asksChoice = slots.danmakuAsksChoice?.invoke() == true
    LaunchedEffect(asksChoice) {
        if (!asksChoice) return@LaunchedEffect

        val hint = if (uiMode == UiMode.Tv) "弹幕匹配不确定 · 在弹幕菜单里选择" else "弹幕匹配不确定 · 点弹幕按钮选择"
        ui.hud.show(HudKind.Info, hint, holdMs = 5_000)
    }

    LaunchedEffect(snap.autoMuted) {
        if (snap.autoMuted) ui.hud.show(HudKind.Info, "已静音自动播放 · 点击画面开启声音", holdMs = 5_000)
    }



    LaunchedEffect(controlsVisible) {
        if (!controlsVisible) { runCatching { rootFocus.requestFocus() }; return@LaunchedEffect }
        if (uiMode != UiMode.Tv) return@LaunchedEffect
        repeat(20) {
            if (ui.panels.open != null) return@LaunchedEffect
            if (runCatching { primary.requestFocus() }.getOrDefault(false)) return@LaunchedEffect
            if (runCatching { seekRequester.requestFocus() }.getOrDefault(false)) return@LaunchedEffect
            delay(40)
        }
    }

    var focusedOnce by remember { mutableStateOf(false) }
    LaunchedEffect(snap.phase) {
        if (uiMode == UiMode.Tv && snap.phase == PlayPhase.Ready && !focusedOnce) {
            delay(120)
            focusedOnce = true
            if (focus.kind == KeyTarget.Other) runCatching { primary.requestFocus() }
        }
    }

    val preview = LocalPlayerPreview.current
    val ready = snap.phase == PlayPhase.Ready
    LaunchedEffect(preview, ready) {
        if (preview == null || !ready) return@LaunchedEffect
        preview.openPanel?.let { ui.panels.show(it) }
        if (preview.lock) {
            ui.locked = true
            ui.controls.bump()
        }
        if (preview.hideControls) {
            delay(50)
            if (ui.controls.visible) ui.controls.toggle()
        }
    }



    val queue by g.queue.state.collectAsState()
    val qSession by g.session.session.collectAsState()
    var queueBusy by remember { mutableStateOf(false) }
    val queueStepTo: (Int) -> Unit = { delta ->
        val client = qSession?.client
        if (client != null && !queueBusy) {
            queueBusy = true
            scope.launch {
                try {
                    val item = stepQueue(EmbyQueueSource(client), g.queue, delta, g.queue.current?.shuffled == true)
                    if (item != null) g.nav.replace(Route.Play(item.id))
                    else toasts.show(if (delta > 0) "已经是队列的最后一项" else "已经是队列的第一项", tone = ToastTone.Info)
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    toasts.show("无法切换", com.gugugaga.core.describeEmbyError(e), ToastTone.Danger)
                } finally {
                    queueBusy = false
                }
            }
        }
    }
    val queueNext = queue?.takeIf { it.meaningful && it.hasNext }
    val queuePrev = queue?.takeIf { it.meaningful && it.hasPrev }

    LaunchedEffect(snap.phase, snap.next, queueNext, settings) {
        if (snap.phase == PlayPhase.Ended && snap.next == null && queueNext != null && PlaybackSettings.of(settings).autoPlayNext) queueStepTo(1)
    }

    val queueDone = queue?.takeIf { it.meaningful && !it.hasNext } != null
    LaunchedEffect(snap.phase, snap.next, queueDone) {
        if (snap.phase == PlayPhase.Ended && snap.switching == null && snap.next == null && queueDone) {
            g.queue.clear()
            onExit()
        }
    }


    val snapNow by rememberUpdatedState(snap)
    val prefsNow by rememberUpdatedState(prefs)
    val settingsNow by rememberUpdatedState(settings)
    val stepNow by rememberUpdatedState(stepMs)
    val queueStepNow by rememberUpdatedState(queueStepTo)
    val actions = remember(controller) {
        PlayerActions(controller, ui, g, prefsStore, primary, onExit, { snapNow }, { prefsNow }, { settingsNow }, { stepNow }, slots) { d -> queueStepNow(d) }
    }
    val gestures = remember(controller) { PageGestures(controller, ui, actions, platform, uiMode, { snapNow }, { prefsNow }) }


    val handleKey: (androidx.compose.ui.input.key.KeyEvent) -> Boolean = remember(actions) {
        { e ->
            val st = KeyState(uiMode, ui.controls.visible, snapNow.skip != null && snapNow.phase == PlayPhase.Ready, focus.kind)
            val like = if (e.type == KeyEventType.KeyDown && ui.panels.open == null && !e.isCtrlPressed && !e.isAltPressed && !e.isMetaPressed) PlayerKeys.eventLike(e) else null
            val cmd = like?.let { PlayerKeys.resolve(it, st) }
            if (cmd != null) actions.run(cmd)

            cmd != null && cmd != PlayerKeyCommand.Bump
        }
    }

    val handleBack: (androidx.compose.ui.input.key.KeyEvent) -> Boolean = remember(ui) {
        { e ->
            if (e.key != Key.Escape && e.key != Key.Back) false
            else when {
                ui.panels.open != null -> {
                    if (e.type == KeyEventType.KeyUp) {
                        ui.panels.close()
                    }
                    true
                }
                windowControls?.fullscreen == true -> {
                    if (e.type == KeyEventType.KeyUp) {
                        windowControls.setFullscreen(false)
                    }
                    true
                }
                ui.controls.visible && uiMode == UiMode.Tv -> {
                    if (e.type == KeyEventType.KeyUp) {
                        ui.controls.toggle()
                    }
                    true
                }
                else -> false
            }
        }
    }
    DisposableEffect(handleKey, handleBack) {
        val detach = PlayerKeyRouter.attach { e -> handleKey(e) || handleBack(e) }
        onDispose { detach() }
    }

    val hiddenCursor = !controlsVisible && snap.phase == PlayPhase.Ready && uiMode == UiMode.Desktop


    var topBarBottomPx by remember { mutableStateOf(0f) }
    var infoTopPx by remember { mutableStateOf(0f) }
    var pageSize by remember { mutableStateOf(IntSize.Zero) }
    val density = LocalDensity.current
    val sideNeedPx = with(density) { (PhoneGlassH + SideControlsGap * 2).toPx() }

    var dropTech by remember(pageSize) { mutableStateOf(false) }


    var hideInfo by remember(pageSize) { mutableStateOf(false) }
    LaunchedEffect(infoTopPx, topBarBottomPx, dropTech) {
        if (infoTopPx > 0f && topBarBottomPx > 0f && infoTopPx - topBarBottomPx < sideNeedPx) {
            if (!dropTech) dropTech = true else hideInfo = true
        }
    }
    Box(
        Modifier
            .fillMaxSize()
            .testTag("player-page")
            .onSizeChanged { pageSize = it }
            .semantics { stateDescription = snap.phase.name }
            .onPreviewKeyEvent { e -> handleKey(e) }
            .onKeyEvent { e -> handleBack(e) }
            .focusRequester(rootFocus)
            .focusable()



            .pointerInput(Unit) {
                var last: androidx.compose.ui.geometry.Offset? = null
                awaitPointerEventScope {
                    while (true) {
                        val ev = awaitPointerEvent(PointerEventPass.Initial)
                        if (ev.type != PointerEventType.Move) continue
                        val ch = ev.changes.firstOrNull { it.type == PointerType.Mouse } ?: continue
                        val p = ch.position
                        val l = last
                        last = p
                        if (l == null || (p - l).getDistance() > 0.5f) ui.controls.bump()
                    }
                }
            }
            .then(if (hiddenCursor) Modifier.pointerHoverIcon(HiddenPointerIcon ?: PointerIcon.Default, overrideDescendants = true) else Modifier),
    ) {
        CompositionLocalProvider(LocalPlayQueue provides queue, LocalSeekPreview provides seekPreviewState) {

        VideoSurface(engine, Modifier.fillMaxSize().testTag("player-surface").playerGestures(gestures, touchGestures = uiMode == UiMode.Phone && !ui.locked)) {
            VeilLayer(controller.veil)
            val dm = slots.danmaku
            if (dm != null) {
                val holding = rememberUpdatedState(snap.holding)
                val clock by controller.clock.collectAsState()
                val duration = rememberUpdatedState(clock.durationMs)
                dm(DanmakuHost(snap.itemId, snap.item, controller.presentationClock, holding, danmakuOn, duration, uiMode), Modifier.fillMaxSize())
            }
        }


        if (!ui.locked) {
            CenterIndicator(snap, snap.buffering, snap.paused, controlsVisible, onPlay = { controller.userGesture(); controller.play() })
            HudView(ui.hud.current)
        }


        var barPx by remember { mutableIntStateOf(0) }
        val external = snap.externalName

        val fullState = snap.phase == PlayPhase.Error || (snap.phase == PlayPhase.Ended && snap.switching == null) || (snap.phase == PlayPhase.External && external != null)
        val showBars = !fullState && (controlsVisible || snap.phase == PlayPhase.Preparing || snap.phase == PlayPhase.Loading) &&


            !ui.panels.drawerOpen(uiMode)
        val phone = uiMode == UiMode.Phone

        val speed = rememberPlayerSpeed(controller)
        AnimatedVisibility(showBars, Modifier.fillMaxSize(), enter = fadeIn(tween(200)), exit = fadeOut(tween(280))) {
            Box(Modifier.fillMaxSize()) {
                when {

                    ui.locked -> PhoneSideControls(
                        true, false, {},
                        onUnlock = {
                            ui.locked = false
                            ui.controls.bump()
                        },
                        onRotate = {},
                        modifier = Modifier.fillMaxSize(),
                    )

                    phone -> {
                        PlayerScrims(Modifier.fillMaxSize())
                        PhoneTopBar(snap, danmakuOn, actions, ui.panels, platform, slots, speed, onBottomEdge = { topBarBottomPx = it })


                        PhoneSideControls(
                            false, platform.canRotate,
                            onLock = {
                                ui.locked = true
                                ui.panels.close()
                                ui.controls.bump()
                            },
                            onUnlock = {},
                            onRotate = {
                                platform.rotate()
                                ui.controls.bump()
                            },
                            modifier = Modifier.fillMaxSize(),
                            bandTop = with(density) { topBarBottomPx.toDp() },
                            bandBottom = if (infoTopPx > 0f) with(density) { infoTopPx.toDp() } else null,
                        )
                        PhoneBottomBar(
                            controller, snap, actions, ui, ui.panels, stepMs, slots,
                            Modifier.align(Alignment.BottomStart).onSizeChanged { barPx = it.height },
                            showTech = !dropTech,
                            showInfo = !hideInfo,
                            onInfoTop = { infoTopPx = it },
                        )
                    }
                    else -> {


                        if (uiMode == UiMode.Desktop) {
                            DesktopPlayerScrims(Modifier.fillMaxSize())




                            val baseDensity = LocalDensity.current
                            val ps = deskPlayerScale(LocalWindowDp.current.width.value.toDouble()).toFloat()
                            CompositionLocalProvider(
                                LocalDensity provides Density(baseDensity.density * ps, baseDensity.fontScale * ps),
                            ) {
                                DesktopPlayerTop(snap, actions, fullscreen, speed, Modifier.align(Alignment.TopStart))
                                DesktopPlayerRail(snap, actions, ui.panels, Modifier.align(Alignment.CenterEnd).padding(end = 12.dp))
                                DesktopPlayerBottom(
                                    controller, snap, prefs, actions, ui, stepMs, slots, primary, danmakuOn,
                                    onVolume = { v -> controller.setVolume(v) },
                                    volumeOverride = LocalPlayerPreview.current?.volume,
                                    modifier = Modifier.align(Alignment.BottomStart).onSizeChanged { barPx = it.height },
                                )
                            }
                        } else {
                            TopBar(
                                snap, danmakuOn, fullscreen, actions, ui.panels, slots, Modifier.align(Alignment.TopStart),
                                primary = primary, optionsRequester = optionsRequester, backRequester = backRequester,
                                seekRequester = seekRequester,
                            )
                            BottomBar(
                                controller, snap, prefs, fullscreen, actions, ui, stepMs, slots, primary,
                                Modifier.align(Alignment.BottomStart).onSizeChanged { barPx = it.height },
                                optionsRequester = optionsRequester, seekRequester = seekRequester,
                            )
                        }
                    }
                }
            }
        }

        SeekPreviewOverlay(seekPreviewState, Modifier.fillMaxSize())
        val raise = with(LocalDensity.current) { if (showBars) barPx.toDp() + 12.dp else 24.dp }



        val menuOpen = ui.panels.open != null
        if (!ui.locked) {
            val sw = snap.switching
            if (sw != null && showsSwitchChip(snap, menuOpen)) SwitchChip(sw, Modifier.align(Alignment.BottomCenter).padding(bottom = raise))
            val showNext = snap.next != null && (snap.autoNext != AutoNextState.Idle || LocalPlayerPreview.current?.nextCard == true) && snap.phase == PlayPhase.Ready
            val skip = snap.skip
            if (skip != null && snap.phase == PlayPhase.Ready && sw == null && !menuOpen && !(showNext && skip.kind == SkipKind.Credits)) {
                SkipButton(skip.label, { controller.skip() }, Modifier.align(Alignment.BottomEnd).padding(end = d.space4 + d.safeX, bottom = raise))
            }
            val next = snap.next
            if (showNext && next != null && !menuOpen) {


                val end = if (phone) nextCardEndPadding(d.safeX) else d.space4 + d.safeX
                NextCardWithClock(controller, next, snap.autoNext == AutoNextState.Counting, Modifier.align(Alignment.BottomEnd).padding(end = end, bottom = raise))
            }
            if (ui.debug && !menuOpen) {
                val clock by controller.clock.collectAsState()
                DebugOverlay(controller, snap, clock, Modifier.align(Alignment.TopStart).padding(top = 104.dp, start = d.space4 + d.safeX), danmakuLine = slots.danmakuStats)
            }
        }


        when {
            snap.phase == PlayPhase.Error -> ErrorOverlay(
                snap.errorView ?: quietErrorView(),
                snap.versions,
                snap.sourceId,
                ErrorHandlers(controller::retry, controller::switchCore, controller::setSource, controller::openExternalNow, onExit),
            )

            snap.phase == PlayPhase.Ended && snap.switching == null -> EndOverlay(
                nextTitle = snap.next?.let { PlayerFormat.nextEpisodeTitle(it) } ?: queueNext?.entries?.getOrNull(queueNext.index + 1)?.name,
                onNext = { if (snap.next != null) controller.playNext() else queueStepTo(1) },
                onReplay = { controller.play() },
                onExit = onExit,
            )
            snap.phase == PlayPhase.External && external != null -> ExternalOverlay(external, onExit, controller::useEmbedded)
            else -> Unit
        }

        if (fullState) {
            if (phone) PhoneTopBar(snap, danmakuOn, actions, ui.panels, platform, slots, speed)
            else TopBar(
                snap, danmakuOn, fullscreen, actions, ui.panels, slots, Modifier.align(Alignment.TopStart),
                primary = primary, optionsRequester = optionsRequester, backRequester = backRequester,
                seekRequester = seekRequester,
            )
        }

        PlayerPanels(
            ui.panels, controller, snap, prefs, controller::positionMs, ui.debug, { ui.debug = it },
            onEpisode = { ep -> g.queue.nowPlaying(ep.id); g.nav.replace(Route.Play(ep.id)) },
            slots = slots,

            onNextPeak = if (slots.nextPeakAfter != null && slots.heatQuery?.hasPeaks != false) ({ actions.run(PlayerKeyCommand.NextPeak) }) else null,
            danmakuOn = danmakuOn,
            onToggleDanmaku = actions::toggleDanmaku,

            onQueueSelect = { i -> queueStepTo(i - (queue?.index ?: 0)) },
            fullscreen = fullscreen,
            onFullscreen = actions::toggleFullscreen,
        )


        if (!menuOpen) ToastHost(toasts)
        }
    }
}


private fun danmakuEnabled(settings: JsonObject): Boolean {
    val render = (settings["danmaku"] as? JsonObject)?.get("render") as? JsonObject
    return (render?.get("enabled") as? JsonPrimitive)?.booleanOrNull ?: true
}


private class PageGestures(
    private val controller: PlayController,
    private val ui: PlayerUi,
    private val actions: PlayerActions,
    private val platform: PlayerPlatform,
    private val uiMode: UiMode,
    private val snap: () -> PlayerSnapshot,
    private val prefs: () -> PlayerPrefsData,
) : SurfaceGestures {
    private var rateBefore = 1.0


    private fun locked(): Boolean = ui.locked

    override fun onTap(zone: TapZone) {
        if (locked()) return
        ui.controls.toggle()
    }

    override fun onDoubleTap(zone: TapZone) {
        if (locked()) return
        when (zone) {
            TapZone.Left -> actions.userSeek(-actions.step(), HudKind.SkipBack)
            TapZone.Right -> actions.userSeek(actions.step(), HudKind.SkipForward)
            TapZone.Center -> actions.run(PlayerKeyCommand.PlayPause)
        }
    }

    override fun onClick() {
        if (locked()) return
        ui.controls.bump()

        if (controller.userGesture()) return
        controller.togglePlay()
    }

    override fun onDoubleClick() {
        if (locked()) return
        ui.controls.bump()
        if (uiMode == UiMode.Desktop) actions.toggleFullscreen()
    }

    override fun onSeekPreview(target: Double) {
        if (locked()) return

        controller.setScrubbing(true)
        controller.scrubTo(target)
        ui.controls.bump()
        val dur = actions.duration()



        val from = controller.positionMs()
        val delta = target - from
        val sign = if (delta >= 0) "+" else "-"
        val offset = PlayerFormat.formatClock(kotlin.math.abs(delta))
        ui.hud.show(HudKind.Seek, "${PlayerFormat.formatClock(target)}  $sign$offset", if (dur > 0) target / dur else null, holdMs = 0)
    }

    override fun onSeekCommit(target: Double) {
        if (locked()) return
        controller.setScrubbing(false)
        controller.seekTo(target)
        val dur = actions.duration()
        ui.hud.show(HudKind.Seek, PlayerFormat.formatClock(target), if (dur > 0) target / dur else null, holdMs = 600)
    }

    override fun onSeekCancel() {
        controller.scrubCancel()
        if (locked()) return
        ui.hud.clear()
    }

    override fun onAdjust(brightness: Boolean, value01: Double) {
        if (locked()) return
        if (brightness) {
            platform.brightness?.set(value01)
            ui.hud.show(HudKind.Brightness, "亮度 ${kotlin.math.round(value01 * 100).toInt()}%", value01)
        } else {
            val sys = platform.systemVolume
            if (sys != null) sys.set(value01) else controller.setVolume(value01)
            ui.hud.show(HudKind.Volume, "音量 ${kotlin.math.round(value01 * 100).toInt()}%", value01)
        }
    }

    override fun onLongPressStart() {
        if (locked()) return
        rateBefore = snap().rate
        controller.setRate(2.0)
        ui.hud.show(HudKind.Rate, "2x 倍速播放中", holdMs = 0)
    }

    override fun onLongPressEnd() {
        if (locked()) return
        controller.setRate(rateBefore)
        ui.hud.clear()
    }

    override fun read(): GestureStart {
        val p = prefs()
        return GestureStart(controller.positionMs(), actions.duration(), platform.systemVolume?.get() ?: if (p.muted) 0.0 else p.volume, platform.brightness?.get())
    }

    override fun onAnyTouch() {
        if (locked()) return
        controller.userGesture()
    }
}


internal class PlayerActions(
    private val controller: PlayController,
    private val ui: PlayerUi,
    private val g: AppGraph,
    private val prefsStore: PlayerPrefsStore,
    private val primary: FocusRequester,
    private val exit: () -> Unit,
    private val snap: () -> PlayerSnapshot,
    private val prefs: () -> PlayerPrefsData,
    private val settings: () -> JsonObject,
    private val stepMs: () -> Double,
    private val slots: PlayerSlots,

    private val queueStep: (Int) -> Unit = {},
) {
    fun step(): Double = stepMs()

    fun duration(): Double = controller.clock.value.durationMs.takeIf { it > 0 } ?: snap().resolved?.durationMs?.toDouble() ?: 0.0

    fun exitNow() = exit()

    fun toggleFullscreen() {
        val c = g.deps.windowControls ?: return
        c.setFullscreen(!c.fullscreen)
    }

    fun toggleDanmaku() {
        val s = settings()
        val dm = (s["danmaku"] as? JsonObject) ?: JsonObject(emptyMap())
        val render = (dm["render"] as? JsonObject) ?: JsonObject(emptyMap())
        val on = (render["enabled"] as? JsonPrimitive)?.booleanOrNull ?: true
        g.settings.patch("danmaku", "render" to JsonObject(render.toMutableMap().also { it["enabled"] = JsonPrimitive(!on) }))
        ui.hud.show(HudKind.Info, if (on) "弹幕已关闭" else "弹幕已开启")
    }

    fun toggleFavorite() {
        val before = snap().favorite ?: return
        controller.toggleFavorite()
        ui.hud.show(HudKind.Info, if (before) "已取消收藏" else "已收藏", holdMs = 1_000)
    }


    fun userSeek(deltaMs: Double, kind: HudKind? = null) {
        val cur = ui.pendingSeek
        val base = cur?.first ?: controller.positionMs()
        val total = (cur?.second ?: 0.0) + deltaMs
        cur?.third?.cancel()
        val dur = duration()
        val target = maxOf(0.0, if (dur > 0) minOf(base + total, dur) else base + total)
        if (kind != null) {
            ui.hud.show(kind, "${if (total > 0) "+" else "-"}${kotlin.math.round(kotlin.math.abs(total) / 1000).toInt()} 秒", holdMs = 1_000)
        } else {
            ui.hud.show(HudKind.Seek, "${PlayerFormat.formatClock(target)}${if (dur > 0) " / ${PlayerFormat.formatClock(dur)}" else ""}", if (dur > 0) target / dur else null, holdMs = 1_100)
        }
        val job = ui.scope.launch {
            delay(320)
            ui.pendingSeek = null
            controller.seekTo(target)
        }
        ui.pendingSeek = Triple(base, total, job)
    }

    fun run(cmd: PlayerKeyCommand) {
        ui.controls.bump()
        controller.userGesture()
        when (cmd) {
            PlayerKeyCommand.PlayPause -> {
                val wasPaused = snap().paused
                controller.togglePlay()
                ui.hud.show(if (wasPaused) HudKind.Play else HudKind.Pause, if (wasPaused) "播放" else "暂停", holdMs = 700)
            }
            is PlayerKeyCommand.Seek -> userSeek(cmd.dir * (if (cmd.big == true) step() * 3 else step()))
            is PlayerKeyCommand.Volume -> {
                val p = prefs()
                val v = ((if (p.muted) 0.0 else p.volume) + cmd.delta).coerceIn(0.0, 1.0)
                controller.setVolume(v)
                ui.hud.show(HudKind.Volume, "音量 ${kotlin.math.round(v * 100).toInt()}%", v)
            }
            PlayerKeyCommand.Mute -> {
                controller.toggleMute()
                val p = prefsStore.value
                ui.hud.show(HudKind.Volume, if (p.muted) "静音" else "音量 ${kotlin.math.round(p.volume * 100).toInt()}%")
            }
            PlayerKeyCommand.Fullscreen -> toggleFullscreen()
            PlayerKeyCommand.Danmaku -> toggleDanmaku()
            PlayerKeyCommand.Debug -> ui.debug = !ui.debug
            is PlayerKeyCommand.Rate -> {
                val r = PlayerFormat.stepRate(snap().rate, cmd.dir)
                controller.setRate(r)
                ui.hud.show(HudKind.Rate, "${PlayerFormat.rateLabel(r)} 倍速")
            }

            PlayerKeyCommand.Next -> if (snap().next != null) controller.playNext() else queueStep(1)
            PlayerKeyCommand.Prev -> if (snap().prev != null) controller.playPrev() else queueStep(-1)
            is PlayerKeyCommand.ShowControls -> {
                ui.controls.bump()
            }
            PlayerKeyCommand.Episodes -> ui.panels.show(PanelId.Episodes, PanelId.More)
            PlayerKeyCommand.Skip -> controller.skip()
            PlayerKeyCommand.Stop -> exit()
            is PlayerKeyCommand.Fraction -> {
                val dur = duration()
                if (dur > 0) controller.seekTo(dur * cmd.f)
            }
            PlayerKeyCommand.NextPeak -> {
                val find = slots.nextPeakAfter
                val t = find?.invoke(controller.positionMs())
                if (t == null) {
                    ui.hud.show(HudKind.Info, if (find == null || slots.heatQuery?.hasPeaks == false) "这一集没有可跳转的高能点" else "后面没有高能点了", holdMs = 1_400)
                } else {
                    controller.seekTo(t)
                    ui.hud.show(HudKind.Seek, "高能 · ${PlayerFormat.formatClock(t)}", holdMs = 1_400)
                }
            }
            PlayerKeyCommand.Subtitles -> {
                val s = snap()
                val cur = s.subtitles.firstOrNull { it.selected }?.index
                val first = s.subtitles.firstOrNull { it.index != null }?.index
                controller.selectSubtitle(if (cur == null) first else null)
                ui.hud.show(HudKind.Info, if (cur == null) "字幕已开启" else "字幕已关闭")
            }
            PlayerKeyCommand.Favorite -> toggleFavorite()
            PlayerKeyCommand.Bump -> Unit
        }
    }
}










@Composable
private fun TopBar(
    snap: PlayerSnapshot,
    danmakuOn: Boolean,
    fullscreen: Boolean,
    actions: PlayerActions,
    panels: PanelState,
    slots: PlayerSlots,
    modifier: Modifier,
    primary: FocusRequester? = null,
    optionsRequester: FocusRequester? = null,
    backRequester: FocusRequester? = null,
    seekRequester: FocusRequester? = null,
) {
    val g = LocalGraph.current
    val d = GuguTheme.dimens

    val titleBar = if (g.deps.windowControls != null && !fullscreen) 36.dp else 0.dp
    val top = WindowInsets.safeDrawing.asPaddingValues().calculateTopPadding()
    val metrics = tvTitleMetrics()
    val downTarget = seekRequester ?: primary
    Row(
        modifier.fillMaxWidth().padding(top = titleBar + top + d.space3 + d.safeY, start = d.space4 + d.safeX, end = d.space4 + d.safeX),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        PlayerIconButton(
            "返回",
            actions::exitNow,
            Modifier
                .testTag("player-back")
                .focusProperties {
                    optionsRequester?.let { right = it }
                    downTarget?.let { down = it }
                },
            size = metrics.lineH,
            focusRequester = backRequester,
            glass = true,
        ) { PIcon(GuguIcon.ArrowLeft) }
        PlayerTitleBlock(
            snap,
            onVersions = { panels.show(PanelId.Quality) },
            metrics = metrics,
            modifier = Modifier
                .weight(1f)
                .testTag("player-title-block")
                .focusProperties {
                    backRequester?.let { left = it }
                    optionsRequester?.let { right = it }
                    downTarget?.let { down = it }
                },
            subtitleCandidates = if (snap.phase == PlayPhase.Error) tvSubtitleCandidates(snap, null) else tvSubtitleCandidates(snap, engineBadge(snap)),
        )
        Row(
            Modifier
                .testTag("player-options")
                .focusProperties {
                    downTarget?.let { down = it }
                },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {

            val warns = slots.danmakuWarns?.invoke() == true
            PlayerIconButton(
                if (danmakuOn) "弹幕（长按关闭）" else "弹幕（长按开启）",
                { panels.show(PanelId.Danmaku) },
                Modifier
                    .testTag("player-danmaku")
                    .sceneAnchor(panels.anchor(PanelId.Danmaku))
                    .focusProperties {
                        backRequester?.let { left = it }
                        downTarget?.let { down = it }
                    },
                focusRequester = optionsRequester,
                toggled = danmakuOn,
                glass = true,
                onLongClick = actions::toggleDanmaku,
            ) { DanmakuButtonGlyph(danmakuOn, warns) }
            PlayerIconButton(
                "字幕",
                { panels.show(PanelId.Subtitles) },
                Modifier
                    .testTag("player-subtitles")
                    .sceneAnchor(panels.anchor(PanelId.Subtitles))
                    .focusProperties { downTarget?.let { down = it } },
                enabled = snap.phase == PlayPhase.Ready,
                glass = true,
            ) { PIcon(GuguIcon.Captions) }
            PlayerIconButton(
                "音轨",
                { panels.show(PanelId.Audio) },
                Modifier
                    .testTag("player-audio")
                    .sceneAnchor(panels.anchor(PanelId.Audio))
                    .focusProperties { downTarget?.let { down = it } },
                enabled = snap.phase == PlayPhase.Ready,
                glass = true,
            ) { PIcon(GuguIcon.AudioLines) }
            PlayerIconButton(
                "倍速 ${PlayerFormat.rateLabel(snap.rate)}",
                { panels.show(PanelId.Speed) },
                Modifier
                    .testTag("player-speed")
                    .sceneAnchor(panels.anchor(PanelId.Speed))
                    .focusProperties { downTarget?.let { down = it } },
                glass = true,
            ) { PIcon(GuguIcon.Gauge) }
            PlayerIconButton(
                "更多设置",
                { panels.show(PanelId.More) },
                Modifier
                    .testTag("player-more")
                    .sceneAnchor(panels.anchor(PanelId.More))
                    .focusProperties { downTarget?.let { down = it } },
                glass = true,
            ) { PIcon(GuguIcon.Ellipsis) }

            FavoriteButton(
                snap.favorite,
                snap.favoriteBusy,
                actions::toggleFavorite,
                Modifier
                    .testTag("player-favorite")
                    .focusProperties { downTarget?.let { down = it } },
                glass = true,
            )
        }
    }
}

private fun engineBadge(snap: PlayerSnapshot): String? {
    val id = snap.engineId ?: return null
    val name = when (id.id) {
        "web" -> "网页"
        "exoplayer" -> "ExoPlayer"
        "vlc" -> "libVLC"
        else -> id.id
    }
    val mode = when (snap.mode) {
        PlaybackMode.Direct -> "直连"
        PlaybackMode.Remux -> "转封装"
        PlaybackMode.Transcode -> "转码"
        null -> ""
    }
    return listOf(name, mode).filter { it.isNotEmpty() }.joinToString(" · ")
}



@Composable
private fun BottomBar(
    controller: PlayController,
    snap: PlayerSnapshot,
    prefs: PlayerPrefsData,
    fullscreen: Boolean,
    actions: PlayerActions,
    ui: PlayerUi,
    stepMs: Double,
    slots: PlayerSlots,
    primary: FocusRequester,
    modifier: Modifier,
    optionsRequester: FocusRequester? = null,
    seekRequester: FocusRequester? = null,
) {
    val g = LocalGraph.current
    val d = GuguTheme.dimens
    val uiMode = d.mode
    val bottom = WindowInsets.safeDrawing.asPaddingValues().calculateBottomPadding()



    val playSize = playerButtonSize()
    val focusOutset: Dp = (playSize * (PressConfig.FOCUS_SCALE_TV - 1f)) / 2f + PressConfig.FOCUS_RING_TV_DP.dp
    val upTarget = seekRequester ?: optionsRequester
    Column(
        modifier
            .fillMaxWidth()
            .padding(bottom = bottom + d.space3 + d.safeY, start = d.space4 + d.safeX, end = d.space4 + d.safeX),
        verticalArrangement = Arrangement.spacedBy(focusOutset + 8.dp),
    ) {
        SeekRow(controller, snap, stepMs, ui, slots, optionsRequester = optionsRequester, primary = primary, seekRequester = seekRequester)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            val queue = LocalPlayQueue.current
            val qPrev = queue != null && queue.meaningful && queue.hasPrev
            val qNext = queue != null && queue.meaningful && queue.hasNext
            PlayerIconButton(
                if (snap.prev == null && qPrev) "上一项" else "上一集",
                { actions.run(PlayerKeyCommand.Prev) },
                Modifier
                    .testTag("player-prev")
                    .focusProperties { upTarget?.let { up = it } },
                enabled = snap.prev != null || qPrev,
                glass = true,
            ) { PIcon(GuguIcon.SkipBack) }

            PlayerIconButton(
                if (snap.paused) "播放" else "暂停",
                { actions.run(PlayerKeyCommand.PlayPause) },
                Modifier
                    .testTag("player-play")
                    .focusProperties { upTarget?.let { up = it } },
                focusRequester = primary,
                glass = true,
            ) {
                PIcon(if (snap.paused) GuguIcon.Play else GuguIcon.Pause, filled = true)
            }
            PlayerIconButton(
                if (snap.next == null && qNext) "下一项" else "下一集",
                { actions.run(PlayerKeyCommand.Next) },
                Modifier
                    .testTag("player-next")
                    .focusProperties { upTarget?.let { up = it } },
                enabled = snap.next != null || qNext,
                glass = true,
            ) { PIcon(GuguIcon.SkipForward) }
            if (uiMode == UiMode.Desktop) {
                val muted = prefs.muted || snap.autoMuted
                PlayerIconButton(if (muted) "取消静音" else "静音", { actions.run(PlayerKeyCommand.Mute) }, Modifier.testTag("player-mute"), glass = true) {
                    when {
                        muted || prefs.volume == 0.0 -> PGlyph(PlayerGlyph.VolumeX)
                        prefs.volume < 0.5 -> PGlyph(PlayerGlyph.Volume1)
                        else -> PIcon(GuguIcon.Volume2)
                    }
                }
                Box(Modifier.width(d.r(7f)).padding(end = 10.dp).testTag("player-volume")) {
                    Slider(if (muted) 0f else prefs.volume.toFloat(), { v -> controller.setVolume(v.toDouble()) }, label = "音量")
                }
            }
            Spacer(Modifier.weight(1f))

            if (g.deps.windowControls != null) {
                PlayerIconButton(if (fullscreen) "退出全屏" else "全屏", actions::toggleFullscreen, Modifier.testTag("player-fullscreen"), glass = true) {
                    PGlyph(if (fullscreen) PlayerGlyph.Minimize else PlayerGlyph.Maximize)
                }
            }
        }
    }
}


@Composable
private fun SeekRow(
    controller: PlayController,
    snap: PlayerSnapshot,
    stepMs: Double,
    ui: PlayerUi,
    slots: PlayerSlots,
    optionsRequester: FocusRequester? = null,
    primary: FocusRequester? = null,
    seekRequester: FocusRequester? = null,
) {
    val clock by controller.clock.collectAsState()
    val pos = rememberUpdatedState(clock.positionMs)
    val dur = clock.durationMs.takeIf { it > 0 } ?: snap.resolved?.durationMs?.toDouble() ?: 0.0
    Row(
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.focusProperties {
            optionsRequester?.let { up = it }
            primary?.let { down = it }
        },
    ) {
        SeekRailSlot {
            PlayerTag(PlayerFormat.formatClock(clock.positionMs), Modifier.widthIn(min = SeekTimeMinWidth).testTag("player-time"), tabular = true)
        }
        PlayerSeekBar(
            position = pos,
            durationMs = dur,
            bufferedMs = clock.bufferedMs,
            chapters = snap.markers.chapters,
            stepMs = stepMs,
            enabled = snap.phase == PlayPhase.Ready,

            onScrubbing = {
                ui.scrubbing = it
                controller.setScrubbing(it)
            },
            onScrubMove = { ms -> controller.scrubTo(ms) },
            onCommit = { ms -> controller.seekTo(ms) },
            modifier = Modifier
                .weight(1f)
                .then(if (seekRequester != null) Modifier.focusRequester(seekRequester) else Modifier)
                .focusProperties {
                    optionsRequester?.let { up = it }
                    primary?.let { down = it }
                },
            heat = slots.heatStrip,
            heatQuery = slots.heatQuery,
            chapterThumb = rememberChapterThumb(snap.itemId),
        )
        SeekRailSlot {
            PlayerTag(PlayerFormat.formatClock(dur), Modifier.widthIn(min = SeekTimeMinWidth).testTag("player-duration"), tabular = true)
        }
    }
}

@Composable
private fun NextCardWithClock(controller: PlayController, next: BaseItemDto, counting: Boolean, modifier: Modifier) {
    val clock by controller.clock.collectAsState()
    NextCard(next, counting, maxOf(0.0, clock.durationMs - clock.positionMs), { controller.playNext() }, { controller.cancelAutoNext() }, modifier)
}