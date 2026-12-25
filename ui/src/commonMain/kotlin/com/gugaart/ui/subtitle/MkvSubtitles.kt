package com.gugaart.ui.subtitle










internal class MkvTrack(
    val number: Long,
    val type: Int,
    val codec: String,

    val header: ByteArray?,
    val packed: Boolean,
) {
    val isText: Boolean get() = type == SUBTITLE && codec.startsWith("S_TEXT/")
    val isAss: Boolean get() = codec == "S_TEXT/ASS" || codec == "S_TEXT/SSA"

    companion object {
        const val SUBTITLE = 0x11
    }
}


internal class MkvHead(val segment: Long, val tracks: List<MkvTrack>, val index: Long?, val scaleNs: Long) {
    fun track(number: Long): MkvTrack? = tracks.firstOrNull { it.number == number }
}


internal data class MkvCue(val timeMs: Long, val track: Long, val cluster: Long, val at: Long, val durationMs: Long?) {

    val start: Long get() = cluster + 4 + 1 + at
}


class MkvLine(val startMs: Long, val endMs: Long, val data: ByteArray)

internal sealed interface MkvPeek {
    class Got(val head: MkvHead) : MkvPeek


    class More(val bytes: Long) : MkvPeek

    data object NotMkv : MkvPeek
}


internal expect fun inflateZlib(data: ByteArray, max: Int = 1 shl 20): ByteArray?

internal object Mkv {
    private const val EBML = 0x1A45DFA3L
    private const val SEGMENT = 0x18538067L
    private const val SEEK_HEAD = 0x114D9B74L
    private const val SEEK = 0x4DBBL
    private const val SEEK_ID = 0x53ABL
    private const val SEEK_POSITION = 0x53ACL
    private const val INFO = 0x1549A966L
    private const val SCALE = 0x2AD7B1L
    private const val TRACKS = 0x1654AE6BL
    private const val TRACK = 0xAEL
    private const val TRACK_NUMBER = 0xD7L
    private const val TRACK_TYPE = 0x83L
    private const val CODEC_ID = 0x86L
    private const val CODEC_PRIVATE = 0x63A2L
    private const val ENCODINGS = 0x6D80L
    private const val ENCODING = 0x6240L
    private const val ENCODING_SCOPE = 0x5032L
    private const val COMPRESSION = 0x5034L
    private const val COMPRESSION_ALGO = 0x4254L
    private const val CLUSTER = 0x1F43B675L
    private const val CUES = 0x1C53BB6BL
    private const val CUE = 0xBBL
    private const val CUE_TIME = 0xB3L
    private const val CUE_POSITIONS = 0xB7L
    private const val CUE_TRACK = 0xF7L
    private const val CUE_CLUSTER = 0xF1L
    private const val CUE_RELATIVE = 0xF0L
    private const val CUE_DURATION = 0xB2L
    private const val GROUP = 0xA0L
    private const val BLOCK = 0xA1L
    private const val DURATION = 0x9BL
    private const val SIMPLE_BLOCK = 0xA3L

    private const val UNKNOWN = Long.MAX_VALUE

    private class Element(val id: Long, val data: Int, val size: Long) {
        val end: Long get() = if (size == UNKNOWN) UNKNOWN else data + size
    }


    private fun element(b: ByteArray, at: Int): Element? {
        fun byte(i: Int) = b[i].toInt() and 0xff
        if (at < 0 || at >= b.size) return null
        val idLen = byte(at).countLeadingZeroBits() - 23
        if (idLen > 4 || at + idLen >= b.size) return null
        var id = 0L
        for (i in 0 until idLen) id = (id shl 8) or byte(at + i).toLong()
        val s = at + idLen
        val len = byte(s).countLeadingZeroBits() - 23
        if (len > 8 || s + len > b.size) return null
        val mask = 0xff shr len
        var size = (byte(s) and mask).toLong()
        var unknown = byte(s) and mask == mask
        for (i in 1 until len) {
            size = (size shl 8) or byte(s + i).toLong()
            if (byte(s + i) != 0xff) unknown = false
        }
        return Element(id, s + len, if (unknown) UNKNOWN else size)
    }


