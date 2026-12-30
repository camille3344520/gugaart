package com.gugaart.ui.tv

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.offset
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.gugaart.ui.components.progressLine
import com.gugaart.ui.theme.Guga
import com.gugaart.ui.wide.LocalOnTop
import com.gugaart.ui.wide.LocalUnderPlayer
import com.gugaart.ui.wide.LocalWideNav
import com.gugugaga.ds.focus.LocalBackDispatcher
import com.gugugaga.ds.focus.LocalFocusRegistry
import com.gugugaga.ds.focus.LocalFocusZone
import com.gugugaga.ds.focus.ZoneRestore
import com.gugugaga.ds.focus.focusKey
import com.gugugaga.ds.focus.focusZone
import com.gugugaga.ds.focus.fullFocusKey
import com.gugugaga.ds.focus.routeDefault
import com.gugugaga.ds.icons.GuguIcon
import com.gugugaga.ds.icons.Icon
import com.gugugaga.ds.physics.LocalMotionPrefs
import com.gugugaga.ds.physics.PressState
import com.gugugaga.ds.physics.keyPressable
import com.gugugaga.ds.physics.rememberPressState
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch






object TvFocusSpec {
    const val CARD_LIFT = 1.08f
    const val BUTTON_LIFT = 1.04f


    val FRAME = 4.dp


    val CORNER_ARM = 26.dp
    val CORNER_STROKE = 4.dp
    val CORNER_GAP = 15.dp


    val CORNER_ROOM = 20.dp


    val EDGE_FADE = 22.dp


    val CORNER_OPEN = 14.dp


    val CORNER_ARM_SMALL = 18.dp
    val CORNER_STROKE_SMALL = 3.dp
    val CORNER_GAP_SMALL = 10.dp
    const val LIFT_MS = 200


    val BUTTON_HEIGHT = 76.dp
    val BUTTON_PAD = 32.dp





    val BUTTON_GAP = 32.dp
    const val BUTTON_BORDER_ALPHA = 0.5f
    const val BUTTON_FILL_ALPHA = 0.5f
}


enum class TvFocusKind {

    Card,


    Block,


    OnPaper,


    OnGlass,


    Row,


    Chip,
}


fun Modifier.proofCorners(on: Boolean, color: Color, arm: Dp = TvFocusSpec.CORNER_ARM, stroke: Dp = TvFocusSpec.CORNER_STROKE, gap: Dp = TvFocusSpec.CORNER_GAP): Modifier =
    if (!on) this else drawWithContent {
        drawContent()
        val g = gap.toPx()
        val a = arm.toPx()
        val w = stroke.toPx()
        val l = -g + w / 2
        val t = -g + w / 2
        val r = size.width + g - w / 2
        val b = size.height + g - w / 2

        drawLine(color, Offset(l - w / 2, t), Offset(l - w / 2 + a, t), w); drawLine(color, Offset(l, t - w / 2), Offset(l, t - w / 2 + a), w)
        drawLine(color, Offset(r + w / 2, t), Offset(r + w / 2 - a, t), w); drawLine(color, Offset(r, t - w / 2), Offset(r, t - w / 2 + a), w)
        drawLine(color, Offset(l - w / 2, b), Offset(l - w / 2 + a, b), w); drawLine(color, Offset(l, b + w / 2), Offset(l, b + w / 2 - a), w)
        drawLine(color, Offset(r + w / 2, b), Offset(r + w / 2 - a, b), w); drawLine(color, Offset(r, b + w / 2), Offset(r, b + w / 2 - a), w)
    }




@Composable
fun TvScrollColumn(modifier: Modifier = Modifier, state: ScrollState = rememberScrollState(), content: @Composable ColumnScope.() -> Unit) =
    TvKeepInView(TvFocusSpec.CORNER_ROOM * 3) { Column(modifier.tvScroll(state), content = content) }







