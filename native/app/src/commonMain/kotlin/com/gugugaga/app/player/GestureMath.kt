package com.gugugaga.app.player

import kotlin.math.abs

enum class TapZone(val id: String) { Left("left"), Center("center"), Right("right") }

enum class DragAxis(val id: String) { Horizontal("horizontal"), Vertical("vertical") }


object GestureMath {
    const val DOUBLE_TAP_MS = 280L
    const val LONG_PRESS_MS = 500L


    val HOLD_RATES = listOf(1.5, 2.0, 3.0)
    const val HOLD_BASE_INDEX = 1

    const val HOLD_STEP_FRACTION = 0.12

    const val HOLD_LOCK_FRACTION = 0.15

    const val PINCH_OUT = 1.15
    const val PINCH_IN = 0.87


    fun holdRateFor(dxFraction: Double): Double {
        val steps = kotlin.math.round(dxFraction / HOLD_STEP_FRACTION).toInt()
        return HOLD_RATES[(HOLD_BASE_INDEX + steps).coerceIn(0, HOLD_RATES.lastIndex)]
    }


    fun pinchFill(ratio: Double): Boolean? = when {
        ratio >= PINCH_OUT -> true
        ratio <= PINCH_IN -> false
        else -> null
    }


    const val SEEK_SPAN_FRACTION = 0.2
    const val SEEK_SPAN_MIN_MS = 90_000.0
    const val SEEK_SPAN_MAX_MS = 600_000.0

    const val SEEK_ACCEL_REF_PX_PER_MS = 1.5
    const val SEEK_ACCEL_MAX = 3.0


    fun tapZone(x: Double, width: Double): TapZone {
        if (width <= 0) return TapZone.Center
        val f = x / width
        return if (f < 1.0 / 3) TapZone.Left else if (f > 2.0 / 3) TapZone.Right else TapZone.Center
    }


    fun classifyDrag(dx: Double, dy: Double, threshold: Double = 12.0): DragAxis? {
        if (abs(dx) < threshold && abs(dy) < threshold) return null
        return if (abs(dx) >= abs(dy)) DragAxis.Horizontal else DragAxis.Vertical
    }


    fun seekTargetFor(startMs: Double, dx: Double, width: Double, durationMs: Double, spanMs: Double = 90_000.0): Double {
        if (width <= 0) return startMs
        val t = startMs + (dx / width) * spanMs
        return maxOf(0.0, if (durationMs > 0) minOf(t, durationMs) else t)
    }






    fun seekSpanFor(durationMs: Double): Double =
        if (durationMs <= 0) SEEK_SPAN_MIN_MS else (durationMs * SEEK_SPAN_FRACTION).coerceIn(SEEK_SPAN_MIN_MS, SEEK_SPAN_MAX_MS)






    fun seekAccel(velocityPxPerMs: Double): Double =
        (1.0 + abs(velocityPxPerMs) / SEEK_ACCEL_REF_PX_PER_MS).coerceIn(1.0, SEEK_ACCEL_MAX)


    fun adjustFor(start01: Double, dy: Double, height: Double): Double {
        if (height <= 0) return start01
        return (start01 - dy / height).coerceIn(0.0, 1.0)
    }
}
