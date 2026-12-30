package com.gugaart.ui.desktop

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.LocalPinnableContainer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.gugaart.ui.components.CoverImage
import com.gugaart.ui.components.HatchPlate
import com.gugaart.ui.components.OnNewFront
import com.gugaart.ui.components.ProofTick
import com.gugaart.ui.components.SealSlot
import com.gugaart.ui.components.Skeleton
import com.gugaart.ui.components.backToStart
import com.gugaart.ui.components.highlighted
import com.gugaart.ui.components.progressLine
import com.gugaart.ui.components.spot
import com.gugaart.ui.data.Framing
import com.gugaart.ui.data.Kind
import com.gugaart.ui.data.Rules
import com.gugaart.ui.data.Title
import com.gugaart.ui.screens.LocalChrome
import com.gugaart.ui.screens.PageChrome
import com.gugaart.ui.screens.open
import com.gugaart.ui.screens.play
import com.gugaart.ui.screens.toggleFavorite
import com.gugaart.ui.screens.togglePlayed
import com.gugaart.ui.theme.Guga
import com.gugaart.ui.wide.LocalWideNav
import com.gugaart.ui.wide.WideNav
import com.gugaart.ui.wide.twinRule
import com.gugugaga.app.AppGraph
import com.gugugaga.app.data.rememberImage
import com.gugugaga.app.nav.Route
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.ds.icons.GuguIcon
import com.gugugaga.ds.icons.Icon
import com.gugugaga.ds.physics.LocalInputMode
import com.gugugaga.ds.physics.LocalMotionPrefs
import com.gugugaga.ds.physics.PressState
import com.gugugaga.ds.physics.pressGraphics
import com.gugugaga.ds.physics.pressable
import com.gugugaga.ds.physics.rememberPressState
import kotlin.math.floor
import kotlin.math.roundToInt
import com.gugaart.ui.presswork.asCover
import com.gugaart.ui.presswork.meltAway
import com.gugaart.ui.presswork.meltStops
import com.gugaart.ui.wide.CoverSlot
import com.gugaart.ui.wide.LocalOnTop
import com.gugaart.ui.wide.LocalUnderPlayer





object DeskSpec {

    const val CARD_MIN = 15.6f


    const val GRID_ROW_GAP = 3.2f


    const val TILT_Y = 7f
    const val TILT_X = 4f


    const val GLOW_TALL = 0.16f
    const val GLOW_SIDE = 0.34f


    const val HOVER_SCALE = 1.03f


    val FOCUS_WIDTH = 2.dp
    val FOCUS_GROW = 4.dp


    const val HEAD_GAP = 1.6f
    const val RULE_TO_HEAD = 1.4f


    val RULE_THICK = 2.dp
    val RULE_GAP = 2.dp
    val RULE_THIN = 1.dp


    const val TOC_THUMB = 12.8f
    const val TOC_PAD = 1.4f


    const val PLAY_MARK = 3.2f
    const val PLAY_MARK_L = 6f


    const val ROW_ARROW = 4.8f


    fun rowCount(windowWidthDp: Float): Int = when {
        windowWidthDp <= 1280f -> 6
        windowWidthDp >= 2700f -> 11
        windowWidthDp >= 1900f -> 9
        else -> 7
    }


    fun wallColumns(contentWidthDp: Float, gutterDp: Float, remDp: Float): Int =
        floor((contentWidthDp + gutterDp) / (CARD_MIN * remDp + gutterDp)).toInt().coerceAtLeast(1)


    const val XL_FROM = 2200f
}


@Composable
@ReadOnlyComposable
fun rsp(x: Float): TextUnit = (Guga.dimens.rem.value * x).sp


@Composable
@ReadOnlyComposable
fun slipColor(): Color = Guga.colors.ink.copy(alpha = 0.055f).compositeOver(Guga.colors.paper)




@Stable
class HoverState {
    var over by mutableStateOf(false)
        internal set
    var at by mutableStateOf(Offset.Zero)
        internal set
}


@Composable
fun rememberHover(): HoverState {
    val state = remember { HoverState() }
    val covered = LocalUnderPlayer.current || !LocalOnTop.current
    DisposableEffect(covered) {
        if (covered) {
            state.over = false
            state.at = Offset.Zero
        }
        onDispose {}
    }
    return state
}






