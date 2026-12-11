package com.gugaart.ui.subtitle

/*
 * 压缩包里的字幕（2.2）：字幕站常把一套字幕打成 zip（简 / 繁 / 双语，或者一季每集一份）。这里在内存里读 zip
 * （中央目录 + 存储 / deflate 两种；加密的、ZIP64 跳过），挑出 srt / ass / ssa，按「是不是这一集」「是不是简体」排好。
 * 解压交给平台的 zlib（[inflateRaw]）。rar / 7z 认得出、解不开（说一句）。纯函数，有单测。
 */

/** 原始 deflate（没有 zlib 头）解成 [expectedSize] 字节；坏数据 / 长度对不上 = null。 */
expect fun inflateRaw(data: ByteArray, expectedSize: Int): ByteArray?

/** 包里的一份字幕。 */
data class ArchiveSub(val name: String, val text: String, val format: SubFormat)

class ArchiveException(message: String) : Exception(message)

object SubtitleArchive {
    const val MAX_ENTRY = 8 shl 20
    const val MAX_TOTAL = 32 shl 20
    const val MAX_SUBS = 8

    fun isZip(b: ByteArray): Boolean = b.size >= 4 && b[0] == 'P'.code.toByte() && b[1] == 'K'.code.toByte() && b[2] == 3.toByte() && b[3] == 4.toByte()

    /** rar / 7z：认得出，解不开。 */
    fun unsupportedKind(b: ByteArray): String? = when {
        b.size >= 4 && b[0] == 'R'.code.toByte() && b[1] == 'a'.code.toByte() && b[2] == 'r'.code.toByte() && b[3] == '!'.code.toByte() -> "rar"
        b.size >= 6 && b[0] == '7'.code.toByte() && b[1] == 'z'.code.toByte() && (b[2].toInt() and 0xFF) == 0xBC && (b[3].toInt() and 0xFF) == 0xAF -> "7z"
        else -> null
    }

    private fun u16(b: ByteArray, at: Int): Int = (b[at].toInt() and 0xFF) or ((b[at + 1].toInt() and 0xFF) shl 8)
    private fun u32(b: ByteArray, at: Int): Long = u16(b, at).toLong() or (u16(b, at + 2).toLong() shl 16)

    private fun entryName(raw: ByteArray, utf8Flag: Boolean): String {
        if (utf8Flag) return raw.decodeToString()
        return try {
            raw.decodeToString(throwOnInvalidSequence = true)
        } catch (_: CharacterCodingException) {
            decodeGb18030(raw) ?: raw.decodeToString()
        }
    }

    /** zip 里的文件：名字 → 解开的字节（只要 [want] 说要的）。 */
    fun unzip(b: ByteArray, want: (String) -> Boolean): List<Pair<String, ByteArray>> {
        if (!isZip(b)) throw ArchiveException("不是 zip")
        // 中央目录的结尾（最后 22 + 注释 ≤ 65535 字节里找签名）
        var eocd = -1
        var i = b.size - 22
        val stop = maxOf(0, b.size - 22 - 65_535)
        while (i >= stop) {
            if (u32(b, i) == 0x06054b50L) {
                eocd = i
                break
            }
            i--
        }
        if (eocd < 0) throw ArchiveException("压缩包不完整")
        val count = u16(b, eocd + 10)
        var at = u32(b, eocd + 16).toInt()
        val out = ArrayList<Pair<String, ByteArray>>()
        var total = 0L
        repeat(count) {
            if (at < 0 || at + 46 > b.size || u32(b, at) != 0x02014b50L) return out
            val flags = u16(b, at + 8)
            val method = u16(b, at + 10)
            val comp = u32(b, at + 20)
            val size = u32(b, at + 24)
            val nameLen = u16(b, at + 28)
            val extraLen = u16(b, at + 30)
            val commentLen = u16(b, at + 32)
            val local = u32(b, at + 42)
            if (at + 46 + nameLen > b.size) return out
            val name = entryName(b.copyOfRange(at + 46, at + 46 + nameLen), flags and 0x800 != 0)
            at += 46 + nameLen + extraLen + commentLen
            val encrypted = flags and 1 != 0
            val zip64 = comp == 0xFFFFFFFFL || size == 0xFFFFFFFFL || local == 0xFFFFFFFFL
            if (encrypted || zip64 || name.endsWith("/") || !want(name)) return@repeat
            if (size > MAX_ENTRY || total + size > MAX_TOTAL) return@repeat
            val l = local.toInt()
            if (l + 30 > b.size || u32(b, l) != 0x04034b50L) return@repeat
            val start = l + 30 + u16(b, l + 26) + u16(b, l + 28)
            val end = start + comp.toInt()
            if (start < 0 || end > b.size) return@repeat
            val data = b.copyOfRange(start, end)
            val bytes = when (method) {
                0 -> data.takeIf { it.size.toLong() == size }
                8 -> inflateRaw(data, size.toInt())
                else -> null
            } ?: return@repeat
            total += bytes.size
            out += name to bytes
        }
        return out
    }

