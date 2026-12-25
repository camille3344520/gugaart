package com.gugugaga.ds.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.layout.onSizeChanged
import kotlinx.coroutines.flow.first
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import com.gugugaga.ds.focus.focusKey
import com.gugugaga.ds.focus.routeDefault
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import com.gugugaga.ds.glass.LensMode
import com.gugugaga.ds.glass.LensSource
import com.gugugaga.ds.glass.MaterialName
import com.gugugaga.ds.glass.currentLensMode
import com.gugugaga.ds.glass.glass
import com.gugugaga.ds.glass.lensGlass
import com.gugugaga.ds.glass.lensTrack
import com.gugugaga.ds.glass.rememberLensSource
import com.gugugaga.ds.icons.GuguIcon
import com.gugugaga.ds.icons.Icon
import com.gugugaga.ds.physics.LocalFocusRingColors
import com.gugugaga.ds.physics.LocalInputMode
import com.gugugaga.ds.physics.LocalMotionPrefs
import com.gugugaga.ds.physics.PressConfig
import com.gugugaga.ds.physics.PressKind
import com.gugugaga.ds.physics.focusInset
import com.gugugaga.ds.physics.focusRing
import com.gugugaga.ds.physics.pressGraphics
import com.gugugaga.ds.physics.pressable
import com.gugugaga.ds.physics.rememberPressState
import com.gugugaga.ds.physics.rememberSlidingIndicator
import com.gugugaga.ds.physics.IndicatorMath
import com.gugugaga.ds.theme.GuguColors
import com.gugugaga.ds.theme.GuguTheme
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.roundToInt
import androidx.compose.ui.unit.IntOffset


data class Option<T>(val value: T, val label: String, val icon: GuguIcon? = null, val tag: String? = null)

private val Pill = RoundedCornerShape(percent = 50)


internal fun Modifier.lensThumb(c: GuguColors): Modifier = this
    .shadow(if (c.isDark) 5.dp else 4.dp, Pill, ambientColor = Color.Black.copy(alpha = 0.4f), spotColor = Color.Black.copy(alpha = if (c.isDark) 0.6f else 0.32f))
    .background(
        if (c.isDark) Brush.linearGradient(0f to Color.White.copy(alpha = 0.34f), 0.55f to Color.White.copy(alpha = 0.1f), 1f to Color.White.copy(alpha = 0.24f))
        else Brush.linearGradient(listOf(Color.White.copy(alpha = 0.95f), Color.White.copy(alpha = 0.7f))),
        Pill,
    )
    .border(0.75.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = if (c.isDark) 0.85f else 1f), Color.Transparent)), Pill)


private class ItemBounds { val x = mutableStateListOf<Float>(); val w = mutableStateListOf<Float>() }

private fun ItemBounds.at(v: Float): Pair<Float, Float> {
    if (x.isEmpty()) return 0f to 0f
    val i0 = floor(v).toInt().coerceIn(0, x.size - 1)
    val i1 = ceil(v).toInt().coerceIn(0, x.size - 1)
    val t = v - i0
    return (x[i0] + (x[i1] - x[i0]) * t) to (w[i0] + (w[i1] - w[i0]) * t)
}










