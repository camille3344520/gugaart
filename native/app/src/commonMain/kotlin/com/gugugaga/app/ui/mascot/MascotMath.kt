package com.gugugaga.app.ui.mascot

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt













data class Vec2(val x: Double, val y: Double) {
    companion object {
        val ZERO = Vec2(0.0, 0.0)
    }
}

fun clampD(v: Double, lo: Double, hi: Double): Double = if (v < lo) lo else if (v > hi) hi else v

object MascotMath {


    const val GAZE_REACH = 1.25





    fun gazeFromOffset(dx: Double, dy: Double, size: Double, reach: Double = GAZE_REACH): Vec2 {
        val d = hypot(dx, dy)
        if (!(d > 0) || !(size > 0)) return Vec2.ZERO
        val m = 1 - exp(-d / (size * reach))
        return Vec2((dx / d) * m, (dy / d) * m)
    }


    val IRIS_TRAVEL = Vec2(13.0, 8.0)


    const val PUPIL_DEPTH = 1.14
    const val HIGHLIGHT_DEPTH = 0.32


    val PENGUIN_TRAVEL = Vec2(5.5, 4.5)


    val CROSS = Vec2(7.0, 2.5)


    fun motionScale(sizePx: Double): Double = clampD(0.9 + ((sizePx - 44) / (128 - 44)) * 0.45, 0.9, 1.35)

    data class EyeOffsets(val iris: Vec2, val pupil: Vec2, val highlight: Vec2)


    fun eyeOffsets(gaze: Vec2, cross: Double, side: Int, scale: Double): EyeOffsets {
        val ex = clampD(gaze.x * IRIS_TRAVEL.x + side * cross * CROSS.x, -IRIS_TRAVEL.x * 1.35, IRIS_TRAVEL.x * 1.35) * scale
        val ey = clampD(gaze.y * IRIS_TRAVEL.y + cross * CROSS.y, -IRIS_TRAVEL.y * 1.35, IRIS_TRAVEL.y * 1.35) * scale
        return EyeOffsets(
            iris = Vec2(ex, ey),
            pupil = Vec2(ex * PUPIL_DEPTH, ey * PUPIL_DEPTH),
            highlight = Vec2(ex * HIGHLIGHT_DEPTH, ey * HIGHLIGHT_DEPTH),
        )
    }

    fun penguinOffset(gaze: Vec2, scale: Double): Vec2 = Vec2(gaze.x * PENGUIN_TRAVEL.x * scale, gaze.y * PENGUIN_TRAVEL.y * scale)



    const val HAND_UP = 14.0
    const val HAND_DOWN = 8.0


    const val HAND_SIDE = 3.0

    data class HandTargets(val l: Double, val r: Double)





    fun handTargets(gaze: Vec2, scale: Double): HandTargets {
        val up = -gaze.y
        val lift = (if (up >= 0) up * HAND_UP else up * HAND_DOWN) * scale
        val side = gaze.x * HAND_SIDE * scale
        return HandTargets(lift - side + 0.0, -(lift + side) + 0.0)
    }





    val HAND_SPRING = SpringSpec(stiffness = 280.0, damping = 0.55)


    val EYE_SPRING = SpringSpec(stiffness = 420.0, damping = 0.8)


    val CROSS_SPRING = SpringSpec(stiffness = 220.0, damping = 0.75)


    const val FLAP_VELOCITY = 440.0

    private const val MAX_SUBSTEP = 1.0 / 240






    fun stepSpring(s: SpringState, target: Double, spec: SpringSpec, dtSeconds: Double) {
        val d = clampD(dtSeconds, 0.0, 0.05)
        if (d == 0.0) return
        val z = spec.damping
        val w0 = sqrt(spec.stiffness)
        if (z < 1) {
            val a = s.x - target
            val wd = w0 * sqrt(1 - z * z)
            val b = (s.v + z * w0 * a) / wd
            val e = exp(-z * w0 * d)
            val c = cos(wd * d)
            val sn = sin(wd * d)
            s.x = target + e * (a * c + b * sn)
            s.v = e * ((-z * w0 * a + wd * b) * c + (-z * w0 * b - wd * a) * sn)
            return
        }
        val c = 2 * z * w0
        val n = max(1, kotlin.math.ceil(d / MAX_SUBSTEP).toInt())
        val h = d / n
        repeat(n) {
            s.v += (-spec.stiffness * (s.x - target) - c * s.v) * h
            s.x += s.v * h
        }
    }

    fun springSettled(s: SpringState, target: Double, eps: Double = 0.012, veps: Double = 0.06): Boolean =
        abs(s.x - target) < eps && abs(s.v) < veps


    enum class PointerKind { Mouse, Pen, Touch }

    data class PointerState(val x: Double, val y: Double, val type: PointerKind, val t: Double, val down: Boolean, val releasedAt: Double?)


    const val IDLE_RETURN_MS = 3000.0


    const val TOUCH_HOLD_MS = 600.0


    fun gazeActive(p: PointerState?, now: Double): Boolean {
        if (p == null) return false
        if (p.type == PointerKind.Touch) {
            if (p.down) return true
            return p.releasedAt != null && now - p.releasedAt <= TOUCH_HOLD_MS
        }
        return now - p.t <= IDLE_RETURN_MS
    }


    fun gazeExpiry(p: PointerState?): Double? {
        if (p == null) return null
        if (p.type == PointerKind.Touch) return if (p.down) null else (p.releasedAt?.plus(TOUCH_HOLD_MS))
        return p.t + IDLE_RETURN_MS
    }


    const val BLINK_MS = 135.0

    private fun smooth(t: Double): Double {
        val c = clampD(t, 0.0, 1.0)
        return c * c * (3 - 2 * c)
    }


    fun blinkOpacity(elapsed: Double): Double {
        if (elapsed <= 0 || elapsed >= BLINK_MS) return 0.0
        if (elapsed < 50) return smooth(elapsed / 50)
        if (elapsed < 65) return 1.0
        return 1 - smooth((elapsed - 65) / 70)
    }

    const val SURPRISE_MS = 700.0


    fun surpriseOpacity(elapsed: Double): Double {
        if (elapsed <= 0 || elapsed >= SURPRISE_MS) return 0.0
        if (elapsed < 70) return smooth(elapsed / 70)
        if (elapsed > SURPRISE_MS - 220) return 1 - smooth((elapsed - (SURPRISE_MS - 220)) / 220)
        return 1.0
    }

    val BLINK_EVERY_MS_MIN = 3000.0
    val BLINK_EVERY_MS_MAX = 6000.0

    fun nextBlinkDelay(random: () -> Double = { kotlin.random.Random.nextDouble() }, min: Double = BLINK_EVERY_MS_MIN, max: Double = BLINK_EVERY_MS_MAX): Double =
        min + clampD(random(), 0.0, 1.0) * (max - min)
}


data class SpringSpec(val stiffness: Double, val damping: Double)



data class SpringState(var x: Double = 0.0, var v: Double = 0.0)
