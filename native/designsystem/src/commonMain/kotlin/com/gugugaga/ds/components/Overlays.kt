package com.gugugaga.ds.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.focus.focusRequester
import com.gugugaga.ds.focus.LocalBackDispatcher
import com.gugugaga.ds.focus.LocalFocusRegistry
import com.gugugaga.ds.focus.focusZone
import com.gugugaga.ds.physics.PressState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import com.gugugaga.ds.glass.MaterialName
import com.gugugaga.ds.glass.SceneAnchor
import com.gugugaga.ds.glass.SceneOverlay
import com.gugugaga.ds.glass.SceneScrim
import com.gugugaga.ds.icons.GuguIcon
import com.gugugaga.ds.icons.Icon
import com.gugugaga.ds.physics.PressConfig
import com.gugugaga.ds.physics.PressKind
import com.gugugaga.ds.physics.pressable
import com.gugugaga.ds.physics.rememberPressState
import com.gugugaga.ds.theme.GuguTheme
import com.gugugaga.ds.glass.sceneAnchor
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.testTag
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.max
import kotlin.math.roundToInt


@Composable
private fun OverlayTransition(open: Boolean, content: @Composable BoxScope.(state: MutableTransitionState<Boolean>) -> Unit) {
    val state = remember { MutableTransitionState(false) }
    state.targetState = open
    if (state.currentState || state.targetState) {
        SceneOverlay { content(state) }
    }
}










@Composable
private fun overlayFocus(open: Boolean, onDismiss: () -> Unit, initial: FocusRequester? = null, trapSuspended: () -> Boolean = { false }): Modifier {
    val registry = LocalFocusRegistry.current
    val back = LocalBackDispatcher.current
    val dismiss by rememberUpdatedState(onDismiss)
    val panel = remember { FocusRequester() }
    val trap = remember { booleanArrayOf(false) }
    val returnTo = remember { arrayOfNulls<PressState>(1) }
    DisposableEffect(open) {
        if (!open) return@DisposableEffect onDispose { }
        val pop = back.push { dismiss(); true }
        onDispose { pop() }
    }
    LaunchedEffect(open) {
        if (open) {
            val trigger = registry.lastFocusedPress
            returnTo[0] = if (trigger != null && trigger.focused) trigger else null
            trap[0] = true

            withFrameNanos { }
            withFrameNanos { }
            val target = initial
            if (target == null || !runCatching { target.requestFocus() }.getOrDefault(false)) runCatching { panel.requestFocus() }
        } else {
            trap[0] = false
            val r = returnTo[0]
            returnTo[0] = null
            if (r != null) runCatching { r.focusRequester.requestFocus() }
        }
    }


    val focusManager = LocalFocusManager.current
    return Modifier
        .onKeyEvent { e ->
            if (e.type != KeyEventType.KeyDown) return@onKeyEvent false
            val dir = when (e.key) {
                Key.DirectionUp -> FocusDirection.Up
                Key.DirectionDown -> FocusDirection.Down
                Key.DirectionLeft -> FocusDirection.Left
                Key.DirectionRight -> FocusDirection.Right
                else -> return@onKeyEvent false
            }
            focusManager.moveFocus(dir)
            true
        }
        .focusRequester(panel)
        .focusZone("overlay", trap = true, trapActive = { trap[0] && !trapSuspended() })
}


internal fun Modifier.dismissOnTap(onDismiss: () -> Unit): Modifier = pointerInput(onDismiss) {
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false).consume()
        val up = waitForUpOrCancel()
        if (up) onDismiss()
    }
}

private suspend fun androidx.compose.ui.input.pointer.AwaitPointerEventScope.waitForUpOrCancel(): Boolean {
    while (true) {
        val ev = awaitPointerEvent()
        if (ev.changes.all { !it.pressed }) return true
    }
}

internal fun Modifier.escToClose(onDismiss: () -> Unit): Modifier = onKeyEvent { e ->
    if (e.type == KeyEventType.KeyUp && (e.key == Key.Escape || e.key == Key.Back)) { onDismiss(); true } else false
}


enum class PopoverPlacement {

    Auto,


    Above,





    Side,
}


enum class PopoverAlign { Start, End }




















@Composable
fun Popover(
    open: Boolean,
    anchor: SceneAnchor,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    initialFocus: FocusRequester? = null,
    placement: PopoverPlacement = PopoverPlacement.Auto,
    align: PopoverAlign = PopoverAlign.Start,
    radius: Dp? = null,
    scrim: Boolean = true,
    onOutsideTap: (() -> Unit)? = null,
    minWidth: Dp? = null,
    maxWidth: Dp? = null,
    contentPadding: Dp? = null,

    enterMs: Int? = null,
    trapSuspended: () -> Boolean = { false },
    content: @Composable ColumnScope.() -> Unit,
) {
    PopoverImpl(
        open, anchor, onDismiss, modifier, initialFocus, placement, align, radius, scrim, onOutsideTap, minWidth, maxWidth, contentPadding,
        enterMs, trapSuspended, fromRow = placement == PopoverPlacement.Side, contentKey = null,
    ) { content() }
}






