package com.gugaart.ui.subtitle

import com.gugaart.ui.search.SearchFold





object ChineseConvert {

    private val PHRASES: Map<String, String> = mapOf(
        "瞭解" to "了解", "明瞭" to "明了", "甚麼" to "什么", "甚麽" to "什么",
        "藉口" to "借口", "憑藉" to "凭借", "藉由" to "借由", "藉著" to "借着",

        "著名" to "著名", "著作" to "著作", "顯著" to "显著", "土著" to "土著", "名著" to "名著", "原著" to "原著", "編著" to "编著",
        "著者" to "著者", "著稱" to "著称", "昭著" to "昭著", "卓著" to "卓著", "論著" to "论著", "專著" to "专著", "巨著" to "巨著",

        "乾隆" to "乾隆", "乾坤" to "乾坤", "乾清" to "乾清",
    )


    private val CHARS: Map<Char, Char> = mapOf('著' to '着', '妳' to '你', '衹' to '只')

    private fun one(c: Char): Char = CHARS[c] ?: SearchFold.simplify(c)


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


    fun changedChars(s: String): Int {
        val t = toSimplified(s)
        if (t.length != s.length) return 1
        var n = 0
        for (i in s.indices) if (s[i] != t[i]) n++
        return n
    }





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
