package com.gugugaga.player.apple

import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized















data class PipSize(val width: Int, val height: Int)


data class PipSaved(val hwdec: String, val swsScaler: String?, val swsFast: String?)


object PipPlan {
    const val MAX_W = 960
    const val MAX_H = 540


    const val VO_PIP = "libmpv"
    const val VO_WINDOW = "gpu-next"


    const val HWDEC_PIP = "videotoolbox-copy"


    const val HITCH_MS = 100.0


    const val FAST_SCALER_PIXEL_RATE = 3840.0 * 2160.0 * 30.0





    fun frameSize(w: Int?, h: Int?, maxW: Int = MAX_W, maxH: Int = MAX_H): PipSize {
        if (w == null || h == null || w <= 0 || h <= 0) return PipSize(maxW, maxH)
        val scale = minOf(maxW.toDouble() / w, maxH.toDouble() / h, 1.0)
        fun even(v: Double) = (kotlin.math.round(v / 2.0).toInt() * 2).coerceAtLeast(2)
        return PipSize(even(w * scale), even(h * scale))
    }


    fun hwdec(current: String?): String = if (current == MpvApplePlan.SOFTWARE) MpvApplePlan.SOFTWARE else HWDEC_PIP


    fun fastScaler(w: Int?, h: Int?, fps: Double?): Boolean {
        if (w == null || h == null || w <= 0 || h <= 0) return false
        val rate = fps?.takeIf { it > 0 } ?: if (w.toLong() * h >= 3840L * 2000) 60.0 else 30.0
        return w.toDouble() * h * rate > FAST_SCALER_PIXEL_RATE
    }


    fun enter(saved: PipSaved, fast: Boolean): List<Pair<String, String>> = buildList {
        add("hwdec" to hwdec(saved.hwdec))
        if (fast) {
            add("sws-scaler" to "fast-bilinear")
            add("sws-fast" to "yes")
        }
        add("vo" to VO_PIP)
    }


    fun leave(saved: PipSaved, fast: Boolean): List<Pair<String, String>> = buildList {
        if (fast) {
            saved.swsScaler?.let { add("sws-scaler" to it) }
            saved.swsFast?.let { add("sws-fast" to it) }
        }
        add("hwdec" to saved.hwdec)
        add("vo" to VO_WINDOW)
    }
}





class PipFrameStats {
    private val stamps = ArrayList<Long>()
    private var errors = 0


    private val lock = SynchronizedObject()

    fun record(nanos: Long) = synchronized(lock) { stamps += nanos; Unit }
    fun error() = synchronized(lock) { errors++; Unit }
    fun reset() = synchronized(lock) {
        stamps.clear()
        errors = 0
    }

    fun snapshot(): Summary = synchronized(lock) { summarize(stamps.toList(), errors) }

    data class Summary(val frames: Int, val firstNanos: Long?, val lastNanos: Long?, val maxGapMs: Double, val hitches: Int, val errors: Int)

    companion object {

        fun summarize(stamps: List<Long>, errors: Int = 0): Summary {
            val gaps = stamps.zipWithNext { a, b -> (b - a) / 1e6 }
            return Summary(stamps.size, stamps.firstOrNull(), stamps.lastOrNull(), gaps.maxOrNull() ?: 0.0, gaps.count { it > PipPlan.HITCH_MS }, errors)
        }
    }
}






interface PipPlayback {
    val paused: Boolean
    fun play()
    fun pause()


    val positionMs: Double? get() = null


    val durationMs: Double? get() = null


    val rate: Double get() = 1.0


    fun seekTo(ms: Double) {}
}


data class PipRange(val startSec: Double, val durationSec: Double)


data class PipClock(val positionMs: Double, val durationMs: Double?, val paused: Boolean, val rate: Double)










object PipTimeline {

    const val MIN_DURATION_MS = 1_000.0


    const val DRIFT_MS = 1_500.0


    fun range(durationMs: Double?): PipRange? =
        durationMs?.takeIf { it.isFinite() && it >= MIN_DURATION_MS }?.let { PipRange(0.0, it / 1000.0) }





    fun skipTarget(positionMs: Double, intervalSec: Double, durationMs: Double?): Double {
        if (!intervalSec.isFinite()) return positionMs.coerceAtLeast(0.0)
        val target = positionMs + intervalSec * 1000.0
        val end = range(durationMs)?.let { (it.durationSec * 1000.0 - 1000.0).coerceAtLeast(0.0) } ?: Double.MAX_VALUE
        return target.coerceIn(0.0, end)
    }


    fun seconds(value: Long, timescale: Int, flags: Int): Double = if (flags and 1 == 0 || timescale <= 0) 0.0 else value.toDouble() / timescale


    fun timebase(c: PipClock): Pair<Double, Double> = (c.positionMs / 1000.0).coerceAtLeast(0.0) to if (c.paused) 0.0 else c.rate.coerceAtLeast(0.0)





    fun needsInvalidate(last: PipClock?, now: PipClock, elapsedMs: Double): Boolean {
        if (last == null) return true
        if (last.paused != now.paused || last.durationMs != now.durationMs || last.rate != now.rate) return true
        val expected = last.positionMs + (if (last.paused) 0.0 else elapsedMs * last.rate)
        return kotlin.math.abs(now.positionMs - expected) > DRIFT_MS
    }
}


interface PipFrameIo {

    fun awaitUpdate(timeoutMs: Long)


    fun frameDue(): Boolean


    fun renderAndQueue(size: PipSize): Boolean
}






class PipFramePump(private val io: PipFrameIo, val size: PipSize, private val now: () -> Long, val stats: PipFrameStats = PipFrameStats()) {

    fun step(): Boolean {
        io.awaitUpdate(WAIT_MS)
        if (!io.frameDue()) return false
        val ok = runCatching { io.renderAndQueue(size) }.getOrDefault(false)
        if (ok) stats.record(now()) else stats.error()
        return ok
    }

    companion object {
        const val WAIT_MS = 200L
    }
}


enum class PipEnd {

    Restored,


    Closed,
}





class PipSessionState {
    private var restoreSeen = false
    private var stopAsked = false


    fun begin() {
        restoreSeen = false
        stopAsked = false
    }


    fun stopRequested() {
        stopAsked = true
    }


    fun restore() {
        restoreSeen = true
    }


    fun didStop(): PipEnd = if (restoreSeen || stopAsked) PipEnd.Restored else PipEnd.Closed
}