@Composable
internal fun PopoverImpl(
    open: Boolean,
    anchor: SceneAnchor,
    onDismiss: () -> Unit,
    modifier: Modifier,
    initialFocus: FocusRequester?,
    placement: PopoverPlacement,
    align: PopoverAlign,
    radius: Dp?,
    scrim: Boolean,
    onOutsideTap: (() -> Unit)?,
    minWidth: Dp?,
    maxWidth: Dp?,
    contentPadding: Dp?,
    enterMs: Int?,
    trapSuspended: () -> Boolean,
    fromRow: Boolean,
    contentKey: Any?,
    content: @Composable ColumnScope.(key: Any?) -> Unit,
) {
    val d = GuguTheme.dimens

    val focus = overlayFocus(open, onDismiss, initialFocus, trapSuspended)
    if (glassMorphHere()) {
        GlassMorph(
            open, anchor, onOutsideTap ?: onDismiss, modifier.escToClose(onDismiss).then(focus),
            placement = placement, align = align, radius = radius ?: d.radiusMd, material = MaterialName.Pop,
            fromRow = fromRow, scrim = scrim, minWidth = minWidth ?: d.r(12f), maxWidth = maxWidth ?: d.r(26f), contentKey = contentKey,
        ) { k ->
            Column(Modifier.verticalScroll(rememberScrollState()).padding(contentPadding ?: d.r(0.4f)), verticalArrangement = Arrangement.spacedBy(d.r(0.1f))) { content(k) }
        }
        return
    }
    OverlayTransition(open) { state ->
        val tr = rememberTransition(state, label = "popover")
        val a by tr.animateFloat({ tween(enterMs ?: PressConfig.DUR_FAST) }, label = "a") { if (it) 1f else 0f }
        val s by tr.animateFloat({ tween(enterMs ?: PressConfig.DUR_BASE, easing = PressConfig.EaseSpring) }, label = "s") { if (it) 1f else 0f }
        if (scrim) Box(Modifier.fillMaxSize().dismissOnTap(onOutsideTap ?: onDismiss))
        val density = LocalDensity.current
        val margin = with(density) { 8.dp.toPx() }

        val safeX = with(density) { d.safeX.toPx() }.coerceAtLeast(margin)
        val safeY = with(density) { d.safeY.toPx() }.coerceAtLeast(margin)
        var above = false
        var leftSide = false
        Layout(
            content = {
                GlassSurface(
                    modifier
                        .widthIn(min = minWidth ?: d.r(12f), max = maxWidth ?: d.r(26f))
                        .escToClose(onDismiss)
                        .then(focus)
                        .graphicsLayer {
                            alpha = a
                            val k = 0.96f + 0.04f * s
                            scaleX = k; scaleY = k
                            if (placement == PopoverPlacement.Side) {
                                translationX = (if (leftSide) 4f else -4f) * density.density * (1f - s)
                                transformOrigin = TransformOrigin(if (leftSide) 1f else 0f, 0f)
                            } else {
                                translationY = (if (above) 4f else -4f) * density.density * (1f - s)
                                transformOrigin = TransformOrigin(if (align == PopoverAlign.End) 1f else 0.5f, if (above) 1f else 0f)
                            }
                        },
                    material = MaterialName.Pop,
                    radius = radius ?: d.radiusMd,
                ) {
                    Column(Modifier.verticalScroll(rememberScrollState()).padding(contentPadding ?: d.r(0.4f)), verticalArrangement = Arrangement.spacedBy(d.r(0.1f))) { content(contentKey) }
                }
            },
            modifier = Modifier.fillMaxSize(),
        ) { measurables, cons ->
            val sw = cons.maxWidth
            val sh = cons.maxHeight
            val b: Rect = anchor.bounds
            var placeable: androidx.compose.ui.layout.Placeable? = null
            val p0 = placePopover(placement, align, b, sw.toFloat(), sh.toFloat(), margin, safeX, safeY, density.density,
                measure = { maxW, maxH ->
                    measurables.first().measure(Constraints(maxWidth = maxW.toInt().coerceAtLeast(0), maxHeight = maxH.toInt().coerceAtLeast(0)))
                        .also { placeable = it }.let { it.width to it.height }
                },
                naturalHeight = { measurables.first().maxIntrinsicHeight((sw - 2 * safeX).toInt().coerceAtLeast(0)).takeIf { it > 0 } ?: Int.MAX_VALUE },
            )
            above = p0.above
            leftSide = p0.leftSide
            val p = placeable!!
            layout(sw, sh) { p.place(p0.x.roundToInt(), p0.y.roundToInt()) }
        }
    }
}


internal data class PopoverPlace(val x: Float, val y: Float, val maxW: Float, val maxH: Float, val above: Boolean, val leftSide: Boolean)







internal fun placePopover(
    placement: PopoverPlacement,
    align: PopoverAlign,
    b: Rect,
    sw: Float,
    sh: Float,
    margin: Float,
    safeX: Float,
    safeY: Float,
    density: Float,
    measure: (maxW: Float, maxH: Float) -> Pair<Int, Int>,

    naturalHeight: (() -> Int)? = null,
): PopoverPlace {
    if (placement == PopoverPlacement.Side) {
        val gap = 4f * density
        val maxH = (sh - 2 * safeY).coerceAtLeast(80f)
        val (w, h) = measure(sw - 2 * safeX, maxH)
        val right = b.right + gap


        val fitsRight = right + w <= sw - safeX
        val fitsLeft = b.left - gap - w >= safeX
        val towardCentreIsLeft = b.center.x > sw / 2f
        val left = if (towardCentreIsLeft) fitsLeft else !fitsRight && fitsLeft
        val x = if (left) b.left - gap - w else right.coerceAtMost(max(safeX, sw - safeX - w))

        val y = (b.top - 6f * density).coerceIn(safeY, max(safeY, sh - safeY - h))
        return PopoverPlace(x, y, sw - 2 * safeX, maxH, above = false, leftSide = left)
    }
    val below = sh - b.bottom - margin - safeY
    val up = b.top - margin - safeY
    val above = when (placement) {
        PopoverPlacement.Above -> !(up < 200f * density && below > up)


        else -> below < 200f * density && up > below && (naturalHeight?.invoke() ?: measure(sw - 2 * safeX, below.coerceAtLeast(80f)).second) > below
    }
    val maxH = (if (above) up else below).coerceAtLeast(80f)
    val (w, h) = measure(sw - 2 * safeX, maxH)
    val wantX = if (align == PopoverAlign.End) b.right - w else b.left
    val x = wantX.coerceIn(safeX, max(safeX, sw - w - safeX))
    val y = if (above) b.top - margin - h else b.bottom + margin
    return PopoverPlace(x, y, sw - 2 * safeX, maxH, above = above, leftSide = false)
}