    private inline fun each(b: ByteArray, from: Int, to: Long, visit: (Element) -> Boolean) {
        var at = from.toLong()
        val end = minOf(to, b.size.toLong())
        while (at < end) {
            val e = element(b, at.toInt()) ?: return
            if (!visit(e) || e.end > end) return
            at = e.end
        }
    }

    private fun whole(b: ByteArray, e: Element) = e.end <= b.size

    private fun uint(b: ByteArray, e: Element): Long {
        var v = 0L
        if (whole(b, e) && e.size <= 8) for (i in e.data until e.end.toInt()) v = (v shl 8) or (b[i].toLong() and 0xff)
        return v
    }

    private fun bytes(b: ByteArray, e: Element): ByteArray? = if (whole(b, e)) b.copyOfRange(e.data, e.end.toInt()) else null


    fun head(b: ByteArray): MkvPeek {
        val first = element(b, 0)?.takeIf { it.id == EBML && it.size < 4096 } ?: return MkvPeek.NotMkv
        val segment = element(b, first.end.toInt())?.takeIf { it.id == SEGMENT } ?: return MkvPeek.NotMkv
        var index: Long? = null
        var scale = 1_000_000L
        var at = segment.data.toLong()
        while (true) {
            val e = (if (at < b.size) element(b, at.toInt()) else null) ?: return MkvPeek.More(at + 64)
            when (e.id) {
                SEEK_HEAD -> seekOf(b, e, CUES)?.let { index = segment.data + it }
                INFO -> each(b, e.data, e.end) { if (it.id == SCALE) scale = uint(b, it).coerceAtLeast(1); true }
                CUES -> index = at
                CLUSTER -> return MkvPeek.NotMkv
                TRACKS -> {
                    if (!whole(b, e)) return MkvPeek.More(e.end)
                    val tracks = ArrayList<MkvTrack>()
                    each(b, e.data, e.end) { t -> if (t.id == TRACK) tracks += track(b, t); true }
                    return MkvPeek.Got(MkvHead(segment.data.toLong(), tracks, index, scale))
                }
            }
            if (e.end == UNKNOWN) return MkvPeek.NotMkv
            at = e.end
        }
    }

    private fun seekOf(b: ByteArray, head: Element, wanted: Long): Long? {
        var found: Long? = null
        each(b, head.data, head.end) { s ->
            if (s.id == SEEK) {
                var id = 0L
                var pos: Long? = null
                each(b, s.data, s.end) { if (it.id == SEEK_ID) id = uint(b, it) else if (it.id == SEEK_POSITION) pos = uint(b, it); true }
                if (id == wanted) found = pos
            }
            true
        }
        return found
    }

    private fun track(b: ByteArray, t: Element): MkvTrack {
        var number = 0L
        var type = 0
        var codec = ""
        var header: ByteArray? = null
        var packed = false
        each(b, t.data, t.end) { e ->
            when (e.id) {
                TRACK_NUMBER -> number = uint(b, e)
                TRACK_TYPE -> type = uint(b, e).toInt()
                CODEC_ID -> codec = bytes(b, e)?.decodeToString()?.trimEnd('\u0000').orEmpty()
                CODEC_PRIVATE -> header = bytes(b, e)
                ENCODINGS -> each(b, e.data, e.end) { one -> if (one.id == ENCODING && zlib(b, one)) packed = true; true }
            }
            true
        }
        return MkvTrack(number, type, codec, header, packed)
    }


