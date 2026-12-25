package com.gugaart.ui.subtitle

import kotlin.math.abs
import kotlin.math.roundToInt












data class DanmakuVerdict(val isDanmaku: Boolean, val reason: String)


const val DANMAKU_LABEL = "这是弹幕，不是字幕"

object DanmakuSniff {

    const val MIN_ASS_LINES = 20


    const val FLY_SHARE = 0.5


    const val SIGNED_FLY_SHARE = 0.3


    const val DEFAULT_PLAY_RES_X = 384.0


    const val MIN_SRT_CUES = 20


    const val SRT_PER_MINUTE = 30.0


    const val SRT_OVERLAP_SHARE = 0.5


    const val SRT_OVERLAP_MS = 500L






    val SIGNATURES = listOf(
        "AcplayDefault",
        "Danmaku2ASS",
        "DanmakuFactory",
        "biliass",
        "Niconvert",
        "BiliLocal",
        "ASS Danmaku",
        "danmu2ass",
        "DanmakuConverter",
    )


    fun judge(text: String, format: SubFormat? = null): DanmakuVerdict {
        val ass = text.contains("[Events]", ignoreCase = true) || DIALOGUE_HEAD.containsMatchIn(text)
        return when {
            ass -> judgeAss(text)
            "-->" in text -> judgeSrt(text)
            format == SubFormat.Srt -> judgeSrt(text)
            else -> DanmakuVerdict(false, "认不出格式，不判")
        }
    }



    fun judgeAss(text: String): DanmakuVerdict {
        var section = ""
        var playResX: Double? = null
        val info = StringBuilder()
        val styles = ArrayList<String>()
        var fields = 10
        var dialogues = 0
        var flying = 0
        for (raw in text.lineSequence()) {
            val line = raw.trim().trimStart('\uFEFF')
            if (line.startsWith("[") && line.endsWith("]")) {
                section = line.lowercase()
                continue
            }
            when {
                section == "[script info]" -> {
                    info.append(line).append('\n')
                    if (line.startsWith("PlayResX", ignoreCase = true)) {
                        playResX = line.substringAfter(':').trim().toDoubleOrNull()?.takeIf { it > 0 }
                    }
                }
                section.contains("styles") -> if (line.startsWith("Style:", ignoreCase = true)) {
                    styles += line.substringAfter(':').substringBefore(',').trim()
                }

                else -> when {
                    line.startsWith("Format:", ignoreCase = true) && section == "[events]" ->
                        fields = line.substringAfter(':').split(',').size.coerceAtLeast(1)
                    line.startsWith("Dialogue:", ignoreCase = true) -> {
                        dialogues++
                        val body = line.substringAfter(':').split(',', limit = fields).last()
                        if (isFlyingLine(body, playResX ?: DEFAULT_PLAY_RES_X)) flying++
                    }
                }
            }
        }
        val signature = signatureOf(info.toString(), styles)
        if (dialogues == 0) return DanmakuVerdict(false, "ASS：没有对白")
        val share = flying.toDouble() / dialogues
        val pct = "${(share * 100).roundToInt()}%"
        val res = if (playResX != null) "PlayResX ${playResX.toInt()}" else "没写 PlayResX（按 384 放宽）"
        return when {
            dialogues >= MIN_ASS_LINES && share > FLY_SHARE ->
                DanmakuVerdict(true, "ASS：$dialogues 条对白里 $flying 条横向飘过（$pct，$res）" + (signature?.let { "，签名 $it" } ?: ""))
            signature != null && flying > 0 && share >= SIGNED_FLY_SHARE ->
                DanmakuVerdict(true, "ASS：弹幕工具签名 $signature，横向飘过 $flying / $dialogues（$pct）")
            dialogues < MIN_ASS_LINES && signature == null ->
                DanmakuVerdict(false, "ASS：对白只有 $dialogues 条（少于 $MIN_ASS_LINES 条不判）")
            else -> DanmakuVerdict(false, "ASS：$dialogues 条对白，横向飘过 $flying 条（$pct）" + (signature?.let { "，签名 $it 但飘过的不够三成" } ?: ""))
        }
    }