sealed interface MenuEntry
data class MenuItem(
    val label: String,
    val onClick: () -> Unit,
    val icon: GuguIcon? = null,
    val checked: Boolean = false,
    val hint: String? = null,
    val danger: Boolean = false,
    val enabled: Boolean = true,

    val submenu: List<MenuEntry>? = null,

    val keepOpen: Boolean = false,
    val testTag: String? = null,
) : MenuEntry
data object MenuSeparator : MenuEntry
data class MenuLabel(val text: String) : MenuEntry





data class MenuSwitchItem(
    val label: String,
    val checked: Boolean,
    val onToggle: () -> Unit,
    val enabled: Boolean = true,
    val testTag: String? = null,
) : MenuEntry






enum class MenuStyle { Default, Cascade }













@Composable
fun Menu(
    open: Boolean,
    anchor: SceneAnchor,
    onDismiss: () -> Unit,
    items: List<MenuEntry>,
    modifier: Modifier = Modifier,
    style: MenuStyle = MenuStyle.Default,
    placement: PopoverPlacement = PopoverPlacement.Auto,
    align: PopoverAlign = PopoverAlign.Start,
    minWidth: Dp? = null,
    maxWidth: Dp? = null,
) {
    CascadeLevel(open, anchor, onDismiss, onDismiss, items, modifier, style, placement, align, minWidth, maxWidth, sub = false)
}


internal fun menuLevel(items: List<MenuEntry>, path: List<Int>): List<MenuEntry> {
    var level = items
    for (i in path) level = (level.getOrNull(i) as? MenuItem)?.submenu ?: return level
    return level
}


internal fun allMenuLevels(items: List<MenuEntry>): List<List<MenuEntry>> =
    listOf(items) + items.filterIsInstance<MenuItem>().mapNotNull { it.submenu }.flatMap { allMenuLevels(it) }


internal fun menuLevelTitle(items: List<MenuEntry>, path: List<Int>): String =
    if (path.isEmpty()) "" else (menuLevel(items, path.dropLast(1)).getOrNull(path.last()) as? MenuItem)?.label ?: ""


internal fun menuLevelFocus(level: List<MenuEntry>): Int? {
    val checked = level.indexOfFirst { it is MenuItem && it.checked && it.enabled }
    if (checked >= 0) return checked
    return level.indexOfFirst { (it is MenuItem && it.enabled) || (it is MenuSwitchItem && it.enabled) }.takeIf { it >= 0 }
}

