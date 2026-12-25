package com.gugugaga.danmaku.render

import com.gugugaga.danmaku.DanmakuItem
import com.gugugaga.danmaku.DanmakuMode
import com.gugugaga.danmaku.jsRound
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min


class ActiveComment {
    lateinit var item: DanmakuItem
    var mode: DanmakuMode = DanmakuMode.Scroll


    var text: String = ""


    var t0 = 0.0


    var dur = 0.0


    var end = 0.0


    var w = 0.0


    var h = 0.0
    var fontPx = 0.0


    var lane = 0
    var span = 1


    var y = 0.0


    var x0 = 0.0
    var x1 = 0.0


    var vx = 0.0
    var prio = 0


    var queued = false


    var handle: Any? = null


    fun xAt(tD: Double): Double = if (mode == DanmakuMode.Scroll) x0 + vx * (tD - t0) else x0
}


class Geometry(
    val width: Double,
    val height: Double,

    val areaHeight: Double,

    val basePx: Double,

    val laneHeight: Double,
    val laneCount: Int,
)







fun danmakuFontPx(layerHeight: Double, fontScale: Double): Double =
    max(MIN_BASE_PX, (24 * layerHeight) / 1080) * fontScale


const val MIN_BASE_PX = 14.0


interface DanmakuBackend {

    fun spawn(c: ActiveComment, tD: Double)
    fun release(c: ActiveComment)
    fun clear()
}

data class EngineParams(

    val speed: Double = 1.0,
    val fontScale: Double = 1.0,

    val area: Double = 0.6,
    val modeScroll: Boolean = true,
    val modeTop: Boolean = true,
    val modeBottom: Boolean = true,

    val cap: Int = 80,

    val spawnBudget: Int = 8,
) {
    fun allows(m: DanmakuMode): Boolean = when (m) {
        DanmakuMode.Scroll -> modeScroll
        DanmakuMode.Top -> modeTop
        DanmakuMode.Bottom -> modeBottom
    }
}

class EngineOptions(
    val scrollDurationMs: Double = 8000.0,
    val fixedDurationMs: Double = 4000.0,

    val maxDeferMs: Double = 300.0,

    val maxChars: Int = 120,

    val prefetchMs: Double = 1500.0,
)

private class Pending(val item: DanmakuItem, val prio: Int, val since: Double, var retry: Boolean)

private class Queued(val c: ActiveComment, val item: DanmakuItem)

private const val LINE_HEIGHT = 1.3


private const val REPLAY_LIFETIMES = 2