@Composable
internal fun rememberStripScroll(pitch: Float, vararg keys: Any?, front: List<String>? = null): ScrollState {
    val scroll = rememberSaveable(*keys, saver = ScrollState.Saver) { ScrollState(0) }
    var first by rememberSaveable(*keys) { mutableStateOf(0f) }
    if (front != null) OnNewFront(front) { if (scroll.backToStart()) first = 0f }
    val step by rememberUpdatedState(pitch)

    val own = remember(scroll) { intArrayOf(-1) }
    LaunchedEffect(scroll) {
        var sliding = false
        snapshotFlow { scroll.isScrollInProgress to scroll.value }.collect { (on, at) ->
            if ((on || sliding) && at != own[0] && step > 0f) {
                first = at / step
                own[0] = -1
            }
            sliding = on
        }
    }
    LaunchedEffect(scroll, pitch) {
        snapshotFlow { scroll.maxValue }.collect { max ->
            val to = (first * pitch).roundToInt().coerceAtMost(max)
            if (max == Int.MAX_VALUE || scroll.isScrollInProgress || scroll.value == to) return@collect
            own[0] = to
            scroll.scrollTo(to)
        }
    }
    return scroll
}


fun Modifier.hover(state: HoverState): Modifier = pointerInput(state) {
    awaitPointerEventScope {
        while (true) {
            val e = awaitPointerEvent(PointerEventPass.Initial)
            when (e.type) {
                PointerEventType.Enter, PointerEventType.Move -> {
                    val p = e.changes.firstOrNull()?.position ?: continue
                    state.over = true
                    if (size.width > 0 && size.height > 0) {
                        state.at = Offset((p.x / size.width * 2f - 1f).coerceIn(-1f, 1f), (p.y / size.height * 2f - 1f).coerceIn(-1f, 1f))
                    }
                }
                PointerEventType.Exit -> {
                    state.over = false
                    state.at = Offset.Zero
                }
            }
        }
    }
}


private fun DrawScope.posterGlow(ink: Color, peak: Float) {
    val h = size.height * DeskSpec.GLOW_TALL
    val at = Rect(0f, size.height - h * 0.2f, size.width, size.height + h)
    val canvas = drawContext.canvas
    canvas.saveLayer(at, Paint())
    drawRect(Brush.verticalGradient(listOf(ink.copy(alpha = peak), Color.Transparent), at.top, at.bottom), at.topLeft, at.size)
    val side = DeskSpec.GLOW_SIDE
    val across = meltStops(Color.Black, 0f, side) + meltAway(Color.Black, 1f - side, 1f)
    drawRect(Brush.horizontalGradient(*across, startX = at.left, endX = at.right), at.topLeft, at.size, blendMode = BlendMode.DstIn)
    canvas.restore()
}





internal fun PointerEvent.isContextPress(ctrlClickIsContext: Boolean): Boolean =
    type == PointerEventType.Press &&
        (buttons.isSecondaryPressed || (ctrlClickIsContext && buttons.isPrimaryPressed && keyboardModifiers.isCtrlPressed))


@Composable
internal fun ctrlClickIsContext(): Boolean = LocalDesktopHost.current.modifier == ModifierGlyph.Cmd


fun Modifier.onRightClick(onClick: (Offset) -> Unit): Modifier = composed {
    var coords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val cb by rememberUpdatedState(onClick)
    val ctrlCtx by rememberUpdatedState(ctrlClickIsContext())
    onGloballyPositioned { coords = it }.pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                val e = awaitPointerEvent()
                if (e.isContextPress(ctrlCtx)) {
                    val ch = e.changes.firstOrNull() ?: continue
                    ch.consume()
                    cb(coords?.takeIf { it.isAttached }?.localToRoot(ch.position) ?: ch.position)
                }
            }
        }
    }
}


fun Modifier.hoverLift(state: HoverState, scale: Float = DeskSpec.HOVER_SCALE): Modifier = composed {
    val reduced = LocalMotionPrefs.current.reducedMotion
    val s by animateFloatAsState(if (state.over && !reduced) scale else 1f, spring(0.6f, 420f), label = "hoverLift")
    graphicsLayer {
        scaleX = s
        scaleY = s
    }
}








