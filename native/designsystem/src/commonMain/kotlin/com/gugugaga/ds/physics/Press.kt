package com.gugugaga.ds.physics

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import com.gugugaga.ds.focus.FocusRegistry
import com.gugugaga.ds.focus.LocalFocusRegistry
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.tanh







@Stable
class PressState internal constructor(
    private val scope: CoroutineScope,
    val kind: PressKind,
    internal var prefs: MotionPrefs,
) {
    private val p = Animatable(0f, 0.001f)


    internal val pressInSpec = if (kind == PressKind.TabBar) {
        androidx.compose.animation.core.spring(PressConfig.TABBAR_DAMPING, PressConfig.TABBAR_STIFFNESS, 0.001f)
    } else {
        PressConfig.pressInSpring(0.001f)
    }


    internal val pressOutSpec = if (kind == PressKind.TabBar) {
        androidx.compose.animation.core.spring(PressConfig.TABBAR_DAMPING, PressConfig.TABBAR_STIFFNESS, 0.001f)
    } else {
        PressConfig.pressOutSpring(0.001f)
    }
    private val spotAnim = Animatable(Offset.Zero, Offset.VectorConverter, Offset.VisibilityThreshold)
    private val dragAnim = Animatable(Offset.Zero, Offset.VectorConverter, Offset.VisibilityThreshold)
    private var guard: Job? = null
    internal var start: Offset = Offset.Zero
        private set


    var pressed by mutableStateOf(false)
        private set






    internal var onClick: () -> Unit = {}


    internal var onLongClick: (() -> Unit)? = null


    var focused by mutableStateOf(false)
        internal set


    val focusRequester: FocusRequester = FocusRequester()


    internal var registry: FocusRegistry? = null


    internal var keyDownHere = false


    private var keyHold: Job? = null


    internal var keyLongFired = false


    val progress: Float get() = p.value


    val spot: Offset get() = spotAnim.value


    val dragOffset: Offset get() = dragAnim.value


    internal var onPressChange: ((pressed: Boolean, at: Offset) -> Unit)? = null

    fun press(at: Offset) {
        start = at
        pressed = true
        onPressChange?.invoke(true, at)
        scope.launch { p.animateTo(1f, pressInSpec) }
        scope.launch { spotAnim.snapTo(at) }
        scope.launch { dragAnim.snapTo(Offset.Zero) }
        guard?.cancel()
        guard = scope.launch { delay(PressConfig.GUARD_MS); release() }
    }

    fun move(to: Offset, follow: Boolean) {
        scope.launch { spotAnim.snapTo(to) }
        if (follow && !prefs.reducedMotion && !prefs.tv) scope.launch { dragAnim.snapTo(to - start) }
    }

    fun release() {
        guard?.cancel()
        if (!pressed && p.targetValue == 0f) return
        pressed = false
        onPressChange?.invoke(false, start)
        scope.launch { p.animateTo(0f, pressOutSpec) }
        scope.launch { spotAnim.animateTo(start, PressConfig.pressSpring(Offset.VisibilityThreshold)) }
        scope.launch { dragAnim.animateTo(Offset.Zero, PressConfig.pressSpring(Offset.VisibilityThreshold)) }
    }






    internal fun startKeyHold(timeoutMs: Long) {
        if (onLongClick == null) return
        keyLongFired = false
        keyHold?.cancel()
        keyHold = scope.launch {
            delay(timeoutMs)
            if (keyDownHere && !keyLongFired) {
                keyLongFired = true
                onLongClick?.invoke()
            }
        }
    }


    internal fun cancelKeyHold() {
        keyHold?.cancel()
        keyHold = null
    }







    internal fun armHold(timeoutMs: Long, fire: () -> Unit): Job = scope.launch {
        delay(timeoutMs)
        fire()
    }


    fun growth(size: Size, density: Float): PressGrowth {
        if (prefs.tv || prefs.reducedMotion) return PressGrowth(0f, 0f, kind)
        return pressGrowth(size.width / density, size.height / density, kind)
    }






    val grows: Boolean get() = !prefs.tv && !prefs.reducedMotion


    fun scaleFor(widthPx: Float, heightPx: Float, density: Float, progress: Float = p.value): Float {
        if (prefs.tv || prefs.reducedMotion) return 1f
        val d = density.coerceAtLeast(0.01f)
        val g = pressGrowth(widthPx / d, heightPx / d, kind)
        return 1f + max(g.gx, g.gy) * progress
    }


    fun scaleFor(heightPx: Float, density: Float): Float = scaleFor(heightPx, heightPx, density, p.value)


    fun applyTo(scope: GraphicsLayerScope, size: Size) = with(scope) {
        val g = growth(size, density)
        val pv = p.value
        var sx = 1f + g.gx * pv
        var sy = 1f + g.gy * pv
        val d = dragAnim.value
        if (d != Offset.Zero && !prefs.tv && !prefs.reducedMotion) {
            val w = max(1f, size.width)
            val h = max(1f, size.height)
            val m = min(w, h)
            translationX = m * tanh(PressConfig.DRAG_SLOPE * d.x / m)
            translationY = m * tanh(PressConfig.DRAG_SLOPE * d.y / m)
            val maxDragScale = min(PressConfig.DRAG_STRETCH_DP * density / h, PressConfig.DRAG_STRETCH_CAP)
            val a = atan2(d.y, d.x)
            val maxDim = max(w, h)
            sx += maxDragScale * abs(cos(a) * d.x / maxDim) * min(w / h, 1f)
            sy += maxDragScale * abs(sin(a) * d.y / maxDim) * min(h / w, 1f)
        } else {
            translationX = 0f
            translationY = 0f
        }
        scaleX = sx
        scaleY = sy
    }
}

