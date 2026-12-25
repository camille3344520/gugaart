package com.gugugaga.app.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.gugugaga.core.PlaybackMode
import com.gugugaga.core.describeVersion
import com.gugugaga.app.ui.rememberUrlContext
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.ds.components.Menu
import com.gugugaga.ds.components.MenuEntry
import com.gugugaga.ds.components.MenuItem
import com.gugugaga.ds.components.MenuLabel
import com.gugugaga.ds.components.MenuSeparator
import com.gugugaga.ds.components.MenuStyle
import com.gugugaga.ds.components.MenuSwitchItem
import com.gugugaga.ds.components.Popover
import com.gugugaga.ds.components.PopoverAlign
import com.gugugaga.ds.components.PopoverPlacement
import com.gugugaga.ds.components.Switch
import com.gugugaga.ds.components.Text
import com.gugugaga.ds.glass.MaterialName
import com.gugugaga.ds.glass.SceneAnchor
import com.gugugaga.ds.glass.glass
import com.gugugaga.ds.icons.GuguIcon
import com.gugugaga.ds.icons.Icon
import com.gugugaga.ds.physics.PressKind
import com.gugugaga.ds.physics.focusInset
import com.gugugaga.ds.physics.focusRing
import com.gugugaga.ds.physics.pressGraphics
import com.gugugaga.ds.physics.pressHighlight
import com.gugugaga.ds.physics.pressable
import com.gugugaga.ds.physics.rememberPressState
import com.gugugaga.ds.theme.GuguTheme
import com.gugugaga.ds.theme.UiMode


enum class PanelId(val tag: String, val title: String) {
    Audio("player-panel-audio", "音轨"),
    Subtitles("player-panel-subtitles", "字幕"),
    Speed("player-panel-speed", "倍速"),
    Aspect("player-panel-aspect", "画面比例"),
    Quality("player-panel-quality", "版本与画质"),
    More("player-panel-more", "更多"),
    Episodes("player-panel-episodes", "选集与章节"),
    Danmaku("player-panel-danmaku", "弹幕"),
    Picker("player-panel-picker", "弹幕来源"),


    Queue("player-panel-queue", "播放队列"),
}





private val PHONE_ABOVE = setOf(PanelId.Audio, PanelId.Subtitles, PanelId.Speed, PanelId.Episodes)


@Stable
class PanelState {
    var open by mutableStateOf<PanelId?>(null)
        private set
    var anchorOf by mutableStateOf<PanelId?>(null)
        private set




    private var cover by mutableStateOf<androidx.compose.ui.geometry.Rect?>(null)






    val coverRect: androidx.compose.ui.geometry.Rect? get() = if (open == null) null else cover


    internal fun reportCover(id: PanelId, rect: androidx.compose.ui.geometry.Rect) {
        if (open == id) cover = rect
    }

    private val anchors = HashMap<PanelId, SceneAnchor>()

    fun anchor(id: PanelId): SceneAnchor = anchors.getOrPut(id) { SceneAnchor() }


    fun show(id: PanelId, from: PanelId = if (id in OWN_BUTTON) id else PanelId.More) {
        open = id
        anchorOf = from
    }

    fun close() {
        val parent = anchorOf
        if (parent != null && parent != open) {
            anchorOf = null
            open = parent
        } else {
            open = null
            anchorOf = null
            cover = null
        }
    }

    private companion object {
        val OWN_BUTTON = setOf(PanelId.Audio, PanelId.Subtitles, PanelId.Speed, PanelId.More, PanelId.Danmaku, PanelId.Picker, PanelId.Aspect, PanelId.Quality)
    }
}

val ASPECTS: List<Pair<AspectMode, String>> = listOf(
    AspectMode.Contain to "自适应",
    AspectMode.Cover to "填充（裁切）",
    AspectMode.Fill to "拉伸",
    AspectMode.Ratio16x9 to "16 : 9",
    AspectMode.Ratio4x3 to "4 : 3",
)

internal val BITRATES = listOf(0.0, 20.0, 8.0, 4.0, 2.0, 1.0)










