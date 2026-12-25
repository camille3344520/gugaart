package com.gugaart.ui.subtitle

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext


internal class SpanReader(private val net: SubtitleNet, private val plan: ReadPlan) {
    private var at = plan.url to plan.headers

    suspend fun read(span: ByteSpan): RangeBytes? = from(at, span) ?: if (at.first == plan.url) null else from(plan.url to plan.headers, span)

    private suspend fun from(first: Pair<String, Map<String, String>>, span: ByteSpan): RangeBytes? {
        var (url, headers) = first
        repeat(5) {
            val a = net.range(url, headers, span) ?: return null
            if (a.status == 206 && a.bytes != null) {
                at = url to headers
                return RangeBytes(a.bytes, a.total)
            }
            val loc = a.location
            if (a.status !in 300..399 || loc.isNullOrBlank()) return null
            val next = resolveLocation(url, loc)
            if (hostOf(next) != hostOf(url)) headers = emptyMap()
            url = next
        }
        return null
    }
}





internal class MkvReader private constructor(private val spans: SpanReader, val head: MkvHead, private val cues: Map<Long, List<MkvCue>>) {
    private val lines = HashMap<MkvCue, MkvLine?>()


    fun indexed(track: Long): Boolean = !cues[track].isNullOrEmpty()


    fun lines(track: Long): List<MkvLine> = cues[track].orEmpty().mapNotNull { lines[it] }


    suspend fun load(track: Long, fromMs: Long, toMs: Long): Boolean {
        val want = cues[track].orEmpty().filter { it.timeMs in fromMs..toMs && it !in lines }.take(MAX_AT_ONCE)
        if (want.isEmpty()) return true
        var ok = true
        for (part in together(want).chunked(PARALLEL)) ok = coroutineScope { part.map { async { fetch(it) } }.awaitAll() }.all { it } && ok
        return ok
    }

    private suspend fun fetch(group: List<MkvCue>): Boolean {
        val from = group.first().start
        val got = spans.read(ByteSpan(from, (group.last().start - from).toInt() + ONE)) ?: return false
        for (c in group) lines[c] = when (val f = Mkv.line(got.bytes, (c.start - from).toInt(), c, head)) {
            is Mkv.Found.Line -> f.line
            is Mkv.Found.More -> spans.read(ByteSpan(c.start, f.bytes))?.let { Mkv.line(it.bytes, 0, c, head) as? Mkv.Found.Line }?.line
            null -> null
        }
        return true
    }


    sealed interface Opening {
        class Ready(val reader: MkvReader) : Opening


        class Unread(val packed: Boolean) : Opening
        data object Other : Opening
    }

    companion object {
        private const val HEAD = 128 * 1024
        private const val MAX_HEAD = 4L * 1024 * 1024
        private const val MAX_INDEX = 8L * 1024 * 1024


        private const val ONE = 1024
        private const val NEAR = 16 * 1024
        private const val MAX_SPAN = 256 * 1024
        private const val PARALLEL = 4


        private const val MAX_AT_ONCE = 160


        internal fun together(cues: List<MkvCue>): List<List<MkvCue>> {
            val out = ArrayList<ArrayList<MkvCue>>()
            for (c in cues.sortedBy { it.start }) {
                val last = out.lastOrNull()
                if (last != null && c.start - last.last().start <= NEAR && c.start - last.first().start <= MAX_SPAN) last += c else out += arrayListOf(c)
            }
            return out.sortedBy { g -> g.minOf { it.timeMs } }
        }


        suspend fun open(net: SubtitleNet, plan: ReadPlan): MkvReader? = (look(net, plan) as? Opening.Ready)?.reader


        suspend fun look(net: SubtitleNet, plan: ReadPlan): Opening {
            val spans = SpanReader(net, plan)
            val first = spans.read(ByteSpan(0, HEAD)) ?: return Opening.Unread(packed = false)
            var peek = Mkv.head(first.bytes)
            var tries = 0
            while (peek is MkvPeek.More && peek.bytes <= MAX_HEAD && tries++ < 3) {
                peek = Mkv.head(spans.read(ByteSpan(0, (peek.bytes + HEAD).toInt()))?.bytes ?: return Opening.Unread(packed = false))
            }
            val head = (peek as? MkvPeek.Got)?.head ?: return Opening.Other
            val packed = head.tracks.filter { it.isText && it.packed }.mapTo(HashSet()) { it.number }
            val at = head.index
            if (packed.isEmpty() || at == null) return Opening.Ready(MkvReader(spans, head, emptyMap()))
            var index = spans.read(ByteSpan(at, HEAD))?.bytes ?: return Opening.Unread(packed = true)
            val size = Mkv.indexSize(index)
            if (size != null && size > index.size && size <= MAX_INDEX) index = spans.read(ByteSpan(at, size.toInt()))?.bytes ?: return Opening.Unread(packed = true)

            return Opening.Ready(MkvReader(spans, head, withContext(Dispatchers.Default) { Mkv.index(index, head, packed).groupBy { it.track } }))
        }
    }
}
