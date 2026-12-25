package com.gugugaga.app.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.app.ui.WindowButtons
import com.gugugaga.core.MediaSourceInfo
import com.gugugaga.core.describeVersion
import com.gugugaga.core.resolutionLabel
import com.gugugaga.ds.components.Menu
import com.gugugaga.ds.components.MenuEntry
import com.gugugaga.ds.components.MenuItem
import com.gugugaga.ds.components.MenuLabel
import com.gugugaga.ds.components.MenuSeparator
import com.gugugaga.ds.components.MenuStyle
import com.gugugaga.ds.components.MenuSwitchItem
import com.gugugaga.ds.components.PopoverAlign
import com.gugugaga.ds.components.PopoverPlacement
import com.gugugaga.ds.components.Text
import com.gugugaga.ds.glass.sceneAnchor
import com.gugugaga.ds.icons.GuguIcon
import com.gugugaga.ds.theme.GuguTheme
import kotlin.math.roundToInt




















private val BarH = 64.dp

private val DesktopVolumeW = 96.dp
private val DesktopThumbD = 16.dp
private val DesktopVolumeRail = 4.dp
private val InfoH = 22.dp
val DesktopButtonD = 40.dp
val DesktopPlayD = 48.dp
private val DesktopGap = 12.dp
private val BarPadX = 16.dp


@Composable
private fun desktopShadow(): Shadow = playerTextShadow()






private const val SCRIM_START = 0.55f










private const val TOP_PEAK = 0.65f
private const val TOP_SHOULDER = 0.33f
private const val BOTTOM_PEAK = 0.65f





object PlayerScrim {
    private val top = androidx.compose.runtime.mutableStateOf<Float?>(null)
    private val bottom = androidx.compose.runtime.mutableStateOf<Float?>(null)
    var topForTest: Float?
        get() = top.value
        set(v) { top.value = v }
    var bottomForTest: Float?
        get() = bottom.value
        set(v) { bottom.value = v }
}


private fun smoothAlpha(t: Float, peak: Float): Float {
    val x = ((t - SCRIM_START) / (1f - SCRIM_START)).coerceIn(0f, 1f)
    return peak * (x * x * (3f - 2f * x))
}









@Composable
internal fun DesktopPlayerScrims(modifier: Modifier = Modifier) {
    val top = PlayerScrim.topForTest ?: TOP_PEAK
    val bottom = PlayerScrim.bottomForTest ?: BOTTOM_PEAK
    Box(modifier.fillMaxSize()) {
        Box(
            Modifier.fillMaxWidth().height(160.dp).align(Alignment.TopCenter)
                .background(Brush.verticalGradient(0f to Color.Black.copy(alpha = top), TOP_SHOULDER to Color.Black.copy(alpha = top * 0.94f), 1f to Color.Transparent)),
        )
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    *listOf(SCRIM_START, 0.63f, 0.71f, 0.79f, 0.87f, 0.93f, 1f)
                        .map { t -> t to Color.Black.copy(alpha = smoothAlpha(t, bottom)) }
                        .toTypedArray(),
                ),
            ),
        )
    }
}


@Composable
internal fun DesktopControlBarSurface(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    Box(modifier.fillMaxWidth(), content = content)
}


@Composable
internal fun DesktopInfoCapsule(text: String, modifier: Modifier = Modifier, tag: String? = null) {
    Box(
        modifier.height(InfoH)
            .then(if (tag != null) Modifier.testTag(tag) else Modifier)
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text, color = Color.White, weight = FontWeight.SemiBold, maxLines = 1,
            style = GuguTheme.type.caption.copy(fontSize = GuguTheme.type.caption.fontSize * 0.92f, fontFeatureSettings = "tnum", shadow = desktopShadow()),
        )
    }
}