@Composable
private fun CascadeLevel(
    open: Boolean,
    anchor: SceneAnchor,
    onDismiss: () -> Unit,
    onDismissAll: () -> Unit,
    items: List<MenuEntry>,
    modifier: Modifier,
    style: MenuStyle,
    placement: PopoverPlacement,
    align: PopoverAlign,
    minWidth: Dp?,
    maxWidth: Dp?,
    sub: Boolean,
) {
    val d = GuguTheme.dimens

    val checked = remember { FocusRequester() }

    var openSub by remember { mutableStateOf<Int?>(null) }


    val inPlace = !sub && glassMorphHere() && d.mode != com.gugugaga.ds.theme.UiMode.Desktop
    var path by remember { mutableStateOf(emptyList<Int>()) }
    val level = if (inPlace) menuLevel(items, path) else items
    val firstChecked = items.firstOrNull { it is MenuItem && it.checked && it.enabled }
    val anchors = remember(items.size) { List(items.size) { SceneAnchor() } }
    val cascade = style == MenuStyle.Cascade

    val stepFocus = remember { FocusRequester() }
    var stepRow by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(open) {
        if (open) {

            stepRow = null
            path = emptyList()
        } else {
            openSub = null
        }
    }
    val goUp: () -> Unit = {
        if (path.isNotEmpty()) {
            stepRow = path.last()
            path = path.dropLast(1)
        }
    }
    val goInto: (Int) -> Unit = { i ->
        stepRow = menuLevelFocus(menuLevel(items, path + i)) ?: -1
        path = path + i
    }
    val up by rememberUpdatedState(goUp)



    var hoverArmed by remember { mutableStateOf(false) }
    val armBase = remember { arrayOfNulls<androidx.compose.ui.geometry.Offset>(1) }
    val armCoords = remember { arrayOfNulls<androidx.compose.ui.layout.LayoutCoordinates>(1) }
    LaunchedEffect(open) {
        if (open) {
            hoverArmed = false
            armBase[0] = null
        }
    }
    val armOnMove = Modifier
        .onGloballyPositioned { armCoords[0] = it }
        .pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    val ev = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                    if (hoverArmed) continue
                    val c = armCoords[0]?.takeIf { it.isAttached } ?: continue
                    val p = ev.changes.firstOrNull() ?: continue
                    val at = c.localToRoot(p.position)
                    val base = armBase[0]
                    if (base == null) armBase[0] = at else if ((at - base).getDistance() > 4f) hoverArmed = true
                }
            }
        }
    val back = LocalBackDispatcher.current
    DisposableEffect(open && path.isNotEmpty()) {
        if (!(open && path.isNotEmpty())) return@DisposableEffect onDispose { }

        val pop = back.push { up(); true }
        onDispose { pop() }
    }
    LaunchedEffect(path) {
        if (stepRow == null) return@LaunchedEffect

        withFrameNanos { }
        withFrameNanos { }
        runCatching { stepFocus.requestFocus() }
    }




    val rowStyle = GuguTheme.type.body.copy(fontSize = remSp(1f))
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val density = LocalDensity.current
    val hasHint = level.any { it is MenuItem && it.hint != null }
    val hasSwitch = level.any { it is MenuSwitchItem }
    val titleStyle = rowStyle.copy(fontWeight = FontWeight.Medium)
    val levelTitle = if (inPlace) menuLevelTitle(items, path) else ""



    val widthLevels = if (inPlace) allMenuLevels(items) else listOf(level)
    val widthHasCheck = cascade && widthLevels.any { l -> l.any { it is MenuItem && it.checked } }
    val textWidth = remember(widthLevels, levelTitle, widthHasCheck, rowStyle, measurer, density) {
        if (!cascade) null else {
            val labels = widthLevels.flatMap { l ->
                l.mapNotNull { e ->
                    when (e) {
                        is MenuItem -> e.label
                        is MenuSwitchItem -> e.label
                        else -> null
                    }
                }
            } + listOfNotNull(levelTitle.takeIf { it.isNotEmpty() })
            val widest = labels.maxOfOrNull { label -> measurer.measure(androidx.compose.ui.text.AnnotatedString(label), titleStyle, maxLines = 1).size.width } ?: 0
            with(density) { widest.toDp() }
        }
    }

    val captionStyle = GuguTheme.type.caption
    val hintWidth = remember(level, captionStyle, measurer, density) {
        if (!cascade) 0.dp else {
            val widest = level.mapNotNull { (it as? MenuItem)?.hint }
                .maxOfOrNull { hint -> measurer.measure(androidx.compose.ui.text.AnnotatedString(hint), captionStyle, maxLines = 1).size.width } ?: 0
            with(density) { widest.toDp() }.coerceAtMost(MenuHintMax)
        }
    }
    val cascadeWidth = when {
        textWidth == null -> null
        else -> {
            val fixed = 16.dp + 16.dp + (if (widthHasCheck) 24.dp else 0.dp) + 24.dp + 8.dp
            val desktop = d.mode == com.gugugaga.ds.theme.UiMode.Desktop
            val wanted = if (d.isPhone) {
                textWidth + fixed + (if (hasHint) 8.dp + MenuHintMax + 8.dp else 0.dp) + (if (hasSwitch) 52.dp else 0.dp)
            } else if (desktop) {

                textWidth + fixed + 8.dp + (if (hasHint) 8.dp + hintWidth + 8.dp else 0.dp) + (if (hasSwitch) 52.dp else 0.dp)
            } else {
                textWidth + fixed + 8.dp
            }
            if (d.isPhone) wanted.coerceIn(220.dp, 320.dp)
            else if (desktop) wanted.coerceIn(DesktopMenuMinWidth, DesktopMenuMaxWidth)
            else wanted.coerceIn(d.r(11f), d.r(13.75f))
        }
    }



    val ab = anchor.bounds
    val phoneCompact = !sub && !cascade && d.isPhone && glassMorphHere() && ab != androidx.compose.ui.geometry.Rect.Zero &&
        with(density) { max(ab.width, ab.height) <= PhoneMenuSmallAnchor.toPx() }
    PopoverImpl(
        open, anchor, onDismiss, modifier.then(armOnMove), initialFocus = if (firstChecked != null) checked else null,
        placement = placement, align = if (phoneCompact) PopoverAlign.End else align, radius = if (cascade) 20.dp else null,
        scrim = !sub,

        onOutsideTap = onDismissAll,
        minWidth = minWidth ?: cascadeWidth,
        maxWidth = maxWidth ?: cascadeWidth ?: (if (phoneCompact) PhoneMenuMaxWidth else null),
        contentPadding = if (cascade) d.r(0.5f) else null,
        enterMs = if (cascade) 160 else null,
        trapSuspended = { openSub != null },
        fromRow = sub,
        contentKey = if (inPlace) path else null,
    ) { key ->
        @Suppress("UNCHECKED_CAST")
        val p = if (inPlace) (key as? List<Int>).orEmpty() else emptyList()
        val shown = if (inPlace) menuLevel(items, p) else items
        val current = !inPlace || p == path
        val checkSlot = cascade && shown.any { it is MenuItem && it.checked }

        val levelKeys = Modifier.onKeyEvent { k ->
            if (!inPlace || p.isEmpty()) return@onKeyEvent false
            val upKey = (k.type == KeyEventType.KeyDown && k.key == Key.DirectionLeft) ||
                (k.type == KeyEventType.KeyUp && (k.key == Key.Escape || k.key == Key.Back))
            if (upKey) goUp()
            upKey
        }
        if (inPlace && p.isNotEmpty()) {
            MenuBackRow(
                menuLevelTitle(items, p), cascade,
                levelKeys.then(if (current && stepRow == -1) Modifier.focusRequester(stepFocus) else Modifier),
                onClick = goUp,
            )
        }
        shown.forEachIndexed { i, e ->
            val stepMod = if (inPlace && current && stepRow == i) Modifier.focusRequester(stepFocus) else Modifier
            when (e) {
                is MenuItem -> {
                    val sm = e.submenu
                    val rowMod = (if (e === firstChecked && p.isEmpty()) Modifier.focusRequester(checked) else Modifier)
                        .then(stepMod)
                        .then(if (sm != null && !inPlace) Modifier.sceneAnchor(anchors[i]) else Modifier)
                        .then(if (e.testTag != null) Modifier.testTag(e.testTag) else Modifier)
                        .then(levelKeys)
                        .onKeyEvent { k ->
                            if (k.type != KeyEventType.KeyDown) return@onKeyEvent false
                            when {

                                k.key == Key.DirectionRight && sm != null -> { if (inPlace) goInto(i) else openSub = i; true }

                                k.key == Key.DirectionLeft && sub -> { onDismiss(); true }
                                else -> false
                            }
                        }
                    MenuRow(
                        e, rowMod, cascade = cascade, leadingCheckSlot = checkSlot, subOpen = !inPlace && openSub == i,
                        onHover = { on -> if (!inPlace && on) openSub = if (sm != null) i else null }, hoverArmed = hoverArmed,
                    ) {
                        when {
                            sm != null && inPlace -> goInto(i)
                            sm != null -> openSub = if (openSub == i) null else i
                            e.keepOpen -> e.onClick()
                            else -> { e.onClick(); onDismissAll() }
                        }
                    }
                    if (sm != null && !inPlace) {
                        CascadeLevel(
                            openSub == i, anchors[i], { if (openSub == i) openSub = null }, onDismissAll, sm, Modifier, style,
                            PopoverPlacement.Side, PopoverAlign.Start, minWidth = null, maxWidth = null, sub = true,
                        )
                    }
                }
                MenuSeparator -> Box(
                    Modifier.padding(horizontal = d.r(if (cascade) 0.5f else 0.4f), vertical = d.r(0.3f)).fillMaxWidth().height(1.dp)

                        .background(if (cascade) if (GuguTheme.colors.isDark) Color.White.copy(alpha = 0.15f) else Color.Black.copy(alpha = 0.1f) else GuguTheme.colors.hairline),
                )
                is MenuLabel -> Text(
                    e.text,
                    Modifier.padding(start = d.r(0.75f), end = d.r(0.75f), top = d.r(0.4f), bottom = d.r(0.2f)),
                    style = GuguTheme.type.caption, color = GuguTheme.colors.onGlassFaint, weight = FontWeight.SemiBold,
                )
                is MenuSwitchItem -> MenuSwitchRow(e, cascade, stepMod.then(levelKeys))
            }
        }
    }
}