@Composable
fun PlayerPanel(state: PanelState, id: PanelId, minWidth: androidx.compose.ui.unit.Dp = 272.dp, content: @Composable ColumnScope.() -> Unit) {
    val open = state.open == id
    val mode = GuguTheme.dimens.mode
    val phone = mode == UiMode.Phone



    if (phone && id in DRAWER_PANELS) {
        DrawerPanel(state, id, content)
    } else if (phone) {
        val d = GuguTheme.dimens
        Popover(
            open = open,
            anchor = state.anchor(state.anchorOf ?: id),
            onDismiss = state::close,
            placement = if (id in PHONE_ABOVE) PopoverPlacement.Above else PopoverPlacement.Auto,
            align = PopoverAlign.End,
            radius = 20.dp,
            enterMs = 160,
            contentPadding = d.r(0.5f),
            minWidth = minWidth,
            modifier = Modifier.testTag(id.tag),
        ) {
            Text(id.title, Modifier.padding(start = 6.dp, end = 6.dp, top = 4.dp, bottom = 2.dp), color = PlayerColors.TextDim, style = GuguTheme.type.caption, weight = FontWeight.SemiBold)
            content()
        }
    } else {


        val windows = mode == UiMode.Desktop




        BoxWithConstraints(Modifier.fillMaxSize()) {
            val maxH = (maxHeight * 0.8f).coerceAtLeast(180.dp)
            Popover(
                open = open,
                anchor = state.anchor(state.anchorOf ?: id),
                onDismiss = state::close,
                modifier = Modifier
                    .testTag(id.tag).widthIn(min = minWidth).heightIn(max = maxH)

                    .onGloballyPositioned { state.reportCover(id, it.boundsInRoot()) },
                placement = if (windows) PopoverPlacement.Above else PopoverPlacement.Auto,
                align = if (windows) PopoverAlign.End else PopoverAlign.Start,
                radius = if (windows) 20.dp else null,
                enterMs = if (windows) 160 else null,
                contentPadding = if (windows) 8.dp else null,
            ) {
                Text(id.title, Modifier.padding(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 4.dp), color = Color.White, weight = FontWeight.Bold)
                content()
            }
        }
    }
}


internal val DRAWER_PANELS = setOf(PanelId.Danmaku, PanelId.Picker)







internal val DrawerGlassShade = Color(0x9910101A)


internal fun PanelState.drawerOpen(mode: UiMode): Boolean = mode == UiMode.Phone && open in DRAWER_PANELS








@Composable
private fun DrawerPanel(state: PanelState, id: PanelId, content: @Composable ColumnScope.() -> Unit) {
    val open = state.open == id
    BoxWithConstraints(Modifier.fillMaxSize()) {

        val wide = maxWidth > maxHeight || maxWidth >= 600.dp
        val enter = if (wide) slideInHorizontally(tween(180)) { it } + fadeIn(tween(120)) else slideInVertically(tween(180)) { it } + fadeIn(tween(120))
        val exit = if (wide) slideOutHorizontally(tween(150)) { it } + fadeOut(tween(120)) else slideOutVertically(tween(150)) { it } + fadeOut(tween(120))
        AnimatedVisibility(visible = open, modifier = Modifier.fillMaxSize(), enter = enter, exit = exit) {
            Box(Modifier.fillMaxSize()) {

                Box(
                    Modifier.fillMaxSize().pointerInput(Unit) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false).consume()
                            if (waitForUpOrCancellation() != null) state.close()
                        }
                    },
                )
                val shape = if (wide) RoundedCornerShape(0.dp) else RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
                Column(
                    Modifier
                        .align(if (wide) Alignment.CenterEnd else Alignment.BottomCenter)
                        .then(if (wide) Modifier.width(400.dp).fillMaxHeight() else Modifier.fillMaxWidth().fillMaxHeight(0.75f))
                        .testTag(id.tag)

                        .onGloballyPositioned { state.reportCover(id, it.boundsInRoot()) }
                        .clip(shape)



                        .glass(MaterialName.Pop, if (wide) 0.dp else 20.dp, shade = DrawerGlassShade),
                ) {

                    Row(
                        Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(id.title, Modifier.weight(1f), color = Color.White, weight = FontWeight.Bold, style = GuguTheme.type.title, maxLines = 1)
                        PlayerIconButton("关闭${id.title}", state::close, Modifier.testTag("${id.tag}-close"), size = 40.dp) { Icon(GuguIcon.X, Color.White, 20.dp) }
                    }
                    Column(
                        Modifier.weight(1f).verticalScroll(rememberScrollState(initial = LocalPlayerPreview.current?.danmakuPanelScrollPx ?: 0)).padding(start = 8.dp, end = 8.dp, bottom = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(GuguTheme.dimens.r(0.1f)),
                    ) {

                        androidx.compose.runtime.CompositionLocalProvider(com.gugugaga.ds.glass.LocalLensOnGlass provides true) { content() }
                    }
                }
            }
        }
    }
}