internal fun desktopInfoItems(snap: PlayerSnapshot, debug: PlayerDebug?): List<Pair<String, String>> {
    val out = ArrayList<Pair<String, String>>()
    val src: MediaSourceInfo? = snap.resolved?.mediaSource ?: snap.versions.firstOrNull { it.id == snap.sourceId }
    val video = src?.mediaStreams?.firstOrNull { it.type == "Video" }
    debug?.engine?.extra?.get("hwdec")?.takeIf { it.isNotBlank() }?.let { out += "decode" to if (it == "no") "SW" else "HW" }
    video?.codec?.takeIf { it.isNotBlank() }?.let { out += "codec" to it.uppercase() }
    val res = resolutionLabel(video?.width, video?.height).ifEmpty { resolutionLabel(debug?.engine?.videoWidth, debug?.engine?.videoHeight) }
    if (res.isNotEmpty()) out += "res" to res
    val fps = video?.realFrameRate?.takeIf { it > 0 } ?: debug?.engine?.fps
    if (fps != null && fps > 0) out += "fps" to "${kotlin.math.round(fps).toInt()}FPS"
    val bitrate = video?.bitRate?.takeIf { it > 0 }
    if (bitrate != null) out += "bitrate" to "${bitrate / 1000}kbps"
    return out
}


@Composable
internal fun androidx.compose.foundation.layout.RowScope.DesktopInfoCapsules(snap: PlayerSnapshot, controller: PlayController) {

    val debug by produceState<PlayerDebug?>(null, snap.engineVersion, snap.itemId) {
        value = runCatching { controller.debug() }.getOrNull()
    }
    val items = remember(snap, debug) { desktopInfoItems(snap, debug) }
    for ((key, value) in items) DesktopInfoCapsule(value, tag = if (key == "decode" || key == "codec") "player-engine" else null)
}





@Composable
internal fun DesktopPlayerTop(snap: PlayerSnapshot, actions: PlayerActions, fullscreen: Boolean, speed: String?, modifier: Modifier = Modifier) {
    val g = LocalGraph.current
    val controls = g.deps.windowControls
    val queue = LocalPlayQueue.current?.takeIf { it.meaningful }
    val sub = listOf(snap.subtitle, queue?.label.orEmpty()).filter { it.isNotEmpty() }.joinToString(" · ")
    val bar: @Composable () -> Unit = {
        Box(Modifier.fillMaxWidth().height(52.dp)) {



            Row(Modifier.align(Alignment.CenterStart).padding(start = BarPadX), verticalAlignment = Alignment.CenterVertically) {
                PlayerIconButton("返回", actions::exitNow, Modifier.testTag("player-back"), size = DesktopButtonD, glass = true) { PIcon(GuguIcon.ArrowLeft) }
            }
            Row(
                Modifier.align(Alignment.Center).padding(horizontal = 220.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    snap.title.ifEmpty { "正在加载…" }, Modifier.testTag("player-title").widthIn(max = 420.dp),
                    color = Color.White, weight = FontWeight.Bold, maxLines = 1,
                    style = GuguTheme.type.title.copy(shadow = desktopShadow()),
                )
                if (sub.isNotEmpty()) {
                    Text(
                        sub, Modifier.testTag("player-subtitle"),
                        color = Color.White.copy(alpha = 0.82f), weight = FontWeight.Medium, maxLines = 1,
                        style = GuguTheme.type.body.copy(shadow = desktopShadow()),
                    )
                }
            }
            Row(Modifier.align(Alignment.CenterEnd), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DesktopGap)) {


                PlayerSpeedText(speed, plate = false)

                if (controls != null) PlayerPinButton(controls.alwaysOnTop, { controls.setAlwaysOnTop(!controls.alwaysOnTop) }, size = DesktopButtonD, glass = true)
                if (controls != null && !fullscreen) WindowButtons(controls, onArt = true)
            }
        }
    }
    if (controls != null) controls.DragArea(modifier.fillMaxWidth().height(52.dp)) { bar() } else Box(modifier) { bar() }
}






