package com.gugaart.ui.tvbox

import com.gugaart.tvbox.TvBoxConfig
import kotlin.concurrent.Volatile












class TvBoxNames(all: Collection<String>) {
    private class Name(val display: String, val group: String?)


    private val shared: Map<String, Int> = HashMap<String, Int>().also { m ->
        for (n in all) for (p in parts(n)) m[p] = (m[p] ?: 0) + 1
    }
    private val names = HashMap<String, Name>()


    private val taken: Map<String, Int> = all.distinct().groupingBy { name(it).display }.eachCount()


    fun display(name: String): String = name(name).display


    fun group(name: String): String? = name(name).group


    fun label(name: String): String {
        val n = name(name)
        return if (n.group != null && (taken[n.display] ?: 0) > 1) "${n.display} · ${n.group}" else n.display
    }

    private fun name(raw: String): Name = names.getOrPut(raw) {
        val parts = parts(raw)
        when (parts.size) {
            0 -> Name(NAMELESS, null)
            1 -> Name(parts[0], null)
            else -> {
                val group = groupOf(parts)
                Name(join(if (group == null) parts else parts - group), group)
            }
        }
    }


    private fun groupOf(parts: List<String>): String? {
        if (parts.none { (shared[it] ?: 0) >= 2 }) return null

        return parts.withIndex().filter { (_, p) -> (shared[p] ?: 0) >= 2 || p.uppercase() in KNOWN }
            .maxWithOrNull(compareBy({ it.value.uppercase() in KNOWN }, { shared[it.value] ?: 0 }, { it.index }))?.value
    }

    companion object {
        private const val NAMELESS = "没写名字的站"


        private val KNOWN = setOf(
            "4K", "1080P", "秒播", "影视", "电影", "追剧", "动漫", "短剧", "漫短", "听书", "音乐", "电台", "体育", "直播", "儿歌", "少儿", "戏曲", "小品", "采集", "搜索", "盘搜", "网盘", "磁力", "教学",
        )

        private val BARS = charArrayOf('┃', '｜', '|', '│', '丨', '‖', '¦')
        private const val OPEN = "【〖「『〔［[（({《〈＜<"
        private const val CLOSE = "】〗」』〕］]）)}》〉＞>"
        private const val EDGE = "-_—–~～·•.。,，:：;；=^`'\"/\\ \u3000"


        private const val PAIRED = "+!！*#"


        @Volatile
        private var memo: Pair<TvBoxConfig, TvBoxNames>? = null


        fun of(config: TvBoxConfig): TvBoxNames = memo?.takeIf { it.first === config }?.second ?: TvBoxNames(config.sites.map { it.name }).also { memo = config to it }


        internal fun parts(raw: String): List<String> {
            val sb = StringBuilder()
            var i = 0
            while (i < raw.length) {
                val c = raw[i]
                if (c.isHighSurrogate() && i + 1 < raw.length && raw[i + 1].isLowSurrogate()) {
                    val cp = 0x10000 + ((c.code - 0xD800) shl 10) + (raw[i + 1].code - 0xDC00)

                    if (cp in 0x20000..0x3FFFF || cp in 0x1D400..0x1D7FF) sb.append(c).append(raw[i + 1])
                    i += 2
                    continue
                }
                i++
                when {
                    c.isSurrogate() || isPictograph(c.code) -> {}
                    c in BARS -> sb.append('\n')
                    c in OPEN -> if (closes(raw, i, c)) sb.append('\n')
                    c in CLOSE -> sb.append('\n')
                    else -> sb.append(c)
                }
            }
            return sb.split('\n').map(::tidy).filter { it.isNotEmpty() }.distinct()
        }

        private fun tidy(half: String): String {
            val s = half.replace(SPACES, " ").trim { it in EDGE }
            return if (s.isNotEmpty() && s[0] in PAIRED) s.trim { it in EDGE || it in PAIRED } else s
        }

        private val SPACES = Regex("[\\s\\u3000]+")


        private fun closes(raw: String, from: Int, open: Char): Boolean = raw.indexOf(CLOSE[OPEN.indexOf(open)], from) >= 0


        private fun isPictograph(c: Int): Boolean = c in 0x2190..0x21FF || c in 0x2300..0x23FF || c in 0x25A0..0x27BF || c in 0x2900..0x297F || c in 0x2B00..0x2BFF ||
            c in 0xFE00..0xFE0F || c in 0x200B..0x200F || c in 0x2060..0x206F || c == 0xFEFF || c == 0x20E3 || c == 0x3030 || c == 0x303D || c == 0x3297 || c == 0x3299 || c in 0xE000..0xF8FF || c == 0x00A9 || c == 0x00AE || c == 0x2122


        private fun join(parts: List<String>): String = buildString {
            for (p in parts) {
                if (isNotEmpty() && !(last().code in CJK && p.first().code in CJK)) append(' ')
                append(p)
            }
        }

        private val CJK = 0x3400..0x9FFF
    }
}