private fun Modifier.tvScroll(state: ScrollState): Modifier = this
    .layout { measurable, c ->
        val room = TvFocusSpec.CORNER_ROOM.roundToPx()
        val p = measurable.measure(c.offset(horizontal = room * 2, vertical = room * 2))
        layout((p.width - room * 2).coerceAtLeast(0), (p.height - room * 2).coerceAtLeast(0)) { p.place(-room, -room) }
    }
    .drawWithContent {
        val room = TvFocusSpec.CORNER_ROOM.toPx()
        val fade = TvFocusSpec.EDGE_FADE.toPx()
        val top = if (state.value > 0) room else null
        val bottom = if (state.value < state.maxValue) size.height - room else null
        clipRect(-size.width, top?.plus(fade) ?: 0f, size.width * 2, bottom?.minus(fade) ?: size.height) { this@drawWithContent.drawContent() }
        top?.let { fadedStrip(gone = it, whole = it + fade) }
        bottom?.let { fadedStrip(gone = it, whole = it - fade) }
    }
    .verticalScroll(state)
    .padding(TvFocusSpec.CORNER_ROOM)


private fun ContentDrawScope.fadedStrip(gone: Float, whole: Float) {
    val strip = Rect(-size.width, minOf(gone, whole), size.width * 2, maxOf(gone, whole))
    drawContext.canvas.saveLayer(strip, Paint())
    clipRect(strip.left, strip.top, strip.right, strip.bottom) { this@fadedStrip.drawContent() }
    drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black), gone, whole), strip.topLeft, strip.size, blendMode = BlendMode.DstIn)
    drawContext.canvas.restore()
}


fun Modifier.focusFrame(on: Boolean, color: Color, width: Dp = TvFocusSpec.FRAME): Modifier =
    if (!on) this else drawWithContent {
        drawContent()
        val w = width.toPx()
        drawRect(color, Offset(-w / 2, -w / 2), Size(size.width + w, size.height + w), style = Stroke(w))
    }


@Composable
fun Modifier.tvCardFrame(focused: Boolean): Modifier = focusFrame(focused, Guga.colors.ink).proofCorners(focused, Guga.colors.seal)


@Composable
fun Modifier.tvCardFrame(focused: () -> Boolean): Modifier {
    val ink = Guga.colors.ink
    val seal = Guga.colors.seal
    return drawWithCache {
        val fw = TvFocusSpec.FRAME.toPx()
        val stroke = Stroke(fw)
        val g = TvFocusSpec.CORNER_GAP.toPx()
        val a = TvFocusSpec.CORNER_ARM.toPx()
        val w = TvFocusSpec.CORNER_STROKE.toPx()
        val l = -g + w / 2
        val t = -g + w / 2
        val r = size.width + g - w / 2
        val b = size.height + g - w / 2
        val framePos = Offset(-fw / 2, -fw / 2)
        val frameSize = Size(size.width + fw, size.height + fw)
        onDrawWithContent {
            drawContent()
            if (!focused()) return@onDrawWithContent
            drawRect(ink, framePos, frameSize, style = stroke)
            drawLine(seal, Offset(l - w / 2, t), Offset(l - w / 2 + a, t), w); drawLine(seal, Offset(l, t - w / 2), Offset(l, t - w / 2 + a), w)
            drawLine(seal, Offset(r + w / 2, t), Offset(r + w / 2 - a, t), w); drawLine(seal, Offset(r, t - w / 2), Offset(r, t - w / 2 + a), w)
            drawLine(seal, Offset(l - w / 2, b), Offset(l - w / 2 + a, b), w); drawLine(seal, Offset(l, b + w / 2), Offset(l, b + w / 2 - a), w)
            drawLine(seal, Offset(r + w / 2, b), Offset(r + w / 2 - a, b), w); drawLine(seal, Offset(r, b + w / 2), Offset(r, b + w / 2 - a), w)
        }
    }
}










