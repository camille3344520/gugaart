package com.gugaart.ui.subtitle

/*
 * 字幕的一句一句（2.2 AI 翻译用）：SRT / ASS 读成 [Cue]，再写回 SRT。只管时间和文字；ASS 的样式、特效标签不要
 * （翻出来的是一条新的纯文字字幕）。纯函数，有单测。
 */

/** 一句字幕：[text] 里多行用 `\n`。 */
data class Cue(val startMs: Long, val endMs: Long, val text: String)

object SubtitleCues {
    private val SRT_TIME = Regex("""(\d{1,2}):(\d{2}):(\d{2})[,.](\d{1,3})""")
    private val ASS_TIME = Regex("""(\d+):(\d{2}):(\d{2})[.:](\d{1,3})""")
    private val HTML_TAG = Regex("""</?[a-zA-Z][^>]*>""")
    private val ASS_TAG = Regex("""\{[^}]*\}""")

    fun parse(text: String, format: SubFormat): List<Cue> = when (format) {
        SubFormat.Srt -> srt(text)
        SubFormat.Ass, SubFormat.Ssa -> ass(text)
    }

    private fun ms(m: MatchResult, fracDigits: Int = m.groupValues[4].length): Long {
        val (h, mi, s, f) = m.destructured
        val frac = f.toLong() * when (fracDigits) {
            1 -> 100
            2 -> 10
            else -> 1
        }
        return ((h.toLong() * 60 + mi.toLong()) * 60 + s.toLong()) * 1000 + frac
    }

    private fun srt(text: String): List<Cue> {
        val out = ArrayList<Cue>()
        val lines = text.replace("\r\n", "\n").replace('\r', '\n').split('\n')
        var i = 0
        while (i < lines.size) {
            val line = lines[i]
            if ("-->" !in line) {
                i++
                continue
            }
            val times = SRT_TIME.findAll(line).toList()
            i++
            val body = StringBuilder()
            while (i < lines.size && lines[i].isNotBlank()) {
                // 下一块的编号行紧跟着时间行（没有空行隔开）：不算正文
                if (i + 1 < lines.size && "-->" in lines[i + 1] && lines[i].trim().all { it.isDigit() }) break
                if (body.isNotEmpty()) body.append('\n')
                body.append(lines[i].trim())
                i++
            }
            if (times.size < 2) continue
            val t = body.toString().replace(HTML_TAG, "").replace(ASS_TAG, "").trim()
            if (t.isNotEmpty()) out += Cue(ms(times[0]), ms(times[1]), t)
        }
        return out.sortedBy { it.startMs }
    }

    private fun ass(text: String): List<Cue> {
        val out = ArrayList<Cue>()
        var fields = listOf("layer", "start", "end", "style", "name", "marginl", "marginr", "marginv", "effect", "text")
        var events = false
        for (raw in text.lineSequence()) {
            val line = raw.trim()
            if (line.startsWith("[")) {
                events = line.equals("[Events]", ignoreCase = true)
                continue
            }
            if (!events) continue
            if (line.startsWith("Format:", ignoreCase = true)) {
                fields = line.substringAfter(':').split(',').map { it.trim().lowercase() }
                continue
            }
            if (!line.startsWith("Dialogue:", ignoreCase = true)) continue
            val parts = line.substringAfter(':').split(',', limit = fields.size)
            if (parts.size < fields.size) continue
            fun f(name: String) = fields.indexOf(name).takeIf { it >= 0 }?.let { parts[it].trim() }
            val start = f("start")?.let { ASS_TIME.matchEntire(it) } ?: continue
            val end = f("end")?.let { ASS_TIME.matchEntire(it) } ?: continue
            val body = parts[fields.indexOf("text").takeIf { it >= 0 } ?: continue]
                .replace(ASS_TAG, "")
                .replace("\\N", "\n").replace("\\n", "\n").replace("\\h", " ")
                .lines().joinToString("\n") { it.trim() }.trim()
            if (body.isNotEmpty()) out += Cue(ms(start), ms(end), body)
        }
        // 特效字幕常把同一句拆成几层：同时间同文字的只留一句
        return out.distinctBy { Triple(it.startMs, it.endMs, it.text) }.sortedBy { it.startMs }
    }

    private fun stamp(ms: Long): String {
        val v = ms.coerceAtLeast(0)
        val h = v / 3_600_000
        val m = v / 60_000 % 60
        val s = v / 1000 % 60
        val f = v % 1000
        return "${pad(h, 2)}:${pad(m, 2)}:${pad(s, 2)},${pad(f, 3)}"
    }

    private fun pad(v: Long, n: Int) = v.toString().padStart(n, '0')

    fun toSrt(cues: List<Cue>): String = buildString {
        cues.forEachIndexed { i, c ->
            append(i + 1).append('\n')
            append(stamp(c.startMs)).append(" --> ").append(stamp(c.endMs)).append('\n')
            append(c.text).append("\n\n")
        }
    }
}