@Composable
private fun MenuBackRow(title: String, cascade: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val c = GuguTheme.colors
    val d = GuguTheme.dimens
    val press = rememberPressState(PressKind.Button)
    val shape = RoundedCornerShape(if (cascade) 10.dp else d.radiusSm)
    val (tint, k) = ghostTint(c)
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = if (cascade) cascadeRowHeight(d) else d.ctlHSm)
            .testTag(MenuBackTag)
            .flatRow(press, shape, rowFocusFill(c), tint, k)
            .pressable(press, role = Role.Button, label = "返回：$title", onClick = onClick)
            .padding(horizontal = d.r(if (cascade) 1f else 0.75f), vertical = d.r(0.5f)),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(d.r(0.5f)),
    ) {
        Icon(GuguIcon.ChevronLeft, c.onGlassDim, d.r(0.95f), strokeWidth = 2.2f)
        Text(title, Modifier.weight(1f), color = c.text, weight = FontWeight.Bold, size = remSp(1f), maxLines = 1)
    }
}


internal const val MenuBackTag = "menu-back"


@Composable
private fun MenuSwitchRow(item: MenuSwitchItem, cascade: Boolean, modifier: Modifier = Modifier) {
    val c = GuguTheme.colors
    val d = GuguTheme.dimens
    val press = rememberPressState(PressKind.Button)
    val shape = RoundedCornerShape(if (cascade) 10.dp else d.radiusSm)
    val (tint, k) = ghostTint(c)
    Row(
        modifier
            .fillMaxWidth()
            .then(if (cascade) Modifier.semantics { selected = item.checked } else Modifier)
            .heightIn(min = if (cascade) cascadeRowHeight(d) else d.ctlHSm)
            .then(if (item.testTag != null) Modifier.testTag(item.testTag) else Modifier)

            .flatRow(press, shape, rowFocusFill(c), tint, k)
            .pressable(press, enabled = item.enabled, role = Role.Button, label = item.label, onClick = { item.onToggle() })
            .alpha(if (item.enabled) 1f else 0.4f)
            .padding(horizontal = d.r(if (cascade) 1f else 0.75f), vertical = d.r(0.5f)),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(d.r(0.5f)),
    ) {
        Text(item.label, Modifier.weight(1f), color = c.text, weight = FontWeight.Medium, size = remSp(1f), maxLines = 1)
        Switch(item.checked, { if (item.enabled) item.onToggle() }, label = item.label, enabled = item.enabled)
    }
}


private fun cascadeRowHeight(d: com.gugugaga.ds.theme.Dimens): androidx.compose.ui.unit.Dp = if (d.isPhone) 48.dp else d.ctlH




internal val DesktopMenuMinWidth = 230.dp


internal val DesktopMenuMaxWidth = 360.dp


private val MenuHintMax = 120.dp


internal val PhoneMenuMaxWidth = 252.dp


internal val PhoneMenuSmallAnchor = 120.dp


internal const val MenuChevronTag = "menu-chevron"
internal const val MenuValueTag = "menu-value"