@Composable
internal fun DesktopPlayerRail(snap: PlayerSnapshot, actions: PlayerActions, panels: PanelState, modifier: Modifier = Modifier) {
    val shot = rememberScreenshotAction(snap)
    Column(
        modifier.testTag("player-rail"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(DesktopGap),
    ) {
        if (shot != null) {
            PlayerIconButton("截图", shot, Modifier.testTag("player-shot"), size = DesktopButtonD, glass = true) {
                PIcon(GuguIcon.Camera)
            }
        }
        PlayerIconButton("播放队列", { panels.show(PanelId.Queue) }, Modifier.testTag("player-queue").sceneAnchor(panels.anchor(PanelId.Queue)), size = DesktopButtonD, glass = true) {
            PIcon(GuguIcon.ListVideo)
        }
        FavoriteButton(snap.favorite, snap.favoriteBusy, actions::toggleFavorite, Modifier.testTag("player-favorite"), size = DesktopButtonD, glass = true)
    }
}


@Composable
internal fun DesktopCircleButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tag: String? = null,
    onLongClick: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    PlayerIconButton(
        label, onClick,
        modifier.then(if (tag != null) Modifier.testTag(tag) else Modifier),
        toggled = false, size = DesktopButtonD, glass = true, onLongClick = onLongClick,
        content = content,
    )
}

@Composable
private fun canPrev(snap: PlayerSnapshot): Boolean {
    val q = LocalPlayQueue.current
    return snap.prev != null || (q != null && q.meaningful && q.hasPrev)
}

@Composable
private fun canNext(snap: PlayerSnapshot): Boolean {
    val q = LocalPlayQueue.current
    return snap.next != null || (q != null && q.meaningful && q.hasNext)
}






@Composable
internal fun DesktopPlayerBottom(
    controller: PlayController,
    snap: PlayerSnapshot,
    prefs: PlayerPrefsData,
    actions: PlayerActions,
    ui: PlayerUi,
    stepMs: Double,
    slots: PlayerSlots,
    primary: FocusRequester,
    danmakuOn: Boolean,
    onVolume: (Double) -> Unit,

    volumeOverride: Double? = null,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxWidth()) {

        Row(
            Modifier.fillMaxWidth().padding(start = BarPadX, end = BarPadX, bottom = 8.dp).testTag("player-info"),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DesktopInfoCapsules(snap, controller)
        }
        DesktopControlBarSurface(Modifier.testTag("player-bar")) {
            Column {


                val band = if (slots.heatStrip != null) slots.heatQuery?.reach ?: 0.dp else 0.dp
                val extra = maxOf(0.dp, band - BarH / 2)
                if (extra > 0.dp) Box(Modifier.fillMaxWidth().height(extra))
                Row(
                    Modifier.fillMaxWidth().height(BarH).padding(horizontal = BarPadX),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(DesktopGap),
                ) {

                    PlayerIconButton("上一集", { actions.run(PlayerKeyCommand.Prev) }, Modifier.testTag("player-prev"), enabled = canPrev(snap), size = DesktopButtonD, glass = true) { PIcon(GuguIcon.SkipBack) }
                    PlayerIconButton(
                        if (snap.paused) "播放" else "暂停", { actions.run(PlayerKeyCommand.PlayPause) }, Modifier.testTag("player-play"),
                        size = DesktopPlayD, focusRequester = primary, glass = true,
                    ) { PIcon(if (snap.paused) GuguIcon.Play else GuguIcon.Pause, filled = true) }
                    PlayerIconButton("下一集", { actions.run(PlayerKeyCommand.Next) }, Modifier.testTag("player-next"), enabled = canNext(snap), size = DesktopButtonD, glass = true) { PIcon(GuguIcon.SkipForward) }
                    DesktopSeekRow(controller, snap, stepMs, ui, slots)
                    DesktopVolume(prefs.muted || snap.autoMuted, volumeOverride ?: prefs.volume, { actions.run(PlayerKeyCommand.Mute) }, onVolume)
                    DesktopCircleButton("音轨", { ui.panels.show(PanelId.Audio) }, Modifier.sceneAnchor(ui.panels.anchor(PanelId.Audio)), tag = "player-audio") { PIcon(GuguIcon.AudioLines) }
                    DesktopCircleButton("字幕", { ui.panels.show(PanelId.Subtitles) }, Modifier.sceneAnchor(ui.panels.anchor(PanelId.Subtitles)), tag = "player-subtitles") { PIcon(GuguIcon.Captions) }
                    DesktopCircleButton(
                        if (danmakuOn) "弹幕（长按关闭）" else "弹幕（长按开启）",
                        { ui.panels.show(PanelId.Danmaku) }, Modifier.sceneAnchor(ui.panels.anchor(PanelId.Danmaku)),
                        tag = "player-danmaku", onLongClick = { actions.toggleDanmaku() },
                    ) { DanmakuButtonGlyph(danmakuOn, slots.danmakuWarns?.invoke() == true) }
                    DesktopCircleButton("倍速 ${PlayerFormat.rateLabel(snap.rate)}", { ui.panels.show(PanelId.Speed) }, Modifier.sceneAnchor(ui.panels.anchor(PanelId.Speed)), tag = "player-speed") { PIcon(GuguIcon.Gauge) }
                    DesktopCircleButton("更多设置", { ui.panels.show(PanelId.More) }, Modifier.sceneAnchor(ui.panels.anchor(PanelId.More)), tag = "player-more") { PIcon(GuguIcon.Ellipsis) }
                }
            }
        }
    }
}


