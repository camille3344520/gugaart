package com.gugugaga.accelerator






internal data class SchedParams(
    val chunk: Long,
    val total: Long,
    val windowBlocks: Int,
    val threads: Int,
    val secondaryBlocks: Int,

    val headChunk: Long = 0,
    val headBytes: Long = 0,
) {
    val grid: BlockGrid get() = BlockGrid(chunk, total, headChunk, headBytes)
}





internal class BlockGrid(val chunk: Long, val total: Long, headChunk: Long = 0, headBytes: Long = 0) {
    val headChunk: Long = if (headChunk in 1 until chunk && headBytes >= headChunk) headChunk else 0
    val headBlocks: Int = if (this.headChunk == 0L) 0 else minOf(headBytes / this.headChunk, (total + this.headChunk - 1) / this.headChunk).toInt()
    val headEnd: Long = headBlocks * this.headChunk
    val count: Int = headBlocks + if (total > headEnd) ((total - headEnd + chunk - 1) / chunk).toInt() else 0

    fun indexOf(offset: Long): Int = if (offset < headEnd) (offset / headChunk).toInt() else headBlocks + ((offset - headEnd) / chunk).toInt()
    fun startOf(index: Int): Long = if (index < headBlocks) index * headChunk else headEnd + (index - headBlocks) * chunk
    fun lengthOf(index: Int): Int = (minOf(startOf(index) + (if (index < headBlocks) headChunk else chunk), total) - startOf(index)).toInt()
}

internal data class SchedReader(val id: Int,  val cursor: Long,  val end: Long,  val seq: Int)

internal data class SchedBlock(
    val index: Int,
    val done: Boolean,
    val loading: Boolean,

    val pinned: Boolean,

    val lastUse: Long,
    val received: Int,
)


internal data class SchedStart(val index: Int, val from: Long?)

internal data class SchedPlan(val wanted: List<Int>, val cancel: List<Int>, val evict: List<Int>, val start: List<SchedStart>)

private data class Cand(val index: Int, val dist: Int, val sec: Int, val seq: Int)

private val CAND_ORDER = Comparator<Cand> { a, b ->
    when {
        a.dist != b.dist -> a.dist.compareTo(b.dist)
        a.sec != b.sec -> a.sec.compareTo(b.sec)
        a.seq != b.seq -> b.seq.compareTo(a.seq)
        else -> a.index.compareTo(b.index)
    }
}

internal fun blockCount(total: Long, chunk: Long): Int = ((total + chunk - 1) / chunk).toInt()

internal fun planSchedule(p: SchedParams, readers: List<SchedReader>, blocks: List<SchedBlock>): SchedPlan {
    val grid = p.grid
    val nBlocks = grid.count
    val k = maxOf(1, p.windowBlocks)
    val threads = maxOf(1, minOf(p.threads, k))


    var primarySeq = Int.MIN_VALUE
    var anyActive = false
    for (r in readers) if (r.cursor <= r.end && (!anyActive || r.seq > primarySeq)) { primarySeq = r.seq; anyActive = true }

    val cand = HashMap<Int, Cand>()
    for (r in readers) {
        if (r.cursor > r.end || nBlocks == 0) continue
        val isPrimary = r.seq == primarySeq
        val b0 = grid.indexOf(r.cursor)
        val bEnd = minOf(grid.indexOf(r.end), nBlocks - 1)
        val span = if (isPrimary) k else minOf(p.secondaryBlocks, k)
        var i = b0
        while (i <= bEnd && i < b0 + span) {
            val c = Cand(i, i - b0, if (isPrimary) 0 else 1, r.seq)
            val prev = cand[i]
            if (prev == null || CAND_ORDER.compare(c, prev) < 0) cand[i] = c
            i++
        }
    }
    val ranked = cand.values.sortedWith(CAND_ORDER).take(k)
    val wanted = ranked.map { it.index }
    val wantedSet = wanted.toHashSet()
    val candOf = ranked.associateBy { it.index }


    val byIndex = blocks.associateBy { it.index }
    val cancel = ArrayList<Int>()
    val evict = ArrayList<Int>()
    val evictSet = HashSet<Int>()
    var held = blocks.size
    var loading = 0

    fun doEvict(idx: Int) {
        if (!evictSet.add(idx)) return
        evict.add(idx)
        held--
    }

    for (b in blocks) {
        if (!b.loading) continue
        if (b.index in wantedSet) {
            loading++
        } else {
            cancel.add(b.index)
            if (b.received == 0 && !b.pinned) doEvict(b.index)
        }
    }


    var free = threads - loading

    val victims = blocks
        .filter { it.index !in wantedSet && !it.pinned && it.index !in evictSet }
        .sortedWith(compareBy<SchedBlock>({ it.lastUse }, { it.index }))
    var victimPos = 0
    fun nextVictim(): SchedBlock? {
        while (victimPos < victims.size) {
            val v = victims[victimPos++]
            if (v.index !in evictSet) return v
        }
        return null
    }


    val preemptable = ranked.filter { byIndex[it.index]?.loading == true }.reversed()
    val preempted = HashSet<Int>()

    val start = ArrayList<SchedStart>()
    for (idx in wanted) {
        val b = byIndex[idx]
        if (b != null && (b.done || b.loading)) continue
        if (idx in preempted) continue

        if (free <= 0) {

            if (candOf.getValue(idx).dist == 0) {
                val victim = preemptable.firstOrNull { it.dist > 0 && it.index !in preempted }
                if (victim != null) {
                    preempted.add(victim.index)
                    cancel.add(victim.index)
                    val vb = byIndex.getValue(victim.index)
                    if (vb.received == 0 && !vb.pinned) doEvict(victim.index)
                    free++
                }
            }
            if (free <= 0) break
        }
        if (b == null) {
            if (held >= k) {
                val v = nextVictim() ?: continue
                doEvict(v.index)
            }
            held++
            start.add(SchedStart(idx, startOffset(idx, grid, readers)))
        } else {
            start.add(SchedStart(idx, null))
        }
        free--
    }
    return SchedPlan(wanted, cancel, evict, start)
}


private fun startOffset(index: Int, grid: BlockGrid, readers: List<SchedReader>): Long {
    var from = grid.startOf(index)
    var found = false
    for (r in readers) {
        if (r.cursor > r.end || grid.indexOf(r.cursor) != index) continue
        if (!found || r.cursor < from) from = r.cursor
        found = true
    }
    return from
}