@Composable
fun <T> SegmentedControl(
    options: List<Option<T>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    checkmark: Boolean = false,
    block: Boolean = false,
    height: Dp = GuguTheme.dimens.ctlH,

    entryFocus: Boolean = false,

    focusKeyPrefix: String = "seg",

    scrollable: Boolean = true,

    compact: Boolean = false,
) {
    val c = GuguTheme.colors
    val d = GuguTheme.dimens
    val density = LocalDensity.current
    val index = options.indexOfFirst { it.value == selected }.coerceAtLeast(0)
    val ind = rememberSlidingIndicator(index.toFloat(), options.size)
    LaunchedEffect(index) { if (ind.targetValue != index.toFloat()) ind.animateTo(index.toFloat()) }
    val bounds = remember(options.size) { ItemBounds().apply { repeat(options.size) { x.add(0f); w.add(0f) } } }
    val itemH = height - d.r(0.5f)
    Box(
        modifier
            .then(if (block) Modifier.fillMaxWidth() else Modifier)
            .glass(MaterialName.Bar, 999.dp)


            .clip(Pill)
            .padding(d.r(0.25f)),
    ) {


        val expandX = with(density) { PressConfig.INDICATOR_EXPAND_SEGMENTED_X_DP.dp.toPx() }
        val expandY = with(density) { PressConfig.INDICATOR_EXPAND_Y_DP.dp.toPx() }
        Box(
            Modifier



                .offset { IntOffset(bounds.at(ind.value).first.roundToInt(), 0) }
                .graphicsLayer {
                    val w = bounds.at(ind.value).second
                    ind.applyTo(this, expandX, expandY)
                    alpha = if (w > 0f) 1f else 0f
                }
                .width(with(density) { bounds.at(ind.value).second.toDp() })
                .height(itemH),
        ) {


            val lensAtRest = d.indicatorRestsAsLens
            val lensGlass = if (lensAtRest) Modifier.glass(com.gugugaga.ds.glass.GlassModel.restingLens(com.gugugaga.ds.glass.glassThemeHere()), 999.dp) else Modifier.glass(MaterialName.Thumb, 999.dp)
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = if (lensAtRest) 1f else IndicatorMath.glassAlpha(ind.lift) }.testTag("thumb-lens").then(lensGlass))
            if (!lensAtRest) Box(Modifier.fillMaxSize().graphicsLayer { alpha = IndicatorMath.solidAlpha(ind.lift) }.lensThumb(c).testTag("thumb-pill"))
        }
        androidx.compose.runtime.CompositionLocalProvider(com.gugugaga.ds.theme.LocalOnGlass provides true) {
        Row(Modifier.then(if (block) Modifier.fillMaxWidth() else if (scrollable) Modifier.horizontalScroll(rememberScrollState()) else Modifier)) {
            options.forEachIndexed { i, o ->
                val press = rememberPressState(PressKind.Button)
                val on = i == index
                Row(
                    Modifier
                        .then(if (block) Modifier.weight(1f) else Modifier)
                        .height(itemH)
                        .widthIn(min = if (d.isPhone) d.minTouch else 0.dp)
                        .onGloballyPositioned { bounds.x[i] = it.positionInParent().x; bounds.w[i] = it.size.width.toFloat() }

                        .pressGraphics(press)

                        .focusInset(press, Pill, if (d.isTv) Color.Transparent else if (c.isDark) Color.White.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.06f))


                        .then(if (entryFocus) Modifier.routeDefault(on) else Modifier)
                        .then(Modifier.focusKey(if (entryFocus) "$focusKeyPrefix-${o.value}" else null))
                        .pressable(press, role = Role.Tab, label = o.label) { onSelect(o.value) }
                        .then(if (o.tag != null) Modifier.testTag(o.tag) else Modifier)
                        .padding(horizontal = if (compact) d.r(0.6f) else d.r(1f)),
                    horizontalArrangement = Arrangement.spacedBy(d.r(0.9375f * 0.45f), Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val fg by androidx.compose.animation.animateColorAsState(if (on) c.text else c.onGlassDim, tween(PressConfig.DUR_BASE), label = "segFg")
                    if (o.icon != null) Icon(o.icon, fg, d.r(0.9375f * 1.15f))
                    if (checkmark && on) Icon(GuguIcon.Check, fg, d.r(0.9375f), strokeWidth = 3f)
                    Text(o.label, color = fg, weight = FontWeight.SemiBold, maxLines = 1)
                }
            }
        }
        }
    }
}

enum class TabsVariant { Underline, Pill }