@Composable
fun PanelSection(title: String?, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 6.dp)) {
        if (title != null) Text(title, Modifier.padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 2.dp), color = PlayerColors.TextDim, style = GuguTheme.type.caption, weight = FontWeight.SemiBold)
        content()
    }
}





@Composable
fun ChoiceRow(label: String, onClick: () -> Unit, modifier: Modifier = Modifier, hint: String? = null, checked: Boolean = false, enabled: Boolean = true, chevron: Boolean = false, focusRequester: androidx.compose.ui.focus.FocusRequester? = null) {
    val d = GuguTheme.dimens
    val press = rememberPressState(PressKind.Button)
    val shape = RoundedCornerShape(if (d.isPhone) 10.dp else d.radiusSm)
    val leading = d.isPhone
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = if (d.isPhone) 44.dp else d.ctlHSm + 4.dp)
            .semantics { selected = checked }


            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)



            .pressGraphics(press)
            .clip(shape)
            .focusInset(press, shape, com.gugugaga.ds.components.rowFocusFill(GuguTheme.colors))
            .pressHighlight(press, shape)
            .pressable(press, enabled = enabled, role = Role.Button, label = label, onClick = onClick)
            .alpha(if (enabled) 1f else 0.4f)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (leading) Box(Modifier.size(20.dp), contentAlignment = Alignment.Center) {
            if (checked) Icon(GuguIcon.Check, Color.White, 16.dp, strokeWidth = 2.8f)
        }
        Column(Modifier.weight(1f)) {
            Text(label, color = Color.White, weight = if (checked) FontWeight.Bold else FontWeight.Medium, maxLines = 2)
            if (hint != null) Text(hint, color = PlayerColors.TextDim, style = GuguTheme.type.caption, maxLines = 2)
        }
        if (checked && !leading) Icon(GuguIcon.Check, Color.White, 18.dp, strokeWidth = 3f)
        if (chevron) Icon(GuguIcon.ChevronRight, PlayerColors.TextDim, 18.dp)
    }
}






