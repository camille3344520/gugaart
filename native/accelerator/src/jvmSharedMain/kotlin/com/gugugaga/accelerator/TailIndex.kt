package com.gugugaga.accelerator











internal sealed class TailPlan {

    data class None(val why: String) : TailPlan()


    data class Prefetch(val kind: String, val start: Long, val end: Long) : TailPlan()





    data class Probe(val offset: Long, val length: Int) : TailPlan()
}


internal const val MKV_CUES_MAX = 4L * 1024 * 1024


internal const val MP4_MOOV_MAX = 16L * 1024 * 1024


internal const val TAIL_PROBE_BYTES = 32






internal fun tailIndexPlan(head: ByteArray, total: Long, block0End: Long, contentType: String?): TailPlan {
    if (total <= 0L) return TailPlan.None("empty file")
    if (head.size < 8) return TailPlan.None("head too small")
    return when (containerOf(head, contentType)) {
        Container.Mkv -> mkvPlan(head, total, block0End)
        Container.Mp4 -> mp4Walk(head, 0L, total, from = 0L, sawMdat = false, block0End = block0End)
        Container.Other -> TailPlan.None("container not handled")
    }
}


internal fun mp4PlanAfterProbe(probe: ByteArray, offset: Long, total: Long, block0End: Long): TailPlan =
    mp4Walk(probe, offset, total, from = offset, sawMdat = true, block0End = block0End)

private enum class Container { Mkv, Mp4, Other }

private val EBML_MAGIC = byteArrayOf(0x1A, 0x45, 0xDF.toByte(), 0xA3.toByte())

private fun containerOf(head: ByteArray, contentType: String?): Container {
    if (head.size >= 4 && (0 until 4).all { head[it] == EBML_MAGIC[it] }) return Container.Mkv
    if (head.size >= 8) {
        val type = String(head, 4, 4, Charsets.ISO_8859_1)
        if (type in MP4_TOP_TYPES) return Container.Mp4
    }
    return when (contentType?.lowercase()?.substringBefore(';')?.trim()) {
        "video/x-matroska", "video/webm", "audio/x-matroska", "application/x-matroska" -> Container.Mkv
        "video/mp4", "video/quicktime", "audio/mp4", "video/x-m4v" -> Container.Mp4
        else -> Container.Other
    }
}





private const val ID_SEGMENT = 0x18538067L
private const val ID_SEEK_HEAD = 0x114D9B74L
private const val ID_SEEK = 0x4DBBL
private const val ID_SEEK_ID = 0x53ABL
private const val ID_SEEK_POSITION = 0x53ACL
private const val ID_CUES = 0x1C53BB6BL

private fun mkvPlan(head: ByteArray, total: Long, block0End: Long): TailPlan {
    val end = head.size.toLong()
    var pos = 0L
    var segmentData = -1L

    var guard = 0
    while (pos < end && guard++ < 8) {
        val id = readElementId(head, pos) ?: return TailPlan.None("EBML header cut off")
        val size = readSize(head, pos + id.second) ?: return TailPlan.None("EBML size cut off")
        val dataStart = pos + id.second + size.second
        if (id.first == ID_SEGMENT) {
            segmentData = dataStart
            break
        }
        val body = size.first ?: return TailPlan.None("unknown-size element before the Segment")
        if (body < 0 || body > end - dataStart) return TailPlan.None("the EBML header runs past the head")
        pos = dataStart + body
    }
    if (segmentData < 0) return TailPlan.None("no Segment in the head")

    pos = segmentData
    guard = 0
    while (pos < end && guard++ < 16) {
        val id = readElementId(head, pos) ?: return TailPlan.None("Segment children cut off")
        val size = readSize(head, pos + id.second) ?: return TailPlan.None("Segment child size cut off")
        val dataStart = pos + id.second + size.second
        if (id.first == ID_SEEK_HEAD) {
            val bodyLen = size.first ?: return TailPlan.None("unknown-size SeekHead")
            val bodyEnd = if (bodyLen > end - dataStart) end else dataStart + bodyLen
            val cuesAt = seekEntryPosition(head, dataStart, bodyEnd) ?: return TailPlan.None("no Cues entry in the SeekHead")
            val cuesStart = segmentData + cuesAt
            if (cuesAt < 0 || cuesStart < 0 || cuesStart >= total) return TailPlan.None("Cues beyond the file")

            if (cuesStart < block0End) return TailPlan.None("Cues inside block 0")
            return TailPlan.Prefetch("MKV Cues", cuesStart, minOf(cuesStart + MKV_CUES_MAX, total))
        }
        if (id.first == ID_CUES) return TailPlan.None("no SeekHead, Cues is already in the head")
        val body = size.first ?: return TailPlan.None("unknown-size element before the SeekHead")
        if (body < 0 || body > end - dataStart) return TailPlan.None("an element before the SeekHead runs past the head")
        pos = dataStart + body
    }
    return TailPlan.None("no SeekHead in the head")
}


