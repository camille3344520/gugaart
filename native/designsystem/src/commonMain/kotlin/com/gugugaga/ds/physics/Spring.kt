package com.gugugaga.ds.physics

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.round
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.sqrt








data class SpringSpec(

    val stiffness: Double,

    val damping: Double,
    val mass: Double = 1.0,
)

object Springs {

    val CRITICAL = SpringSpec(300.0, 1.0)


    val BOUNCE = SpringSpec(360.0, 0.42)

    private const val DT = 0.004


    fun position(spec: SpringSpec, from: Double, to: Double, t: Double, v0: Double = 0.0): Double {
        val w0 = sqrt(spec.stiffness / spec.mass)
        val z = spec.damping
        val x0 = from - to
        if (t <= 0.0) return from
        if (z < 1.0) {
            val wd = w0 * sqrt(1 - z * z)
            val a = x0
            val b = (v0 + z * w0 * x0) / wd
            return to + exp(-z * w0 * t) * (a * cos(wd * t) + b * sin(wd * t))
        }
        if (z == 1.0) return to + exp(-w0 * t) * (x0 + (v0 + w0 * x0) * t)
        val s = sqrt(z * z - 1)
        val r1 = -w0 * (z - s)
        val r2 = -w0 * (z + s)
        val c2 = (v0 - r1 * x0) / (r2 - r1)
        val c1 = x0 - c2
        return to + c1 * exp(r1 * t) + c2 * exp(r2 * t)
    }


    fun settleTime(spec: SpringSpec, from: Double, to: Double, v0: Double = 0.0, eps: Double = 0.0015, maxSec: Double = 2.5): Double {
        var last = 0.0
        var t = 0.0
        while (t <= maxSec) {
            if (abs(position(spec, from, to, t, v0) - to) > eps) last = t
            t += DT
        }
        return min(maxSec, last + DT)
    }


    fun peakOvershoot(spec: SpringSpec, from: Double, to: Double, v0: Double = 0.0, maxSec: Double = 1.5): Double {
        val dir = sign(from - to).let { if (it == 0.0) 1.0 else it }
        var peak = 0.0
        var t = 0.0
        while (t <= maxSec) {
            peak = max(peak, -dir * (position(spec, from, to, t, v0) - to))
            t += 0.002
        }
        return peak
    }


    fun overshootRatio(spec: SpringSpec): Double = peakOvershoot(spec, 1.0, 0.0, 0.0)


    fun velocityForPeak(spec: SpringSpec, from: Double, to: Double, peak: Double): Double {
        if (peak <= 0) return 0.0
        val dir = sign(from - to).let { if (it == 0.0) 1.0 else it }
        var lo = 0.0
        var hi = 60 * (abs(from - to) + peak)
        if (peakOvershoot(spec, from, to, -dir * hi) < peak) return -dir * hi
        repeat(28) {
            val mid = (lo + hi) / 2
            if (peakOvershoot(spec, from, to, -dir * mid) < peak) lo = mid else hi = mid
        }
        return -dir * ((lo + hi) / 2)
    }


    fun velocity(spec: SpringSpec, from: Double, to: Double, t: Double, v0: Double = 0.0): Double {
        if (t <= 0) return v0
        val h = 0.001
        val t0 = max(0.0, t - h)
        return (position(spec, from, to, t + h, v0) - position(spec, from, to, t0, v0)) / (t + h - t0)
    }


    fun samples(spec: SpringSpec, from: Double, to: Double, durationMs: Double, steps: Int = 36, v0: Double = 0.0): DoubleArray =
        DoubleArray(steps + 1) { i -> position(spec, from, to, durationMs / 1000.0 * (i.toDouble() / steps), v0) }


    fun keyframes(spec: SpringSpec, from: Double, to: Double, v0: Double = 0.0, steps: Int = 36, eps: Double = 0.0015, maxSec: Double = 2.5): Pair<DoubleArray, Long> {
        val n = max(2, steps)
        val dur = settleTime(spec, from, to, v0, eps, maxSec)
        val values = DoubleArray(n + 1) { i -> position(spec, from, to, dur * i / n, v0) }
        values[n] = to
        return values to round(dur * 1000).toLong()
    }


    fun dampedPeriod(spec: SpringSpec): Double {
        if (spec.damping >= 1.0) return Double.POSITIVE_INFINITY
        return 2 * kotlin.math.PI / (sqrt(spec.stiffness / spec.mass) * sqrt(1 - spec.damping * spec.damping))
    }
}