@Composable
private fun ChapterRow(url: String?, label: String, checked: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    if (url == null) {
        ChoiceRow(label, onClick, modifier, checked = checked)
        return
    }
    val image = com.gugugaga.app.data.rememberImage(url)
    val press = rememberPressState(PressKind.Button)
    val shape = RoundedCornerShape(8.dp)
    Row(
        modifier.fillMaxWidth().semantics { selected = checked }.pressGraphics(press).clip(shape).focusInset(press, shape, com.gugugaga.ds.components.rowFocusFill(GuguTheme.colors)).pressHighlight(press, shape)
            .pressable(press, role = Role.Button, label = label, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(Modifier.width(56.dp).height(32.dp).clip(shape).background(PlayerColors.Card), contentAlignment = Alignment.Center) {
            if (image != null) com.gugugaga.ds.components.ArtImage(image, label, Modifier.fillMaxSize())
        }
        Text(label, Modifier.weight(1f), color = Color.White, weight = if (checked) FontWeight.Bold else FontWeight.Medium, maxLines = 2)
        if (checked) Icon(GuguIcon.Check, Color.White, 18.dp, strokeWidth = 3f)
    }
}


@Composable
fun PlayerPanels(
    state: PanelState,
    controller: PlayController,
    snap: PlayerSnapshot,
    prefs: PlayerPrefsData,
    positionMs: () -> Double,
    debugOn: Boolean,
    onDebug: (Boolean) -> Unit,
    onEpisode: (com.gugugaga.core.BaseItemDto) -> Unit,
    slots: PlayerSlots,
    onNextPeak: (() -> Unit)?,
    danmakuOn: Boolean = true,
    onToggleDanmaku: () -> Unit = {},
    onQueueSelect: ((Int) -> Unit)? = null,
    fullscreen: Boolean = false,
    onFullscreen: () -> Unit = {},
) {
    val phone = GuguTheme.dimens.mode == UiMode.Phone
    val desktop = GuguTheme.dimens.mode == UiMode.Desktop
    val close = state::close


    if (desktop) {
        DesktopPlayerMenus(
            state, controller, snap, prefs, debugOn, onDebug, onEpisode, slots, onNextPeak, onQueueSelect,
            fullscreen, onFullscreen, danmakuOn, onToggleDanmaku,
        )
    } else {
        PlayerPanel(state, PanelId.Audio) {
            if (snap.audio.isEmpty()) Text("没有可切换的音轨", Modifier.padding(12.dp), color = PlayerColors.TextDim)
            for (t in snap.audio) ChoiceRow(t.label, { t.index?.let(controller::selectAudio); close() }, Modifier.testTag("player-audio-${t.index}"), checked = t.selected)
        }

        PlayerPanel(state, PanelId.Subtitles) {
            for (t in snap.subtitles) {
                ChoiceRow(t.label, { controller.selectSubtitle(t.index); close() }, Modifier.testTag("player-subtitle-${t.index ?: "off"}"), hint = t.badge, checked = t.selected)
            }
            PanelSection("字幕延迟") {
                Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val v = snap.subtitleDelayMs
                    PlayerIconButton("字幕提前 0.1 秒", { controller.setSubtitleDelay((v - 100).coerceAtLeast(-30_000)) }, Modifier.testTag("player-subdelay-minus"), size = 36.dp) { Icon(GuguIcon.Minus, Color.White, 18.dp) }
                    Text("${if (v > 0) "+" else ""}${oneDecimalSeconds(v)} 秒", Modifier.testTag("player-subdelay"), color = Color.White, weight = FontWeight.SemiBold, style = GuguTheme.type.body.copy(fontFeatureSettings = "tnum"))
                    PlayerIconButton("字幕推迟 0.1 秒", { controller.setSubtitleDelay((v + 100).coerceAtMost(30_000)) }, Modifier.testTag("player-subdelay-plus"), size = 36.dp) { Icon(GuguIcon.Plus, Color.White, 18.dp) }
                    Text("正数 = 字幕更晚出现", color = PlayerColors.TextDim, style = GuguTheme.type.caption, maxLines = 1)
                }
            }
    }

    PlayerPanel(state, PanelId.Speed) {
        for (r in PlayerFormat.RATES) {
            ChoiceRow(if (r == 1.0) "正常 (1x)" else PlayerFormat.rateLabel(r), { controller.setRate(r); close() }, Modifier.testTag("player-rate-$r"), checked = kotlin.math.abs(snap.rate - r) < 0.01)
        }
    }

    PlayerPanel(state, PanelId.Aspect) {
        for ((mode, label) in ASPECTS) ChoiceRow(label, { controller.setAspect(mode); close() }, Modifier.testTag("player-aspect-${mode.id}"), checked = prefs.aspect == mode)
    }

    PlayerPanel(state, PanelId.Quality) {
        val mode = when (snap.mode) {
            PlaybackMode.Direct -> "直连播放"
            PlaybackMode.Remux -> "转封装"
            PlaybackMode.Transcode -> "服务器转码"
            null -> "—"
        }
        Text("当前：$mode${snap.source?.let { " · ${it.label}" } ?: ""}", Modifier.padding(horizontal = 12.dp, vertical = 2.dp), color = PlayerColors.TextDim, style = GuguTheme.type.caption)
        if (snap.versions.size > 1) {
            PanelSection("版本") {
                for (v in snap.versions) ChoiceRow(describeVersion(v), { controller.setSource(v.id); close() }, Modifier.testTag("player-version-${v.id}"), checked = v.id == snap.sourceId)
            }
        }
        PanelSection("画质上限") {
            for (b in BITRATES) {
                ChoiceRow(if (b == 0.0) "原画 / 自动" else "${b.toInt()} Mbps", { controller.setMaxBitrate(b); close() }, Modifier.testTag("player-bitrate-${b.toInt()}"), checked = snap.maxBitrateMbps == b)
            }
        }
        val alt = controller.coreAlternative()
        if (alt != null || snap.canExternal) {
            PanelSection("播放核心") {
                if (alt != null) ChoiceRow("改用 $alt", { close(); controller.switchCore() }, Modifier.testTag("player-core-switch"), hint = "画面或声音异常时使用")
                if (snap.canExternal) ChoiceRow("用外部播放器打开", { close(); controller.openExternalNow() }, Modifier.testTag("player-core-external"), hint = "手动选择；不回传播放进度")
            }
        }
    }



    if (phone) PhoneSettingsMenu(state, snap, prefs, controller, debugOn, onDebug, onEpisode, slots, onNextPeak)
    else PlayerPanel(state, PanelId.More) {
        ChoiceRow("版本与画质", { state.show(PanelId.Quality, PanelId.More) }, Modifier.testTag("player-more-quality"), hint = "换版本、画质上限、播放核心", chevron = true)
        ChoiceRow("画面比例", { state.show(PanelId.Aspect, PanelId.More) }, Modifier.testTag("player-more-aspect"), hint = ASPECTS.firstOrNull { it.first == prefs.aspect }?.second, chevron = true)
        if (snap.episodes.size > 1 || snap.markers.chapters.isNotEmpty()) {
            ChoiceRow("选集与章节", { state.show(PanelId.Episodes, PanelId.More) }, Modifier.testTag("player-more-episodes"), hint = "跳到其他集，或按章节点跳转", chevron = true)
        }
        if (onNextPeak != null) ChoiceRow("跳到下一个高能点", { close(); onNextPeak() }, Modifier.testTag("player-more-peak"), hint = "弹幕最密集的时刻")
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("调试信息", color = Color.White, weight = FontWeight.Medium)
                Text("引擎、来源、缓冲、首帧", color = PlayerColors.TextDim, style = GuguTheme.type.caption)
            }
            Switch(debugOn, onDebug, Modifier.testTag("player-more-debug"), label = "调试信息")
        }
    }
    }

    PlayerPanel(state, PanelId.Episodes) {
        if (snap.episodes.size > 1) {
            PanelSection("选集") {
                for (ep in snap.episodes) {
                    val current = ep.id == snap.item?.id
                    ChoiceRow(listOf(PlayerFormat.episodeLabel(ep).ifEmpty { ep.indexNumber?.toString() ?: "" }, ep.name).filter { it.isNotEmpty() }.joinToString(" "), {
                        close()
                        if (!current) onEpisode(ep)
                    }, Modifier.testTag("player-episode-${ep.id}"), checked = current)
                }
            }
        }
        val chapters = snap.markers.chapters
        if (chapters.isNotEmpty()) {
            PanelSection("章节") {
                val pos = positionMs()

                val ctx = rememberUrlContext()
                val itemId = snap.itemId
                for (c in chapters) {
                    val url = remember(ctx, itemId, c.sourceIndex, c.imageTag) {
                        if (ctx == null || c.imageTag == null) null
                        else com.gugugaga.core.chapterImageUrl(ctx, itemId, c.sourceIndex, c.imageTag, com.gugugaga.app.media.ImageSizes.options(com.gugugaga.app.media.ImagePurpose.Chapter))
                    }
                    ChapterRow(
                        url = url,
                        label = "${PlayerFormat.formatClock(c.startMs)}  ${com.gugugaga.app.model.chapterTitle(c.name)}",
                        checked = pos >= c.startMs && pos < c.endMs,
                        onClick = { close(); controller.seekTo(c.startMs.toDouble()) },
                        modifier = Modifier.testTag("player-chapter-${c.sourceIndex}"),
                    )
                }
            }
        }
        if (snap.episodes.size <= 1 && chapters.isEmpty()) Text("没有可用的选集或章节信息", Modifier.padding(12.dp), color = PlayerColors.TextDim)
    }

    val dm = slots.danmakuSettings
    val picker = slots.danmakuPicker


    if (dm != null) PlayerPanel(state, PanelId.Danmaku, minWidth = 380.dp) {
        dm(close, onNextPeak ?: {}, { state.show(PanelId.Picker, PanelId.Danmaku) }, { state.close(); slots.onOpenDanmakuSettings?.invoke() })
    }
    if (picker != null) PlayerPanel(state, PanelId.Picker, minWidth = 380.dp) { picker(close) }
}

