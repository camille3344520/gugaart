package com.gugugaga.danmaku.render

import com.gugugaga.danmaku.DanmakuMode










class ScrollEntry(
    val t0: Double,
    val end: Double,
    val w: Double,

    val v: Double,

    val gap: Double,
)


fun scrollPairFree(early: ScrollEntry, late: ScrollEntry, gap: Double): Boolean {
    val tS = late.t0
    if (early.end <= tS) return true

    if (early.v * (tS - early.t0) < early.w + gap) return false

    val tE = if (early.end < late.end) early.end else late.end
    return early.v * (tE - early.t0) - late.v * (tE - tS) >= early.w + gap
}

class LaneAllocator {
    private var scroll: ArrayList<ArrayList<ScrollEntry>> = ArrayList()


    private var top: ArrayList<ArrayList<Double>> = ArrayList()
    private var bottom: ArrayList<ArrayList<Double>> = ArrayList()
    private var lanes = 0


    fun configure(laneCount: Int) {
        lanes = maxOf(1, laneCount)
        reset()
    }

    val laneCount: Int get() = lanes

    fun reset() {
        scroll = ArrayList()
        top = ArrayList()
        bottom = ArrayList()
        for (i in 0 until lanes) {
            scroll.add(ArrayList())
            top.add(ArrayList())
            bottom.add(ArrayList())
        }
    }


    fun purge(now: Double) {
        for (lane in scroll) {
            var j = 0
            for (i in lane.indices) {
                val e = lane[i]
                if (e.end > now) lane[j++] = e
            }
            while (lane.size > j) lane.removeAt(lane.size - 1)
        }
        for (pool in listOf(top, bottom)) {
            for (lane in pool) {
                var j = 0
                var i = 0
                while (i < lane.size) {
                    if (lane[i + 1] > now) {
                        lane[j++] = lane[i]
                        lane[j++] = lane[i + 1]
                    }
                    i += 2
                }
                while (lane.size > j) lane.removeAt(lane.size - 1)
            }
        }
    }





    fun placeScroll(t0: Double, dur: Double, w: Double, bigW: Double, gap: Double, span: Int = 1): Int {
        val cand = ScrollEntry(t0, t0 + dur, w, (bigW + w) / dur, gap)
        val last = lanes - span
        for (i in 0..last) {
            var ok = true
            var k = 0
            while (k < span && ok) {
                val lane = scroll[i + k]
                for (j in lane.indices) {
                    val other = lane[j]
                    val g = if (other.gap > gap) other.gap else gap
                    val free = if (other.t0 <= cand.t0) scrollPairFree(other, cand, g) else scrollPairFree(cand, other, g)
                    if (!free) {
                        ok = false
                        break
                    }
                }
                k++
            }
            if (ok) {
                for (kk in 0 until span) scroll[i + kk].add(cand)
                return i
            }
        }
        return -1
    }


    fun placeFixed(mode: DanmakuMode, t0: Double, dur: Double, span: Int = 1): Int {
        val laneList = if (mode == DanmakuMode.Top) top else bottom
        val end = t0 + dur
        val last = lanes - span
        for (i in 0..last) {
            var ok = true
            var k = 0
            while (k < span && ok) {
                val lane = laneList[i + k]
                var j = 0
                while (j < lane.size) {

                    if (t0 < lane[j + 1] && lane[j] < end) {
                        ok = false
                        break
                    }
                    j += 2
                }
                k++
            }
            if (ok) {
                for (kk in 0 until span) {
                    laneList[i + kk].add(t0)
                    laneList[i + kk].add(end)
                }
                return i
            }
        }
        return -1
    }


    fun busyScrollLanes(now: Double): Int = scroll.count { lane -> lane.any { it.end > now } }
}
