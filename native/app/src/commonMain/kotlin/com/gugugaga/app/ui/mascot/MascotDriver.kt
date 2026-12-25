package com.gugugaga.app.ui.mascot

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import com.gugugaga.ds.theme.GuguTheme
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.max
import kotlin.random.Random
























val LocalMascotRandom = staticCompositionLocalOf<() -> Double> { { Random.nextDouble() } }





@Stable
class MascotPointerState internal constructor() {
    var x: Double by mutableStateOf(0.0)
        private set
    var y: Double by mutableStateOf(0.0)
        private set
    var type: MascotMath.PointerKind by mutableStateOf(MascotMath.PointerKind.Mouse)
        private set
    var down: Boolean by mutableStateOf(false)
        private set


    var epoch: Int by mutableStateOf(0)
        private set


    var downSeq: Int by mutableStateOf(0)
        private set
    var downX: Double = 0.0
        private set
    var downY: Double = 0.0
        private set


    var upSeq: Int = 0
        private set


    var present: Boolean = false
        private set


    var observers: Int = 0
        internal set


    private var stampedEpoch = Int.MIN_VALUE
    private var stampedUp = 0
    private var activityAt = Double.NEGATIVE_INFINITY
    private var releasedAt: Double? = null

    internal fun onMove(px: Double, py: Double, kind: MascotMath.PointerKind) {
        present = true
        x = px; y = py; type = kind

        if (kind == MascotMath.PointerKind.Touch) down = true
        epoch++
    }

    internal fun onDown(px: Double, py: Double, kind: MascotMath.PointerKind) {
        present = true
        x = px; y = py; type = kind
        down = true
        downX = px; downY = py
        downSeq++
        epoch++
    }

    internal fun onUp(px: Double, py: Double, kind: MascotMath.PointerKind) {
        present = true
        x = px; y = py; type = kind
        down = false
        upSeq++
        epoch++
    }


    internal fun onBlur() {
        present = false
        epoch++
    }


    internal fun stamp(t: Double) {
        if (epoch != stampedEpoch) {
            stampedEpoch = epoch
            activityAt = t
        }
        if (upSeq != stampedUp) {
            stampedUp = upSeq
            releasedAt = t
        }
        if (down) releasedAt = null
    }


    internal fun view(): MascotMath.PointerState? =
        if (present) MascotMath.PointerState(x, y, type, activityAt, down, releasedAt) else null
}


val LocalMascotPointer = staticCompositionLocalOf<MascotPointerState?> { null }

@Composable
fun rememberMascotPointerState(): MascotPointerState = remember { MascotPointerState() }







fun Modifier.installMascotPointerTracking(state: MascotPointerState): Modifier = composed {
    var origin by remember { mutableStateOf(Offset.Zero) }
    val windowInfo = LocalWindowInfo.current
    LaunchedEffect(windowInfo, state) {
        snapshotFlow { windowInfo.isWindowFocused }.collect { focused -> if (!focused) state.onBlur() }
    }
    this
        .onGloballyPositioned { origin = it.positionInWindow() }
        .pointerInput(state) {
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    if (state.observers <= 0) continue
                    val change = event.changes.firstOrNull() ?: continue
                    val kind = when (change.type) {
                        PointerType.Touch -> MascotMath.PointerKind.Touch
                        PointerType.Stylus, PointerType.Eraser -> MascotMath.PointerKind.Pen
                        else -> MascotMath.PointerKind.Mouse
                    }
                    val pos = change.position + origin
                    when (event.type) {
                        PointerEventType.Press -> state.onDown(pos.x.toDouble(), pos.y.toDouble(), kind)
                        PointerEventType.Release -> state.onUp(pos.x.toDouble(), pos.y.toDouble(), kind)

                        PointerEventType.Move, PointerEventType.Enter -> state.onMove(pos.x.toDouble(), pos.y.toDouble(), kind)
                        else -> {}
                    }
                }
            }
        }
}


@Stable
class MascotRuntime internal constructor() {
    var pose: MascotPose by mutableStateOf(MascotPose.REST)
        internal set
    var boundsInWindow: Rect by mutableStateOf(Rect.Zero)


    var frames: Int = 0
        internal set


    var blinks: Int = 0
        internal set


    var active: Boolean = false
        internal set
}






private suspend fun sleepUntil(waitMs: Long, changed: () -> Boolean) = coroutineScope {
    val wake = CompletableDeferred<Unit>()
    val timer = launch { delay(waitMs); wake.complete(Unit) }
    val watcher = launch { snapshotFlow { changed() }.first { it }; wake.complete(Unit) }
    try {
        wake.await()
    } finally {
        timer.cancel()
        watcher.cancel()
    }
}








