package com.gugugaga.app.player

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch






interface SurfaceGestures {

    fun onTap(zone: TapZone)


    fun onDoubleTap(zone: TapZone)


    fun onClick()


    fun onDoubleClick()


    fun onSeekPreview(target: Double)
    fun onSeekCommit(target: Double)
    fun onSeekCancel()


    fun onAdjust(brightness: Boolean, value01: Double)
    fun onLongPressStart()
    fun onLongPressEnd()


    fun onLongPressMove(dxFraction: Double, dyFraction: Double) {}


    fun onPinch(ratio: Double) {}
    fun onPinchEnd(ratio: Double) {}


    fun read(): GestureStart


    fun onAnyTouch() {}
}

data class GestureStart(val positionMs: Double, val durationMs: Double, val volume: Double, val brightness: Double?)







fun Modifier.playerGestures(h: SurfaceGestures, touchGestures: Boolean): Modifier = pointerInput(touchGestures) {
    coroutineScope {
        var lastTap: Pair<Long, TapZone>? = null
        var tapJob: Job? = null
        var lastClickAt = -1L
        var clickJob: Job? = null
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = true)
            val touch = down.type == PointerType.Touch || down.type == PointerType.Stylus
            val w = size.width.toDouble()
            val hgt = size.height.toDouble()
            if (!touch || !touchGestures) {

                var up = false
                while (true) {
                    val ev = awaitPointerEvent()
                    val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                    if (!ch.pressed) {
                        up = !ch.isConsumed
                        break
                    }
                }
                if (!up) return@awaitEachGesture
                val t = down.uptimeMillis
                if (lastClickAt >= 0 && t - lastClickAt < DOUBLE_CLICK_MS) {
                    clickJob?.cancel()
                    clickJob = null
                    lastClickAt = -1
                    h.onDoubleClick()
                } else {
                    lastClickAt = t
                    clickJob?.cancel()
                    clickJob = launch {
                        delay(DOUBLE_CLICK_MS)
                        clickJob = null
                        lastClickAt = -1
                        h.onClick()
                    }
                }
                return@awaitEachGesture
            }
            h.onAnyTouch()
            val start = h.read()
            val left = down.position.x < w / 2
            var axis: DragAxis? = null
            var long = false
            var seekTarget: Double? = null


            var lastX = down.position.x.toDouble()
            var lastT = down.uptimeMillis
            val longJob = launch {
                delay(GestureMath.LONG_PRESS_MS)
                if (axis == null) {
                    long = true
                    h.onLongPressStart()
                }
            }
            var cancelled = false
            var upX = down.position.x.toDouble()
            var pinchFrom = 0.0
            var pinchRatio = 1.0
            while (true) {
                val ev = awaitPointerEvent()

                val pressed = ev.changes.filter { it.pressed }
                if (pinchFrom > 0.0 || (axis == null && !long && pressed.size >= 2)) {
                    if (pressed.size < 2) {
                        if (pressed.isEmpty()) break
                        continue
                    }
                    val d = (pressed[0].position - pressed[1].position).getDistance().toDouble()
                    if (pinchFrom <= 0.0) {
                        longJob.cancel()
                        pinchFrom = d.coerceAtLeast(1.0)
                    }
                    pinchRatio = d / pinchFrom
                    pressed.forEach { it.consume() }
                    h.onPinch(pinchRatio)
                    continue
                }
                val ch = ev.changes.firstOrNull { it.id == down.id }
                if (ch == null) {
                    cancelled = true
                    break
                }
                if (!ch.pressed) {
                    upX = ch.position.x.toDouble()
                    break
                }
                val dx = (ch.position.x - down.position.x).toDouble()
                val dy = (ch.position.y - down.position.y).toDouble()
                if (axis == null) {
                    if (long) {
                        ch.consume()
                        h.onLongPressMove(dx / w, dy / hgt)
                        continue
                    }
                    axis = GestureMath.classifyDrag(dx, dy)
                    if (axis == null) continue
                    longJob.cancel()
                }
                ch.consume()
                if (axis == DragAxis.Horizontal) {
                    val v = h.read()
                    val now = ch.uptimeMillis
                    val ddx = ch.position.x.toDouble() - lastX
                    val dt = (now - lastT).coerceAtLeast(1L)
                    val accel = GestureMath.seekAccel(kotlin.math.abs(ddx) / dt)
                    val span = GestureMath.seekSpanFor(v.durationMs)
                    val base = seekTarget ?: start.positionMs
                    val next = base + (ddx / w) * span * accel
                    seekTarget = if (v.durationMs > 0) next.coerceIn(0.0, v.durationMs) else maxOf(0.0, next)
                    lastX = ch.position.x.toDouble()
                    lastT = now
                    h.onSeekPreview(seekTarget!!)
                } else {
                    val useBrightness = left && start.brightness != null
                    val from = if (useBrightness) start.brightness!! else start.volume
                    h.onAdjust(useBrightness, GestureMath.adjustFor(from, dy, hgt))
                }
            }
            longJob.cancel()
            if (pinchFrom > 0.0) {
                h.onPinchEnd(pinchRatio)
                return@awaitEachGesture
            }
            if (long) {
                h.onLongPressEnd()
                return@awaitEachGesture
            }
            if (axis == DragAxis.Horizontal) {
                val target = seekTarget
                if (cancelled || target == null) h.onSeekCancel() else h.onSeekCommit(target)
                return@awaitEachGesture
            }
            if (axis == DragAxis.Vertical || cancelled) return@awaitEachGesture
            val zone = GestureMath.tapZone(upX, w)
            val now = down.uptimeMillis
            val prev = lastTap
            if (prev != null && now - prev.first < GestureMath.DOUBLE_TAP_MS && prev.second == zone) {
                tapJob?.cancel()
                tapJob = null
                lastTap = null
                h.onDoubleTap(zone)
                return@awaitEachGesture
            }
            lastTap = now to zone
            tapJob?.cancel()
            tapJob = launch {
                delay(GestureMath.DOUBLE_TAP_MS)
                tapJob = null
                lastTap = null
                h.onTap(zone)
            }
        }
    }
}


const val DOUBLE_CLICK_MS = 300L