@Composable
private fun RowScope.DesktopSeekRow(controller: PlayController, snap: PlayerSnapshot, stepMs: Double, ui: PlayerUi, slots: PlayerSlots) {
    val clock by controller.clock.collectAsState()
    val pos = rememberUpdatedState(clock.positionMs)
    val dur = clock.durationMs.takeIf { it > 0 } ?: snap.resolved?.durationMs?.toDouble() ?: 0.0
    BellTime(PlayerFormat.formatClock(clock.positionMs), Modifier.testTag("player-time"))


    val seekH = GuguTheme.dimens.r(1.75f)
    Box(
        Modifier.weight(1f).fillMaxHeight().padding(horizontal = 4.dp),
        contentAlignment = Alignment.BottomStart,
    ) {
        PlayerSeekBar(
            position = pos,
            durationMs = dur,
            bufferedMs = clock.bufferedMs,
            chapters = snap.markers.chapters,
            stepMs = stepMs,
            enabled = snap.phase == PlayPhase.Ready,
            onScrubbing = { ui.scrubbing = it },
            onCommit = { ms -> controller.seekTo(ms) },
            modifier = Modifier.offset(y = -(BarH / 2 - seekH / 2)),
            heat = slots.heatStrip,
            heatQuery = slots.heatQuery,
            chapterThumb = rememberChapterThumb(snap.itemId),
        )
    }
    BellTime(PlayerFormat.formatClock(dur), Modifier.testTag("player-duration"))
}


@Composable
private fun BellTime(text: String, modifier: Modifier = Modifier) {
    Text(
        text, modifier,
        color = Color.White, weight = FontWeight.SemiBold, maxLines = 1,
        style = GuguTheme.type.caption.copy(fontFeatureSettings = "tnum", shadow = desktopShadow()),
    )
}










