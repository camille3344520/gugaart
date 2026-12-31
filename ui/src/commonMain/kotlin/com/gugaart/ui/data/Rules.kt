package com.gugaart.ui.data

import kotlin.math.roundToInt





object Rules {



    fun episodeNoTier(n: Int): Int = when {
        n < 100 -> 0
        n < 1000 -> 1
        else -> 2
    }


    fun episodeNo(n: Int): String = if (n in 0..9) "0$n" else n.toString()


    fun episodePages(numbers: List<Int>, size: Int = 50): List<EpisodePage> {
        if (numbers.size <= size) return emptyList()
        return numbers.chunked(size).mapIndexed { i, chunk -> EpisodePage(i, i * size, chunk.size, "${chunk.first()}–${chunk.last()}") }
    }






    fun episodePagesOf(numbers: List<Int?>, size: Int = 50): List<EpisodePage> {
        if (numbers.size <= size) return emptyList()
        return numbers.chunked(size).mapIndexed { i, chunk ->
            val nums = chunk.filterNotNull()
            val label = if (nums.isEmpty()) "${i * size + 1}–${i * size + chunk.size}" else "${nums.min()}–${nums.max()}"
            EpisodePage(i, i * size, chunk.size, label)
        }
    }




    fun titleUnits(name: String): Int {
        var half = 0
        var full = 0
        for (ch in name) {
            when {
                ch.isWhitespace() -> half++
                ch.code < 0x2E80 -> half++
                else -> full++
            }
        }
        return full + (half + 1) / 2
    }


    fun titleTier(name: String): Int {
        val n = titleUnits(name)
        return when {
            n <= 4 -> 0
            n <= 7 -> 1
            n <= 10 -> 2
            else -> 3
        }
    }

    val TITLE_SCALE = floatArrayOf(1f, 0.78f, 0.6f, 0.47f)


    fun isLatinTitle(name: String): Boolean {
        val letters = name.count { !it.isWhitespace() }
        if (letters == 0) return false
        return name.count { it.code in 0x21..0x24F } * 10 >= letters * 7
    }




    fun critic(r: Double?): Int? = r?.takeIf { it > 0.0 }?.roundToInt()?.coerceIn(1, 100)


    fun rating(r: Double?): String? {
        if (r == null || r <= 0.0 || r.isNaN()) return null
        val tenths = (r * 10).roundToInt()
        if (tenths >= 100) return "10"
        return "${tenths / 10}.${tenths % 10}"
    }


    fun progress(positionTicks: Long?, runtimeTicks: Long?): Float {
        if (positionTicks == null || runtimeTicks == null || runtimeTicks <= 0 || positionTicks <= 0) return 0f
        return (positionTicks.toDouble() / runtimeTicks).toFloat().coerceIn(0f, 1f)
    }


    fun minutes(sec: Long): String {
        val m = ((sec + 30) / 60).coerceAtLeast(1)
        return if (m < 60) "$m 分钟" else if (m % 60 == 0L) "${m / 60} 小时" else "${m / 60} 小时 ${m % 60} 分钟"
    }


    fun minutesOnly(sec: Long): String = "${((sec + 30) / 60).coerceAtLeast(1)} 分钟"


    fun clock(ms: Long): String {
        val total = (ms / 1000).coerceAtLeast(0)
        val h = total / 3600
        val m = total % 3600 / 60
        val s = total % 60
        fun two(v: Long) = if (v < 10) "0$v" else v.toString()
        return if (h > 0) "$h:${two(m)}:${two(s)}" else "${two(m)}:${two(s)}"
    }





    fun progressLabel(progress: Float, runtimeSec: Long?, phone: Boolean, played: Boolean = false): String {
        if (progress <= 0f) return if (played) "已看" else "未看"
        val pct = (progress * 100).roundToInt().coerceIn(1, 99)
        if (runtimeSec == null || runtimeSec <= 0) return "$pct%"
        return "剩余 ${minutesOnly((runtimeSec * (1f - progress)).toLong())} · $pct%"
    }


    fun remaining(progress: Float, runtimeSec: Long?): String? {
        if (runtimeSec == null || runtimeSec <= 0) return null
        return "剩余 ${minutesOnly((runtimeSec * (1f - progress.coerceIn(0f, 1f))).toLong())}"
    }




    fun kicker(parts: List<String?>): List<String> = parts.mapNotNull { it?.trim()?.takeIf(String::isNotEmpty) }.take(4)

    private val DATE = Regex("""\d{4}\s*[-/.年]\s*\d{1,2}\s*[-/.月]\s*\d{1,2}""")


    val DIRTY_WORDS = listOf("配信", "発売", "发售", "發售", "上映日", "公開日", "release date", "coming soon", "http://", "https://", "www.")