@Composable
fun <T> Tabs(
    items: List<Option<T>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    variant: TabsVariant = TabsVariant.Underline,
) {
    if (variant == TabsVariant.Pill) {
        SegmentedControl(items, selected, onSelect, modifier)
        return
    }
    val c = GuguTheme.colors
    val d = GuguTheme.dimens
    val index = items.indexOfFirst { it.value == selected }.coerceAtLeast(0)
    val ind = rememberSlidingIndicator(index.toFloat(), items.size)
    LaunchedEffect(index) { if (ind.targetValue != index.toFloat()) ind.animateTo(index.toFloat()) }
    val bounds = remember(items.size) { ItemBounds().apply { repeat(items.size) { x.add(0f); w.add(0f) } } }


    val scroll = androidx.compose.foundation.rememberScrollState()
    var viewport by remember { mutableStateOf(0) }
    var placed by remember { mutableStateOf(false) }
    LaunchedEffect(index, items.size) {




        snapshotFlow {
            Triple(bounds.x.getOrElse(index) { 0f }, bounds.w.getOrElse(index) { 0f }, viewport to scroll.maxValue)
        }.collect { (x, w, range) ->
            val (vp, max) = range
            if (w <= 0f || vp <= 0) return@collect
            val centred = (x + w / 2f - vp / 2f).roundToInt()
            if (max <= 0 && x + w > vp + 0.5f) return@collect
            val target = centred.coerceIn(0, max)
            if (!placed) scroll.scrollTo(target) else if (scroll.value != target) scroll.animateScrollTo(target)
            placed = true
        }
    }
    Box(modifier.onSizeChanged { viewport = it.width }.drawBehind { drawRect(c.hairline, Offset(0f, size.height - 1.dp.toPx()), Size(size.width, 1.dp.toPx())) }) {
      Box(Modifier.horizontalScroll(scroll)) {
        Row(horizontalArrangement = Arrangement.spacedBy(d.r(0.25f))) {
            items.forEachIndexed { i, o ->
                val press = rememberPressState(PressKind.Button)
                val on = i == index
                val shape = RoundedCornerShape(topStart = d.radiusSm, topEnd = d.radiusSm)
                Row(
                    Modifier
                        .height(d.ctlH + d.r(0.1f))
                        .onGloballyPositioned { bounds.x[i] = it.positionInParent().x; bounds.w[i] = it.size.width.toFloat() }
                        .focusRing(press, shape)
                        .pressGraphics(press)
                        .pressable(press, role = Role.Tab, label = o.label) { onSelect(o.value) }
                        .padding(horizontal = d.r(1f)),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(d.r(0.42f)),
                ) {
                    if (o.icon != null) Icon(o.icon, if (on) c.text else c.textDim, d.r(1.08f))
                    Text(o.label, color = if (on) c.text else c.textDim, weight = FontWeight.SemiBold, maxLines = 1)
                }
            }
        }
        Box(
            Modifier
                .align(Alignment.BottomStart)


                .offset { IntOffset(bounds.at(ind.value).first.roundToInt(), 0) }
                .width(100.dp)
                .height(3.dp)
                .drawBehind {
                    val w = bounds.at(ind.value).second
                    if (w <= 0f) return@drawBehind
                    val sx = w / size.width
                    val r = kotlin.math.min(3.dp.toPx(), kotlin.math.min(size.width, size.height) / 2f)
                    drawRoundRect(c.accentSafe, size = Size(size.width * sx, size.height), cornerRadius = CornerRadius(r * sx, r))
                },
        )
      }
    }
}





private val LensRoom = 8.dp
private val SliderLensRoom = 20.dp


private val SliderRail = 4.dp






private fun Modifier.thumbAt(geom: androidx.compose.ui.unit.Density.() -> Rect): Modifier = layout { measurable, constraints ->
    val g = geom()
    val w = g.width.roundToInt().coerceAtLeast(1)
    val h = g.height.roundToInt().coerceAtLeast(1)
    val p = measurable.measure(Constraints.fixed(w, h))
    layout(constraints.maxWidth, constraints.maxHeight) { p.place((g.center.x - w / 2f).roundToInt(), (g.center.y - h / 2f).roundToInt()) }
}


private fun Modifier.thumbLook(lens: LensSource?, mode: LensMode, shape: androidx.compose.ui.graphics.Shape = CircleShape): Modifier =
    if (mode == LensMode.Solid) {
        shadow(3.dp, shape, ambientColor = Color.Black.copy(alpha = 0.4f), spotColor = Color.Black.copy(alpha = 0.4f)).background(Color.White, shape)
    } else {
        lensGlass(lens, mode, 999.dp)
    }


private const val SWITCH_THUMB_HEIGHT = 0.8f


private const val SWITCH_THUMB_ASPECT = 1.4f