    private fun zlib(b: ByteArray, encoding: Element): Boolean {
        var scope = 1L
        var algo: Long? = null
        each(b, encoding.data, encoding.end) { e ->
            if (e.id == ENCODING_SCOPE) scope = uint(b, e)
            if (e.id == COMPRESSION) {
                algo = 0
                each(b, e.data, e.end) { if (it.id == COMPRESSION_ALGO) algo = uint(b, it); true }
            }
            true
        }
        return algo == 0L && scope and 1L == 1L
    }


    fun indexSize(b: ByteArray): Long? = element(b, 0)?.takeIf { it.id == CUES && it.size != UNKNOWN }?.end


    fun index(b: ByteArray, head: MkvHead, wanted: Set<Long>): List<MkvCue> {
        val top = element(b, 0)?.takeIf { it.id == CUES } ?: return emptyList()
        val out = ArrayList<MkvCue>()
        fun ms(v: Long) = v * head.scaleNs / 1_000_000
        each(b, top.data, top.end) { c ->
            if (c.id == CUE) {
                var time = 0L
                each(b, c.data, c.end) { p ->
                    if (p.id == CUE_TIME) time = uint(b, p)
                    if (p.id == CUE_POSITIONS) {
                        var track = 0L
                        var cluster: Long? = null
                        var at: Long? = null
                        var length: Long? = null
                        each(b, p.data, p.end) { e ->
                            when (e.id) {
                                CUE_TRACK -> track = uint(b, e)
                                CUE_CLUSTER -> cluster = uint(b, e)
                                CUE_RELATIVE -> at = uint(b, e)
                                CUE_DURATION -> length = uint(b, e)
                            }
                            true
                        }
                        val from = cluster
                        val rel = at
                        if (track in wanted && from != null && rel != null) out += MkvCue(ms(time), track, head.segment + from, rel, length?.let(::ms))
                    }
                    true
                }
            }
            true
        }
        return out.sortedBy { it.timeMs }
    }

    sealed interface Found {
        class Line(val line: MkvLine) : Found


        class More(val bytes: Int) : Found
    }


    fun line(b: ByteArray, from: Int, cue: MkvCue, head: MkvHead): Found? {
        for (skip in 0 until 8) {
            val e = element(b, from + skip) ?: continue
            if ((e.id != GROUP && e.id != SIMPLE_BLOCK) || e.size > MAX_LINE) continue
            if (!whole(b, e)) {

                if (trackAt(b, if (e.id == GROUP) element(b, e.data)?.takeIf { it.id == BLOCK }?.data ?: continue else e.data) == cue.track) return Found.More((e.end - from).toInt())
                continue
            }
            var block: Element? = if (e.id == SIMPLE_BLOCK) e else null
            var length = cue.durationMs
            if (e.id == GROUP) each(b, e.data, e.end) { c ->
                if (c.id == BLOCK) block = c
                if (c.id == DURATION) length = uint(b, c) * head.scaleNs / 1_000_000
                true
            }
            val k = block?.takeIf { whole(b, it) } ?: continue
            if (trackAt(b, k.data) != cue.track) continue

            val data = k.data + trackSize(b, k.data) + 3
            if (data >= k.end) continue
            val raw = b.copyOfRange(data, k.end.toInt())
            val text = (if (head.track(cue.track)?.packed == true) inflateZlib(raw) else raw) ?: return null
            return Found.Line(MkvLine(cue.timeMs, cue.timeMs + (length?.takeIf { it > 0 } ?: 3_000), text))
        }
        return null
    }

    private fun trackSize(b: ByteArray, at: Int): Int = (b[at].toInt() and 0xff).countLeadingZeroBits() - 23

    private fun trackAt(b: ByteArray, at: Int): Long? {
        if (at >= b.size) return null
        val len = trackSize(b, at)
        if (len > 4 || at + len > b.size) return null
        var v = (b[at].toInt() and (0xff shr len)).toLong()
        for (i in 1 until len) v = (v shl 8) or (b[at + i].toLong() and 0xff)
        return v
    }


    private const val MAX_LINE = 256L * 1024
}