@Composable
fun TvFocusable(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    kind: TvFocusKind = TvFocusKind.Block,
    key: String? = null,
    default: Boolean = false,
    label: String? = null,
    enabled: Boolean = true,
    onLongClick: (() -> Unit)? = null,
    press: PressState = rememberPressState(),
    contentAlignment: Alignment = Alignment.TopStart,
    origin: TransformOrigin = TransformOrigin.Center,
    onFocus: (() -> Unit)? = null,

    frame: Boolean = true,

    leaf: Boolean = false,
    content: @Composable BoxScope.(focused: Boolean) -> Unit,
) {
    val colors = Guga.colors
    val focused = press.focused
    val sysReduced = LocalMotionPrefs.current.reducedMotion
    val tv = LocalWideNav.current.tv
    val live = com.gugaart.ui.wide.LocalFocusKeysLive.current


    val entry = default && live && com.gugaart.ui.wide.LocalOnTop.current
    val lift = when (kind) {
        TvFocusKind.Card -> TvFocusSpec.CARD_LIFT
        TvFocusKind.Block -> TvFocusSpec.BUTTON_LIFT
        else -> 1f
    }
    val skipLift = remember(focused) { focused && tv.skipNextLift.also { if (it) tv.skipNextLift = false } }
    val scaleAnim = if (lift == 1f) null else animateFloatAsState(if (focused) lift else 1f, tween(remember(focused, sysReduced) { if (sysReduced || skipLift || TvPerfGovernor.degraded) 0 else TvFocusSpec.LIFT_MS }), label = "tv-lift")
    val small = kind == TvFocusKind.Chip
    val corners = kind != TvFocusKind.OnGlass
    val clickNow by rememberUpdatedState(onClick)
    val longClick by rememberUpdatedState(onLongClick)
    val focusCb by rememberUpdatedState(onFocus)
    val hasMenu = onLongClick != null
    val scope = rememberCoroutineScope()
    val holdMs = LocalViewConfiguration.current.longPressTimeoutMillis
    val okState = remember { TvOkKeyState() }
    val registry = LocalFocusRegistry.current
    val zone = LocalFocusZone.current
    val noted = remember { arrayOfNulls<String>(1) }
    val lane = LocalTvLane.current


    DisposableEffect(focused, hasMenu, key) {
        val mine: (() -> Unit)? = if (hasMenu) ({ longClick?.invoke() }) else null
        val swapped = focused && key != null && noted[0].let { it != null && it != key }
        val handing = swapped && lane?.handing == true
        if (swapped && !handing) registry.onKeyFocused?.invoke(fullFocusKey(zone, key))
        noted[0] = key.takeIf { focused }
        if (focused) {
            tv.focusedPicture = null
            if (!handing) focusCb?.invoke()
            tv.focusedLongClick = mine
            TvPerfTiming.onFocusGained(key ?: label ?: "item")
        } else {
            okState.clear()
        }
        onDispose {
            if (focused && mine != null && tv.focusedLongClick === mine) tv.focusedLongClick = null
        }
    }


    val held: (() -> Unit)? = onLongClick?.let { lc -> { tv.okHold.longPressFired(press, swallowRemaining = true); lc() } }
    Box(
        modifier
            .zIndex(if (focused) 3f else 0f)
            .focusKey(if (live) key else null)
            .routeDefault(entry)
            .onPreviewKeyEvent { e ->
                if (!enabled || !isOkKey(e.key) || e.isCtrlPressed || e.isAltPressed || e.isMetaPressed) return@onPreviewKeyEvent false


                if (!press.focused && okState.key == null) return@onPreviewKeyEvent false

                if (longClick == null && okState.key == null) return@onPreviewKeyEvent false
                when (e.type) {
                    KeyEventType.KeyDown -> {
                        val lc = longClick
                        if (lc != null && (okState.key == e.key || e.isRepeatOrLongPress())) {
                            if (!okState.longFired) {
                                okState.holdJob?.cancel()
                                okState.holdJob = null
                                okState.longFired = true
                                okState.key = null
                                press.release()
                                tv.okHold.longPressFired(press, pressedKey = e.key, swallowRemaining = true)
                                lc()
                            }
                            true
                        } else if (okState.key == null) {
                            okState.key = e.key
                            okState.longFired = false
                            press.press(Offset.Zero)
                            if (lc != null) {
                                okState.holdJob?.cancel()
                                okState.holdJob = scope.launch {
                                    delay(holdMs)
                                    if (okState.key == e.key && !okState.longFired) {
                                        okState.longFired = true
                                        okState.key = null
                                        press.release()
                                        tv.okHold.longPressFired(press, pressedKey = e.key, swallowRemaining = true)
                                        longClick?.invoke()
                                    }
                                }
                            }
                            true
                        } else {
                            true
                        }
                    }
                    KeyEventType.KeyUp -> {
                        val mine = okState.key == e.key
                        val fired = okState.longFired
                        okState.clear()
                        press.release()
                        if (mine && !fired) {
                            tv.okHold.reset()
                            clickNow()
                        }
                        true
                    }
                    else -> false
                }
            }

            .keyPressable(press, enabled = enabled, label = label, onLongClick = held, leaf = leaf, onClick = onClick)
            .testTag("tv-focusable"),
        propagateMinConstraints = true,
    ) {
        val scaleMod = if (scaleAnim != null) {
            Modifier.graphicsLayer {
                val s = scaleAnim.value
                scaleX = s
                scaleY = s
                transformOrigin = origin
            }
        } else Modifier
        Box(
            scaleMod
                .proofCorners(
                    focused && corners && frame,
                    colors.seal,
                    if (small) TvFocusSpec.CORNER_ARM_SMALL else TvFocusSpec.CORNER_ARM,
                    if (small) TvFocusSpec.CORNER_STROKE_SMALL else TvFocusSpec.CORNER_STROKE,
                    if (small) TvFocusSpec.CORNER_GAP_SMALL else TvFocusSpec.CORNER_GAP,
                )
                .then(
                    when {
                        !focused || !frame -> Modifier
                        kind == TvFocusKind.Card -> Modifier.focusFrame(true, colors.ink)
                        kind == TvFocusKind.OnPaper -> Modifier.background(colors.onInk)
                        else -> Modifier.background(colors.ink)
                    },
                ),
            contentAlignment = contentAlignment,
        ) { content(focused) }
    }
}