@Composable
private fun MenuRow(
    item: MenuItem,
    modifier: Modifier = Modifier,
    cascade: Boolean = false,
    leadingCheckSlot: Boolean = false,
    subOpen: Boolean = false,
    onHover: (Boolean) -> Unit = {},

    hoverArmed: Boolean = true,
    onClick: () -> Unit,
) {
    val c = GuguTheme.colors
    val d = GuguTheme.dimens
    val press = rememberPressState(PressKind.Button)

    val shape = RoundedCornerShape(if (cascade) 10.dp else d.radiusSm)
    val (tint, k) = ghostTint(c)
    val fg = if (item.danger) c.onGlassDanger else c.text
    val hoverSource = remember { MutableInteractionSource() }
    val hovered by hoverSource.collectIsHoveredAsState()

    LaunchedEffect(hovered, hoverArmed) {
        if (!hovered || !hoverArmed) return@LaunchedEffect
        delay(250)
        onHover(true)
    }
    val wash = if (c.isDark) Color.White.copy(alpha = 0.1f) else Color.Black.copy(alpha = 0.06f)
    Row(
        modifier
            .fillMaxWidth()

            .then(if (cascade) Modifier.semantics { selected = item.checked } else Modifier)
            .heightIn(min = if (cascade) cascadeRowHeight(d) else d.ctlHSm)
            .hoverable(hoverSource)
            .then(if (cascade && (hovered || subOpen)) Modifier.background(wash, shape) else Modifier)
            .flatRow(press, shape, rowFocusFill(c), tint, k)
            .pressable(press, enabled = item.enabled, role = Role.Button, label = item.label, onClick = onClick)
            .alpha(if (item.enabled) 1f else 0.4f)
            .padding(horizontal = d.r(if (cascade) 1f else 0.75f), vertical = d.r(0.5f)),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(d.r(if (cascade) 0.5f else 0.7f)),
    ) {
        if (cascade) {

            if (leadingCheckSlot) {
                Box(Modifier.size(d.r(1.5f)), contentAlignment = Alignment.Center) {
                    if (item.checked) Icon(GuguIcon.Check, c.text, d.r(0.95f), strokeWidth = 2.6f)
                }
            }

            if (item.hint == null) {
                Text(item.label, Modifier.weight(1f), color = fg, weight = FontWeight.Medium, size = remSp(1f), maxLines = 1)
            } else {
                Text(item.label, color = fg, weight = FontWeight.Medium, size = remSp(1f), maxLines = 1)
                Spacer(Modifier.weight(1f))
                Text(
                    item.hint,
                    Modifier.widthIn(max = MenuHintMax).testTag(MenuValueTag),
                    style = GuguTheme.type.caption, color = c.onGlassDim, maxLines = 1,
                    align = androidx.compose.ui.text.style.TextAlign.End,
                )
            }


            Box(Modifier.size(d.r(1.5f)).testTag(MenuChevronTag), contentAlignment = Alignment.Center) {
                if (item.submenu != null) Icon(GuguIcon.ChevronRight, c.onGlassDim, d.r(0.95f), strokeWidth = 2.2f)
            }
        } else {
            if (item.icon != null) Icon(item.icon, if (item.danger) c.onGlassDanger else c.onGlassDim, d.r(0.9375f * 1.2f))

            if (item.hint == null) {
                Text(item.label, Modifier.weight(1f), color = fg, weight = if (item.checked) FontWeight.Bold else FontWeight.Medium, maxLines = 1)
            } else {
                Text(item.label, color = fg, weight = if (item.checked) FontWeight.Bold else FontWeight.Medium, maxLines = 1)
                Text(item.hint, Modifier.weight(1f), style = GuguTheme.type.caption, color = c.onGlassFaint, maxLines = 1, align = androidx.compose.ui.text.style.TextAlign.End)
            }
            if (item.checked) Icon(GuguIcon.Check, c.accentSafeText, d.r(0.9375f * 1.1f), strokeWidth = 3f)
            if (item.submenu != null) Icon(GuguIcon.ChevronRight, c.onGlassDim, d.r(0.95f))
        }
    }
}







@Composable
fun SidePanel(
    open: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    top: Dp = 0.dp,
    width: Dp = 280.dp,
    inset: Dp = 8.dp,
    initialFocus: FocusRequester? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val d = GuguTheme.dimens
    val focus = overlayFocus(open, onDismiss, initialFocus)
    OverlayTransition(open) { state ->
        val tr = rememberTransition(state, label = "side")
        val a by tr.animateFloat({ tween(PressConfig.DUR_FAST) }, label = "a") { if (it) 1f else 0f }
        val s by tr.animateFloat({ tween(PressConfig.DUR_BASE, easing = PressConfig.EaseSpring) }, label = "s") { if (it) 1f else 0f }
        val density = LocalDensity.current.density
        Box(Modifier.fillMaxSize().dismissOnTap(onDismiss))
        Box(Modifier.fillMaxSize().padding(start = inset, top = top + inset, bottom = inset)) {
            GlassSurface(
                modifier
                    .widthIn(max = width)
                    .fillMaxWidth()
                    .escToClose(onDismiss)
                    .then(focus)
                    .graphicsLayer {
                        alpha = a
                        translationX = -24f * density * (1f - s)
                    },
                material = MaterialName.Pop,
                radius = 20.dp,
            ) {
                Column(Modifier.verticalScroll(rememberScrollState()).padding(d.r(0.5f)), verticalArrangement = Arrangement.spacedBy(d.r(0.1f)), content = content)
            }
        }
    }
}