@Composable
fun rememberPressState(kind: PressKind = PressKind.Auto): PressState {
    val scope = rememberCoroutineScope()
    val prefs = LocalMotionPrefs.current
    val registry = LocalFocusRegistry.current
    return remember(scope, kind) { PressState(scope, kind, prefs) }.also { it.prefs = prefs; it.registry = registry }
}


















fun Modifier.pressable(
    state: PressState,
    enabled: Boolean = true,
    role: Role? = Role.Button,
    label: String? = null,
    focusable: Boolean = true,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit = {},
): Modifier = this
    .also {
        state.onClick = onClick
        state.onLongClick = onLongClick
    }
    .semantics {
        if (role != null) this.role = role
        if (label != null) contentDescription = label
        if (!enabled) disabled()
        onClick { if (enabled) onClick(); enabled }
        if (onLongClick != null) {
            onLongClick { if (enabled) onLongClick(); enabled }
        }
    }
    .focusRequester(state.focusRequester)
    .onFocusChanged {
        state.focused = it.isFocused
        if (it.isFocused) {
            state.registry?.lastFocusedPress = state
        } else {

            state.keyDownHere = false
            state.cancelKeyHold()
        }
    }
    .composed {

        val holdMs = LocalViewConfiguration.current.longPressTimeoutMillis
        Modifier.onKeyEvent { e ->
            if (!enabled) return@onKeyEvent false
            val activate = e.key == Key.Enter || e.key == Key.Spacebar || e.key == Key.NumPadEnter || e.key == Key.DirectionCenter
            if (!activate) return@onKeyEvent false
            when (e.type) {
                KeyEventType.KeyDown -> {
                    if (!state.pressed) state.press(state.start)


                    if (!state.keyDownHere) {
                        state.keyDownHere = true
                        state.startKeyHold(holdMs)
                    }
                    true
                }
                KeyEventType.KeyUp -> {


                    val mine = state.keyDownHere
                    state.keyDownHere = false
                    state.cancelKeyHold()
                    state.release()
                    val long = state.keyLongFired
                    state.keyLongFired = false
                    if (mine && !long) state.onClick()
                    true
                }
                else -> false
            }
        }
    }
    .then(if (focusable && enabled) Modifier.focusable() else Modifier)
    .composed {
        val rightClickIsLongClick = LocalSecondaryClickIsLongClick.current
        Modifier.pointerInput(state, enabled, rightClickIsLongClick) {
        if (!enabled) return@pointerInput
        awaitEachGesture {




            val down = if (!rightClickIsLongClick) awaitFirstDown(requireUnconsumed = true) else {
                var ev: PointerEvent
                do { ev = awaitPointerEvent() } while (!ev.changes.all { it.changedToDown() })
                ev.changes[0]
            }
            val nonPrimaryMouse = rightClickIsLongClick && down.type == PointerType.Mouse && !currentEvent.buttons.isPrimaryPressed
            if (nonPrimaryMouse && !(currentEvent.buttons.isSecondaryPressed && state.onLongClick != null)) return@awaitEachGesture



            if (nonPrimaryMouse) {
                down.consume()
                while (true) {
                    val ev = awaitPointerEvent()
                    val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                    if (ch.changedToUpIgnoreConsumed()) {
                        if (ch.position.x >= 0f && ch.position.y >= 0f && ch.position.x <= size.width.toFloat() && ch.position.y <= size.height.toFloat()) {
                            ch.consume()
                            state.onLongClick?.invoke()
                        }
                        break
                    }
                }
                return@awaitEachGesture
            }
            val touch = down.type == PointerType.Touch
            val slop = PressConfig.TOUCH_SLOP_DP.dp.toPx()
            state.press(down.position)
            var clicked = false



            var longFired = false
            val hold = if (state.onLongClick != null) {
                state.armHold(viewConfiguration.longPressTimeoutMillis) {
                    if (!longFired) {
                        longFired = true
                        state.onLongClick?.invoke()
                    }
                }
            } else {
                null
            }
            fun inside(p: Offset) = p.x >= 0f && p.y >= 0f && p.x <= size.width.toFloat() && p.y <= size.height.toFloat()
            try {
                while (true) {
                    val ev = awaitPointerEvent()
                    val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                    if (ch.changedToUpIgnoreConsumed()) {
                        val p = ch.position
                        clicked = !longFired && !ch.isConsumed && inside(p)
                        if (clicked) ch.consume()
                        break
                    }
                    if (ch.isConsumed) break
                    val d = ch.position - down.position
                    if (touch && d.getDistance() > slop) break
                    if (!touch && !inside(ch.position)) {


                        hold?.cancel()
                        continue
                    }
                    state.move(ch.position, follow = !touch)
                }
            } finally {
                hold?.cancel()
            }
            state.release()
            if (clicked && !longFired) state.onClick()
        }
        }
    }





