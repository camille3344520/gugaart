package com.gugaart.ui.tvbox












private val EXT = Regex("""\.(mp4|mkv|mp3|ts|avi|mov|flv|m2ts|webm|rmvb|wmv|mpg|mpeg|vob|ass|srt)(?=$|[\s\[【(（|]).*$""", RegexOption.IGNORE_CASE)


private val NOISE = Regex(
    """(?i)(2160p|1080p|720p|480p|360p|4k|8k|uhd|fhd|hdr10\+?|hdr|h[ .]?26[456]|x[ .]?26[456]|hevc|avc|""" +
        """ddp?5\.1|dd5\.1|truehd|atmos|dts-?hd|dts|eac3|ac3|aac|flac|(?<![0-9])(?:7\.1|5\.1|2\.0)(?![0-9])|""" +
        """web-?dl|webrip|bluray|blu-?ray|remux|bdrip|hdrip|dvdrip|hdtv|complete|internal|repack|proper)"""
)


private val YEAR = Regex("""(?<![0-9])((?:19|20)\d{2})(?![0-9])""")


private const val SEASON_NUM = """[0-9一二三四五六七八九十]+"""



private val BARE_NUM = Regex("""(?<![0-9A-Za-z])(?<![0-9]\.)(\d{1,4})(?![0-9]|\.[0-9]|(?!v[0-9])[A-Za-z])(?!\s*帧)""")
private val SQUARE = Regex("""\[[^\]]*\]""")
private val CJK_BRACKET = Regex("""【[^】]*】""")
private val PAREN = Regex("""[（(][^）)]*[）)]""")
private val MARK_SXE = Regex("""(?i)S\d{1,2}\s*E\s*(\d{1,4})""")
private val MARK_E = Regex("""(?i)(?:(?<![a-z])EP?\s*\.?\s*|EP)(\d{1,4})""")
private val MARK_DI = Regex("""第\s*(\d{1,4})\s*[集话話期]""")
private val MARK_JI = Regex("""(\d{1,4})\s*[集话話期]""")


private val DATED = Regex("""(?<![0-9])(?:19|20)[0-9]{2}\s*[-./年]\s*(0[1-9]|1[0-2])\s*[-./月]\s*(0[1-9]|[12][0-9]|3[01])(?![0-9A-Za-z])\s*日?(\s*期)?""")


private fun MatchResult.monthDay(): Int = groupValues[1].toInt() * 100 + groupValues[2].toInt()
private val TITLE_TAGS = Regex("""(?i)(4k|8k|2160p|1080p|720p|480p|uhd|fhd|hdr10\+?|hdr|bd|hd|国语|粤语|中字|双语|多语|无删减|未删减|导演剪辑版|剪辑版|真彩|杜比|杜比视界|高码|纯净)""")
private val TITLE_STATUS = Regex("""更新至\s*\d+\s*集|全\s*\d+\s*集|已完结|完结(?!季|篇|章)|更新中|更至\d+集""")
private val SEASON_WORD = Regex("""第\s*$SEASON_NUM\s*[季部]""")
private val S_TOKEN = Regex("""(?i)\bS\d{1,2}\b""")
private val SEASON_CAPTURE = Regex("""第\s*($SEASON_NUM)\s*[季部]""")
private val S_CAPTURE = Regex("""(?i)\bS(\d{1,2})\b""")


private val DASH_NUM = Regex("""(?<=\s)[-–—]\s+(\d{1,4})(?:v\d)?(?=\s|$|[\[(（【.])""")


private val BOX_NUM = Regex("""(?i)[\[【]\s*(\d{1,3})(?:v\d)?\s*(?:END|FIN|完)?\s*[\]】]""")
private val BOX_SIZES = setOf(360, 480, 540, 576, 720)


private val GROUP_HEAD = Regex("""^\s*\[(?!\s*[0-9.]+\s*(?:[KMGT]i?B|[MG])\s*])[^\]]*\p{L}[^\]]*]""")

private fun releaseNumber(name: String): Int? {
    if (!GROUP_HEAD.containsMatchIn(name)) return null
    DASH_NUM.findAll(episodeText(name)).lastOrNull()?.let { return it.groupValues[1].toInt() }
    return BOX_NUM.findAll(name).map { it.groupValues[1].toInt() }.lastOrNull { it !in BOX_SIZES }
}