fun Modifier.deskFocusRing(press: PressState, force: Boolean = false, inside: Boolean = false): Modifier = composed {
    remembersFocus().focusRing(force || (press.focused && LocalInputMode.current.keyboard), Guga.colors.ink, inside)
}





fun Modifier.deskFocusFrame(height: Dp): Modifier = composed {
    var focused by remember { mutableStateOf(false) }
    remembersFocus().onFocusChanged { focused = it.hasFocus }.focusRing(focused && LocalInputMode.current.keyboard, Guga.colors.ink, inside = false, height)
}


@Composable
internal fun columnWidth(total: Dp, cols: Int, gap: Dp): Dp = with(LocalDensity.current) { floor(((total - gap * (cols - 1)) / cols).toPx()).toDp() }


internal class DeskFocusMemory {
    var last: FocusRequester? = null
}

internal val LocalDeskFocusMemory = staticCompositionLocalOf<DeskFocusMemory?> { null }

@Composable
private fun Modifier.remembersFocus(): Modifier {
    val memory = LocalDeskFocusMemory.current ?: return this
    val me = remember { FocusRequester() }
    return focusRequester(me).onFocusChanged { if (it.hasFocus) memory.last = me }
}

private fun Modifier.focusRing(show: Boolean, ink: Color, inside: Boolean, height: Dp = Dp.Unspecified): Modifier =
    drawWithContent {
        drawContent()
        if (show) {
            val g = DeskSpec.FOCUS_GROW.toPx()
            val w = DeskSpec.FOCUS_WIDTH.toPx()
            if (inside) {
                val h = size.height - 2 * g
                drawRoundRect(ink, Offset(g, g), Size(size.width - 2 * g, h), androidx.compose.ui.geometry.CornerRadius(h / 2, h / 2), style = Stroke(w))
            } else {
                val h = if (height == Dp.Unspecified) size.height else height.toPx()
                drawRect(ink, Offset(-g - w / 2, -g - w / 2), Size(size.width + 2 * g + w, h + 2 * g + w), style = Stroke(w))
            }
        }
    }










object DesktopKeys {

    var onArrow: ((Int) -> Boolean)? = null


    var onEnter: (() -> Boolean)? = null


    var onFilter: (() -> Boolean)? = null


    var onEscape: (() -> Boolean)? = null


    var hovered: Title? by mutableStateOf(null)
    var pageTarget: Title? by mutableStateOf(null)


    var typing: Boolean by mutableStateOf(false)

    val target: Title? get() = hovered ?: pageTarget

    fun handle(e: KeyEvent, graph: AppGraph, nav: WideNav, chrome: PageChrome, modifier: ModifierGlyph = ModifierGlyph.Ctrl, idle: com.gugaart.ui.idle.IdleClock? = null): Boolean {

        if (e.key == Key.Escape) {
            if (e.type != KeyEventType.KeyUp) return false

            if (DesktopServerMenu.escape()) return true
            val open = DesktopContextMenu.target != null || DesktopAccountMenu.open || DesktopAccountMenu.leaving
            if (open) {
                DesktopContextMenu.close()
                DesktopAccountMenu.closeAll()
                return true
            }
            return onEscape?.invoke() ?: false
        }
        if (e.type != KeyEventType.KeyDown) return false
        val ctrl = e.isCtrlPressed || e.isMetaPressed
        if (e.isAltPressed) return false
        if (ctrl) {

            if (e.isShiftPressed && e.key == Key.S) {
                if (!DesktopCommandSink.claimOnce(DesktopCommand.Servers)) return true
                return DesktopCommands.run(DesktopCommand.Servers, graph, nav, chrome, idle)
            }
            val c = when (e.key) {
                Key.K -> DesktopCommand.Search
                Key.Comma -> DesktopCommand.Settings
                Key.F -> DesktopCommand.Filter
                else -> null
            }
            if (c != null) {

                if (!DesktopCommandSink.claimOnce(c)) return true
                return DesktopCommands.run(c, graph, nav, chrome, idle)
            }

            if (modifier == ModifierGlyph.Cmd && e.isMetaPressed) {
                val c2 = when (e.key) {
                    Key.R -> DesktopCommand.Reprint
                    Key.LeftBracket -> DesktopCommand.Back
                    Key.One -> DesktopCommand.GoHome
                    Key.Two -> DesktopCommand.GoDiscover
                    Key.Three -> DesktopCommand.GoLibs
                    Key.Four -> DesktopCommand.GoMe
                    else -> null
                }
                if (c2 != null) {
                    if (!DesktopCommandSink.claimOnce(c2)) return true
                    return DesktopCommands.run(c2, graph, nav, chrome, idle)
                }
            }
            return false
        }
        if (e.key == Key.F5) return DesktopCommands.run(DesktopCommand.Reprint, graph, nav, chrome, idle)
        if (typing || graph.isTyping) return false

        if (DesktopServerMenu.open) digitOf(e.key)?.let { n -> return DesktopServerMenu.pickNth(n) }
        return when (e.key) {
            Key.Slash -> DesktopCommands.run(DesktopCommand.Search, graph, nav, chrome, idle)
            Key.V -> DesktopCommands.run(DesktopCommand.Favorite, graph, nav, chrome, idle)
            Key.W -> DesktopCommands.run(DesktopCommand.Played, graph, nav, chrome, idle)
            Key.DirectionLeft -> onArrow?.invoke(-1) ?: false
            Key.DirectionRight -> onArrow?.invoke(1) ?: false
            Key.Enter, Key.NumPadEnter -> onEnter?.invoke() ?: false
            else -> false
        }
    }