@Composable
fun TvButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: GuguIcon? = null,
    trailing: String? = null,
    key: String? = null,
    default: Boolean = false,
    onLongClick: (() -> Unit)? = null,
    slot: (@Composable (focused: Boolean) -> Unit)? = null,
    progress: Float = 0f,
    padding: PaddingValues = PaddingValues(horizontal = TvFocusSpec.BUTTON_PAD),
    onFocus: (() -> Unit)? = null,
) {
    val colors = Guga.colors
    val press = rememberPressState()
    TvFocusable(
        onClick,
        modifier.then(if (progress > 0f) Modifier.progressLine(progress, colors.spot, colors.line, 5.dp, outside = true) else Modifier),
        TvFocusKind.Block, key, default, text, onLongClick = onLongClick, press = press, onFocus = onFocus,
    ) { focused ->
        val ink = if (focused) colors.onInk else colors.ink
        Row(
            Modifier
                .then(if (focused) Modifier else Modifier.background(colors.paper.copy(alpha = TvFocusSpec.BUTTON_FILL_ALPHA)).border(Guga.dimens.ruleStrong, colors.ink.copy(alpha = TvFocusSpec.BUTTON_BORDER_ALPHA)))
                .height(TvFocusSpec.BUTTON_HEIGHT)
                .padding(padding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (icon != null) Icon(icon, if (focused) colors.onInk else if (icon == GuguIcon.Play) colors.spot else colors.ink, 28.dp, filled = icon == GuguIcon.Play)
            BasicText(text, style = Guga.song(Guga.type.lead, FontWeight.Bold, ink, letterSpacing = 0.06.em), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (trailing != null) BasicText(trailing, style = Guga.note(23.sp, ink.copy(alpha = if (focused) 0.66f else 0.7f)), maxLines = 1)
            slot?.invoke(focused)
        }
    }
}








@Composable
fun TvBack(enabled: Boolean = true, onBack: () -> Unit) {
    val back = LocalBackDispatcher.current
    val cb by rememberUpdatedState(onBack)
    val on = enabled && com.gugaart.ui.idle.LocalPageShown.current
    DisposableEffect(back, on) {
        val off = if (on) back.push { cb(); true } else null
        onDispose { off?.invoke() }
    }
}








@Composable
fun TvMenuKey(enabled: Boolean = true, onMenu: () -> Boolean) {
    val tv = LocalWideNav.current.tv
    val cb by rememberUpdatedState(onMenu)
    val on = enabled && LocalOnTop.current && !LocalUnderPlayer.current
    DisposableEffect(tv, on) {
        val h: () -> Boolean = { cb() }
        if (on) tv.onMenu = h
        onDispose { if (tv.onMenu === h) tv.onMenu = null }
    }
}





internal fun Modifier.tvTrap(id: String, active: () -> Boolean): Modifier =
    focusZone(id, ZoneRestore.Nearest, trap = true, trapActive = { com.gugaart.ui.lock.AppLock.task == null && active() })


@Composable
fun TvModal(active: Boolean = true) {
    val tv = LocalWideNav.current.tv
    DisposableEffect(tv, active) {
        if (active) tv.modals++
        onDispose { if (active) tv.modals-- }
    }
}

private class TvOkKeyState {
    var key: Key? = null
    var longFired = false
    var holdJob: Job? = null
    fun clear() {
        key = null
        longFired = false
        holdJob?.cancel()
        holdJob = null
    }
}