private fun seasonNumOf(token: String): Int? {
    token.toIntOrNull()?.let { return it }
    val digit = mapOf("一" to 1, "二" to 2, "三" to 3, "四" to 4, "五" to 5, "六" to 6, "七" to 7, "八" to 8, "九" to 9)
    if (token == "十") return 10
    if (token.startsWith("十")) return 10 + (digit[token.removePrefix("十")] ?: return null)
    if (token.endsWith("十")) return (digit[token.removeSuffix("十")] ?: return null) * 10
    if (token.contains("十")) {
        val (a, b) = token.split("十", limit = 2)
        return (digit[a] ?: return null) * 10 + (digit[b] ?: return null)
    }
    return digit[token]
}






internal fun tvboxEpisodeNumber(name: String, index: Int): Int = numberWritten(name) ?: (index + 1)


private fun numberWritten(name: String): Int? {
    tvboxEpisodeMarked(name)?.let { return it }

    val text = episodeText(name)

    DATED.find(text)?.let { return it.monthDay() }
    val s = text.replace(NOISE, " ").replace(YEAR, " ")
    return BARE_NUM.find(s)?.let { it.groupValues[1].toInt() }
}






internal const val TVBOX_PART = 1_000_000

internal fun tvboxPlainNumber(number: Int): Int = number % TVBOX_PART

internal fun tvboxPartOf(number: Int): Int = number / TVBOX_PART


internal fun tvboxOrder(number: Int): Int = tvboxPlainNumber(number) * 3 + tvboxPartOf(number)

private const val PART_WORDS = "上中下"


internal fun tvboxNumberLabel(number: Int, unit: String = "集", part: Int? = tvboxPartOf(number).takeIf { it > 0 }): String =
    "第 ${tvboxPlainNumber(number)} $unit" + part?.let { " ${PART_WORDS[it]}" }.orEmpty()


private const val PART_MARK = """[\s\-–—_.·:：|、,，）)\]】]*[（(\[【]?\s*([上中下])(?:半?[集部篇]|半场|半)?(?![\p{L}\p{N}])"""


private val PART_AFTER_NUMBER = Regex("""(\d+)\s*[集话話期回]?""" + PART_MARK)


private val PART_AFTER_DATE = Regex("""(?:19|20)\d{2}\s*[-./年]\s*(?:0?[1-9]|1[0-2])\s*[-./月]\s*(?:0?[1-9]|[12]\d|3[01])(?!\d)\s*日?\s*期?""" + PART_MARK)


internal fun tvboxPartWritten(name: String, number: Int): Int? {
    val s = name.replace(EXT, "")

    val m = PART_AFTER_DATE.find(s) ?: PART_AFTER_NUMBER.findAll(s).firstOrNull { it.groupValues[1].takeLast(4).toInt() == number } ?: return null
    return PART_WORDS.indexOf(m.groupValues.last())
}


internal fun tvboxWithPart(number: Int, name: String): Int = number + (tvboxPartWritten(name, number) ?: 0) * TVBOX_PART


internal fun tvboxEpisodeKey(name: String, index: Int): Int = numberWritten(name)?.let { tvboxWithPart(it, name) } ?: (index + 1)


private fun episodeText(name: String): String =
    name.replace(SQUARE, " ").replace(CJK_BRACKET, " ").trim().replace(EXT, "")





internal fun tvboxEpisodeMarked(name: String): Int? {
    val s = episodeText(name)
    MARK_SXE.find(s)?.let { return it.groupValues[1].toInt() }
    MARK_E.find(s)?.let { return it.groupValues[1].toInt() }
    MARK_DI.find(s)?.let { return it.groupValues[1].toInt() }

    DATED.find(s)?.takeIf { it.groupValues[3].isNotEmpty() }?.let { return it.monthDay() }
    MARK_JI.find(s)?.let { return it.groupValues[1].toInt() }
    return releaseNumber(name)
}


internal fun tvboxCleanTitle(raw: String): String {
    var s = raw
    s = s.replace(CJK_BRACKET, "")
    s = s.replace(SQUARE, "")
    s = s.replace(PAREN, "")
    s = s.replace(TITLE_TAGS, "")
    s = s.replace(TITLE_STATUS, "")

    s = s.replace(SEASON_WORD, "")
    s = s.replace(S_TOKEN, "")
    return s.trim().trim('-', '·', '：', ':', ' ').trim()
}