private fun seekEntryPosition(buf: ByteArray, from: Long, to: Long): Long? {
    val end = minOf(to, buf.size.toLong())
    var pos = from
    var guard = 0
    while (pos < end && guard++ < 64) {
        val id = readElementId(buf, pos) ?: return null
        val size = readSize(buf, pos + id.second) ?: return null
        val dataStart = pos + id.second + size.second
        val bodyLen = size.first ?: return null
        if (bodyLen < 0 || bodyLen > end - dataStart) return null
        val bodyEnd = dataStart + bodyLen
        if (id.first == ID_SEEK) seekFindCuesId(buf, dataStart, bodyEnd)?.let { return it }
        pos = bodyEnd
    }
    return null
}


private fun seekFindCuesId(buf: ByteArray, from: Long, to: Long): Long? {
    val end = minOf(to, buf.size.toLong())
    var pos = from
    var idBytes: ByteArray? = null
    var position: Long? = null
    var guard = 0
    while (pos < end && guard++ < 16) {
        val id = readElementId(buf, pos) ?: return null
        val size = readSize(buf, pos + id.second) ?: return null
        val dataStart = pos + id.second + size.second
        val bodyLen = size.first ?: return null
        if (bodyLen < 0 || bodyLen > end - dataStart) return null
        val bodyEnd = dataStart + bodyLen
        when (id.first) {
            ID_SEEK_ID -> if (bodyLen in 1..8) idBytes = buf.copyOfRange(dataStart.toInt(), bodyEnd.toInt())
            ID_SEEK_POSITION -> position = readUInt(buf, dataStart, bodyEnd)
        }
        pos = bodyEnd
    }
    val idv = idBytes ?: return null
    return if (idv.size == 4 && readElementId(idv, 0L)?.first == ID_CUES) position else null
}


private fun readElementId(buf: ByteArray, pos: Long): Pair<Long, Int>? {
    if (pos < 0 || pos >= buf.size) return null
    val i = pos.toInt()
    val first = buf[i].toInt() and 0xFF
    if (first == 0) return null
    val bytes = when {
        first and 0x80 != 0 -> 1
        first and 0x40 != 0 -> 2
        first and 0x20 != 0 -> 3
        first and 0x10 != 0 -> 4
        else -> return null
    }
    if (i + bytes > buf.size) return null
    var v = 0L
    for (k in 0 until bytes) v = (v shl 8) or (buf[i + k].toLong() and 0xFF)
    return v to bytes
}


private fun readSize(buf: ByteArray, pos: Long): Pair<Long?, Int>? {
    if (pos < 0 || pos >= buf.size) return null
    val i = pos.toInt()
    val first = buf[i].toInt() and 0xFF
    if (first == 0) return null
    var bytes = 1
    var mask = 0x80
    while (bytes <= 8 && (first and mask) == 0) {
        mask = mask shr 1
        bytes++
    }
    if (bytes > 8 || i + bytes > buf.size) return null
    var v = (first and (mask - 1)).toLong()
    var allOnes = v == (mask - 1).toLong()
    for (k in 1 until bytes) {
        val b = buf[i + k].toLong() and 0xFF
        v = (v shl 8) or b
        if (b != 0xFFL) allOnes = false
    }
    return (if (allOnes) null else v) to bytes
}