    fun isDirtyTagline(tagline: String): Boolean {
        val t = tagline.trim()
        if (t.isEmpty()) return true
        if (DATE.containsMatchIn(t)) return true
        val lower = t.lowercase()
        return DIRTY_WORDS.any { lower.contains(it) }
    }


    fun cleanOverview(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        val sb = StringBuilder(raw.length)
        var lastSpace = false
        for (ch in raw) {
            val c = when (ch) {
                '\r', '\n', '\t', '　', ' ' -> ' '
                else -> ch
            }
            if (c == ' ') {
                lastSpace = true
                continue
            }

            if (lastSpace && sb.isNotEmpty() && sb.last().code < 0x2E80 && c.code < 0x2E80) sb.append(' ')
            lastSpace = false
            sb.append(c)
        }
        return sb.toString()
    }

    private const val ENDERS = "。！？!?…"


    fun firstSentences(overview: String, maxChars: Int = 60): String {
        val text = cleanOverview(overview)
        if (text.isEmpty()) return ""
        var end = -1
        var i = 0
        while (i < text.length) {
            if (text[i] in ENDERS) {

                var j = i + 1
                while (j < text.length && (text[j] in ENDERS || text[j] in "”」』\"")) j++
                if (end < 0 || j <= maxChars) end = j
                if (j > maxChars) break
                i = j
            } else {
                i++
            }
        }
        return if (end < 0) text else text.substring(0, end)
    }


    fun lead(taglines: List<String>, overview: String?): String? {
        taglines.firstOrNull { !isDirtyTagline(it) }?.let { return it.trim() }
        return firstSentences(overview.orEmpty()).takeIf { it.isNotEmpty() }
    }


    fun fold(overview: String?, limit: Int): Fold {
        val text = cleanOverview(overview)
        return Fold(text, text.length, text.length > limit)
    }


    fun studios(names: List<String>, keep: Int = 5): String? {
        val list = names.map { it.trim() }.filter { it.isNotEmpty() }
        if (list.isEmpty()) return null
        return if (list.size <= keep) list.joinToString(" · ") else list.take(keep).joinToString(" · ") + " 等 ${list.size} 家"
    }


    fun monogram(name: String, person: Boolean): String {
        val t = name.trim()
        if (t.isEmpty()) return "?"
        val first = t.first()
        return if (first.code < 0x2E80) first.uppercase() else if (person) first.toString() else t.take(2)
    }





    fun genreZh(name: String): String {
        val t = name.trim()
        if (t.isEmpty() || t.any { it.code >= 0x2E80 }) return t
        return GENRE_ZH[genreKey(t)] ?: t
    }

    private fun genreKey(s: String): String = s.lowercase().replace("&", "and").filter { it.isLetterOrDigit() }

    private val GENRE_ZH: Map<String, String> = listOf(
        "Action" to "动作", "Adventure" to "冒险", "Action & Adventure" to "动作冒险", "Animation" to "动画", "Anime" to "动画",
        "Comedy" to "喜剧", "Crime" to "犯罪", "Documentary" to "纪录", "Drama" to "剧情", "Family" to "家庭", "Fantasy" to "奇幻",
        "History" to "历史", "Horror" to "恐怖", "Music" to "音乐", "Musical" to "歌舞", "Mystery" to "悬疑", "Romance" to "爱情",
        "Science Fiction" to "科幻", "Sci-Fi" to "科幻", "SciFi" to "科幻", "Sci-Fi & Fantasy" to "科幻奇幻", "Science Fiction & Fantasy" to "科幻奇幻",
        "TV Movie" to "电视电影", "Thriller" to "惊悚", "Suspense" to "悬疑", "War" to "战争", "War & Politics" to "战争政治", "Western" to "西部",
        "Kids" to "儿童", "Children" to "儿童", "News" to "新闻", "Reality" to "真人秀", "Reality TV" to "真人秀", "Soap" to "肥皂剧",
        "Talk" to "脱口秀", "Talk Show" to "脱口秀", "Game Show" to "竞赛节目", "Biography" to "传记", "Sport" to "运动", "Sports" to "运动",
        "Short" to "短片", "Adult" to "成人", "Erotic" to "情色", "Film Noir" to "黑色电影", "Martial Arts" to "武侠", "Mini-Series" to "迷你剧",
        "Home and Garden" to "家居", "Food" to "美食", "Travel" to "旅行", "Indie" to "独立", "Disaster" to "灾难", "Superhero" to "超级英雄",
        "Supernatural" to "超自然", "Psychological" to "心理", "Slice of Life" to "日常", "School" to "校园", "Historical" to "历史",
    ).associate { (en, zh) -> genreKey(en) to zh }


    fun ticksToSec(ticks: Long?): Long? = ticks?.takeIf { it > 0 }?.let { it / 10_000_000 }
}

data class EpisodePage(val index: Int, val start: Int, val count: Int, val label: String)

data class Fold(val text: String, val chars: Int, val folded: Boolean)
