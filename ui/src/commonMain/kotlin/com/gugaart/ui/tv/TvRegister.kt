package com.gugaart.ui.tv

import androidx.compose.animation.core.AnimationVector4D
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.TargetBasedAnimation
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import com.gugaart.ui.theme.Guga
import com.gugugaga.ds.physics.LocalMotionPrefs
import com.gugugaga.ds.physics.PressState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.max














@Stable
class TvLane internal constructor() {
    internal var port: LayoutCoordinates? = null
    internal var start = 0f


    internal var handing = false
}


val LocalTvLane = staticCompositionLocalOf<TvLane?> { null }

@Stable
class TvRegister internal constructor(private val scope: CoroutineScope) {
    private var host: LayoutCoordinates? = null
    private var picture: LayoutCoordinates? by mutableStateOf(null)


    private val moved = mutableIntStateOf(0)


    private var slip by mutableStateOf(Rect.Zero)
    private var speed = AnimationVector4D(0f, 0f, 0f, 0f)


    private var lock by mutableFloatStateOf(1f)
    private var lane: TvLane? = null
    private var job: Job? = null


    private var drawn: Rect? = null
    internal var still = false


    internal var roofed = false

    internal fun hostAt(c: LayoutCoordinates) {
        host = c
        moved.intValue++
    }


    internal fun nudge(c: LayoutCoordinates, lane: TvLane?) {
        if (picture === c) moved.intValue++ else take(c, lane)
    }

    private fun rectOf(c: LayoutCoordinates?): Rect? {
        val h = host?.takeIf { it.isAttached } ?: return null
        val p = c?.takeIf { it.isAttached } ?: return null
        val r = h.localBoundingBoxOf(p, clipBounds = false)
        val l = lane ?: return r
        val port = l.port?.takeIf { it.isAttached } ?: return r
        val x = h.localPositionOf(port, Offset(l.start, 0f)).x
        return Rect(x, r.top, x + r.width, r.bottom)
    }





    internal fun take(c: LayoutCoordinates, lane: TvLane?) {
        val from = drawn
        picture = c
        this.lane = lane
        val to = rectOf(c)
        job?.cancel()
        if (still || TvPerfGovernor.degraded || from == null || to == null) {
            slip = Rect.Zero
            speed = AnimationVector4D(0f, 0f, 0f, 0f)
            if (still || TvPerfGovernor.degraded) {
                lock = 1f
                return
            }
        } else slip = Rect(from.left - to.left, from.top - to.top, from.right - to.right, from.bottom - to.bottom)
        val run = TargetBasedAnimation(spring<Rect>(dampingRatio = 1f, stiffness = STIFFNESS), Rect.VectorConverter, slip, Rect.Zero, speed)
        lock = 0f
        job = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            var start = Long.MIN_VALUE
            do {
                val done = withFrameNanos { now ->
                    if (start == Long.MIN_VALUE) start = now - FRAME_NS
                    val t = now - start
                    val there = run.isFinishedFromNanos(t)
                    slip = if (there) Rect.Zero else run.getValueFromNanos(t)
                    speed = if (there) AnimationVector4D(0f, 0f, 0f, 0f) else run.getVelocityVectorFromNanos(t)
                    lock = FastOutSlowInEasing.transform((t / 1_000_000f / LOCK_MS).coerceIn(0f, 1f))
                    there && lock >= 1f
                }
            } while (!done)
        }
    }

    internal fun drop(c: LayoutCoordinates?) {
        if (picture === c) picture = null
    }

    internal fun DrawScope.draw(ink: Color, seal: Color) {
        moved.intValue
        val on = rectOf(picture)
        if (on == null) {
            drawn = null
            return
        }
        val s = slip

        val over = if (roofed) (TvFocusSpec.CORNER_GAP.toPx() - on.top - s.top).coerceAtLeast(0f) else 0f
        val r = Rect(on.left + s.left, on.top + s.top + over, on.right + s.right, on.bottom + s.bottom + over)
        drawn = r
        tvGate(r, ink, seal, 1f - lock, roof = if (roofed) 0f else Float.NEGATIVE_INFINITY)
    }


    val frame: Rect? get() = drawn


    val travelling: Boolean get() = slip.let { max(max(abs(it.left), abs(it.top)), max(abs(it.right), abs(it.bottom))) } > 0.5f

    companion object {

        const val STIFFNESS = 1500f
        const val LOCK_MS = 260
        private const val FRAME_NS = 16_666_667L
    }
}





internal fun DrawScope.tvGate(r: Rect, ink: Color, seal: Color, open: Float, frame: Float = 0f, roof: Float = Float.NEGATIVE_INFINITY) {
    val fw = TvFocusSpec.FRAME.toPx()
    drawRect(ink, Offset(r.left - fw / 2, r.top - fw / 2), Size(r.width + fw, r.height + fw), alpha = 1f - frame * open, style = Stroke(fw))
    val w = TvFocusSpec.CORNER_STROKE.toPx()
    val arm = TvFocusSpec.CORNER_ARM.toPx()
    val gap = TvFocusSpec.CORNER_GAP.toPx() + TvFocusSpec.CORNER_OPEN.toPx() * open
    for (right in 0..1) for (low in 0..1) {
        val x = if (right == 1) r.right + gap - w / 2 else r.left - gap + w / 2
        val y = if (low == 1) r.bottom + gap - w / 2 else (r.top - gap).coerceAtLeast(roof) + w / 2
        val dx = if (right == 1) -1f else 1f
        val dy = if (low == 1) -1f else 1f
        drawLine(seal, Offset(x - dx * w / 2, y), Offset(x - dx * w / 2 + dx * arm, y), w)
        drawLine(seal, Offset(x, y - dy * w / 2), Offset(x, y - dy * w / 2 + dy * arm), w)
    }
}


val LocalTvRegister = staticCompositionLocalOf<TvRegister?> { null }


@Composable
fun TvRegisterHost(modifier: Modifier = Modifier, roofed: Boolean = false, content: @Composable BoxScope.() -> Unit) {
    val scope = rememberCoroutineScope()
    val reg = remember(scope) { TvRegister(scope) }
    reg.still = LocalMotionPrefs.current.reducedMotion
    reg.roofed = roofed
    val ink = Guga.colors.ink
    val seal = Guga.colors.seal
    CompositionLocalProvider(LocalTvRegister provides reg) {
        Box(modifier.onGloballyPositioned(reg::hostAt)) {
            content()
            Spacer(Modifier.matchParentSize().testTag("tv-register").drawBehind { with(reg) { draw(ink, seal) } })
        }
    }
}


@Composable
internal fun TvRegisterMark(press: PressState, picture: () -> LayoutCoordinates?) {
    val reg = LocalTvRegister.current ?: return
    val lane = LocalTvLane.current
    val on = press.focused
    DisposableEffect(reg, on) {
        val c = if (on) picture() else null
        if (c != null) reg.take(c, lane)
        onDispose { if (c != null) reg.drop(c) }
    }
}