@Composable
fun Switch(checked: Boolean, onCheckedChange: (Boolean) -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, label: String? = null, focusable: Boolean = true) {
    val c = GuguTheme.colors
    val d = GuguTheme.dimens
    val prefs = LocalMotionPrefs.current
    val press = rememberPressState(PressKind.Button)
    val target = if (checked) 1f else 0f

    val ind = rememberSlidingIndicator(target, 2)
    LaunchedEffect(target) { if (ind.targetValue != target) ind.animateTo(target) }
    LaunchedEffect(press.pressed) { if (press.pressed) ind.press() else ind.release() }
    val trackW = d.r(3f)
    val trackH = d.r(1.8125f)

    val thumbH = trackH * SWITCH_THUMB_HEIGHT
    val thumbW = thumbH * SWITCH_THUMB_ASPECT
    val inset = (trackH - thumbH) / 2
    val travel = trackW - thumbW - inset * 2
    val mode = currentLensMode()
    val lens = rememberLensSource(mode)



    val on = c.tabSelected
    val off = c.switchOff
    val jelly = !prefs.tv && !prefs.reducedMotion
    Box(
        modifier
            .size(trackW, trackH)
            .focusRing(press, Pill)
            .pressable(press, enabled = enabled, role = Role.Switch, label = label, focusable = focusable) { onCheckedChange(!checked) }
            .alpha(if (enabled) 1f else 0.45f),
    ) {


        Box(
            Modifier.align(Alignment.Center).requiredSize(trackW + LensRoom * 2, trackH + LensRoom * 2)
                .lensTrack(lens)
                .drawBehind {
                    val m = LensRoom.toPx()
                    val p = ind.value.coerceIn(0f, 1f)
                    val h = trackH.toPx()
                    drawRoundRect(androidx.compose.ui.graphics.lerp(off, on, p), Offset(m, m), Size(trackW.toPx(), h), CornerRadius(h / 2f))
                    val a = IndicatorMath.solidAlpha(ind.lift)
                    if (a > 0.01f && mode != LensMode.Solid) {
                        val th = thumbH.toPx()
                        drawRoundRect(
                            Color.White.copy(alpha = a),
                            Offset(m + inset.toPx() + travel.toPx() * p, m + (h - th) / 2f),
                            Size(thumbW.toPx(), th),
                            CornerRadius(th / 2f),
                        )
                    }
                },
        )
        Box(
            Modifier.matchParentSize()
                .thumbAt {
                    val e = 2f * PressConfig.THUMB_LENS_EXPAND_DP.dp.toPx() * ind.lift
                    val w = (thumbW.toPx() + e) * (if (jelly) IndicatorMath.jellyScaleX(ind.velocity) else 1f)
                    val h = (thumbH.toPx() + e) * (if (jelly) IndicatorMath.jellyScaleY(ind.velocity) else 1f)
                    val cx = inset.toPx() + travel.toPx() * ind.value.coerceIn(0f, 1f) + thumbW.toPx() / 2f
                    val cy = trackH.toPx() / 2f
                    Rect(cx - w / 2f, cy - h / 2f, cx + w / 2f, cy + h / 2f)
                }
                .thumbLook(lens, mode, Pill),
        )
    }
}


@Composable
fun SwitchRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit, modifier: Modifier = Modifier, description: String? = null) {
    val c = GuguTheme.colors
    val d = GuguTheme.dimens
    val press = rememberPressState(PressKind.Button)
    val shape = RoundedCornerShape(d.radiusMd)
    val (tint, k) = ghostTint(c)
    Row(
        modifier.fillMaxWidth()
            .flatRow(press, shape, c.fill1, tint, k)
            .pressable(press, role = Role.Switch, label = label) { onCheckedChange(!checked) }
            .padding(horizontal = d.r(1f), vertical = d.r(0.75f)),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(d.r(1f)),
    ) {
        androidx.compose.foundation.layout.Column(Modifier.weight(1f)) {
            Text(label, weight = FontWeight.SemiBold)
            if (description != null) Text(description, style = GuguTheme.type.caption, color = c.textDim)
        }
        Switch(checked, onCheckedChange, label = label, focusable = false)
    }
}