class DanmakuEngine(
    private val meter: TextMeter,
    private val opts: EngineOptions = EngineOptions(),
    private val now: () -> Double = { 0.0 },
    val timeline: Timeline = Timeline(),
) {
    val alloc = LaneAllocator()
    val blocker = BlockMatcher()
    val active = ArrayList<ActiveComment>()
    var geo = Geometry(0.0, 0.0, 0.0, 24.0, 32.0, 1)
        private set
    var params = EngineParams()


    var dropped = 0
        private set
    var spawned = 0
        private set

    private var backend: DanmakuBackend? = null
    private var backlog = ArrayList<Pending>()


    private val spawnQueue = ArrayList<Queued>()
    private val freeList = ArrayList<ActiveComment>()
    private val due = ArrayList<DanmakuItem>()
    private var prefetchIdx = 0

    fun setBackend(b: DanmakuBackend?) {
        backend = b
    }


    fun durationOf(mode: DanmakuMode): Double = if (mode == DanmakuMode.Scroll) opts.scrollDurationMs / params.speed else opts.fixedDurationMs


    fun configure(width: Double, height: Double, params: EngineParams) {
        this.params = params
        val basePx = jsRound(danmakuFontPx(height, params.fontScale))
        val laneHeight = max(8.0, ceil(basePx * LINE_HEIGHT))
        val areaHeight = max(laneHeight, height * params.area)
        val laneCount = max(1, floor(areaHeight / laneHeight).toInt())
        geo = Geometry(width, height, areaHeight, max(8.0, basePx), laneHeight, laneCount)
        alloc.configure(laneCount)
    }


    fun allowed(item: DanmakuItem): Boolean = params.allows(item.mode) && !blocker.blocks(item.text)


    fun clearActive() {
        backend?.clear()
        for (c in active) recycle(c)
        active.clear()
        backlog = ArrayList()
        spawnQueue.clear()
    }


    fun removeWhere(pred: (ActiveComment) -> Boolean): Int {
        var n = 0
        for (i in active.indices.reversed()) {
            val c = active[i]
            if (pred(c)) {
                backend?.release(c)
                removeAt(i)
                n++
            }
        }
        return n
    }


    fun enforceCap() {
        var over = active.size - params.cap
        while (over-- > 0) {
            val i = victimIndex(Double.POSITIVE_INFINITY)
            if (i < 0) break
            backend?.release(active[i])
            removeAt(i)
            dropped++
        }
    }


    fun step(tD: Double) {
        expire(tD)
        val backend = this.backend ?: return


        alloc.purge(tD - max(durationOf(DanmakuMode.Scroll), opts.fixedDurationMs))
        if (spawnQueue.isNotEmpty()) drainSpawnQueue(tD)

        due.clear()
        timeline.drain(tD, due)
        if (due.isEmpty() && backlog.isEmpty()) {
            prefetch(tD)
            return
        }

        val cands = ArrayList<Pending>()
        val prevBacklog = backlog
        backlog = ArrayList()
        for (p in prevBacklog) if (allowed(p.item)) cands.add(p)
        for (item in due) if (allowed(item)) cands.add(Pending(item, priorityOf(item), tD, false))
        due.clear()


        var k = 0
        for (p in cands) {
            if (p.item.timeMs + durationOf(p.item.mode) <= tD) dropped++ else cands[k++] = p
        }
        while (cands.size > k) cands.removeAt(cands.size - 1)
        if (cands.isEmpty()) return

        admit(cands, tD, backend)
        prefetch(tD)
    }





    fun rebuild(tD: Double) {
        clearActive()
        alloc.reset()
        timeline.seek(tD)
        prefetchIdx = timeline.cursorIndex



        val life = max(durationOf(DanmakuMode.Scroll), opts.fixedDurationMs)
        val win = ArrayList<DanmakuItem>()
        timeline.range(tD - REPLAY_LIFETIMES * life, tD, win)
        var cand: List<DanmakuItem> = win.filter { allowed(it) }
        val cap = params.cap
        val limit = max(cap * 5, 150)
        if (cand.size > limit) cand = cand.subList(cand.size - limit, cand.size)

        val placed = ArrayList<ActiveComment>()
        val seen = HashSet<String>()
        for (it in cand) {
            var live = 0
            for (pc in placed) if (pc.end > it.timeMs) live++
            if (live >= cap) continue
            if (live >= cap * 0.5) {
                val key = dedupeKey(it)
                if (!seen.add(key)) continue
            }
            val c = place(it, Double.NEGATIVE_INFINITY, it.timeMs.toDouble())
            if (c != null) placed.add(c)
        }

        val visible = ArrayList<ActiveComment>()
        for (c in placed) {
            if (c.end > tD) visible.add(c) else recycle(c)
        }
        placed.clear()
        placed.addAll(visible)

        if (placed.size > cap) {
            val drop = placed.size - cap
            for (i in 0 until drop) recycle(placed[i])
            repeat(drop) { placed.removeAt(0) }
        }


        placed.sortWith { a, b -> if (b.t0 > a.t0) 1 else if (b.t0 < a.t0) -1 else 0 }
        val nowN = max(12, params.spawnBudget * 2)
        for (i in placed.indices) {
            val c = placed[i]
            active.add(c)
            if (i < nowN) {
                backend?.spawn(c, tD)
                spawned++
            } else {
                c.queued = true
                spawnQueue.add(Queued(c, c.item))
            }
        }
    }

    private fun drainSpawnQueue(tD: Double) {
        val q = spawnQueue
        val budget = max(12, params.spawnBudget * 2)
        var made = 0
        var i = 0
        while (i < q.size && made < budget) {
            val (c, item) = q[i].let { it.c to it.item }
            i++

            if (c.item !== item || !c.queued || c.end <= tD) continue
            c.queued = false
            backend?.spawn(c, tD)
            spawned++
            made++
        }
        repeat(i) { q.removeAt(0) }
    }

    fun destroy() {
        backend = null
        active.clear()
        backlog = ArrayList()
        spawnQueue.clear()
        timeline.clear()
        freeList.clear()
    }


    fun resetPrefetch() {
        prefetchIdx = 0
    }



    private fun admit(candsIn: ArrayList<Pending>, tD: Double, backend: DanmakuBackend) {
        val cap = params.cap
        var cands: List<Pending> = candsIn


        if (active.size >= cap * 0.5) {
            val seen = HashSet<String>()
            for (c in active) seen.add(c.text)
            val kept = ArrayList<Pending>()
            for (p in cands) {
                val key = dedupeKey(p.item)
                if (key in seen) dropped++
                else {
                    seen.add(key)
                    kept.add(p)
                }
            }
            cands = kept
        }



        var list: List<Pending> = cands
        val free = cap - active.size
        if (list.size > free) {
            val sorted = cands.sortedWith { a, b ->
                if (a.prio != b.prio) b.prio - a.prio else b.item.timeMs.compareTo(a.item.timeMs)
            }
            val keep = ArrayList<Pending>()
            for (p in sorted) {
                if (keep.size < free) keep.add(p)
                else {
                    val vi = victimIndex(p.prio.toDouble())
                    if (vi >= 0) {
                        this.backend?.release(active[vi])
                        removeAt(vi)
                        dropped++
                        keep.add(p)
                    } else dropped++
                }
            }
            keep.sortBy { it.item.timeMs }
            list = keep
        }

        val budget = params.spawnBudget
        var made = 0
        for (p in list) {
            if (made >= budget) {
                backlog.add(p)
                continue
            }
            if (active.size >= cap) {
                dropped++
                continue
            }
            val c = place(p.item, tD, if (p.retry) tD else p.item.timeMs.toDouble())
            if (c != null) {
                active.add(c)
                backend.spawn(c, tD)
                spawned++
                made++
            } else if (tD - p.since < opts.maxDeferMs) {
                p.retry = true
                backlog.add(p)
            } else {
                dropped++
            }
        }
    }


    private fun victimIndex(below: Double): Int {
        var best = -1
        var bp = below
        var bt = Double.POSITIVE_INFINITY
        for (i in active.indices) {
            val c = active[i]
            if (c.prio < bp || (c.prio.toDouble() == bp && best >= 0 && c.t0 < bt)) {
                best = i
                bp = c.prio.toDouble()
                bt = c.t0
            }
        }
        return best
    }







    fun remeasureLive() {
        for (c in active) {
            if (c.queued) continue
            val w = meter.width(c.text, c.fontPx)
            if (c.mode == DanmakuMode.Scroll) {
                c.w = w
                c.x1 = -w
                c.vx = -(geo.width + w) / c.dur
            } else {
                c.w = w
                c.x0 = (geo.width - w) / 2
                c.x1 = c.x0
            }
        }
    }


    private fun place(item: DanmakuItem, tD: Double, t0: Double): ActiveComment? {
        val geo = this.geo
        val mode = item.mode
        val sz = item.size
        val size = if (sz == null) 1.0 else if (sz < 0.5) 0.5 else if (sz > 3) 3.0 else sz
        val fontPx = max(8.0, jsRound(geo.basePx * size))
        val text = if (item.text.length > opts.maxChars) item.text.substring(0, opts.maxChars) + "…" else item.text
        val w = meter.width(text, fontPx)
        val boxH = ceil(fontPx * LINE_HEIGHT)
        val span = min(geo.laneCount, max(1, ceil(boxH / geo.laneHeight).toInt()))
        val dur = durationOf(mode)
        if (t0 + dur <= tD) return null

        val lane = if (mode == DanmakuMode.Scroll) alloc.placeScroll(t0, dur, w, geo.width, max(8.0, fontPx * 0.8), span) else alloc.placeFixed(mode, t0, dur, span)
        if (lane < 0) return null

        val c = if (freeList.isNotEmpty()) freeList.removeAt(freeList.size - 1) else ActiveComment()
        c.item = item
        c.mode = mode
        c.text = text
        c.t0 = t0
        c.dur = dur
        c.end = t0 + dur
        c.w = w
        c.h = boxH
        c.fontPx = fontPx
        c.lane = lane
        c.span = span
        c.y = if (mode == DanmakuMode.Bottom) (geo.laneCount - lane - span) * geo.laneHeight else lane * geo.laneHeight
        if (mode == DanmakuMode.Scroll) {
            c.x0 = geo.width
            c.x1 = -w
            c.vx = -(geo.width + w) / dur
        } else {
            c.x0 = (geo.width - w) / 2
            c.x1 = c.x0
            c.vx = 0.0
        }
        c.prio = priorityOf(item)
        c.queued = false
        c.handle = null
        return c
    }

    private fun expire(tD: Double) {
        val a = active
        for (i in a.indices.reversed()) {
            if (tD >= a[i].end) {
                backend?.release(a[i])
                removeAt(i)
            }
        }
    }

    private fun removeAt(i: Int) {
        val a = active
        val c = a[i]
        val last = a.removeAt(a.size - 1)
        if (last !== c) a[i] = last
        recycle(c)
    }

    private fun recycle(c: ActiveComment) {
        c.handle = null
        c.queued = false
        if (freeList.size < 256) freeList.add(c)
    }


    private fun prefetch(tD: Double) {
        val tl = timeline
        var i = if (prefetchIdx < tl.cursorIndex) tl.cursorIndex else prefetchIdx
        val horizon = tD + opts.prefetchMs
        val deadline = now() + 0.6
        var n = 0
        while (true) {
            val it = tl.at(i) ?: break
            if (it.timeMs > horizon) break
            meter.warm(if (it.text.length > opts.maxChars) it.text.substring(0, opts.maxChars) + "…" else it.text)
            i++
            if ((++n and 7) == 0 && now() > deadline) break
        }
        prefetchIdx = i
    }
}