val LocalSecondaryClickIsLongClick = staticCompositionLocalOf { false }


fun Modifier.pressGraphics(state: PressState): Modifier = graphicsLayer { state.applyTo(this, size) }






fun Modifier.pressHighlight(state: PressState, shape: Shape = RectangleShape, tint: Color = Color.White, k: Float = 1f): Modifier =
    drawWithContent {
        drawContent()
        drawPressHighlight(state, shape, tint, k)
    }

internal fun ContentDrawScope.drawPressHighlight(state: PressState, shape: Shape, tint: Color, k: Float) {
    val p = state.progress
    if (p <= 0.001f || state.prefs.lowPerf) return
    val blend = if (tint == Color.White) BlendMode.Plus else BlendMode.SrcOver
    val outline = shape.createOutline(size, layoutDirection, this)
    val path = Path().apply { addOutline(outline) }
    clipPath(path) {
        if (state.prefs.reducedMotion) {
            drawRect(tint.copy(alpha = (PressConfig.HIGHLIGHT_REDUCED * p).coerceIn(0f, 1f)), blendMode = blend)
            return@clipPath
        }
        drawRect(tint.copy(alpha = (PressConfig.HIGHLIGHT_BASE * k * p).coerceIn(0f, 1f)), blendMode = blend)
        val r = size.minDimension * PressConfig.HIGHLIGHT_RADIUS
        val a = (PressConfig.HIGHLIGHT_SPOT * k * p).coerceIn(0f, 1f)
        val c = Offset(state.spot.x.coerceIn(0f, size.width), state.spot.y.coerceIn(0f, size.height))

        val stops = Array(9) { i ->
            val t = i / 8f
            val at = PressConfig.HIGHLIGHT_INNER_STOP + (1f - PressConfig.HIGHLIGHT_INNER_STOP) * t
            val s = 1f - t
            at to tint.copy(alpha = a * s * s * (3f - 2f * s))
        }
        drawRect(
            Brush.radialGradient(0f to tint.copy(alpha = a), *stops, center = c, radius = r),
            blendMode = blend,
        )
    }
}