private fun readUInt(buf: ByteArray, from: Long, to: Long): Long? {
    if (from < 0 || to <= from || to - from > 8 || to > buf.size) return null
    var v = 0L
    for (i in from.toInt() until to.toInt()) v = (v shl 8) or (buf[i].toLong() and 0xFF)
    return v
}





private val MP4_TOP_TYPES = setOf("ftyp", "styp", "moov", "mdat", "free", "skip", "wide", "pnot", "uuid", "junk")

private class BoxHeader(val type: String, val size: Long, val headerLen: Int, val toEndOfFile: Boolean)


private sealed class BoxRead {
    class Ok(val box: BoxHeader) : BoxRead()
    object Missing : BoxRead()
    object Broken : BoxRead()
}




private fun boxHeader(buf: ByteArray, bufBase: Long, pos: Long): BoxRead {
    val off = pos - bufBase
    if (off < 0 || off >= buf.size) return BoxRead.Missing
    val i = off.toInt()
    if (i + 8 > buf.size) return BoxRead.Missing
    fun u32(at: Int): Long = ((buf[at].toLong() and 0xFF) shl 24) or ((buf[at + 1].toLong() and 0xFF) shl 16) or
        ((buf[at + 2].toLong() and 0xFF) shl 8) or (buf[at + 3].toLong() and 0xFF)
    val size = u32(i)
    val type = String(buf, i + 4, 4, Charsets.ISO_8859_1)
    if (size == 1L) {
        if (i + 16 > buf.size) return BoxRead.Missing
        var large = 0L
        for (k in 0 until 8) large = (large shl 8) or (buf[i + 8 + k].toLong() and 0xFF)
        if (large < 16) return BoxRead.Broken
        return BoxRead.Ok(BoxHeader(type, large, 16, toEndOfFile = false))
    }
    if (size == 0L) return BoxRead.Ok(BoxHeader(type, 0, 8, toEndOfFile = true))
    if (size < 8) return BoxRead.Broken
    return BoxRead.Ok(BoxHeader(type, size, 8, toEndOfFile = false))
}

private fun mp4Walk(buf: ByteArray, bufBase: Long, total: Long, from: Long, sawMdat: Boolean, block0End: Long): TailPlan {
    var pos = from
    var mdatSeen = sawMdat
    var guard = 0
    while (pos < total && guard++ < 64) {
        if (pos < 0) return TailPlan.None("broken box position")
        val read = boxHeader(buf, bufBase, pos)
        val box = when (read) {
            is BoxRead.Broken -> return TailPlan.None("broken box header at $pos")

            BoxRead.Missing -> return if (mdatSeen) TailPlan.Probe(pos, TAIL_PROBE_BYTES) else TailPlan.None("box walk cut off")
            is BoxRead.Ok -> read.box
        }
        when {
            box.type == "moov" -> {
                if (!mdatSeen) return TailPlan.None("faststart (moov before mdat)")

                if (pos < block0End) return TailPlan.None("moov inside block 0")
                val boxEnd = if (box.toEndOfFile) total else pos + box.size
                if (boxEnd < pos) return TailPlan.None("broken moov size")
                return TailPlan.Prefetch("MP4 moov", pos, minOf(minOf(boxEnd, total), pos + MP4_MOOV_MAX))
            }
            box.type == "mdat" -> {
                if (box.toEndOfFile) return TailPlan.None("mdat runs to the end of the file")
                if (box.size < 8 || box.size > total - pos) return TailPlan.None("broken mdat size")
                val next = pos + box.size
                if (next >= total) return TailPlan.None("mdat is the last box")
                mdatSeen = true
                pos = next
            }
            box.toEndOfFile -> return TailPlan.None("box ${box.type} runs to the end of the file")
            box.size > total - pos -> return TailPlan.None("box ${box.type} runs past the end of the file")
            else -> pos += box.size
        }
    }
    return TailPlan.None("no moov after mdat")
}