internal data class TvBoxTitleFacts(val title: String, val season: Int, val year: Int?)


internal fun tvboxTitleFacts(raw: String): TvBoxTitleFacts {
    val year = YEAR.find(raw)?.groupValues?.get(1)?.toIntOrNull()
    val season = SEASON_CAPTURE.find(raw)?.groupValues?.get(1)?.let(::seasonNumOf)
        ?: S_CAPTURE.find(raw)?.groupValues?.get(1)?.toIntOrNull()
        ?: 1
    val title = tvboxCleanTitle(raw).ifEmpty { raw.trim() }
    return TvBoxTitleFacts(title, season, year)
}







internal fun tvboxYear(raw: String?): Int? {
    val y = raw?.trim()?.take(4)?.toIntOrNull() ?: return null
    return y.takeIf { it in 1900..2100 }
}

private val TOTAL_EPISODES = listOf(
    Regex("""全\s*(\d{1,4})\s*[集话話]"""),
    Regex("""共\s*(\d{1,4})\s*[集话話]"""),
    Regex("""(\d{1,4})\s*[集话話]\s*全"""),
    Regex("""第?\s*(\d{1,4})\s*[集话話]\s*(?:已)?完结"""),
)


internal fun tvboxTotalEpisodes(remarks: String?): Int? {
    val s = remarks?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    for (re in TOTAL_EPISODES) {
        val n = re.find(s)?.groupValues?.get(1)?.toIntOrNull() ?: continue
        if (n > 0) return n
    }
    return null
}


internal val EXTRA_EPISODE = Regex("""预告|花絮|彩蛋|特辑|幕后|片花|先导|加更|番外|看点|纯享|采访|特别篇|[Tt]railer""")


internal fun tvboxRegularCount(names: List<String>): Int = names.count { !EXTRA_EPISODE.containsMatchIn(it) }


private val SERIES_TYPE = Regex("""电视剧|连续剧|剧集|短剧|网剧|[国产港台澳美日韩泰英欧大陆内海外]+剧|动漫|动画|番剧|国漫|日漫|综艺|真人秀""")


private val SERIES_REMARKS = Regex("""更新?[至到]\s*第?\s*(?![0-9]+\s*[KkPp])[0-9一二三四五六七八九十]|全\s*\d+\s*[集话話期]|共\s*\d+\s*[集话話期]|\d+\s*[集话話期]\s*全|第\s*\d+\s*[集话話期]|完结""")





internal fun tvboxLooksSeries(typeName: String?, remarks: String?): Boolean {
    val t = typeName?.trim().orEmpty()
    if (t.isNotEmpty() && !t.contains("电影") && !t.endsWith("片") && SERIES_TYPE.containsMatchIn(t)) return true
    return SERIES_REMARKS.containsMatchIn(remarks?.trim().orEmpty())
}


internal fun tvboxGenres(typeName: String?): List<String> {
    val t = typeName?.trim().orEmpty()
    if (t.isEmpty() || t == "网盘" || t == "直播") return emptyList()
    return listOf(t)
}







private val NO_FACT = setOf("未知", "不详", "暂无", "无", "其他", "其它", "none", "null", "unknown", "0", "-", "/")


internal fun tvboxFact(raw: String?): String? = raw?.trim()?.takeIf { it.isNotEmpty() && it.lowercase() !in NO_FACT }


internal fun tvboxFacts(raw: String?): String? = tvboxFact(raw)?.let(::names)?.split(" / ")?.mapNotNull(::tvboxFact)?.distinct()?.joinToString(" / ")?.ifEmpty { null }

private val GENRE_SEP = Regex("[,，、/|\\s]+")


internal fun tvboxKick(typeName: String?, year: Int?): String {
    val genres = tvboxGenres(typeName).flatMap { it.split(GENRE_SEP) }.mapNotNull(::tvboxFact).distinct().take(3).joinToString(" ")
    return listOfNotNull(genres.ifEmpty { null }, year?.toString()).joinToString(" · ")
}

private val STILL_RUNNING = Regex("更新至|更新到|更至|更新中|连载")


internal fun tvboxCountText(count: Int, remarks: String?, unit: String = "集"): String? = when {
    count <= 1 -> null
    tvboxTotalEpisodes(remarks) == count -> "全 $count $unit"
    STILL_RUNNING.containsMatchIn(remarks.orEmpty()) -> "更新至 $count $unit"
    else -> "$count $unit"
}