@Composable
private fun RowScope.DesktopVolume(muted: Boolean, volume: Double, onMute: () -> Unit, onVolume: (Double) -> Unit) {
    PlayerIconButton(if (muted) "取消静音" else "静音", onMute, Modifier.testTag("player-mute"), size = DesktopButtonD, glass = true) {
        when {
            muted || volume == 0.0 -> PGlyph(PlayerGlyph.VolumeX)
            volume < 0.5 -> PGlyph(PlayerGlyph.Volume1)
            else -> PIcon(GuguIcon.Volume2)
        }
    }
    val v = (if (muted) 0f else volume.toFloat()).coerceIn(0f, 1f)
    val live = rememberUpdatedState(onVolume)
    BoxWithConstraints(
        Modifier.width(DesktopVolumeW).height(DesktopButtonD).testTag("player-volume")
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    var dragging = false
                    while (true) {
                        val ev = awaitPointerEvent()
                        val ch = ev.changes.firstOrNull() ?: continue
                        val w = size.width.toFloat().coerceAtLeast(1f)
                        val f = (ch.position.x / w).coerceIn(0f, 1f)
                        when (ev.type) {
                            androidx.compose.ui.input.pointer.PointerEventType.Press -> {
                                dragging = true
                                live.value(f.toDouble())
                                ch.consume()
                            }
                            androidx.compose.ui.input.pointer.PointerEventType.Move -> if (dragging) {
                                live.value(f.toDouble())
                                ch.consume()
                            }
                            androidx.compose.ui.input.pointer.PointerEventType.Release -> if (dragging) {
                                dragging = false
                                ch.consume()
                            }
                            else -> Unit
                        }
                    }
                }
            }
            .semantics { contentDescription = "音量"; stateDescription = "${(v * 100).toInt()} %" },
        contentAlignment = Alignment.CenterStart,
    ) {
        val thumbPx = with(LocalDensity.current) { DesktopThumbD.toPx() }

        Box(
            Modifier.padding(horizontal = DesktopThumbD / 2).fillMaxWidth().height(DesktopVolumeRail)
                .clip(CircleShape).background(Color(0x730A0A0E)),
        ) {
            if (v > 0f) {
                Box(Modifier.fillMaxWidth(v).fillMaxHeight().clip(CircleShape).background(Color.White))
            }
        }
        val start = trackThumbStart(constraints.maxWidth.toFloat(), v, thumbPx)
        Box(
            Modifier.offset { androidx.compose.ui.unit.IntOffset(start.roundToInt(), 0) }
                .size(DesktopThumbD).testTag("player-volume-thumb")
                .shadow(4.dp, CircleShape, ambientColor = Color.Black.copy(alpha = 0.5f), spotColor = Color.Black.copy(alpha = 0.5f))
                .clip(CircleShape).background(Color.White),
        )
    }
}






internal fun trackThumbStart(trackPx: Float, v: Float, thumbPx: Float): Float {
    if (trackPx <= thumbPx) return 0f
    return (trackPx - thumbPx) * v.coerceIn(0f, 1f)
}