@Composable
fun Slider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    onValueChangeEnd: (Float) -> Unit = {},
    buffered: Float? = null,
    progress: Boolean = false,
    label: String? = null,
    steps: Float = 0.05f,
) {
    val c = GuguTheme.colors
    val d = GuguTheme.dimens
    var dragging by remember { mutableStateOf(false) }
    var focused by remember { mutableStateOf(false) }
    val active = dragging || focused
    val railH by animateDpAsState(if (active) d.r(0.375f) else SliderRail, tween(PressConfig.DUR_BASE, easing = PressConfig.EaseSpring), label = "rail")
    val knobS by animateFloatAsState(if (progress && !active) 0f else 1f, tween(PressConfig.DUR_BASE, easing = PressConfig.EaseSpring), label = "knobS")

    val ind = rememberSlidingIndicator(0f, 1)
    LaunchedEffect(dragging) { if (dragging) ind.press() else ind.release() }
    val knob = d.r(1.75f)
    val fill = if (c.isDark) Color.White else Color(0xFF1A1A1F)
    val restFill = fill.copy(alpha = 0.3f)
    val buffer = c.bufferFill

    val rest = Color.White
    val v = value.coerceIn(0f, 1f)
    val mode = currentLensMode()
    val lens = rememberLensSource(mode)
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .height(d.r(1.75f))
            .heightIn(min = if (d.isPhone) d.r(2.75f) else 0.dp)
            .androidxFocus { focused = it }
            .onKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown) return@onKeyEvent false
                when (e.key) {
                    Key.DirectionLeft -> { val n = (v - steps).coerceIn(0f, 1f); onValueChange(n); onValueChangeEnd(n); true }
                    Key.DirectionRight -> { val n = (v + steps).coerceIn(0f, 1f); onValueChange(n); onValueChangeEnd(n); true }
                    else -> false
                }
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val w = size.width.toFloat().coerceAtLeast(1f)
                    dragging = true
                    var last = (down.position.x / w).coerceIn(0f, 1f)
                    onValueChange(last)
                    while (true) {
                        val ev = awaitPointerEvent()
                        val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                        if (!ch.pressed) break
                        last = (ch.position.x / w).coerceIn(0f, 1f)
                        onValueChange(last)
                        ch.consume()
                    }
                    dragging = false
                    onValueChangeEnd(last)
                }
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        val wPx = constraints.maxWidth.toFloat()


        Box(
            Modifier.align(Alignment.Center).requiredSize(maxWidth + SliderLensRoom * 2, maxHeight + SliderLensRoom * 2)
                .lensTrack(lens)
                .drawBehind {
                    val m = SliderLensRoom.toPx()
                    val w = size.width - 2f * m
                    val rh = railH.toPx()
                    val y = m + (size.height - 2f * m - rh) / 2f
                    val cr = CornerRadius(rh / 2f)
                    drawRoundRect(restFill, Offset(m, y), Size(w, rh), cr)
                    if (buffered != null) drawRoundRect(buffer, Offset(m, y), Size(max(rh, w * buffered.coerceIn(0f, 1f)), rh), cr)
                    drawRoundRect(fill, Offset(m, y), Size(max(rh, w * v), rh), cr)
                    val a = IndicatorMath.solidAlpha(ind.lift) * knobS
                    if (a > 0.01f && mode != LensMode.Solid) drawCircle(rest.copy(alpha = rest.alpha * a), knob.toPx() / 2f, Offset(m + w * v, size.height / 2f))
                },
        )
        val knobX = with(LocalDensity.current) { (wPx * v).toDp() } - knob / 2

        if (focused && !progress && (d.isTv || LocalInputMode.current.keyboard)) {
            val rc = LocalFocusRingColors.current
            val pad = 7.dp
            Box(
                Modifier.offset(x = knobX - pad).size(knob + pad * 2)
                    .background(rc.glow.copy(alpha = rc.glow.alpha * 0.6f), CircleShape)
                    .border(3.dp, rc.outer, CircleShape).padding(3.dp).border(2.dp, rc.inner, CircleShape),
            )
        }
        if (knobS > 0.01f) {
            Box(
                Modifier.matchParentSize()
                    .thumbAt {
                        val s = (knob.toPx() + 2f * PressConfig.THUMB_LENS_EXPAND_DP.dp.toPx() * ind.lift) * knobS
                        val cx = wPx * v
                        val cy = maxHeight.toPx() / 2f
                        Rect(cx - s / 2f, cy - s / 2f, cx + s / 2f, cy + s / 2f)
                    }
                    .thumbLook(lens, mode),
            )
        }
    }
}