private fun oneDecimalSeconds(ms: Long): String {
    val tenths = kotlin.math.abs(ms) / 100
    return (if (ms < 0) "-" else "") + "${tenths / 10}.${tenths % 10}"
}









@Composable
private fun PhoneSettingsMenu(
    state: PanelState,
    snap: PlayerSnapshot,
    prefs: PlayerPrefsData,
    controller: PlayController,
    debugOn: Boolean,
    onDebug: (Boolean) -> Unit,
    onEpisode: (com.gugugaga.core.BaseItemDto) -> Unit,
    slots: PlayerSlots,
    onNextPeak: (() -> Unit)?,
) {
    var pending by remember { mutableStateOf<PanelId?>(null) }
    LaunchedEffect(state.open) {
        val p = pending ?: return@LaunchedEffect
        if (state.open == null) {
            pending = null
            state.show(p, PanelId.More)
        }
    }
    val openPanel: (PanelId) -> Unit = { pending = it }

    val screenshot = rememberScreenshotAction(snap)
    val copyInfo = rememberCopyPlayInfo(controller, snap, debugOn)
    val externals = rememberExternalPlayers()
    val pickExternal = rememberExternalPick(controller, snap)
    val pip = LocalGraph.current.deps.player?.pictureInPicture
    val aspectLabel = ASPECTS.firstOrNull { it.first == prefs.aspect }?.second ?: ""
    val episodesLabel = if (snap.episodes.size > 1) "${snap.episodes.size} 集" else if (snap.markers.chapters.isNotEmpty()) "${snap.markers.chapters.size} 章" else ""
    val audioLabel = snap.audio.firstOrNull { it.selected }?.label ?: ""
    val subLabel = snap.subtitles.firstOrNull { it.selected }?.label ?: "关闭"
    val delay = snap.subtitleDelayMs
    val items = buildList<MenuEntry> {
        add(
            MenuItem(
                "版本与画质", {}, hint = versionLabel(snap), testTag = "player-more-quality",
                submenu = buildList {
                    if (snap.versions.size > 1) {
                        add(MenuLabel("版本"))
                        snap.versions.forEachIndexed { i, v ->

                            val video = v.mediaStreams?.firstOrNull { it.type == "Video" }
                            val title = v.name?.takeIf { it.isNotBlank() }
                                ?: com.gugugaga.core.resolutionLabel(video?.width, video?.height).ifEmpty { "版本 ${i + 1}" }
                            add(
                                MenuItem(
                                    title, { controller.setSource(v.id) }, checked = v.id == snap.sourceId, testTag = "player-version-${v.id}",
                                    hint = com.gugugaga.core.describeMediaSource(v).takeIf { it.isNotEmpty() },
                                ),
                            )
                        }
                        add(MenuSeparator)
                    }
                    add(MenuLabel("画质上限"))
                    for (b in BITRATES) add(MenuItem(if (b == 0.0) "原画 / 自动" else "${b.toInt()} Mbps", { controller.setMaxBitrate(b) }, checked = snap.maxBitrateMbps == b, testTag = "player-bitrate-${b.toInt()}"))
                    val alt = controller.coreAlternative()
                    if (alt != null || snap.canExternal) {
                        add(MenuSeparator)
                        add(MenuLabel("播放核心"))
                        if (alt != null) add(MenuItem("改用 $alt", { controller.switchCore() }, testTag = "player-core-switch"))
                        if (snap.canExternal) add(MenuItem("用外部播放器打开", { controller.openExternalNow() }, testTag = "player-core-external"))
                    }
                },
            ),
        )
        add(
            MenuItem(
                "画面比例", {}, hint = aspectLabel, testTag = "player-more-aspect",
                submenu = ASPECTS.map { (mode, label) -> MenuItem(label, { controller.setAspect(mode) }, checked = prefs.aspect == mode, testTag = "player-aspect-${mode.id}") },
            ),
        )
        add(
            MenuItem(
                "音轨", {}, hint = audioLabel, testTag = "player-more-audio",
                submenu = buildList {
                    if (snap.audio.isEmpty()) {
                        add(MenuItem("没有可切换的音轨", {}, enabled = false))
                    } else {
                        for (t in snap.audio) {
                            add(
                                MenuItem(
                                    t.label,
                                    { t.index?.let(controller::selectAudio) },
                                    checked = t.selected,
                                    hint = t.badge,
                                    testTag = "player-audio-${t.index}",
                                )
                            )
                        }
                    }
                },
            ),
        )
        add(
            MenuItem(
                "字幕", {}, hint = subLabel, testTag = "player-more-subtitles",
                submenu = buildList {
                    if (snap.subtitles.isEmpty()) {
                        add(MenuItem("没有可切换的字幕", {}, enabled = false))
                    } else {
                        add(
                            MenuItem(
                                "关闭字幕",
                                { controller.selectSubtitle(null) },
                                checked = snap.subtitleIndex == null,
                                testTag = "player-subtitle-off",
                            )
                        )
                        for (t in snap.subtitles.filter { it.index != null }) {
                            add(
                                MenuItem(
                                    t.label,
                                    { controller.selectSubtitle(t.index) },
                                    checked = t.selected,
                                    hint = t.badge,
                                    testTag = "player-subtitle-${t.index}",
                                )
                            )
                        }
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
                    }
                },
            ),
        )
        if (pip != null) {
            add(
                MenuItem(
                    if (pip.active) "退出画中画" else "画中画",
                    { pip.toggle() },
                    hint = if (pip.active) "正在使用" else null,
                    testTag = "player-more-pip",
                )
            )
        }
        if (snap.episodes.size > 1 || snap.markers.chapters.isNotEmpty()) {
            add(
                MenuItem(
                    "选集与章节", {}, hint = episodesLabel, testTag = "player-more-episodes",
                    submenu = buildList {
                        if (snap.episodes.size > 1) {
                            add(MenuLabel("选集"))
                            for (ep in snap.episodes) {
                                val current = ep.id == snap.item?.id
                                add(
                                    MenuItem(
                                        listOf(PlayerFormat.episodeLabel(ep).ifEmpty { ep.indexNumber?.toString() ?: "" }, ep.name).filter { it.isNotEmpty() }.joinToString(" "),
                                        { if (!current) onEpisode(ep) }, checked = current, testTag = "player-episode-${ep.id}",
                                    ),
                                )
                            }
                        }
                        val chapters = snap.markers.chapters
                        if (chapters.isNotEmpty()) {
                            add(MenuLabel("章节"))
                            for (c in chapters) add(MenuItem("${PlayerFormat.formatClock(c.startMs)}  ${com.gugugaga.app.model.chapterTitle(c.name)}", { controller.seekTo(c.startMs.toDouble()) }, testTag = "player-chapter-${c.sourceIndex}"))
                        }
                    },
                ),
            )
        }
        if (onNextPeak != null) add(MenuItem("跳到下一个高能点", { onNextPeak() }, hint = "最密集的时刻", testTag = "player-more-peak"))

        if (screenshot != null) add(MenuItem("截图", { screenshot() }, hint = "存到相册", testTag = "player-shot-menu"))
        if (pickExternal != null && externals.isNotEmpty()) {
            add(
                MenuItem(
                    "外部播放器", {}, hint = "${externals.size} 个可用", testTag = "player-more-external",
                    submenu = externals.map { p -> MenuItem(p.name, { pickExternal(p) }, testTag = "player-external-${p.id}") },
                ),
            )
        }
        if (copyInfo != null) add(MenuItem("复制播放信息", { copyInfo() }, hint = "引擎、来源、画质", testTag = "player-more-copy"))
        add(MenuSeparator)
        add(MenuSwitchItem("调试信息", debugOn, { onDebug(!debugOn) }, testTag = "player-more-debug"))
    }
    Menu(
        open = state.open == PanelId.More,
        anchor = state.anchor(PanelId.More),
        onDismiss = state::close,
        items = items,
        modifier = Modifier.testTag(PanelId.More.tag),
        style = MenuStyle.Cascade,
        placement = PopoverPlacement.Auto,
        align = PopoverAlign.End,
    )
}
