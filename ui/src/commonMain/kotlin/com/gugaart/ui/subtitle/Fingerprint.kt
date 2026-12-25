package com.gugaart.ui.subtitle

/*
 * 移植自 MeiamSubtitles（https://github.com/91270/MeiamSubtitles ，提交 b0427939，Apache License 2.0，Copyright Meiam）：
 *  - 迅雷 CID：`Emby.MeiamSub.Thunder/ThunderProvider.cs` 的 `GetCidByFileAsync`；
 *  - 射手哈希：`Emby.MeiamSub.Shooter/ShooterProvider.cs` 的 `ComputeFileHashAsync`。
 * 改动：只描述要读文件的哪几段，字节由调用方经 HTTP Range 取来。
 */





data class ByteSpan(val offset: Long, val length: Int) {
    val end: Long get() = offset + length

    fun contains(o: ByteSpan): Boolean = o.offset >= offset && o.end <= end
}


data class FilePrints(val size: Long, val thunderCid: String?, val shooterHash: String?)

object Fingerprint {

    const val CID_BLOCK = 0x5000
    const val CID_WHOLE_BELOW = 0xF000L


    const val SHOOTER_BLOCK = 4096
    const val SHOOTER_MIN = 8L * 1024


    fun thunderSpans(size: Long): List<ByteSpan> = when {
        size <= 0 -> emptyList()
        size < CID_WHOLE_BELOW -> listOf(ByteSpan(0, size.toInt()))
        else -> listOf(ByteSpan(0, CID_BLOCK), ByteSpan(size / 3, CID_BLOCK), ByteSpan(size - CID_BLOCK, CID_BLOCK))
    }


    fun shooterSpans(size: Long): List<ByteSpan> = if (size < SHOOTER_MIN) emptyList() else listOf(
        ByteSpan(4L * 1024, SHOOTER_BLOCK),
        ByteSpan(size / 3 * 2, SHOOTER_BLOCK),
        ByteSpan(size / 3, SHOOTER_BLOCK),
        ByteSpan(size - SHOOTER_MIN, SHOOTER_BLOCK),
    )





    fun plan(size: Long): List<ByteSpan> {
        val spans = thunderSpans(size).toMutableList()
        for (s in shooterSpans(size)) if (spans.none { it.contains(s) }) spans += s
        return spans
    }


    fun slice(got: Map<ByteSpan, ByteArray>, need: ByteSpan): ByteArray? {
        for ((span, bytes) in got) {
            if (!span.contains(need) || bytes.size < span.length) continue
            val from = (need.offset - span.offset).toInt()
            return bytes.copyOfRange(from, from + need.length)
        }
        return null
    }


    fun thunderCid(blocks: List<ByteArray>): String {
        val all = ByteArray(blocks.sumOf { it.size })
        var off = 0
        for (b in blocks) {
            b.copyInto(all, off)
            off += b.size
        }
        return Hashes.hex(Hashes.sha1(all), upper = true)
    }


    fun shooterHash(blocks: List<ByteArray>): String = blocks.joinToString(";") { Hashes.hex(Hashes.md5(it), upper = false) }


    fun prints(size: Long, got: Map<ByteSpan, ByteArray>): FilePrints {
        val cidBlocks = thunderSpans(size).map { slice(got, it) }
        val shooterBlocks = shooterSpans(size).map { slice(got, it) }
        return FilePrints(
            size,
            thunderCid = cidBlocks.takeIf { it.isNotEmpty() && it.all { b -> b != null } }?.let { thunderCid(it.filterNotNull()) },
            shooterHash = shooterBlocks.takeIf { it.isNotEmpty() && it.all { b -> b != null } }?.let { shooterHash(it.filterNotNull()) },
        )
    }





    suspend fun compute(knownSize: Long?, read: suspend (ByteSpan) -> RangeBytes?): FilePrints? {
        val head = read(ByteSpan(0, CID_BLOCK)) ?: return null
        val size = head.total ?: knownSize ?: return null
        if (size <= 0) return null
        val got = LinkedHashMap<ByteSpan, ByteArray>()

        val headSpan = ByteSpan(0, minOf(CID_BLOCK.toLong(), size).toInt())
        if (head.bytes.size >= headSpan.length) got[headSpan] = head.bytes.copyOf(headSpan.length)
        for (s in plan(size)) {
            if (got.keys.any { it.contains(s) }) continue
            val r = read(s) ?: return null
            if (r.bytes.size < s.length) return null
            got[s] = r.bytes.copyOf(s.length)
        }
        return prints(size, got)
    }
}


class RangeBytes(val bytes: ByteArray, val total: Long?)
