package com.gugaart.ui.subtitle

import com.gugaart.ui.search.SearchFold

/**
 * 字幕繁 → 简（2.2）：搜索用的单字表（[SearchFold.simplify]，2966 字）+ 字幕里常见、单字表处理不好的几个词。
 * 只转字，不换用词（「軟體」→「软体」，不改成「软件」）。纯函数，有单测。
 */
object ChineseConvert {
    /** 先认词（最长 2 字）：这些词按这里写的出；其余按单字。值已经是简体。 */
    private val PHRASES: Map<String, String> = mapOf(
        "瞭解" to "了解", "明瞭" to "明了", "甚麼" to "什么", "甚麽" to "什么",
        "藉口" to "借口", "憑藉" to "凭借", "藉由" to "借由", "藉著" to "借着",
        // 「著」一般是「着」（看著、跟著），这些词里留着
        "著名" to "著名", "著作" to "著作", "顯著" to "显著", "土著" to "土著", "名著" to "名著", "原著" to "原著", "編著" to "编著",
        "著者" to "著者", "著稱" to "著称", "昭著" to "昭著", "卓著" to "卓著", "論著" to "论著", "專著" to "专著", "巨著" to "巨著",
        // 「乾」一般是「干」，这些词里留着
        "乾隆" to "乾隆", "乾坤" to "乾坤", "乾清" to "乾清",
    )

    /** 单字表没有、字幕里又常见的。 */
    private val CHARS: Map<Char, Char> = mapOf('著' to '着', '妳' to '你', '衹' to '只')

    private fun one(c: Char): Char = CHARS[c] ?: SearchFold.simplify(c)

    /** 一段文字转成简体。 */
    fun toSimplified(s: String): String {
        val out = StringBuilder(s.length)
        var i = 0
        while (i < s.length) {
            if (i + 1 < s.length) {
                val p = PHRASES[s.substring(i, i + 2)]
                if (p != null) {
                    out.append(p)
                    i += 2
                    continue
                }
            }
            out.append(one(s[i]))
            i++
        }
        return out.toString()
    }

    /** 有几个字会被换掉（0 = 已经是简体，或者不是中文）。 */
    fun changedChars(s: String): Int {
        val t = toSimplified(s)
        if (t.length != s.length) return 1
        var n = 0
        for (i in s.indices) if (s[i] != t[i]) n++
        return n
    }

    /**
     * 整个字幕文件转成简体。SRT：全文（时间行没有汉字）。ASS / SSA：只转 `Dialogue:` 行的正文（第 10 列），
     * 样式名、字体名（「微軟正黑體」这种）不动，不然字体就找不着了。
     */
    fun subtitle(text: String, format: SubFormat): String = when (format) {
        SubFormat.Srt -> toSimplified(text)
        SubFormat.Ass, SubFormat.Ssa -> text.lineSequence().joinToString("\n") { line ->
            if (!line.startsWith("Dialogue:")) return@joinToString line
            var commas = 0
            var at = -1
            for (i in line.indices) if (line[i] == ',') {
                commas++
                if (commas == 9) {
                    at = i
                    break
                }
            }
            if (at < 0) line else line.substring(0, at + 1) + toSimplified(line.substring(at + 1))
        }
    }
}
