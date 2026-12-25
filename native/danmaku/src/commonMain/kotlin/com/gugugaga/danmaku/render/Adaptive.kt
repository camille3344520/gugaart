package com.gugugaga.danmaku.render

import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

enum class Tier(val id: String) { Low("low"), Mid("mid"), High("high") }


class FrameStats(val capacity: Int = 240) {
    private val buf = DoubleArray(capacity)
    private val times = DoubleArray(capacity)
    private var count = 0
    private var head = 0
    private val scratch = DoubleArray(capacity)

    val size: Int get() = count

    fun push(v: Double, at: Double = 0.0) {
        buf[head] = v
        times[head] = at
        head = (head + 1) % capacity
        if (count < capacity) count++
    }

    fun clear() {
        count = 0
        head = 0
    }


    fun percentile(p: Double, last: Int = count): Double {
        val n = min(last, count)
        if (n == 0) return 0.0
        for (i in 0 until n) scratch[i] = buf[(head - 1 - i + capacity * 2) % capacity]
        scratch.sort(0, n)
        val idx = min(n - 1, max(0, ceil(p * n).toInt() - 1))
        return scratch[idx]
    }


    fun percentileWithin(p: Double, now: Double, windowMs: Double): Double {
        var n = 0
        for (i in 0 until count) {
            val idx = (head - 1 - i + capacity * 2) % capacity
            if (times[idx] < now - windowMs) break
            scratch[n++] = buf[idx]
        }
        if (n == 0) return 0.0
        scratch.sort(0, n)
        return scratch[min(n - 1, max(0, ceil(p * n).toInt() - 1))]
    }


    fun countWithin(now: Double, windowMs: Double): Int {
        var n = 0
        for (i in 0 until count) {
            val idx = (head - 1 - i + capacity * 2) % capacity
            if (times[idx] < now - windowMs) break
            n++
        }
        return n
    }

    fun mean(last: Int = count): Double {
        val n = min(last, count)
        if (n == 0) return 0.0
        var sum = 0.0
        for (i in 0 until n) sum += buf[(head - 1 - i + capacity * 2) % capacity]
        return sum / n
    }
}

class AdaptiveOptions(

    val thresholdMs: Double = 24.0,

    val sustainMs: Double = 3000.0,

    val evalEveryMs: Double = 500.0,

    val recoverAfterMs: Double = 10000.0,
    val maxLevel: Int = 4,

    val spikyMaxLevel: Int = 2,

    val windowMs: Double = 2000.0,

    val displayRefreshHz: Double = 0.0,
)










class AdaptiveController(private val o: AdaptiveOptions = AdaptiveOptions()) {
    var level = 0
        private set
    val stats = FrameStats(240)


    var lastP95 = 0.0
        private set


    var lastThreshold = 24.0
        private set

    private var nextEval = 0.0
    private var badSince = -1.0
    private var goodSince = -1.0
    private var recoverWait = o.recoverAfterMs





    fun onFrame(ts: Double, dt: Double): Int {
        if (dt >= 250 || dt <= 0) return 0
        stats.push(dt, ts)
        if (nextEval == 0.0) nextEval = ts + o.evalEveryMs
        if (ts < nextEval) return 0
        nextEval = ts + o.evalEveryMs
        if (stats.countWithin(ts, o.windowMs) < 20) return 0

        val p95 = stats.percentileWithin(0.95, ts, o.windowMs)
        lastP95 = p95
        val thr = threshold()
        lastThreshold = thr



        val spiky = stats.percentileWithin(0.5, ts, o.windowMs) <= thr * 0.8
        val ceiling = if (spiky) min(o.maxLevel, o.spikyMaxLevel) else o.maxLevel

        if (p95 > thr) {
            goodSince = -1.0
            if (badSince < 0) badSince = ts
            if (ts - badSince >= o.sustainMs && level < ceiling) {
                level++
                afterChange()
                recoverWait = min(recoverWait * 2, 60000.0)
                return 1
            }
        } else if (p95 <= thr * 0.8) {
            badSince = -1.0
            if (goodSince < 0) goodSince = ts
            if (ts - goodSince >= recoverWait && level > 0) {
                level--
                afterChange()

                recoverWait = max(o.recoverAfterMs, recoverWait / 2)
                return -1
            }
        } else {
            badSince = -1.0
            goodSince = -1.0
        }
        return 0
    }


    fun reset(level: Int = 0) {
        this.level = level
        afterChange()
        recoverWait = o.recoverAfterMs
    }


    fun refreshHz(): Double {
        if (o.displayRefreshHz > 0) return o.displayRefreshHz
        if (stats.size < 20) return 0.0
        val med = stats.percentile(0.5)
        return if (med > 0) kotlin.math.floor(1000 / med + 0.5) else 0.0
    }

    private fun threshold(): Double {


        val hz = o.displayRefreshHz
        val refreshMs = if (hz > 0 && hz <= 40) 1000 / hz else 0.0
        return max(o.thresholdMs, refreshMs * 1.45)
    }

    private fun afterChange() {
        stats.clear()
        badSince = -1.0
        goodSince = -1.0
        nextEval = 0.0
    }
}

class TierParams(

    val max: Int,

    val spawnBudget: Int,

    val shadow: Boolean,




    val dprCap: Double,
)

fun tierParams(t: Tier): TierParams = when (t) {
    Tier.Low -> TierParams(40, 4, false, 1.0)
    Tier.Mid -> TierParams(80, 8, true, 1.5)
    Tier.High -> TierParams(150, 16, true, 2.0)
}


class LadderEffect(val capFactor: Double, val shadow: Boolean, val forceSprites: Boolean, val dprFactor: Double)

fun ladderEffect(level: Int): LadderEffect = LadderEffect(
    capFactor = if (level >= 4) 0.45 else if (level >= 1) 0.6 else 1.0,
    shadow = level < 2,
    forceSprites = level >= 3,
    dprFactor = if (level >= 4) 0.75 else 1.0,
)


fun effectiveTier(base: Tier, level: Int): Tier {
    val order = listOf(Tier.Low, Tier.Mid, Tier.High)
    val i = order.indexOf(base) - ceil(level / 2.0).toInt()
    return order[max(0, i)]
}