private val LEAD_TAG = Regex("^\\s*[\\[［][^\\]］]*[\\]］]\\s*")
private const val TIPS = "温馨提示"
private val TIPS_AD = Regex("网盘|扫码|cookie|token", RegexOption.IGNORE_CASE)
private const val SENTENCE_END = "。！？!?"





internal fun tvboxSynopsis(raw: String?): String {
    var s = plainText(raw.orEmpty())
    while (true) {
        val next = dropTips(dropNotices(s).replace(LEAD_TAG, "").replace(STAMP, "")).trim()
        if (next == s) break
        s = next
    }
    return if (tvboxFact(s) == null) "" else once(s)
}


private val STAMP = Regex("""【[^】]{2,8}】(?=\s*(?:[。，！？；,.!?;]|$))""")


private val NOTICE = Regex("""网盘|夸克|百度|迅雷|阿里|(?<![A-Za-z])UC(?![A-Za-z])|频道|公众号|[Qq]{1,2}群|(?i:tg)群|电报|交流群|防失联|发布页|备用网址""")





private fun dropNotices(s: String): String {
    val parts = ArrayList<String>()
    val one = StringBuilder()
    var signs = false
    var i = 0
    while (i < s.length) {
        val c = s[i]
        val pair = c in '\uD83C'..'\uD83E'
        if (pair || c in '\u2600'..'\u27BF' || c == '\uFE0F' || c == '\u200D') {
            signs = true
            if (one.isNotBlank()) parts += one.toString().trim()
            one.clear()
            i += if (pair) 2 else 1
        } else {
            one.append(c)
            i++
        }
    }
    if (one.isNotBlank()) parts += one.toString().trim()
    if (!signs || parts.size < 2) return s
    val keep = parts.filterNot { NOTICE.containsMatchIn(it) }
    val rest = keep.joinToString(" ")
    return if (keep.size == parts.size || rest.length < 10) s else rest
}

private fun dropTips(s: String): String {
    val at = s.indexOf(TIPS)
    if (at < 0) return s

    var from = at + TIPS.length
    while (from < s.length && s[from] in ":： ") from++
    var end = s.indexOf(' ', from)
    if (end < 0) {

        val ad = TIPS_AD.find(s, from) ?: return s
        end = s.indexOfAny(SENTENCE_END.toCharArray(), ad.range.last)
        end = if (end < 0) s.length else end + 1
    }
    return if (TIPS_AD.containsMatchIn(s.substring(from, end))) s.removeRange(at, end) else s
}


private fun once(s: String): String {
    val half = s.length / 2
    if (half < 10) return s
    for (cut in half - 1..half + 1) {
        val a = s.substring(0, cut).trim()
        if (a == s.substring(cut).trim()) return a
    }
    return s
}





internal fun tvboxHeroTitle(name: String): String {
    val t = tvboxCardText(name)
    return if (t.season == null) t.name else t.name + " " + t.season
}


internal fun tvboxRuns(numbers: List<Int>, max: Int = 5, unit: String = "集"): String {
    val all = numbers.distinct().sorted()
    val runs = ArrayList<String>()
    var i = 0
    while (i < all.size) {
        var j = i
        while (j + 1 < all.size && all[j + 1] == all[j] + 1) j++
        if (j - i >= 2) runs += "${all[i]}–${all[j]}" else for (k in i..j) runs += "${all[k]}"
        i = j + 1
    }
    return runs.take(max).joinToString("、") + if (runs.size > max) " 等 ${all.size} $unit" else " $unit"
}


internal fun tvboxEpisodeNote(missing: List<Int>, needs: Map<Int, String>, unit: String = "集"): String? {
    val parts = ArrayList<String>()
    if (missing.isNotEmpty()) parts += "第 ${tvboxRuns(missing, unit = unit)}暂无资源"
    for ((pan, ns) in needs.entries.groupBy({ it.value }, { it.key })) parts += "第 ${tvboxRuns(ns, unit = unit)}需登录$pan"
    return parts.joinToString("；").ifEmpty { null }
}

private val HAN = Regex("[\\u4e00-\\u9fff]")


internal fun tvboxPlainError(raw: String?, other: String = "站点无响应"): String = raw?.trim()?.takeIf { "://" !in it && HAN.containsMatchIn(it) && it.length <= 60 } ?: other