@Composable
fun Dialog(
    open: Boolean,
    onDismiss: () -> Unit,
    title: String,
    modifier: Modifier = Modifier,
    description: String? = null,
    narrow: Boolean = false,
    wide: Boolean = false,





    dismissible: Boolean = true,
    footer: (@Composable RowScope.() -> Unit)? = null,
    content: (@Composable ColumnScope.() -> Unit)? = null,
) {
    val c = GuguTheme.colors
    val d = GuguTheme.dimens

    val close: () -> Unit = if (dismissible) onDismiss else ({})
    val focus = overlayFocus(open, close)
    OverlayTransition(open) { state ->
        val tr = rememberTransition(state, label = "dialog")
        val mask by tr.animateFloat({ tween(220) }, label = "mask") { if (it) 1f else 0f }
        val a by tr.animateFloat({ tween(200, easing = PressConfig.EaseApple) }, label = "a") { if (it) 1f else 0f }
        val s by tr.animateFloat({ tween(420, easing = PressConfig.EaseLiquid) }, label = "s") { if (it) 1f else 0f }
        val density = LocalDensity.current.density
        SceneScrim(c.mask.copy(alpha = c.mask.alpha * mask))
        Box(Modifier.fillMaxSize().dismissOnTap(close))

        val sideMargin = if (d.isPhone && narrow) d.r(2f) else d.space4
        Box(Modifier.fillMaxSize().padding(horizontal = sideMargin, vertical = d.space4), contentAlignment = Alignment.Center) {
            GlassSurface(
                modifier
                    .widthIn(max = d.r(if (wide) 48f else if (narrow) 26f else 34f))
                    .fillMaxWidth()
                    .escToClose(close)
                    .then(focus)
                    .graphicsLayer {
                        alpha = a
                        val k = 0.95f + 0.05f * s
                        scaleX = k; scaleY = k
                        translationY = 14f * density * (1f - s)
                    },
                material = MaterialName.Pop,
                radius = d.radiusXl,
            ) {
                Column {
                    Row(Modifier.fillMaxWidth().padding(start = d.r(1.5f), end = d.r(1.25f), top = d.r(1.25f), bottom = d.r(0.5f)), horizontalArrangement = Arrangement.spacedBy(d.space3)) {
                        Column(Modifier.weight(1f)) {
                            Text(title, style = GuguTheme.type.title, weight = FontWeight.Bold)
                            if (description != null) Text(description, Modifier.padding(top = d.r(0.3f)), color = c.onGlassDim)
                        }

                        if (dismissible && footer == null) IconButton(GuguIcon.X, "关闭", onDismiss, size = ButtonSize.Sm)
                    }
                    if (content != null) Column(Modifier.padding(start = d.r(1.5f), end = d.r(1.1f), top = d.r(0.3f), bottom = d.r(0.8f)), content = content)
                    if (footer != null) {
                        if (d.isPhone) {

                            var rowScope: RowScope? = null
                            Row { rowScope = this }
                            DialogFooterFill(Modifier.fillMaxWidth().padding(start = d.r(1.5f), end = d.r(1.5f), top = d.r(0.75f), bottom = d.r(1.25f)), 12.dp) {
                                with(rowScope!!) { footer() }
                            }
                        } else Row(
                            Modifier.fillMaxWidth().padding(start = d.r(1.5f), end = d.r(1.5f), top = d.r(0.75f), bottom = d.r(1.25f)),
                            horizontalArrangement = Arrangement.spacedBy(d.r(0.6f), Alignment.End),
                            verticalAlignment = Alignment.CenterVertically,
                            content = footer,
                        )
                    }
                }
            }
        }
    }
}





@Composable
private fun DialogFooterFill(modifier: Modifier, gap: Dp, content: @Composable () -> Unit) {
    androidx.compose.ui.layout.Layout(content, modifier) { measurables, constraints ->
        val w = constraints.maxWidth
        val g = gap.roundToPx()
        val n = measurables.size
        if (n == 0) return@Layout layout(w, 0) {}
        val natural = measurables.map { it.maxIntrinsicWidth(constraints.maxHeight.coerceAtMost(10_000)).coerceAtMost(w) }
        val share = (w - g * (n - 1)) / n
        val fill = n <= 2 && natural.all { it <= share }
        val placeables = measurables.mapIndexed { i, m ->
            m.measure(androidx.compose.ui.unit.Constraints(minWidth = if (fill) share else natural[i], maxWidth = if (fill) share else natural[i]))
        }
        val h = placeables.maxOf { it.height }
        val used = placeables.sumOf { it.width } + g * (n - 1)
        layout(w, h) {
            var x = if (fill) 0 else (w - used).coerceAtLeast(0)
            for (p in placeables) {
                p.placeRelative(x, (h - p.height) / 2)
                x += p.width + g
            }
        }
    }
}






