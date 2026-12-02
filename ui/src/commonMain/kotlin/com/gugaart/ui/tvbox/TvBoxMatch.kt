package com.gugaart.ui.tvbox

/*
 * 批次 LPD：TVBox 条目喂给播放器 / 弹幕 / 海报查询前的「片名 / 集号 / 季 / 年」规整（纯函数，可单测）。
 *
 * 站点（尤其网盘 / 盘搜源）给的集名常是文件名，形状如 `[5.2GB]E01.mp3【谷YU27-1】`：
 * 旧解析取「第一个数字」会把体积 `5.2GB` 的 5 当集号 → 报头「第 5 集」、弹幕都配错。
 * 这里优先认 `S01E01 / E01 / EP01 / 第01集 / 第1话 / Ep.01`，忽略体积 / 清晰度 / 编码 / 音频 / 年份 / 【】[] 里的东西，
 * 去掉文件扩展名；实在取不到再用列表序号。片名 `谷雨（真彩）` → `谷雨`（去括号版本标签）。
 * 报头「第 N 集」、选集、续看、弹幕共用同一份结果（都在 TvBoxPlayerClient.itemOf 里取）。
 */

/** 文件扩展名（网盘文件名常见）。 */
private val EXT = Regex("""\.(mp4|mkv|mp3|ts|avi|mov|flv|m2ts|webm|rmvb|wmv|mpg|mpeg|vob|ass|srt)$""", RegexOption.IGNORE_CASE)

/** 清晰度 / 编码 / 音频 / 来源等噪声 token（集号解析时忽略）。 */
private val NOISE = Regex(
    """(?i)(2160p|1080p|720p|480p|360p|4k|8k|uhd|fhd|hdr10\+?|hdr|h265|h264|x264|x265|hevc|avc|""" +
        """ddp?5\.1|dd5\.1|truehd|atmos|dts-?hd|dts|eac3|ac3|aac|flac|7\.1|5\.1|2\.0|""" +
        """web-?dl|webrip|bluray|blu-?ray|remux|bdrip|hdrip|dvdrip|hdtv|complete|internal|repack|proper)"""
)

/** 年份（19xx / 20xx），作为独立 token。 */
private val YEAR = Regex("""(?<![0-9])((?:19|20)\d{2})(?![0-9])""")

/** 季号 token：数字或中文数字（第一季 / 第2季 / S2）。 */
private const val SEASON_NUM = """[0-9一二三四五六七八九十]+"""

// 先编好：选集 / 搜索要对每一集、每一张卡调这些，现编正则在电视上几千次就是几秒（12-02 宝珠点播放 ANR）
private val BARE_NUM = Regex("""(?<![0-9.])(\d{1,4})(?![0-9.])""")
private val SQUARE = Regex("""\[[^\]]*\]""")
private val CJK_BRACKET = Regex("""【[^】]*】""")
private val PAREN = Regex("""[（(][^）)]*[）)]""")
private val MARK_SXE = Regex("""(?i)S\d{1,2}\s*E\s*(\d{1,4})""")
private val MARK_E = Regex("""(?i)(?:EP|E)\s*\.?\s*(\d{1,4})""")
private val MARK_DI = Regex("""第\s*(\d{1,4})\s*[集话話期]""")
private val MARK_JI = Regex("""(\d{1,4})\s*[集话話期]""")
private val TITLE_TAGS = Regex("""(?i)(4k|8k|2160p|1080p|720p|480p|uhd|fhd|hdr10\+?|hdr|bd|hd|国语|粤语|中字|双语|多语|无删减|未删减|导演剪辑版|剪辑版|真彩|杜比|杜比视界|高码|纯净)""")
private val TITLE_STATUS = Regex("""更新至\s*\d+\s*集|全\s*\d+\s*集|已完结|完结|更新中|更至\d+集""")
private val SEASON_WORD = Regex("""第\s*$SEASON_NUM\s*[季部]""")
private val S_TOKEN = Regex("""(?i)\bS\d{1,2}\b""")
private val SEASON_CAPTURE = Regex("""第\s*($SEASON_NUM)\s*[季部]""")
private val S_CAPTURE = Regex("""(?i)\bS(\d{1,2})\b""")

/** 中文数字（一…十九、几十）→ Int；阿拉伯数字直接转。只用于季号，范围足够。 */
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

/**
 * 集号：优先 `S01E01` 的 E 段 / `E01` / `EP01` / `Ep.01` / `第01集` / `第1话`；
 * 忽略 `[5.2GB]`、`【…】`、清晰度 / 编码 / 音频 / 年份；去扩展名；取不到 = [index] + 1。
 */
internal fun tvboxEpisodeNumber(name: String, index: Int): Int {
    tvboxEpisodeMarked(name)?.let { return it }
    // 没有标记：去掉噪声 token / 年份后，剩下的独立数字（「01」）才算
    val s = episodeText(name).replace(NOISE, " ").replace(YEAR, " ")
    BARE_NUM.find(s)?.let { return it.groupValues[1].toInt() }
    return index + 1
}

/** 先去掉方括号 / 花括号段（体积、发布组标签）与扩展名——它们里面的数字不是集号。 */
private fun episodeText(name: String): String =
    name.replace(SQUARE, " ").replace(CJK_BRACKET, " ").replace(EXT, "")

/**
 * 明写的集号：`S01E01` / `E01` / `EP01` / `第01集` / `1话`（在去噪之前认，避免误伤）；没写 = null。
 * 合成选集（TvBoxEpisodes.kt）靠它分辨「只有一集的线路」是电影（「正片」「流浪地球2」= 第 1 集）还是剧的某一集（「E03」）。
 */