private fun Modifier.androidxFocus(onFocus: (Boolean) -> Unit): Modifier =
    this.onFocusChanged { onFocus(it.isFocused) }.focusable()


@Composable
fun Chip(text: String, modifier: Modifier = Modifier, icon: GuguIcon? = null, count: Int? = null) {
    val c = GuguTheme.colors
    val d = GuguTheme.dimens
    Row(
        modifier
            .height(d.ctlHSm)
            .background(c.fill1, Pill)
            .border(1.dp, c.border, Pill)
            .padding(horizontal = d.r(0.85f)),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(d.r(0.4f)),
    ) {
        if (icon != null) Icon(icon, c.text, d.r(0.8125f * 1.1f))
        Text(text, style = GuguTheme.type.caption, weight = FontWeight.SemiBold, maxLines = 1)
        if (count != null) Text("$count", style = GuguTheme.type.caption, color = c.text.copy(alpha = 0.7f), weight = FontWeight.SemiBold)
    }
}


@Composable
fun FilterChip(text: String, selected: Boolean, onToggle: (Boolean) -> Unit, modifier: Modifier = Modifier, count: Int? = null) {
    val c = GuguTheme.colors
    val d = GuguTheme.dimens
    val press = rememberPressState(PressKind.Button)
    val fill = if (selected) c.prominentBrush else Brush.verticalGradient(listOf(c.fill1, c.fill1))
    val fg = if (selected) c.prominentFg else c.text
    Row(
        modifier
            .heightIn(min = if (d.isPhone) d.minTouch else d.ctlHSm)
            .height(d.ctlHSm)
            .flatControl(press, Pill, fill, if (selected) c.prominentRim else c.border, if (selected) c.prominentFx else Color.White, if (selected) PressConfig.HIGHLIGHT_K_PROMINENT else 1f)
            .pressable(press, role = Role.Checkbox, label = text) { onToggle(!selected) }
            .padding(horizontal = d.r(0.85f)),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(d.r(0.4f)),
    ) {
        if (selected) Icon(GuguIcon.Check, fg, d.r(0.85f), strokeWidth = 3f)
        Text(text, style = GuguTheme.type.caption, color = fg, weight = FontWeight.SemiBold, maxLines = 1)
        if (count != null) Text("$count", style = GuguTheme.type.caption, color = fg.copy(alpha = 0.7f), weight = FontWeight.SemiBold)
    }
}


@Composable
fun DropdownChip(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, open: Boolean = false) {
    val c = GuguTheme.colors
    val d = GuguTheme.dimens
    val press = rememberPressState(PressKind.Button)
    val rot by animateFloatAsState(if (open) 180f else 0f, tween(PressConfig.DUR_BASE), label = "chev")
    Row(
        modifier
            .height(d.ctlHSm)
            .flatControl(press, Pill, Brush.verticalGradient(listOf(c.fill1, c.fill1)), c.border)
            .pressable(press, label = text, onClick = onClick)
            .padding(start = d.r(0.7f), end = d.r(0.45f)),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(d.r(0.2f)),
    ) {
        Text(text, style = GuguTheme.type.caption, weight = FontWeight.SemiBold, maxLines = 1)
        Icon(GuguIcon.ChevronDown, c.text, d.r(1f), modifier = Modifier.graphicsLayer { rotationZ = rot })
    }
}

enum class BadgeTone { Neutral, Rating, Success, Warning, Danger, Brand }
enum class BadgeVariant { Glass, Soft, Solid }