@Composable
fun BottomSheet(
    open: Boolean,
    onDismiss: () -> Unit,
    title: String,
    modifier: Modifier = Modifier,
    icon: GuguIcon? = null,
    cancelLabel: String = "取消",
    actionLabel: String? = null,
    onAction: () -> Unit = {},
    actionEnabled: Boolean = true,
    actionLoading: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = GuguTheme.colors
    val d = GuguTheme.dimens
    val focus = overlayFocus(open, onDismiss)
    OverlayTransition(open) { state ->
        val scope = rememberCoroutineScope()
        val tr = rememberTransition(state, label = "sheet")

        val slide by tr.animateFloat({ if (targetState) spring(0.8f, 260f, 0.0005f) else spring(1f, 400f, 0.0005f) }, label = "slide") { if (it) 0f else 1.05f }
        val drag = remember { Animatable(0f) }
        val heightPx = remember { floatArrayOf(1f) }
        val offset = object { val value: Float get() = (slide + drag.value).coerceAtLeast(0f) }
        SceneScrim(c.mask.copy(alpha = c.mask.alpha * (1f - offset.value).coerceIn(0f, 1f)))
        Box(Modifier.fillMaxSize().dismissOnTap(onDismiss))
        val topPad = if (d.isPhone) d.r(0.5f) else d.space7

        Box(Modifier.fillMaxSize().imePadding().padding(top = topPad), contentAlignment = Alignment.BottomCenter) {
            GlassSurface(
                modifier
                    .widthIn(max = d.r(42f))
                    .fillMaxWidth()
                    .fillMaxSize()
                    .onSizeChanged { heightPx[0] = it.height.toFloat().coerceAtLeast(1f) }
                    .graphicsLayer { translationY = offset.value * size.height }
                    .escToClose(onDismiss)
                    .then(focus),
                material = MaterialName.Pop,
                radius = d.radiusXl,
            ) {
                Column(Modifier.fillMaxSize()) {

                    Column(
                        Modifier.fillMaxWidth().pointerInput(Unit) {
                            awaitEachGesture {
                                val down = awaitFirstDown()
                                var lastY = down.position.y
                                var lastT = down.uptimeMillis
                                var v = 0f
                                while (true) {
                                    val ev = awaitPointerEvent()
                                    val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!ch.pressed) break
                                    val dy = ch.position.y - lastY
                                    val dt = (ch.uptimeMillis - lastT).coerceAtLeast(1L)
                                    v = dy / dt
                                    lastY = ch.position.y; lastT = ch.uptimeMillis
                                    val f = ((ch.position.y - down.position.y) / heightPx[0]).coerceAtLeast(0f)
                                    scope.launch { drag.snapTo(f) }
                                    if (f > 0f) ch.consume()
                                }
                                val dpPerMs = v / density
                                if (drag.value > 0.25f || dpPerMs > 0.8f) onDismiss()
                                scope.launch { drag.animateTo(0f, spring(0.8f, 260f, 0.0005f)) }
                            }
                        },
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(Modifier.padding(top = d.space2, bottom = d.r(0.125f)).size(d.r(2.25f), d.r(0.3125f)).background(c.borderStrong, RoundedCornerShape(percent = 50)))
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = d.r(3.25f)).padding(start = d.space3, end = d.space3, bottom = d.space2),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                                GlassButton(cancelLabel, onDismiss, size = ButtonSize.Sm)
                            }
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(d.space2)) {
                                if (icon != null) Icon(icon, c.text, d.r(1.5f))
                                Text(title, style = GuguTheme.type.title, weight = FontWeight.Bold, maxLines = 1)
                            }
                            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                                if (actionLabel != null) GlassButton(actionLabel, onAction, variant = ButtonVariant.Prominent, size = ButtonSize.Sm, enabled = actionEnabled, loading = actionLoading)
                            }
                        }
                    }
                    Column(
                        Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = d.space4, vertical = d.space2).padding(bottom = d.space6),
                        verticalArrangement = Arrangement.spacedBy(d.space4),
                        content = content,
                    )
                }
            }
        }
    }
}

enum class ToastTone { Info, Success, Warning, Danger }

@Stable
class ToastMessage internal constructor(val id: Long, val title: String, val description: String?, val tone: ToastTone, val actionLabel: String?, val onAction: (() -> Unit)?, val durationMs: Long?)


@Stable
class ToastState {
    internal val items = mutableStateListOf<ToastMessage>()
    private var next = 1L

    fun show(title: String, description: String? = null, tone: ToastTone = ToastTone.Info, actionLabel: String? = null, onAction: (() -> Unit)? = null, durationMs: Long? = 4000): Long {
        val m = ToastMessage(next++, title, description, tone, actionLabel, onAction, durationMs)
        items.add(m)
        while (items.size > 4) items.removeAt(0)
        return m.id
    }

    fun dismiss(id: Long) { items.removeAll { it.id == id } }
}





@Composable
fun ToastHost(state: ToastState, modifier: Modifier = Modifier) {
    val c = GuguTheme.colors
    val d = GuguTheme.dimens
    if (state.items.isEmpty()) return
    SceneOverlay {
        Column(
            modifier.fillMaxSize().padding(bottom = d.space5 + d.safeY + if (d.isPhone) d.r(4f) else 0.dp, start = d.space4, end = d.space4),
            verticalArrangement = Arrangement.spacedBy(d.space2, Alignment.Bottom),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            for (m in state.items) {
                androidx.compose.runtime.key(m.id) {
                    val enter = remember { Animatable(0f) }
                    LaunchedEffect(Unit) { enter.animateTo(1f, tween(480, easing = PressConfig.EaseLiquid)) }
                    if (m.durationMs != null) LaunchedEffect(m.id) { waitFrameMillis(m.durationMs); state.dismiss(m.id) }
                    val density = LocalDensity.current.density
                    GlassSurface(
                        Modifier.widthIn(min = min(d.r(16f), 600.dp), max = d.r(34f)).graphicsLayer {
                            val t = enter.value
                            alpha = t.coerceIn(0f, 1f)
                            val k = 0.94f + 0.06f * t
                            scaleX = k; scaleY = k
                            translationY = 14f * density * (1f - t)
                        },
                        material = MaterialName.Pop,
                        radius = d.radiusMd,
                    ) {
                        Row(
                            Modifier.padding(start = d.r(1f), end = d.r(0.6f), top = d.r(0.7f), bottom = d.r(0.7f)),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(d.r(0.75f)),
                        ) {
                            val (ic, tint) = when (m.tone) {
                                ToastTone.Info -> GuguIcon.Info to c.accentSafe
                                ToastTone.Success -> GuguIcon.CircleCheck to c.success
                                ToastTone.Warning -> GuguIcon.TriangleAlert to c.warning
                                ToastTone.Danger -> GuguIcon.CircleX to c.danger
                            }
                            Icon(ic, tint, d.r(1.4f))
                            Column(Modifier.weight(1f, fill = false)) {
                                Text(m.title, weight = FontWeight.SemiBold, maxLines = 2)
                                if (m.description != null) Text(m.description, style = GuguTheme.type.caption, color = c.onGlassDim, maxLines = 3)
                            }
                            if (m.actionLabel != null) {
                                GlassButton(m.actionLabel, { m.onAction?.invoke(); state.dismiss(m.id) }, size = ButtonSize.Sm, pressed = true)
                            }
                            IconButton(GuguIcon.X, "关闭", { state.dismiss(m.id) }, size = ButtonSize.Sm)
                        }
                    }
                }
            }
        }
    }
}


suspend fun waitFrameMillis(ms: Long) {
    val start = androidx.compose.runtime.withFrameMillis { it }
    while (androidx.compose.runtime.withFrameMillis { it } - start < ms) {  }
}