internal fun tvboxEpisodeMarked(name: String): Int? {
    val s = episodeText(name)
    MARK_SXE.find(s)?.let { return it.groupValues[1].toInt() }
    MARK_E.find(s)?.let { return it.groupValues[1].toInt() }
    MARK_DI.find(s)?.let { return it.groupValues[1].toInt() }
    MARK_JI.find(s)?.let { return it.groupValues[1].toInt() }
    return null
}

/** 去掉 `【…】` / `[…]` / `(…)` / `（…）` 段，以及清晰度 / 语言 / 版本 / 更新状态 / 季写法等，留下干净片名。 */
internal fun tvboxCleanTitle(raw: String): String {
    var s = raw
    s = s.replace(CJK_BRACKET, "")
    s = s.replace(SQUARE, "")
    s = s.replace(PAREN, "")
    s = s.replace(TITLE_TAGS, "")
    s = s.replace(TITLE_STATUS, "")
    // 季写法留在片名里会给弹幕匹配添乱：去掉「第X季 / 第X部 / SX」（季号另取，见 tvboxTitleFacts）
    s = s.replace(SEASON_WORD, "")
    s = s.replace(S_TOKEN, "")
    return s.trim().trim('-', '·', '：', ':', ' ').trim()
}

/** 规整结果：干净片名 + 季号（缺省 1）+ 年份（取不到 = null）。 */
internal data class TvBoxTitleFacts(val title: String, val season: Int, val year: Int?)

/** 片名规整 + 季号（`第X季 / 第X部 / SX`，含中文数字）+ 年份（括号里或独立的 19xx/20xx）。 */
internal fun tvboxTitleFacts(raw: String): TvBoxTitleFacts {
    val year = YEAR.find(raw)?.groupValues?.get(1)?.toIntOrNull()
    val season = SEASON_CAPTURE.find(raw)?.groupValues?.get(1)?.let(::seasonNumOf)
        ?: S_CAPTURE.find(raw)?.groupValues?.get(1)?.toIntOrNull()
        ?: 1
    val title = tvboxCleanTitle(raw).ifEmpty { raw.trim() }
    return TvBoxTitleFacts(title, season, year)
}

/*
 * 2026-12-02：《宝珠》没有弹幕（26 集的剧被同名 72 集短剧顶掉）。下面几条把站点详情里能用的事实规整出来，给条目（itemOf）和弹幕匹配输入
 * （TvBoxDanmakuIdentity.kt）用：年份只认真的年份、备注里的总集数、一条线路的正片集数、只有一集时看分类 / 备注认不认得出是剧。
 */

/** 站点给的年份（vod_year）：只认 1900–2100 的四位数开头（有的站点给 "0"、空串、"未知"），否则 null（调用方再从片名取）。 */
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

/** 备注里写明的总集数：「全26集」「共26集」「26集全」「第26集已完结」「26集完结」；「更新至22集」「已完结」「HD」= null。 */
internal fun tvboxTotalEpisodes(remarks: String?): Int? {
    val s = remarks?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    for (re in TOTAL_EPISODES) {
        val n = re.find(s)?.groupValues?.get(1)?.toIntOrNull() ?: continue
        if (n > 0) return n
    }
    return null
}

/** 不算正片的集名（预告、花絮、彩蛋、特辑……）。 */
internal val EXTRA_EPISODE = Regex("""预告|花絮|彩蛋|特辑|幕后|片花|先导|加更|番外|看点|纯享|采访|特别篇|[Tt]railer""")

/** 一条线路里算正片的集数（预告 / 花絮 / 彩蛋 / 特辑这类不算）。 */
internal fun tvboxRegularCount(names: List<String>): Int = names.count { !EXTRA_EPISODE.containsMatchIn(it) }

/** 剧集类的分类名（「国产剧」「短剧」「动漫」「综艺」）；带「电影」或以「片」结尾的（剧情片、喜剧片）不算。 */
private val SERIES_TYPE = Regex("""电视剧|连续剧|剧集|短剧|网剧|[国产港台澳美日韩泰英欧大陆内海外]+剧|动漫|动画|番剧|国漫|日漫|综艺|真人秀""")

/** 备注里说明是连载的（更新至 N 集、全 N 集、第 N 集、已完结）。 */
private val SERIES_REMARKS = Regex("""更新至|更新到|更至|全\s*\d+\s*[集话話期]|共\s*\d+\s*[集话話期]|\d+\s*[集话話期]\s*全|第\s*\d+\s*[集话話期]|完结""")

/**
 * 站点的分类 / 备注看得出这是剧集：只有一集（刚开播、网盘里只放了一集）的条目靠它当剧集的第 1 集，而不是一部电影去配弹幕。
 * 拿不准 = false（照旧按集数：一集 = 电影）。
 */
internal fun tvboxLooksSeries(typeName: String?, remarks: String?): Boolean {
    val t = typeName?.trim().orEmpty()
    if (t.isNotEmpty() && !t.contains("电影") && !t.endsWith("片") && SERIES_TYPE.containsMatchIn(t)) return true
    return SERIES_REMARKS.containsMatchIn(remarks?.trim().orEmpty())
}

/** 条目的类型标签（弹幕匹配认「动漫 / 动画」= 动画）：站点分类，网盘 / 直播这种不是片子分类的不给。 */
internal fun tvboxGenres(typeName: String?): List<String> {
    val t = typeName?.trim().orEmpty()
    if (t.isEmpty() || t == "网盘" || t == "直播") return emptyList()
    return listOf(t)
}