@Composable
fun Badge(text: String, modifier: Modifier = Modifier, tone: BadgeTone = BadgeTone.Neutral, variant: BadgeVariant = BadgeVariant.Glass, small: Boolean = false, icon: GuguIcon? = null) {
    val c = GuguTheme.colors
    val d = GuguTheme.dimens
    val (bg, fg, rim) = when {
        tone == BadgeTone.Rating -> Triple(c.rating, c.ratingFg, Color.White.copy(alpha = 0.45f))
        variant == BadgeVariant.Glass -> {
            val wash = when (tone) {
                BadgeTone.Success -> Color(48, 209, 88).copy(alpha = 0.3f)
                BadgeTone.Warning -> Color(255, 159, 10).copy(alpha = 0.3f)
                BadgeTone.Danger -> Color(255, 69, 58).copy(alpha = 0.3f)
                else -> Color.Transparent
            }
            Triple(wash.overOrSelf(c.onArtBg), c.onArtFg, if (tone == BadgeTone.Brand) c.accentHi.copy(alpha = 0.7f) else c.onArtRim)
        }
        variant == BadgeVariant.Soft -> when (tone) {
            BadgeTone.Success -> Triple(c.successSoft, c.successOn, Color.Transparent)
            BadgeTone.Warning -> Triple(c.warningSoft, c.warningOn, Color.Transparent)
            BadgeTone.Danger -> Triple(c.dangerSoft, c.dangerOn, Color.Transparent)
            BadgeTone.Brand -> Triple(c.accentSoft, c.text, Color.Transparent)
            else -> Triple(c.fill1, c.text, Color.Transparent)
        }
        else -> when (tone) {
            BadgeTone.Success -> Triple(Color(0xFF1E7E34), Color.White, Color.Transparent)
            BadgeTone.Warning -> Triple(Color(0xFF9A4A00), Color.White, Color.Transparent)
            BadgeTone.Danger -> Triple(c.dangerFill, Color.White, Color.Transparent)
            BadgeTone.Brand -> Triple(c.accentSafe, c.onAccentSafe, Color.Transparent)
            else -> Triple(Color(0xFF4A4A52), Color.White, Color.Transparent)
        }
    }
    Row(
        modifier
            .height(d.r(if (small) 1.25f else 1.5f))
            .background(bg, Pill)
            .border(1.dp, rim, Pill)
            .padding(horizontal = d.r(if (small) 0.5f else 0.6f)),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(d.r(0.3f)),
    ) {
        if (icon != null) Icon(icon, fg, d.r(0.8f), filled = icon == GuguIcon.Star, strokeWidth = 1.6f)
        Text(text, style = GuguTheme.type.caption, color = fg, weight = FontWeight.SemiBold, size = remSp(if (small) 0.6875f else 0.8125f), maxLines = 1)
    }
}

private fun Color.overOrSelf(bottom: Color): Color = if (alpha == 0f) bottom else Color(
    red * alpha + bottom.red * (1 - alpha), green * alpha + bottom.green * (1 - alpha), blue * alpha + bottom.blue * (1 - alpha), bottom.alpha,
)


@Composable
fun OnArtPill(text: String, modifier: Modifier = Modifier, small: Boolean = false, icon: GuguIcon? = null, iconTint: Color? = null) {
    val c = GuguTheme.colors
    val d = GuguTheme.dimens
    Row(
        modifier
            .height(d.r(if (small) 1.15f else 1.35f))
            .background(c.onArtBg, Pill)
            .border(1.dp, c.onArtRim, Pill)
            .padding(horizontal = d.r(if (small) 0.4f else 0.5f)),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(d.r(0.25f)),
    ) {
        if (icon != null) Icon(icon, iconTint ?: c.onArtFg, d.r(0.8f), filled = icon == GuguIcon.Star, strokeWidth = 1.6f)
        Text(text, color = c.onArtFg, weight = FontWeight.Bold, size = remSp(if (small) 0.6875f else 0.75f), maxLines = 1, style = GuguTheme.type.label)
    }
}


@Composable
fun ProgressBar(value: Float, modifier: Modifier = Modifier, buffer: Float? = null, thin: Boolean = false) {
    val c = GuguTheme.colors
    val d = GuguTheme.dimens
    val fill = if (c.isDark) Brush.horizontalGradient(listOf(c.accentSafe, Color.White)) else Brush.horizontalGradient(listOf(c.accentSafe, c.accentSafe))
    Box(modifier.fillMaxWidth().height(d.r(if (thin) 0.25f else 0.375f)).clip(Pill).background(c.track)) {
        if (buffer != null) Box(Modifier.fillMaxHeight().fillMaxWidth(buffer.coerceIn(0f, 1f)).background(c.bufferFill))
        Box(Modifier.fillMaxHeight().fillMaxWidth(value.coerceIn(0f, 1f)).clip(Pill).background(fill))
    }
}