    internal fun digitOf(key: Key): Int? = when (key) {
        Key.One, Key.NumPad1 -> 1
        Key.Two, Key.NumPad2 -> 2
        Key.Three, Key.NumPad3 -> 3
        Key.Four, Key.NumPad4 -> 4
        Key.Five, Key.NumPad5 -> 5
        Key.Six, Key.NumPad6 -> 6
        Key.Seven, Key.NumPad7 -> 7
        Key.Eight, Key.NumPad8 -> 8
        Key.Nine, Key.NumPad9 -> 9
        else -> null
    }

    fun openSearch(graph: AppGraph) {
        if (graph.nav.route !is Route.Search) graph.nav.navigate(Route.Search())
        graph.requestSearchFocus()
    }
}


fun Modifier.desktopKeys(): Modifier = composed {
    val graph = LocalGraph.current
    val nav = LocalWideNav.current
    val chrome = LocalChrome.current
    val host = LocalDesktopHost.current
    val idle = com.gugaart.ui.idle.LocalIdleClock.current
    onKeyEvent { DesktopKeys.handle(it, graph, nav, chrome, host.modifier, idle) }
}




@Composable
fun Kbd(text: String, modifier: Modifier = Modifier) {
    val colors = Guga.colors
    BasicText(
        text,
        modifier.border(1.dp, colors.line).padding(horizontal = Guga.rem(0.6f), vertical = Guga.rem(0.1f)),
        style = Guga.numeral(rsp(1.1f), colors.dim, letterSpacing = 0.04.em),
        maxLines = 1,
    )
}





@Composable
fun DeskSection(title: String, modifier: Modifier = Modifier, trailing: @Composable RowScope.() -> Unit = {}) {
    val colors = Guga.colors
    Row(
        modifier.fillMaxWidth().padding(bottom = Guga.rem(DeskSpec.HEAD_GAP)).deskTwinRule(colors.ink).padding(top = Guga.rem(DeskSpec.RULE_TO_HEAD)).testTag("desk-section"),
        horizontalArrangement = Arrangement.spacedBy(Guga.rem(1.2f)),
    ) {
        BasicText(title, Modifier.alignByBaseline(), style = Guga.song(rsp(2.4f), FontWeight.Black, letterSpacing = 0.12.em), maxLines = 1)
        Spacer(Modifier.weight(1f))
        trailing()
    }
}


fun Modifier.deskTwinRule(ink: Color): Modifier = twinRule(ink, DeskSpec.RULE_THICK, DeskSpec.RULE_GAP, DeskSpec.RULE_THIN)