    private val SKIP = Regex("""(^|/)(__MACOSX/|\._)""")

    /** 包里的字幕（srt / ass / ssa，解得出文字的）；不是 zip / 解不开抛 [ArchiveException]（一句给人看的话）。 */
    fun subtitles(b: ByteArray): List<ArchiveSub> {
        unsupportedKind(b)?.let { throw ArchiveException("$it 压缩包解不开，只认 zip") }
        val files = unzip(b) { n -> !SKIP.containsMatchIn(n) && SubFormat.of(n.substringAfterLast('.', "")) != null }
        val subs = files.mapNotNull { (name, bytes) ->
            val format = SubFormat.of(name.substringAfterLast('.')) ?: return@mapNotNull null
            val text = (SubtitleText.decode(bytes, format) as? DecodedSubtitle.Ok)?.text ?: return@mapNotNull null
            ArchiveSub(name.substringAfterLast('/'), text, format)
        }
        if (subs.isEmpty()) throw ArchiveException("压缩包里没有字幕")
        return subs
    }

    private fun episodeTokens(season: Int?, episode: Int): List<Regex> {
        val e2 = episode.toString().padStart(2, '0')
        val list = ArrayList<Regex>()
        if (season != null) list += Regex("""s0*$season[ ._-]?e0*$episode(?!\d)""", RegexOption.IGNORE_CASE)
        list += Regex("""(?<![a-z\d])e[p]?0*$episode(?!\d)""", RegexOption.IGNORE_CASE)
        list += Regex("""第\s*0*$episode\s*[集话話]""")
        list += Regex("""[\[【(（]\s*$e2\s*[\]】)）]""")
        list += Regex("""(?<![\d.])${e2}(?![\d.p])""")
        return list
    }

    private val SIMPLIFIED = Regex("""简|簡体|chs|\.sc\.|[._\- \[]sc[._\- \]]|zh-?hans|gb""", RegexOption.IGNORE_CASE)
    private val TRADITIONAL = Regex("""繁|cht|\.tc\.|[._\- \[]tc[._\- \]]|zh-?hant|big5""", RegexOption.IGNORE_CASE)
    private val BILINGUAL = Regex("""双语|雙語|中英|简英|chs&eng|chs\.eng|chs_eng""", RegexOption.IGNORE_CASE)

    /**
     * 排序（最合适的在前），最多 [MAX_SUBS] 份：剧集里有写着「这一集」的，就只留这几份（一季的包不全塞进来）；
     * 再按 简体 / 双语 优先、繁体靠后。
     */
    fun rank(subs: List<ArchiveSub>, season: Int?, episode: Int?): List<ArchiveSub> {
        val mine = if (episode != null) {
            val tokens = episodeTokens(season, episode)
            subs.filter { s -> tokens.any { it.containsMatchIn(s.name) } }.ifEmpty { subs }
        } else subs
        fun score(s: ArchiveSub): Int = (if (SIMPLIFIED.containsMatchIn(s.name)) 4 else 0) +
            (if (BILINGUAL.containsMatchIn(s.name)) 2 else 0) -
            (if (TRADITIONAL.containsMatchIn(s.name) && !SIMPLIFIED.containsMatchIn(s.name)) 3 else 0)
        return mine.sortedWith(compareByDescending<ArchiveSub> { score(it) }.thenBy { it.name }).take(MAX_SUBS)
    }
}