@Composable
internal fun DesktopPlayerMenus(
    state: PanelState,
    controller: PlayController,
    snap: PlayerSnapshot,
    prefs: PlayerPrefsData,
    debugOn: Boolean,
    onDebug: (Boolean) -> Unit,
    onEpisode: (com.gugugaga.core.BaseItemDto) -> Unit,
    slots: PlayerSlots,
    onNextPeak: (() -> Unit)?,
    onQueueSelect: ((Int) -> Unit)?,
    fullscreen: Boolean,
    onFullscreen: () -> Unit,
    danmakuOn: Boolean,
    onToggleDanmaku: () -> Unit,
) {
    val close = state::close

    val copyInfo = rememberCopyPlayInfo(controller, snap, debugOn)
    val externals = rememberExternalPlayers()
    val pickExternal = rememberExternalPick(controller, snap)


    var pending by remember { mutableStateOf<PanelId?>(null) }
    LaunchedEffect(state.open) {
        val p = pending ?: return@LaunchedEffect
        if (state.open == null) {
            pending = null
            state.show(p, PanelId.More)
        }
    }
    val openPanel: (PanelId) -> Unit = { pending = it }


    DesktopMenu(state, PanelId.Audio, buildList {
        if (snap.audio.isEmpty()) add(MenuItem("没有可切换的音轨", {}, enabled = false))
        for (t in snap.audio) add(MenuItem(t.label, { t.index?.let(controller::selectAudio); close() }, checked = t.selected, testTag = "player-audio-${t.index}"))
    })


    val delay = snap.subtitleDelayMs
    DesktopMenu(state, PanelId.Subtitles, buildList {
        add(MenuItem("关闭字幕", { controller.selectSubtitle(null); close() }, checked = snap.subtitleIndex == null, testTag = "player-subtitle-off"))
        for (t in snap.subtitles.filter { it.index != null }) add(MenuItem(t.label, { controller.selectSubtitle(t.index); close() }, checked = t.selected, hint = t.badge, testTag = "player-subtitle-${t.index}"))
        add(MenuSeparator)
        add(
            MenuItem(
                "字幕延迟", {}, hint = "${if (delay > 0) "+" else ""}${oneDecimalSeconds(delay)} 秒", testTag = "player-subdelay",
                submenu = listOf(
                    MenuItem("提前 0.1 秒", { controller.setSubtitleDelay((delay - 100).coerceAtLeast(-30_000)) }, testTag = "player-subdelay-minus", keepOpen = true),
                    MenuItem("推迟 0.1 秒", { controller.setSubtitleDelay((delay + 100).coerceAtMost(30_000)) }, testTag = "player-subdelay-plus", keepOpen = true),
                    MenuItem("归零", { controller.setSubtitleDelay(0) }, testTag = "player-subdelay-zero"),
                ),
            ),
        )
    })


    DesktopMenu(state, PanelId.Speed, PlayerFormat.RATES.map { r ->
        MenuItem(if (r == 1.0) "正常 (1x)" else PlayerFormat.rateLabel(r), { controller.setRate(r); close() }, checked = kotlin.math.abs(snap.rate - r) < 0.01, testTag = "player-rate-$r")
    })




    val aspectLabel = ASPECTS.firstOrNull { it.first == prefs.aspect }?.second ?: ""
    DesktopMenu(state, PanelId.More, buildList {
        add(
            MenuItem(
                "版本与画质", {}, hint = versionHint(snap), testTag = "player-more-quality",
                submenu = buildList {
                    if (snap.versions.size > 1) {
                        add(MenuLabel("版本"))
                        snap.versions.forEachIndexed { i, v ->
                            val video = v.mediaStreams?.firstOrNull { it.type == "Video" }
                            val title = v.name?.takeIf { it.isNotBlank() } ?: resolutionLabel(video?.width, video?.height).ifEmpty { "版本 ${i + 1}" }
                            add(MenuItem(title, { controller.setSource(v.id) }, checked = v.id == snap.sourceId, hint = describeVersion(v).takeIf { it.isNotEmpty() }, testTag = "player-version-${v.id}"))
                        }
                        add(MenuSeparator)
                    }
                    add(MenuLabel("画质上限"))
                    for (b in BITRATES) add(MenuItem(if (b == 0.0) "原画 / 自动" else "${b.toInt()} Mbps", { controller.setMaxBitrate(b) }, checked = snap.maxBitrateMbps == b, testTag = "player-bitrate-${b.toInt()}"))
                },
            ),
        )
        add(MenuItem("画面比例", {}, hint = aspectLabel, testTag = "player-more-aspect", submenu = ASPECTS.map { (mode, label) -> MenuItem(label, { controller.setAspect(mode) }, checked = prefs.aspect == mode, testTag = "player-aspect-${mode.id}") }))
        val alt = controller.coreAlternative()
        if (alt != null || snap.canExternal) {
            add(
                MenuItem(
                    "播放内核", {}, hint = snap.engineId?.id, testTag = "player-more-core",
                    submenu = buildList {
                        if (alt != null) add(MenuItem("改用 $alt", { controller.switchCore() }, testTag = "player-core-switch"))
                        if (snap.canExternal) add(MenuItem("用外部播放器打开", { controller.openExternalNow() }, hint = "手动选择；不回传播放进度", testTag = "player-core-external"))
                    },
                ),
            )
        }
        if (snap.episodes.size > 1 || snap.markers.chapters.isNotEmpty()) {
            add(
                MenuItem(
                    "选集与章节", {}, hint = if (snap.episodes.size > 1) "${snap.episodes.size} 集" else "${snap.markers.chapters.size} 章", testTag = "player-more-episodes",
                    submenu = buildList {
                        if (snap.episodes.size > 1) {
                            add(MenuLabel("选集"))
                            for (ep in snap.episodes) {
                                val current = ep.id == snap.item?.id
                                add(MenuItem(listOf(PlayerFormat.episodeLabel(ep).ifEmpty { ep.indexNumber?.toString() ?: "" }, ep.name).filter { it.isNotEmpty() }.joinToString(" "), { if (!current) onEpisode(ep) }, checked = current, testTag = "player-episode-${ep.id}"))
                            }
                        }
                        if (snap.markers.chapters.isNotEmpty()) {
                            add(MenuLabel("章节"))
                            for (c in snap.markers.chapters) add(MenuItem("${PlayerFormat.formatClock(c.startMs)}  ${com.gugugaga.app.model.chapterTitle(c.name)}", { controller.seekTo(c.startMs.toDouble()) }, testTag = "player-chapter-${c.sourceIndex}"))
                        }
                    },
                ),
            )
        }
        add(MenuSeparator)
        add(MenuItem(if (fullscreen) "退出全屏" else "全屏", { close(); onFullscreen() }, testTag = "player-fullscreen"))

        if (pickExternal != null && externals.isNotEmpty()) {
            add(
                MenuItem(
                    "外部播放器", {}, hint = "${externals.size} 个可用", testTag = "player-more-external",
                    submenu = externals.map { p -> MenuItem(p.name, { close(); pickExternal(p) }, testTag = "player-external-${p.id}") },
                ),
            )
        }

        if (copyInfo != null) add(MenuItem("复制播放信息", { close(); copyInfo() }, hint = "引擎、来源、画质", testTag = "player-more-copy"))
        add(MenuSwitchItem("调试信息", debugOn, { onDebug(!debugOn) }, testTag = "player-more-debug"))
    })


    val queue = LocalPlayQueue.current
    DesktopMenu(state, PanelId.Queue, buildList {
        if (queue == null || !queue.meaningful) {
            add(MenuItem("这个播放列表只有一项", {}, enabled = false))
        } else {
            add(MenuLabel(queue.title.ifBlank { "播放队列" }))
            queue.entries.forEachIndexed { i, e ->
                add(MenuItem(e.name, { onQueueSelect?.invoke(i); close() }, checked = i == queue.index, enabled = onQueueSelect != null, testTag = "player-queue-$i"))
            }
        }
    })
}


@Composable
private fun DesktopMenu(state: PanelState, id: PanelId, items: List<MenuEntry>) {
    Menu(
        open = state.open == id,
        anchor = state.anchor(id),
        onDismiss = state::close,
        items = items,
        modifier = Modifier.testTag(id.tag),
        style = MenuStyle.Cascade,
        placement = PopoverPlacement.Above,
        align = PopoverAlign.End,
    )
}

private fun versionHint(snap: PlayerSnapshot): String? {
    val src = snap.resolved?.mediaSource ?: snap.versions.firstOrNull { it.id == snap.sourceId } ?: return null
    val video = src.mediaStreams?.firstOrNull { it.type == "Video" }
    return resolutionLabel(video?.width, video?.height).takeIf { it.isNotEmpty() }
}


private fun oneDecimalSeconds(ms: Long): String {
    val tenths = kotlin.math.abs(ms) / 100
    return (if (ms < 0) "-" else "") + "${tenths / 10}.${tenths % 10}"
}