@Composable
fun RowScope.SectionNote(text: String, onClick: (() -> Unit)? = null, link: String? = null) {
    val colors = Guga.colors
    val hover = rememberHover()
    val press = rememberPressState()
    BasicText(
        com.gugaart.ui.components.linked(text, link, colors.ink),
        Modifier.alignByBaseline().then(
            if (onClick != null) Modifier.hover(hover).deskFocusRing(press).pressGraphics(press).pressable(press, label = text, onClick = onClick) else Modifier,
        ),
        style = Guga.note(rsp(1.25f), if (hover.over) colors.ink else colors.dim),
        maxLines = 1,
    )
}


@Composable
fun DeskButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: GuguIcon? = GuguIcon.Play, small: Boolean = false, outline: Boolean = false, danger: Boolean = false, note: String? = null) {
    val colors = Guga.colors
    val press = rememberPressState()
    val hover = rememberHover()
    val ink = if (outline) colors.ink else if (danger) Color.White else colors.onInk
    Row(
        modifier
            .hover(hover)
            .hoverLift(hover)
            .deskFocusRing(press)
            .pressGraphics(press)
            .height(Guga.rem(if (small) 3.8f else 4.8f))
            .then(if (outline) Modifier.border(1.dp, colors.faint) else Modifier.background(if (danger) colors.seal else colors.ink))
            .pressable(press, label = text, onClick = onClick)
            .padding(start = Guga.rem(if (icon == null) (if (small) 1.8f else 2.4f) else if (small) 1.5f else 2f), end = Guga.rem(if (small) 1.8f else 2.4f)),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Guga.rem(1f)),
    ) {
        if (icon != null) Icon(icon, ink, Guga.rem(if (small) 1.3f else 1.5f), filled = icon == GuguIcon.Play)
        BasicText(text, style = Guga.song(rsp(if (small) 1.4f else 1.55f), FontWeight.Bold, ink, letterSpacing = 0.06.em), maxLines = 1)
        if (note != null) BasicText(note, style = Guga.numeral(rsp(1.25f), ink.copy(alpha = 0.7f)), maxLines = 1)
    }
}


@Composable
fun DeskLink(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, active: Boolean = false, icon: GuguIcon? = null) {
    val colors = Guga.colors
    val press = rememberPressState()
    val hover = rememberHover()
    val ink = if (hover.over || active) colors.spot else colors.ink
    Row(
        modifier
            .hover(hover)
            .deskFocusRing(press)
            .pressGraphics(press)
            .pressable(press, label = text, onClick = onClick)
            .drawBehind { drawLine(ink, Offset(0f, size.height - 0.5.dp.toPx()), Offset(size.width, size.height - 0.5.dp.toPx()), 1.dp.toPx()) }
            .padding(bottom = Guga.rem(0.3f)),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Guga.rem(0.6f)),
    ) {
        if (icon != null) Icon(icon, ink, Guga.rem(1.4f))
        BasicText(text, style = Guga.song(rsp(1.4f), FontWeight.SemiBold, ink), maxLines = 1)
    }
}


@Composable
fun DeskChip(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, solid: Boolean = false, strong: Boolean = false, icon: GuguIcon? = null, note: String? = null, trailingIcon: GuguIcon? = null, height: Float = 3f, tag: String = "desk-chip") {
    val colors = Guga.colors
    val press = rememberPressState()
    val hover = rememberHover()
    val ink = if (solid) colors.onInk else colors.ink
    Row(
        modifier
            .hover(hover)
            .hoverLift(hover)
            .deskFocusRing(press)
            .pressGraphics(press)
            .height(Guga.rem(height))
            .then(if (solid) Modifier.background(colors.ink) else Modifier.border(1.dp, if (strong || hover.over) colors.ink else colors.line))
            .pressable(press, label = text, onClick = onClick)
            .padding(horizontal = Guga.rem(1.2f))
            .testTag(if (solid) "$tag-on" else tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Guga.rem(0.8f)),
    ) {
        if (icon != null) Icon(icon, ink, Guga.rem(1.3f))
        BasicText(text, style = Guga.song(rsp(1.3f), FontWeight.SemiBold, ink), maxLines = 1)
        if (note != null) BasicText(note, style = Guga.note(rsp(1.25f), ink.copy(alpha = 0.55f)), maxLines = 1)
        if (trailingIcon != null) Icon(trailingIcon, ink, Guga.rem(1.2f))
    }
}