@Stable
class InputModeState {
    var keyboard by mutableStateOf(false)
}

val LocalInputMode = staticCompositionLocalOf { InputModeState() }


data class FocusRingColors(val inner: Color, val outer: Color, val glow: Color)

val LocalFocusRingColors = staticCompositionLocalOf {
    FocusRingColors(inner = Color(0x570A0A10), outer = Color(0xFFC3BBAC), glow = Color(0x8CC3BBAC))
}





fun Modifier.focusRing(state: PressState, shape: Shape, lift: Float = 1f): Modifier = composed {
    val prefs = LocalMotionPrefs.current
    val mode = LocalInputMode.current
    val colors = LocalFocusRingColors.current
    val show = state.focused && (prefs.tv || mode.keyboard)
    val target = if (show && prefs.tv && !prefs.reducedMotion) 1f + (PressConfig.FOCUS_SCALE_TV - 1f) * lift else 1f
    val s by animateFloatAsState(target, tween(PressConfig.FOCUS_MS, easing = PressConfig.EaseSpring), label = "focusLift")
    val ringA by animateFloatAsState(if (show) 1f else 0f, tween(PressConfig.FOCUS_MS, easing = PressConfig.EaseSpring), label = "focusRing")
    this
        .graphicsLayer { scaleX = s; scaleY = s }
        .drawWithContent {
            drawContent()
            if (ringA <= 0.01f) return@drawWithContent
            val w = (if (prefs.tv) PressConfig.FOCUS_RING_TV_DP else PressConfig.FOCUS_RING_DP).dp.toPx()
            val glow = (if (prefs.tv) PressConfig.FOCUS_GLOW_TV_DP else PressConfig.FOCUS_GLOW_DP).dp.toPx()
            fun ring(grow: Float, width: Float, color: Color) {
                val sz = Size(size.width + 2 * grow, size.height + 2 * grow)
                val o: Outline = shape.createOutline(sz, layoutDirection, this)
                translate(-grow, -grow) { drawOutline(o, color.copy(alpha = color.alpha * ringA), style = Stroke(width)) }
            }

            val steps = 6
            for (i in steps downTo 1) {
                val t = i / steps.toFloat()
                ring(w * 1.5f + glow * 0.5f * t, glow * 0.5f / steps * 2f, colors.glow.copy(alpha = colors.glow.alpha * (1f - t) * 0.6f))
            }
            ring(w * 1.5f, w, colors.outer)
            ring(w * 0.5f, w, colors.inner)
        }
}








fun Modifier.focusInset(state: PressState, shape: Shape, fill: Color): Modifier = composed {
    val prefs = LocalMotionPrefs.current
    val mode = LocalInputMode.current
    val colors = LocalFocusRingColors.current
    val show = state.focused && (prefs.tv || mode.keyboard)
    val a by animateFloatAsState(if (show) 1f else 0f, tween(PressConfig.FOCUS_MS, easing = PressConfig.EaseSpring), label = "focusInset")
    this.drawWithContent {
        if (a > 0.01f) {
            val o = shape.createOutline(size, layoutDirection, this)
            drawOutline(o, fill.copy(alpha = fill.alpha * a))
        }
        drawContent()
        if (a <= 0.01f) return@drawWithContent
        val w = (if (prefs.tv) PressConfig.FOCUS_RING_TV_DP else PressConfig.FOCUS_RING_DP).dp.toPx()
        val inner = Size((size.width - w).coerceAtLeast(0f), (size.height - w).coerceAtLeast(0f))
        val o = shape.createOutline(inner, layoutDirection, this)
        translate(w / 2f, w / 2f) { drawOutline(o, colors.outer.copy(alpha = colors.outer.alpha * a), style = Stroke(w)) }
    }
}

private inline fun androidx.compose.ui.graphics.drawscope.DrawScope.translate(x: Float, y: Float, block: androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit) {
    drawContext.transform.translate(x, y)
    try { block() } finally { drawContext.transform.translate(-x, -y) }
}