fun Modifier.trackMascotBounds(runtime: MascotRuntime): Modifier = this.onGloballyPositioned {
    val at = it.positionInWindow()
    val s = it.size
    runtime.boundsInWindow = Rect(at.x, at.y, at.x + s.width, at.y + s.height)
}










@Composable
fun rememberMascotRuntime(interactive: Boolean = true, hands: Boolean = true): MascotRuntime {
    val pointer = LocalMascotPointer.current
    val random = LocalMascotRandom.current
    val reducedMotion = GuguTheme.current.motion.reducedMotion
    val windowInfo = LocalWindowInfo.current
    val density = LocalDensity.current.density
    val rig = remember { MascotRig() }
    val runtime = remember(rig) { MascotRuntime() }
    val active = interactive && !reducedMotion && pointer != null
    val handsNow by rememberUpdatedState(hands)
    runtime.active = active

    DisposableEffect(active, pointer) {
        val p = pointer?.takeIf { active }
        p?.let { it.observers++ }
        onDispose { p?.let { it.observers-- } }
    }

    LaunchedEffect(active, pointer) {
        if (!active || pointer == null) {

            rig.reset()
            runtime.pose = rig.pose
            return@LaunchedEffect
        }
        var nextBlinkAt = Double.NaN
        var lastFrameT = Double.NaN

        var seenEpoch = Int.MIN_VALUE
        var seenDown = pointer.downSeq


        fun visibleBounds(): Rect? {
            val b = runtime.boundsInWindow
            if (b.width <= 0f || b.height <= 0f) return null
            val win = windowInfo.containerSize
            if (win.width > 0 && win.height > 0 && !b.overlaps(Rect(0f, 0f, win.width.toFloat(), win.height.toFloat()))) return null
            return b
        }

        while (isActive) {

            if (!lastFrameT.isNaN() && pointer.epoch == seenEpoch) {
                val view = pointer.view()
                val expiry = if (MascotMath.gazeActive(view, lastFrameT)) MascotMath.gazeExpiry(view) else null
                val untilBlink = nextBlinkAt - lastFrameT
                val untilExpiry = if (expiry != null) expiry - lastFrameT else Double.POSITIVE_INFINITY
                val waitMs = minOf(untilBlink, untilExpiry).coerceIn(0.0, 60_000.0).toLong() + 1
                sleepUntil(waitMs) { pointer.epoch != seenEpoch }
            }


            var busy = true
            var prevT = Double.NaN
            while (busy && isActive) {
                withFrameNanos { nanos ->
                    val t = nanos / 1_000_000.0
                    val dt = if (prevT.isNaN()) 1.0 / 60 else (t - prevT) / 1000.0
                    prevT = t
                    lastFrameT = t


                    seenEpoch = pointer.epoch
                    pointer.stamp(t)
                    if (nextBlinkAt.isNaN()) nextBlinkAt = t + MascotMath.nextBlinkDelay(random)
                    runtime.frames++
                    val bounds = visibleBounds()
                    if (t >= nextBlinkAt) {
                        if (bounds != null) {
                            rig.blink(t)
                            runtime.blinks++
                        }
                        nextBlinkAt = t + MascotMath.nextBlinkDelay(random)
                    }
                    if (bounds == null) {
                        busy = false
                        return@withFrameNanos
                    }
                    val sizePx = max(bounds.width, bounds.height).toDouble()
                    val cx = bounds.left + bounds.width / 2f
                    val cy = bounds.top + bounds.height / 2f
                    val view = pointer.view()
                    val gazeOn = MascotMath.gazeActive(view, t)
                    val gaze = if (gazeOn) MascotMath.gazeFromOffset(pointer.x - cx, pointer.y - cy, sizePx) else Vec2.ZERO
                    val hover = gazeOn && pointer.type != MascotMath.PointerKind.Touch && bounds.contains(Offset(pointer.x.toFloat(), pointer.y.toFloat()))
                    if (pointer.downSeq != seenDown) {
                        seenDown = pointer.downSeq
                        if (bounds.contains(Offset(pointer.downX.toFloat(), pointer.downY.toFloat()))) rig.press(t)
                    }

                    busy = rig.update(MascotFrame(t, dt, sizePx / density, gaze, hover, motion = true, hands = handsNow))
                    runtime.pose = rig.pose
                }
            }
        }
    }
    return runtime
}