@Composable
fun DeskPosterCard(
    title: Title?,
    width: Dp,
    modifier: Modifier = Modifier,
    number: String? = null,
    meta: String? = title?.let { defaultMeta(it) },
    wrap: Boolean = false,
    highlight: IntRange? = null,
    forceHover: Boolean = false,

    forceFocus: Boolean = false,
    onOpen: (Title) -> Unit = {},
) {
    val colors = Guga.colors
    val graph = LocalGraph.current
    val chrome = LocalChrome.current
    val press = rememberPressState()
    val hover = rememberHover()
    val hot = title != null && (hover.over || forceHover)
    val reduced = LocalMotionPrefs.current.reducedMotion
    val at = if (forceHover && !hover.over) Offset(0.9f, -0.8f) else hover.at
    val tiltY by animateFloatAsState(if (hot && !reduced) at.x * DeskSpec.TILT_Y else 0f, spring(0.8f, 300f), label = "tiltY")
    val tiltX by animateFloatAsState(if (hot && !reduced) -at.y * DeskSpec.TILT_X else 0f, spring(0.8f, 300f), label = "tiltX")
    val glow by animateFloatAsState(if (hot) 1f else 0f, label = "glow")

    val bmp = if (title != null && hot) rememberImage(title.art.poster, keepPrevious = true) else null
    val own = remember(bmp) { bmp?.spot() } ?: colors.spot
    if (title != null) {

        val on = LocalOnTop.current
        DisposableEffect(hot && on, title.id) {
            if (hot && on && !forceHover) DesktopKeys.hovered = title
            onDispose { if (DesktopKeys.hovered?.id == title.id) DesktopKeys.hovered = null }
        }
    }
    val density = LocalDensity.current

    val seriesPlay = if (title?.kind == Kind.Series) key(title.id) { rememberSeriesPlay() } else null
    if (seriesPlay?.looking == true) {

        val lazyItem = LocalPinnableContainer.current
        DisposableEffect(lazyItem) {
            val pin = lazyItem?.pin()
            onDispose { pin?.release() }
        }
    }
    Column(
        modifier
            .width(width)
            .then(
                if (title == null) Modifier else Modifier
                    .hover(hover)
                    .onRightClick { DesktopContextMenu.open(title, it) },
            )
            .testTag(if (hot) "desk-card-hover" else "desk-card"),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .drawBehind {

                    if (glow > 0f) posterGlow(own, 0.55f * glow)
                }
                .deskFocusRing(press, forceFocus)
                .then(if (title != null) Modifier.pressable(press, label = title.name) { onOpen(title) } else Modifier)
                .pressGraphics(press)
                .graphicsLayer {
                    cameraDistance = 18f * density.density
                    rotationY = tiltY
                    rotationX = tiltX
                }
                .border(1.dp, colors.ink.copy(alpha = 0.2f + 0.3f * glow))
                .drawWithContent {
                    drawContent()

                    if (glow > 0f) {
                        val x = size.width * (0.5f + at.x * 0.5f)
                        drawRect(
                            Brush.linearGradient(
                                listOf(Color.White.copy(alpha = 0.22f * glow), Color.Transparent, Color.Transparent, Color.White.copy(alpha = 0.07f * glow)),
                                Offset(x - size.width * 0.7f, 0f),
                                Offset(x + size.width * 0.5f, size.height * 0.7f),
                            ),
                        )
                    }
                },
        ) {
            if (title == null) {
                Skeleton(Modifier.fillMaxSize())
            } else {
                CoverSlot(remember(title) { title.asCover() }, press, Modifier.matchParentSize()) {
                    CoverImage(title.art.poster, Modifier.fillMaxSize(), Framing(0.5f, 0.5f)) {
                        HatchPlate(Rules.monogram(title.name, person = title.kind == Kind.Person), Modifier.fillMaxSize(), caption = title.name.takeIf { title.kind != Kind.Person })
                    }
                }
                if (title.progress > 0f) Box(Modifier.matchParentSize().progressLine(title.progress, colors.spot, thickness = Guga.rem(0.3f), outside = false))
            }
        }
        if (title == null) {
            Skeleton(Modifier.padding(top = Guga.rem(1.2f)).fillMaxWidth(0.8f).height(Guga.rem(1.5f)))
            Skeleton(Modifier.padding(top = Guga.rem(0.7f)).fillMaxWidth(0.5f).height(Guga.rem(1.1f)))
            return@Column
        }
        val favId = title.id
        val fav = chrome.isFavorite(favId, title.favorite)
        val seen = chrome.isPlayed(title.id, title.played)
        Row(Modifier.padding(top = Guga.rem(1f)), horizontalArrangement = Arrangement.spacedBy(Guga.rem(1f))) {
            if (number != null) BasicText(number, style = Guga.numeral(rsp(2.2f), colors.faint), maxLines = 1)
            Column(Modifier.weight(1f)) {
                val namePress = rememberPressState()
                BasicText(
                    highlighted(title.name, highlight, colors.spot),
                    Modifier.pressable(namePress, label = null, focusable = false) { onOpen(title) },
                    style = Guga.song(rsp(1.5f), FontWeight.Bold, if (seen) colors.dim else colors.ink, lineHeight = rsp(2.1f)),
                    maxLines = if (wrap) 2 else 1,
                    overflow = TextOverflow.Ellipsis,
                )

                Box(Modifier.height(Guga.rem(2.2f)).fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
                    if (seriesPlay?.looking == true) {

                        Row(Modifier.testTag("desk-card-looking"), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Guga.rem(0.4f))) {
                            Icon(GuguIcon.Play, colors.dim, Guga.rem(1.1f), filled = true)
                            BasicText(LOOKING_FOR_NEXT, style = Guga.song(rsp(1.2f), FontWeight.SemiBold, colors.dim), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    } else if (hot) {
                        Row(Modifier.testTag("desk-card-actions"), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Guga.rem(1.2f))) {
                            when {
                                seriesPlay != null -> QuickAction("播放", GuguIcon.Play) { seriesPlay.start(title) }
                                title.kind == Kind.Movie || title.kind == Kind.Episode -> QuickAction("播放", GuguIcon.Play) { graph.play(title.id, title.positionSec?.times(1000)) }
                                else -> QuickAction("打开", null) { graph.open(title.id) }
                            }
                            val sealPress = rememberPressState()
                            SealSlot(fav, Modifier.pressGraphics(sealPress).deskFocusRing(sealPress).pressable(sealPress, label = if (fav) "取消收藏" else "收藏") { graph.toggleFavorite(chrome, favId, fav) }, size = Guga.rem(2f), frame = true)
                            val tickPress = rememberPressState()
                            Box(Modifier.size(Guga.rem(2.2f)).pressGraphics(tickPress).pressable(tickPress, label = if (seen) "标记未看" else "标记已看") { graph.togglePlayed(chrome, title.id, seen) }, contentAlignment = Alignment.Center) {
                                ProofTick(seen, size = Guga.rem(1.3f))
                            }
                            val more = rememberPressState()
                            var pos by remember { mutableStateOf<LayoutCoordinates?>(null) }
                            Box(
                                Modifier.size(Guga.rem(2.2f)).onGloballyPositioned { pos = it }.pressGraphics(more).pressable(more, label = "更多") {
                                    DesktopContextMenu.open(title, pos?.takeIf { it.isAttached }?.localToRoot(Offset.Zero) ?: Offset.Zero)
                                },
                                contentAlignment = Alignment.Center,
                            ) { Icon(GuguIcon.Ellipsis, colors.ink, Guga.rem(1.5f)) }
                        }
                    } else if (!meta.isNullOrEmpty()) {
                        BasicText(meta, style = Guga.note(rsp(1.2f), colors.dim), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}


fun defaultMeta(t: Title): String = (listOfNotNull(t.year?.toString()) + t.genres.take(2)).joinToString(" · ")

@Composable
private fun QuickAction(text: String, icon: GuguIcon?, onClick: () -> Unit) {
    val colors = Guga.colors
    val press = rememberPressState()
    val hover = rememberHover()
    val ink = if (hover.over) colors.spot else colors.ink
    Row(Modifier.hover(hover).pressGraphics(press).deskFocusRing(press).pressable(press, label = text, onClick = onClick), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Guga.rem(0.4f))) {
        if (icon != null) Icon(icon, ink, Guga.rem(1.1f), filled = true)
        BasicText(text, style = Guga.song(rsp(1.2f), FontWeight.SemiBold, ink), maxLines = 1)
    }
}




@Composable
internal fun PlayMark(solid: Boolean, modifier: Modifier = Modifier, size: Float = DeskSpec.PLAY_MARK) {
    val colors = Guga.colors
    Box(
        modifier.size(Guga.rem(size))
            .background(if (solid) colors.ink else colors.inkWell.copy(alpha = 0.82f))
            .border(1.dp, colors.ink.copy(alpha = if (solid) 1f else 0.45f))
            .testTag("play-mark"),
        contentAlignment = Alignment.Center,
    ) {
        Icon(GuguIcon.Play, if (solid) colors.onInk else colors.ink, Guga.rem(size * 0.44f), filled = true)
    }
}


internal fun playLabel(name: String, progress: Float): String = (if (progress > 0f) "续看" else "播放") + " " + name







@Composable
fun DeskTocRow(number: String, name: String, sub: String, thumbUrl: String?, progress: Float, onClick: () -> Unit, modifier: Modifier = Modifier, menu: Title? = null, current: Boolean = false, highlight: IntRange? = null, onPlay: (() -> Unit)? = null) {
    val colors = Guga.colors
    val press = rememberPressState()
    val hover = rememberHover()
    val words = rememberHover()
    val lit = if (onPlay == null) hover.over else words.over
    val pad = Guga.rem(DeskSpec.TOC_PAD)
    val opens = Modifier.deskFocusRing(press).pressGraphics(press).pressable(press, label = name, onClick = onClick)
    Row(
        modifier
            .fillMaxWidth()
            .hover(hover)
            .then(if (menu != null) Modifier.onRightClick { DesktopContextMenu.open(menu, it) } else Modifier)
            .drawBehind { drawLine(colors.line, Offset(0f, size.height - 0.5.dp.toPx()), Offset(size.width, size.height - 0.5.dp.toPx()), 1.dp.toPx()) }
            .then(if (onPlay == null) opens.padding(vertical = pad) else Modifier)
            .testTag(if (hover.over) "desk-toc-hover" else "desk-toc"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(


            Modifier.weight(1f).then(if (onPlay != null) Modifier.hover(words).then(opens).heightIn(min = Guga.rem(DeskSpec.TOC_THUMB * 9f / 16f) + pad * 2 - 2.dp).testTag("desk-toc-open") else Modifier),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicText(number, Modifier.width(Guga.rem(4.6f)), style = Guga.numeral(rsp(2.6f), colors.faint), maxLines = 1)
            Spacer(Modifier.width(Guga.rem(1.6f)))
            Column(Modifier.weight(1f)) {
                BasicText(highlighted(name, highlight, colors.spot), style = Guga.song(rsp(1.65f), FontWeight.Bold, if (lit || current) colors.spot else colors.ink), maxLines = 1, overflow = TextOverflow.Ellipsis)
                BasicText(sub, Modifier.padding(top = Guga.rem(0.3f)), style = Guga.note(rsp(1.25f), colors.dim), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.width(Guga.rem(1.6f)))
        }
        val playPress = rememberPressState()
        val picture = rememberHover()

        Box(if (onPlay != null) Modifier.hover(picture).pressable(playPress, label = playLabel(name, progress), onClick = onPlay).testTag("desk-toc-play").padding(vertical = pad) else Modifier) {
            Box(
                (if (onPlay != null) Modifier.deskFocusRing(playPress).pressGraphics(playPress) else Modifier)
                    .width(Guga.rem(DeskSpec.TOC_THUMB)).aspectRatio(16f / 9f).border(1.dp, colors.line).progressLine(progress, colors.spot, thickness = Guga.rem(0.3f), outside = false),
            ) {
                CoverImage(thumbUrl, Modifier.fillMaxSize(), Framing(0.5f, 0.35f)) { HatchPlate(Rules.monogram(name, person = false), Modifier.fillMaxSize(), textSize = rsp(1.5f)) }
                val keyed = playPress.focused && LocalInputMode.current.keyboard
                if (onPlay != null && (hover.over || keyed)) PlayMark(picture.over || keyed, Modifier.align(Alignment.Center))
            }
        }
    }
}