    fun signatureOf(scriptInfo: String, styleNames: List<String>): String? =
        SIGNATURES.firstOrNull { sig -> styleNames.any { it.contains(sig, ignoreCase = true) } || scriptInfo.contains(sig, ignoreCase = true) }





    fun isFlyingLine(body: String, resX: Double): Boolean {
        if (KARAOKE.containsMatchIn(body)) return false
        val m = MOVE.find(body) ?: return false
        val (x1, y1, x2, y2) = m.destructured.toList().map { it.toDouble() }
        return isFlyBy(x1, y1, x2, y2, resX)
    }

    fun isFlyBy(x1: Double, y1: Double, x2: Double, y2: Double, resX: Double): Boolean {
        if (abs(y1 - y2) > 0.5) return false
        if (x1 <= x2) return false
        if (x1 - x2 < resX * 0.5) return false
        return x1 >= resX || x2 < 0
    }




    data class Cue(val start: Long, val end: Long)

    fun judgeSrt(text: String): DanmakuVerdict {
        val cues = SRT_TIME.findAll(text).map { m ->
            val g = m.groupValues
            Cue(clock(g[1], g[2], g[3], g[4]), clock(g[5], g[6], g[7], g[8]))
        }.filter { it.end >= it.start }.sortedBy { it.start }.toList()

        val groups = ArrayList<Cue>(cues.size)
        for (c in cues) if (groups.lastOrNull() != c) groups += c
        val n = groups.size
        if (n < MIN_SRT_CUES) return DanmakuVerdict(false, "SRT：只有 $n 条（少于 $MIN_SRT_CUES 条不判）")
        val span = (groups.maxOf { it.end } - groups.first().start).coerceAtLeast(60_000L)
        val perMinute = n * 60_000.0 / span
        var overlaps = 0
        for (i in 1 until n) {
            val prev = groups[i - 1]
            val cur = groups[i]
            if (cur.start > prev.start && prev.end - cur.start >= SRT_OVERLAP_MS) overlaps++
        }
        val share = overlaps.toDouble() / (n - 1)
        val why = "SRT：$n 条，每分钟 ${perMinute.roundToInt()} 条，${(share * 100).roundToInt()}% 和前一条重叠"
        return DanmakuVerdict(perMinute >= SRT_PER_MINUTE && share > SRT_OVERLAP_SHARE, why)
    }

    private fun clock(h: String, m: String, s: String, ms: String): Long =
        ((h.toLong() * 60 + m.toLong()) * 60 + s.toLong()) * 1000 + ms.padEnd(3, '0').take(3).toLong()







    fun nameLooksLikeDanmaku(name: String): Boolean =
        "弹幕" in name || "彈幕" in name || name.contains("danmaku", ignoreCase = true) || AV_ID.containsMatchIn(name) || BV_ID.containsMatchIn(name)

    private const val NUM = """(-?\d+(?:\.\d+)?)"""
    private val MOVE = Regex("""\\move\(\s*$NUM\s*,\s*$NUM\s*,\s*$NUM\s*,\s*$NUM""", RegexOption.IGNORE_CASE)
    private val KARAOKE = Regex("""\\[kK][fo]?\d""")
    private val DIALOGUE_HEAD = Regex("""^\s*Dialogue:""", setOf(RegexOption.IGNORE_CASE, RegexOption.MULTILINE))
    private val SRT_TIME = Regex("""(\d{1,2}):(\d{2}):(\d{2})[,.](\d{1,3})\s*-->\s*(\d{1,2}):(\d{2}):(\d{2})[,.](\d{1,3})""")
    private val AV_ID = Regex("""(^|[^A-Za-z0-9])[aA][vV]\d{5,}""")
    private val BV_ID = Regex("""(^|[^A-Za-z0-9])BV1[0-9A-Za-z]{9}([^0-9A-Za-z]|$)""")
}





object DanmakuCache {
    const val MAX = 300
    private val map = LinkedHashMap<String, DanmakuVerdict>()

    fun get(url: String): DanmakuVerdict? = runCatching { map[url] }.getOrNull()

    fun put(url: String, v: DanmakuVerdict) {

        runCatching {
            map.remove(url)
            map[url] = v
            while (map.size > MAX) map.remove(map.keys.first())
        }
    }

    fun clear() {
        runCatching { map.clear() }
    }
}
