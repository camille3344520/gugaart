package com.gugaart.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.unit.dp
import com.gugaart.ui.presswork.IssueStage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch







@Stable
class EdgeBackState {

    val offset = Animatable(0f)


    var width = 1f
        internal set


    val fraction: Float get() = (offset.value / width).coerceIn(0f, 1f)


    val active: Boolean by androidx.compose.runtime.derivedStateOf { offset.value > 0f }

    companion object {

        val EDGE = 22.dp


        const val COMMIT_FRACTION = 1f / 3f


        const val FLING_DP_PER_S = 800f


        const val UNDER_PARALLAX = 0.3f


        const val UNDER_DIM = 0.45f

        const val SETTLE_MS = 220


        fun commits(offsetPx: Float, widthPx: Float, velocityPxPerS: Float, density: Float): Boolean =
            offsetPx >= widthPx * COMMIT_FRACTION || (offsetPx > 0f && velocityPxPerS >= FLING_DP_PER_S * density)






        fun releaseSpeed(trackedPxPerS: Float, dxPx: Float, elapsedMs: Long): Float =
            if (trackedPxPerS < 0f || elapsedMs <= 0L) trackedPxPerS else maxOf(trackedPxPerS, dxPx * 1000f / elapsedMs)


        fun underOffset(offsetPx: Float, widthPx: Float): Float = -UNDER_PARALLAX * (widthPx - offsetPx).coerceAtLeast(0f)
    }
}






fun Modifier.edgeBackGesture(state: EdgeBackState, enabled: Boolean, scope: CoroutineScope, turn: IssueStage? = null, onBack: () -> Unit): Modifier =
    if (!enabled) this else pointerInput(state, turn, onBack) {
        val edge = EdgeBackState.EDGE.toPx()
        val slop = viewConfiguration.touchSlop
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            state.width = size.width.toFloat().coerceAtLeast(1f)
            if (down.position.x > edge) return@awaitEachGesture
            val tracker = VelocityTracker()
            tracker.addPointerInputChange(down)
            fun speed(ch: PointerInputChange, dx: Float) = EdgeBackState.releaseSpeed(tracker.calculateVelocity().x, dx, ch.uptimeMillis - down.uptimeMillis)
            var dragging = false

            var closing = false
            try { while (true) {
                val ev = awaitPointerEvent(PointerEventPass.Initial)
                val ch = ev.changes.firstOrNull { it.id == down.id } ?: break

                tracker.addPointerInputChange(ch)
                val dx = ch.position.x - down.position.x
                val dy = ch.position.y - down.position.y
                if (!dragging) {
                    if (!ch.pressed) break

                    if (dx > slop && dx > kotlin.math.abs(dy)) {
                        dragging = true
                        closing = turn?.beginBack() == true
                    } else if (kotlin.math.abs(dy) > slop) break
                }
                if (dragging) {

                    val cancelled = !ch.pressed && ch.isConsumed
                    ch.consume()
                    val x = dx.coerceIn(0f, state.width)
                    if (closing) {
                        if (ch.pressed) {
                            turn!!.dragBack(x / state.width, androidx.compose.ui.geometry.Offset(x, dy))
                            continue
                        }
                        closing = false
                        turn!!.endBack(!cancelled && EdgeBackState.commits(x, state.width, speed(ch, dx), density), onBack)
                        break
                    }
                    if (!ch.pressed) {
                        val v = speed(ch, dx)
                        val go = !cancelled && EdgeBackState.commits(state.offset.value, state.width, v, density)
                        scope.launch {
                            if (go) {
                                state.offset.animateTo(state.width, tween(EdgeBackState.SETTLE_MS))

                                turn?.cutNext()
                                onBack()
                                state.offset.snapTo(0f)
                            } else {
                                state.offset.animateTo(0f, tween(EdgeBackState.SETTLE_MS))
                            }
                        }
                        break
                    }
                    scope.launch { state.offset.snapTo(x) }
                }
            } } finally {

                if (closing) turn?.endBack(false) {}
            }
        }
    }
