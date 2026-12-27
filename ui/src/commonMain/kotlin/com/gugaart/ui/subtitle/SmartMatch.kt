package com.gugaart.ui.subtitle

import com.gugaart.ui.player.cnNumber
import com.gugugaga.danmaku.match.t2s
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt
































data class SmartScore(
    val points: Int,
    val reasons: List<String>,
    val isExactHash: Boolean,




    val pinned: Boolean = true,
) {
    val passes: Boolean get() = points >= SmartMatch.THRESHOLD && pinned


    fun summary(): String = reasons.joinToString(" · ")
}


data class ScoredHit(val hit: SubtitleHit, val score: SmartScore)


data class NameParts(
    val titleTokens: Set<String>,
    val year: Int?,
    val season: Int?,
    val episode: Int?,

    val resolution: String?,

    val source: String?,

    val group: String?,

    val code: String? = null,

    val finalSeason: Boolean = false,




    val looseSeason: Int? = null,
    val looseEpisode: Int? = null,
)






data class SmartFile(
    val fileName: String,
    val name: String? = null,
    val season: Int? = null,
    val episode: Int? = null,
    val year: Int? = null,
    val runtimeMs: Long? = null,

    val isStrm: Boolean = false,
    val subtitleLangs: List<String> = SmartMatch.DEFAULT_LANGS,
    val manualQuery: String? = null,

    val lastSeason: Int? = null,

    val seasonEpisodes: Int? = null,

    val altTitles: List<Set<String>> = emptyList(),
) {

    val parts: NameParts = parseName(manualQuery ?: fileName)

    val titleTokens: Set<String> =
        if (manualQuery != null) parts.titleTokens
        else parts.titleTokens + (name?.let { parseName(it).titleTokens } ?: emptySet())


    val effSeason: Int? = parts.season ?: season
    val effEpisode: Int? = parts.episode ?: episode
    val effYear: Int? = parts.year ?: year


    val effCode: String? = parts.code ?: if (manualQuery == null) name?.let { parseName(it).code } else null

    companion object {

        fun of(
            target: SubtitleTarget,
            langs: List<String> = SmartMatch.DEFAULT_LANGS,
            query: String? = null,
            lastSeason: Int? = null,
            seasonEpisodes: Int? = null,
            aliases: List<String> = emptyList(),
        ): SmartFile = SmartFile(
            fileName = target.fileName,
            name = target.name,
            season = target.season,
            episode = target.episode,
            year = target.year,
            runtimeMs = target.runtimeMs,
            isStrm = target.isStrm,
            subtitleLangs = langs,
            manualQuery = query?.takeIf { it.isNotBlank() && it.trim() != target.nameQuery.trim() },
            lastSeason = lastSeason,
            seasonEpisodes = seasonEpisodes,
            altTitles = aliases.map { parseName(it).titleTokens }.filter { it.isNotEmpty() }.distinct(),
        )
    }
}

object SmartMatch {

    const val THRESHOLD = 40


    val DEFAULT_LANGS = listOf("zh-Hans", "zh", "chi", "zho", "zh-Hant")


    const val W_HASH = 60


    const val W_CODE = 40
    const val W_TITLE = 20
    const val W_EPISODE = 12
    const val W_YEAR = 5
    const val W_YEAR_OFF = -8
    const val W_RESOLUTION = 7
    const val W_RESOLUTION_OFF = -3
    const val W_SOURCE = 5
    const val W_SOURCE_FAMILY = 2
    const val W_GROUP = 9
    const val W_LANG_FIRST = 12
    const val W_LANG_STEP = 2
    const val W_LANG_CHINESE_FALLBACK = 3
    const val W_DURATION_CLOSE = 8
    const val W_DURATION_NEAR = 3
    const val W_DURATION_FAR = -6
    const val W_FORMAT_SRT = 4
    const val W_FORMAT_ASS = 3
    const val W_DOWNLOADS_HIGH = 4
    const val W_DOWNLOADS_MID = 2
    const val W_DOWNLOADS_LOW = 1





    fun score(hit: SubtitleHit, file: SmartFile): SmartScore {
        val sub = parseName(hit.name)
        val reasons = ArrayList<String>(6)


        val exact = hit.match == SubMatch.Fingerprint && !(hit.source == SubSource.Server && file.isStrm)
        if (hit.match == SubMatch.Fingerprint && !exact) reasons += "服务器标记指纹一致，strm 不计入"


        val isEpisode = file.episode != null
        val subSeason: Int? = sub.season
            ?: (if (sub.finalSeason) file.lastSeason ?: FINAL_UNKNOWN else null)
            ?: (if (isEpisode) sub.looseSeason else null)
        val subEpisode: Int? = sub.episode ?: (if (isEpisode) sub.looseEpisode else null)
        val seasonOff = file.effSeason != null && subSeason != null && file.effSeason != subSeason
        val episodeOff = file.effEpisode != null && subEpisode != null && file.effEpisode != subEpisode
        if (seasonOff || episodeOff) {
            val want = epLabel(file.effSeason, file.effEpisode)
            val got = if (subSeason == FINAL_UNKNOWN) "Final" else epLabel(subSeason, subEpisode)
            return SmartScore(0, listOf("季集不符（$want ≠ $got）"), exact, pinned = false)
        }

        if (isEpisode && (file.effSeason ?: 1) >= 1 && SIDE_STORY.containsMatchIn(foldName(hit.name)) && !SIDE_STORY.containsMatchIn(foldName(file.fileName))) {
            return SmartScore(0, listOf("非正片"), exact, pinned = false)
        }

        val fileCode = file.effCode
        if (fileCode != null && sub.code != null && fileCode != sub.code) {
            return SmartScore(0, listOf("编号不符（$fileCode ≠ ${sub.code}）"), exact, pinned = false)
        }


        val short = hit.durationMs
        if (!exact && short != null && short > 0 && file.runtimeMs != null && short < file.runtimeMs / 3) {
            return SmartScore(0, listOf("时长相差较大"), exact, pinned = false)
        }

        var pts = 0
        if (exact) {
            pts += W_HASH
            reasons += if (hit.source == SubSource.Server) "指纹一致（服务器）" else "指纹一致"
        }


        val theirs = sub.titleTokens
        fun coverageOf(mine: Set<String>): Double {
            val shared = mine intersect theirs
            return if (mine.isEmpty() || theirs.isEmpty() || shared.isEmpty()) 0.0 else shared.size.toDouble() / min(mine.size, theirs.size)
        }

        val coverage = (listOf(file.titleTokens) + (if (file.manualQuery == null) file.altTitles else emptyList())).maxOf { coverageOf(it) }
        val titlePts = (W_TITLE * coverage).roundToInt()
        pts += titlePts

        val matched = ArrayList<String>(6)
        if (fileCode != null && sub.code == fileCode) { pts += W_CODE; matched += "编号" }
        if (titlePts > 0) matched += "片名"


        val fy = file.effYear
        if (fy != null && sub.year != null) {
            if (fy == sub.year) { pts += W_YEAR; matched += "年份" } else { pts += W_YEAR_OFF; reasons += "年份不符（$fy ≠ ${sub.year}）" }
        }

        if (file.effEpisode != null && subEpisode != null && file.effEpisode == subEpisode &&
            (file.effSeason == null || subSeason == null || file.effSeason == subSeason)
        ) {
            pts += W_EPISODE; matched += "集数"
        }

        if (file.parts.resolution != null && sub.resolution != null) {
            if (file.parts.resolution == sub.resolution) { pts += W_RESOLUTION; matched += "分辨率" } else pts += W_RESOLUTION_OFF
        }

        val srcA = file.parts.source
        val srcB = sub.source
        if (srcA != null && srcB != null) {
            when {
                srcA == srcB -> { pts += W_SOURCE; matched += "来源" }
                sameFamily(srcA, srcB) -> pts += W_SOURCE_FAMILY
            }
        }

        if (file.parts.group != null && sub.group != null && file.parts.group == sub.group) { pts += W_GROUP; matched += "发布组" }
        if (matched.isNotEmpty()) reasons += if (matched.size >= 2) matched.joinToString("、") + "均一致" else matched.single() + "一致"


        val lang = langPoints(hit.lang, file.subtitleLangs)
        pts += lang.first
        reasons += lang.second


        val d = hit.durationMs
        val rt = file.runtimeMs
        if (d != null && d > 0 && rt != null && rt > 0) {
            val diff = abs(rt - d).toDouble() / rt
            when {
                diff <= 0.03 -> { pts += W_DURATION_CLOSE; reasons += "时长接近" }
                diff <= 0.15 -> { pts += W_DURATION_NEAR; reasons += "时长略有差异" }
                else -> { pts += W_DURATION_FAR; reasons += "时长相差较大" }
            }
        }

        when (hit.format.lowercase()) {
            "srt" -> pts += W_FORMAT_SRT
            "ass", "ssa" -> pts += W_FORMAT_ASS
        }

        val dl = hit.downloadCount ?: 0
        if (dl > 0) {
            pts += when {
                dl >= 1000 -> W_DOWNLOADS_HIGH
                dl >= 100 -> W_DOWNLOADS_MID
                else -> W_DOWNLOADS_LOW
            }
            reasons += "下载 $dl 次"
        }

        val pinned = when {
            exact -> true
            fileCode != null && sub.code == fileCode -> true
            file.effEpisode == null -> true
            subEpisode == null -> subSeason != null && subSeason == file.effSeason && file.seasonEpisodes == 1 && file.effEpisode == 1
            subSeason != null -> true
            else -> (file.effSeason ?: 1) <= 1
        }
        if (!pinned) reasons += if (subEpisode == null) "未标注集数" else "未标注季数"
        return SmartScore(pts, reasons, exact, pinned)
    }


    private const val FINAL_UNKNOWN = -1





    fun rank(hits: List<SubtitleHit>, file: SmartFile): List<ScoredHit> =
        hits.distinctBy { it.key }.map { ScoredHit(it, score(it, file)) }.sortedWith(
            compareByDescending<ScoredHit> { it.score.points }
                .thenByDescending { it.score.isExactHash }
                .thenBy { it.hit.lang.rank }
                .thenBy { if (it.hit.toEmby) 0 else 1 }
                .thenBy { it.hit.source.order }
                .thenBy { it.hit.key },
        )


    fun bestOf(hits: List<SubtitleHit>, file: SmartFile): ScoredHit? = rank(hits, file).firstOrNull { it.score.passes }


    fun langPoints(lang: SubLang, langs: List<String>): Pair<Int, String> {
        val families = langFamilies(langs)
        val mine = familyOf(lang)
        val at = families.indexOfFirst { it == mine || (mine == "zh" && (it == "hans" || it == "hant")) }
        val label = langLabel(lang)
        if (at < 0) {

            return if (mine == "hans" || mine == "hant" || mine == "zh") W_LANG_CHINESE_FALLBACK to label else 0 to label
        }
        val base = maxOf(0, W_LANG_FIRST - W_LANG_STEP * at)
        val off = when (lang) {
            SubLang.SimplifiedBilingual, SubLang.TraditionalBilingual -> 1
            SubLang.Chinese -> 3
            SubLang.Unknown -> 4
            else -> 0
        }
        return maxOf(0, base - off) to (if (at == 0) "$label（首选）" else label)
    }

    private fun epLabel(season: Int?, episode: Int?): String = when {
        season != null && episode != null -> "S${season.toString().padStart(2, '0')}E${episode.toString().padStart(2, '0')}"
        episode != null -> "第 $episode 集"
        season != null -> "第 $season 季"
        else -> "—"
    }

    private fun sameFamily(a: String, b: String): Boolean =
        (a.startsWith("web") && b.startsWith("web")) || (a in BLURAY_FAMILY && b in BLURAY_FAMILY)

    private val BLURAY_FAMILY = setOf("bluray", "remux")


    private fun langFamilies(langs: List<String>): List<String> {
        val src = langs.ifEmpty { DEFAULT_LANGS }
        val out = ArrayList<String>(4)
        for (code in src) {
            val f = familyOfCode(code.trim().lowercase())
            if (f != null && f !in out) out += f
        }
        return out.ifEmpty { listOf("hans", "hant") }
    }

    private fun familyOfCode(code: String): String? = when {
        code.isEmpty() -> null
        code == "zh-hant" || code == "cht" || code == "tc" || code == "big5" || code == "zh-tw" || code == "zh-hk" -> "hant"
        code == "zh-hans" || code == "zh" || code == "chi" || code == "zho" || code == "chs" || code == "sc" || code == "zh-cn" || code == "cmn" -> "hans"
        code == "yue" -> "zh"
        code == "en" || code == "eng" -> "en"
        code == "ja" || code == "jpn" -> "ja"
        code == "ko" || code == "kor" -> "ko"
        else -> code
    }

    private fun familyOf(lang: SubLang): String = when (lang) {
        SubLang.Simplified, SubLang.SimplifiedBilingual -> "hans"
        SubLang.Traditional, SubLang.TraditionalBilingual -> "hant"
        SubLang.Chinese -> "zh"
        SubLang.English -> "en"
        SubLang.Japanese -> "ja"
        SubLang.Korean -> "ko"
        SubLang.Unknown -> "unknown"
    }

    private fun langLabel(lang: SubLang): String = when (lang) {
        SubLang.Simplified -> "简体中文"
        SubLang.SimplifiedBilingual -> "简体双语"
        SubLang.Traditional -> "繁体中文"
        SubLang.TraditionalBilingual -> "繁体双语"
        SubLang.Chinese -> "中文"
        SubLang.English -> "英文"
        SubLang.Japanese -> "日文"
        SubLang.Korean -> "韩文"
        SubLang.Unknown -> "语言未知"
    }
}



private val EXT_TAIL = Regex("""\.(mkv|mp4|m4v|avi|ts|m2ts|mov|wmv|flv|webm|rmvb|iso|mpg|mpeg|vob|strm|srt|ass|ssa|smi|sub|idx|vtt|zip|rar|7z)$""", RegexOption.IGNORE_CASE)
private val LANG_TAIL = Regex("""(\.(chs|cht|chi|zho|eng|en|sc|tc|gb|big5|hans|hant|zh|cn|tw|hk|jpn|kor|forced|sdh)){1,4}$""", RegexOption.IGNORE_CASE)
private val BRACKETS = Regex("""\[[^\]]*\]|【[^】]*】|\{[^}]*\}|\([^)]*\)""")
private val RE_SE = Regex("""s(\d{1,2})[ ._-]*e(\d{1,3})""", RegexOption.IGNORE_CASE)
private val RE_X = Regex("""(^|[^0-9])(\d{1,2})x(\d{1,3})([^0-9]|$)""", RegexOption.IGNORE_CASE)
private val RE_SEASON_WORD = Regex("""season[ ._-]*(\d{1,2})""", RegexOption.IGNORE_CASE)

private val RE_EPISODE_WORD = Regex("""(?<![a-z])(?:episode|act)[ ._-]*(\d{1,3})(?![0-9])""", RegexOption.IGNORE_CASE)
private val RE_CN_EP = Regex("""第\s*([0-9]{1,4}|[一二两三四五六七八九十]{1,3})\s*[集话話期回]""")

private val RE_CN_SEASON = Regex("""第\s*([0-9一二两三四五六七八九十]{1,3})\s*季""")





private val RE_ORDINAL_STAGE = Regex("""(?i)(first|second|third|fourth|fifth|sixth|seventh|eighth|ninth|tenth|eleventh|twelfth)[ ._-]*(?:stage|season)""")
private val RE_NUM_STAGE = Regex("""(?i)(?:^|[^a-z0-9])(\d{1,2})(?:st|nd|rd|th)[ ._-]*(?:stage|season)""")
private val RE_CN_PART = Regex("""第\s*([0-9一二两三四五六七八九十]{1,3})\s*部""")
private val RE_STAGE_GLUED = Regex("""(?i)(?:^|[^a-z])stage(\d{1,2})(?![0-9])""")
private val ORDINALS = listOf("first", "second", "third", "fourth", "fifth", "sixth", "seventh", "eighth", "ninth", "tenth", "eleventh", "twelfth")


private val SIDE_STORY = Regex("""(?i)battle[ ._-]*stage|extra[ ._-]*stage|legend[ ._-]*[0-9]|赛车专辑|(?:^|[^a-z])(?:ova|oad)(?:[^a-z]|$)|特别篇|番外|总集篇|新剧场版""")


private val RE_FINAL = Regex("""(?i)final[ ._-]*(?:stage|season)|最终[季部]""")


private val RE_ORD_ALONE = Regex("""(?i)(?:^|[^a-z0-9])(\d{1,2})(?:st|nd|rd|th)(?=$|[ ._\-\]】」)])""")


private val RE_EP_AFTER_SEASON = Regex("""^[ ._\-\])】」]*[(\[【「]?[ ]*(\d{1,3})(?![0-9])(?![ ]*(?:[pik](?![a-z])|x[0-9]|×|bit|fps|帧|年|季|部|期))""", RegexOption.IGNORE_CASE)


private val RE_GLUED_SE = Regex("""[\u4e00-\u9fff](\d)[ _.\-]+(\d{1,3})(?![0-9])(?![ ]*[集话季部期年回篇章岁])""")
private val RE_GLUED_EP = Regex("""[\u4e00-\u9fff](\d{1,3})(?![0-9])(?![ ]*[集话季部期年回篇章岁])""")


private val RE_TRAIL_SE = Regex("""(?:^|[ _.])(\d{1,2})[ _.]+(\d{1,3})$""")


private val RE_BRACKET_EP = Regex("""[\[【(](\d{1,3})[\]】)]""")
private val NOT_EPISODE_NUMBERS = setOf(480, 576, 720)

private val SEASON_MARKS = listOf(RE_CN_SEASON, RE_CN_PART, RE_ORDINAL_STAGE, RE_NUM_STAGE, RE_STAGE_GLUED, RE_FINAL, RE_SEASON_WORD, RE_ORD_ALONE)


private fun episodeAfterSeason(s: String): Int? {
    for (re in SEASON_MARKS) for (m in re.findAll(s)) {
        val rest = s.substring(m.range.last + 1)
        RE_EP_AFTER_SEASON.find(rest)?.groupValues?.get(1)?.toIntOrNull()?.takeIf { it > 0 }?.let { return it }
    }
    return null
}





internal fun foldName(raw: String): String = buildString(raw.length) {
    for (ch in t2s(raw)) append(
        when {
            ch in '\uFF01'..'\uFF5E' -> ch - 0xFEE0
            ch == '\u3000' || ch == '\u00A0' || ch in '\u2000'..'\u200B' || ch == '\u202F' || ch == '\u205F' || ch == '\uFEFF' -> ' '
            else -> ch
        },
    )
}

private fun stageSeason(s: String): Int? =
    RE_ORDINAL_STAGE.find(s)?.groupValues?.get(1)?.let { ORDINALS.indexOf(it.lowercase()) + 1 }?.takeIf { it > 0 }
        ?: RE_NUM_STAGE.find(s)?.groupValues?.get(1)?.toIntOrNull()?.takeIf { it in 1..99 }
        ?: RE_CN_PART.find(s)?.groupValues?.get(1)?.let(::cnNumber)?.takeIf { it in 1..99 }
        ?: RE_STAGE_GLUED.find(s)?.groupValues?.get(1)?.toIntOrNull()?.takeIf { it in 1..99 }
        ?: RE_ORD_ALONE.find(s)?.groupValues?.get(1)?.toIntOrNull()?.takeIf { it in 1..99 }
private val RE_EP = Regex("""(^|[^a-z0-9])(?:ep[ ._-]*|e)(\d{1,3})([^0-9]|$)""", RegexOption.IGNORE_CASE)
private val RE_S_ONLY = Regex("""(^|[^a-z0-9])s(\d{1,2})([^0-9]|$)""", RegexOption.IGNORE_CASE)
private val RE_YEAR = Regex("""(^|[^0-9])((?:19|20)\d{2})([^0-9]|$)""")
private val RE_RES = Regex("""(^|[^0-9])(2160|1080|720|480|576|4320)[pi]([^0-9]|$)""", RegexOption.IGNORE_CASE)
private val RE_UHD = Regex("""(^|[^a-z0-9])(4k|8k|uhd)([^a-z0-9]|$)""", RegexOption.IGNORE_CASE)
private val RE_GROUP_TAIL = Regex("""-([a-z0-9]{2,})$""", RegexOption.IGNORE_CASE)
private val RE_GROUP_HEAD = Regex("""^\[([^\]]{2,20})\]|^【([^】]{2,20})】""")


private val NOISE = setOf(
    "x264", "h264", "x265", "h265", "hevc", "avc", "av1", "xvid", "divx", "vp9", "mpeg2", "h264hi10p", "hi10p",
    "aac", "aac2", "ac3", "eac3", "ddp", "dd", "dts", "dtshd", "truehd", "atmos", "flac", "mp3", "opus", "pcm", "ma", "hdma",
    "10bit", "8bit", "10bits", "hdr", "hdr10", "hdr10plus", "dv", "dovi", "dolby", "vision", "sdr", "hfr", "60fps", "fps",
    "multi", "multisub", "multisubs", "subs", "sub", "subbed", "dubbed", "dual", "audio", "internal", "proper", "repack", "real",
    "extended", "unrated", "remastered", "criterion", "limited", "retail", "complete", "remux", "bdremux", "uhdbluray",
    "chs", "cht", "chi", "zho", "eng", "en", "jpn", "jp", "kor", "kr", "sc", "tc", "gb", "big5", "hans", "hant",
    "simplified", "traditional", "chinese", "english", "japanese", "korean", "bilingual", "forced", "sdh", "cc",
    "简体", "繁体", "简中", "繁中", "中英", "双语", "雙語", "中字", "字幕", "中文", "英文", "日语", "韩语", "内嵌", "外挂", "高清", "超清", "蓝光", "原盘", "特效", "翻译", "校对", "时轴",
    "web", "webdl", "webrip", "bluray", "blu", "ray", "bdrip", "brrip", "bd", "dvd", "dvdrip", "dvdscr", "hdtv", "hdrip", "hdcam", "cam", "telesync", "tc", "ts", "hd", "sd", "uhd", "dl", "rip",
    "4k", "8k", "2160p", "1080p", "720p", "480p", "576p", "4320p", "1080i", "720i", "2160", "1080", "720", "480",
    "srt", "ass", "ssa", "smi", "vtt", "idx", "mkv", "mp4", "avi", "strm", "zip", "rar", "7z",
    "season", "episode", "ep", "part", "cd", "disc", "vol", "volume", "movie", "film", "series", "show", "tv", "all", "final", "end",
    "the", "a", "an", "of", "and", "to", "in", "on", "at", "for", "with", "by", "from",
    "stream", "video", "play", "playlist", "index", "master", "download", "media", "file",
    "第", "集", "季", "话", "話", "期", "回", "版", "之", "和", "与",
)


private val NOISE_SINGLE_CJK = setOf("简", "繁", "中", "英", "日", "韩", "版", "集", "季", "第", "字", "幕", "之", "和", "与")





fun parseName(raw: String): NameParts {
    var s = foldName(raw.trim())

    while (true) {
        val next = EXT_TAIL.replace(s, "")
        val next2 = LANG_TAIL.replace(next, "")
        if (next2 == s) break
        s = next2
    }
    val headGroup = RE_GROUP_HEAD.find(s)?.let { m -> (m.groupValues[1].ifEmpty { m.groupValues[2] }).lowercase() }
    val noBrackets = BRACKETS.replace(s, " ")

    val tailGroup = RE_GROUP_TAIL.find(noBrackets.trim())?.groupValues?.get(1)?.lowercase()
        ?.takeIf { g -> g.any { it in 'a'..'z' } && g !in NOISE }
    val group = tailGroup ?: headGroup?.takeIf { it !in NOISE && it.any { c -> c in 'a'..'z' } }

    val season: Int?
    val episode: Int?
    val se = RE_SE.find(s)
    val x = RE_X.find(s)
    when {
        se != null -> { season = se.groupValues[1].toIntOrNull(); episode = se.groupValues[2].toIntOrNull() }
        x != null -> { season = x.groupValues[2].toIntOrNull(); episode = x.groupValues[3].toIntOrNull() }
        else -> {
            season = RE_CN_SEASON.find(s)?.groupValues?.get(1)?.let(::cnNumber)?.takeIf { it in 1..99 }
                ?: stageSeason(s)
                ?: RE_SEASON_WORD.find(s)?.groupValues?.get(1)?.toIntOrNull()
                ?: RE_S_ONLY.find(s)?.groupValues?.get(2)?.toIntOrNull()
            episode = RE_CN_EP.find(s)?.groupValues?.get(1)?.let(::cnNumber)
                ?: RE_EPISODE_WORD.find(s)?.groupValues?.get(1)?.toIntOrNull()
                ?: RE_EP.find(s)?.groupValues?.get(2)?.toIntOrNull()
                ?: episodeAfterSeason(s)
        }
    }
    val finalSeason = season == null && RE_FINAL.containsMatchIn(s)

    var looseSeason: Int? = null
    var looseEpisode: Int? = null
    if (episode == null) {
        val glued = RE_GLUED_SE.find(noBrackets)
        val trail = RE_TRAIL_SE.find(s)

        val mixed = words(noBrackets).any { w -> w.any { it in '0'..'9' } && w.any { it in 'a'..'z' } && w !in NOISE && codeIn(w) == null }
        when {
            glued != null -> { looseSeason = glued.groupValues[1].toIntOrNull(); looseEpisode = glued.groupValues[2].toIntOrNull() }
            trail != null && season == null -> { looseSeason = trail.groupValues[1].toIntOrNull(); looseEpisode = trail.groupValues[2].toIntOrNull() }
            mixed -> {}
            else -> looseEpisode = RE_GLUED_EP.find(noBrackets)?.groupValues?.get(1)?.toIntOrNull()

                ?: words(noBrackets).filter { w -> w.length <= 3 && w.all { it in '0'..'9' } && w.toInt() !in NOT_EPISODE_NUMBERS }.singleOrNull()?.toInt()
                ?: RE_BRACKET_EP.findAll(s).mapNotNull { it.groupValues[1].toIntOrNull() }.firstOrNull { it > 0 && it !in NOT_EPISODE_NUMBERS }
        }
        if (looseSeason != null && season != null) looseSeason = null
        if (looseEpisode == 0) looseEpisode = null
    }
    val year = RE_YEAR.find(s)?.groupValues?.get(2)?.toIntOrNull()
    val resolution = RE_RES.find(s)?.let { it.groupValues[2] + "p" }
        ?: RE_UHD.find(s)?.let { when (it.groupValues[2].lowercase()) { "8k" -> "4320p"; else -> "2160p" } }
    val source = sourceOf(s)
    val code = codeIn(noBrackets)



    val tokenSource = if (words(noBrackets).any { it.any { c -> c.isLetter() } }) noBrackets
    else BRACKETS.findAll(s).drop(1).joinToString(" ") { it.value.drop(1).dropLast(1) }
    val tokens = words(tokenSource).filterTo(LinkedHashSet<String>()) { w ->
        when {
            w.isEmpty() -> false
            w.all { it in '0'..'9' } -> false
            code != null && w in code.words -> false
            w in NOISE -> false
            w.length == 1 && w in NOISE_SINGLE_CJK -> false
            w == group -> false
            w == year?.toString() -> false
            RE_SE.matches(w) || RE_X.matches(w) -> false
            Regex("""^s\d{1,2}$""").matches(w) || Regex("""^ep?\d{1,3}$""").matches(w) || Regex("""^\d{1,2}x\d{1,3}$""").matches(w) -> false
            w.length < 2 && !isCjk(w) -> false
            else -> true
        }
    }
    return NameParts(tokens, year, season, episode, resolution, source, group, code?.code, finalSeason, looseSeason, looseEpisode)
}





fun codeOf(raw: String): String? {
    var s = raw.trim()
    while (true) {
        val next = LANG_TAIL.replace(EXT_TAIL.replace(s, ""), "")
        if (next == s) break
        s = next
    }
    return codeIn(BRACKETS.replace(s, " "))?.code
}


private class CodeHit(val code: String, val words: Set<String>)







private val RE_CODE = Regex("""(?:^|[^A-Za-z0-9])((?:[Ff][Cc]2[-_ ]?)?)([0-9]{0,3})([A-Za-z]{2,6})([-_ ]?)([0-9]{2,7})(?![0-9])([A-Za-z]*)""")
private val CODE_NOISE = setOf("hi", "ma", "ch", "bit", "bits", "fps", "hz", "mb", "gb", "kbps", "mbps", "mp", "ps", "av", "vc", "op", "ed", "sp", "ova", "oad", "ncop", "nced", "pv", "cm", "no", "nr", "s", "e", "x")
private val CODE_UNIT_TAIL = setOf("p", "i", "k", "bit", "bits", "fps", "hz", "ch", "kbps", "mbps")

private fun codeIn(s: String): CodeHit? {
    for (m in RE_CODE.findAll(s)) {
        val fc2 = m.groupValues[1]
        val lead = m.groupValues[2]
        val letters = m.groupValues[3]
        val sep = m.groupValues[4]
        val digits = m.groupValues[5]
        val tail = m.groupValues[6]
        val low = letters.lowercase()
        if (low in NOISE || low in CODE_NOISE) continue
        if (tail.lowercase() in CODE_UNIT_TAIL) continue
        val upper = letters.all { it in 'A'..'Z' }
        val lower = letters.all { it in 'a'..'z' }
        if (!upper && !lower) continue
        if (sep == " " && !upper) continue
        if (digits.length == 4 && digits.toInt() in 1900..2099) continue
        val number = digits.trimStart('0').ifEmpty { "0" }
        val head = if (fc2.isNotEmpty()) "FC2-" + lead.uppercase() + letters.uppercase() else lead.uppercase() + letters.uppercase()
        val words = setOfNotNull(low, (lead + letters).lowercase(), "fc2".takeIf { fc2.isNotEmpty() })
        return CodeHit("$head-$number", words)
    }
    return null
}

private fun sourceOf(s: String): String? {
    val n = s.lowercase()
    fun has(vararg w: String) = w.any { Regex("(^|[^a-z0-9])${Regex.escape(it)}([^a-z0-9]|$)").containsMatchIn(n) }
    return when {
        has("remux", "bdremux") -> "remux"
        has("bluray", "blu-ray", "bdrip", "brrip", "bd", "uhdbluray") -> "bluray"
        has("web-dl", "webdl", "web dl") -> "webdl"
        has("webrip", "web-rip") -> "webrip"
        has("web") -> "web"
        has("hdtv") -> "hdtv"
        has("dvdrip", "dvd", "dvdscr") -> "dvd"
        has("hdrip") -> "hdrip"
        else -> null
    }
}

private fun isCjk(w: String): Boolean = w.any { it >= '\u4e00' && it <= '\u9fff' }


private fun words(s: String): List<String> {
    val out = ArrayList<String>()
    val sb = StringBuilder()
    var kind = 0
    fun flush() {
        if (sb.isNotEmpty()) { out += sb.toString(); sb.clear() }
    }
    for (c in s.lowercase()) {
        val k = when {
            c in 'a'..'z' || c in '0'..'9' -> 1
            c >= '\u4e00' && c <= '\u9fff' -> 2
            c >= '\u3040' && c <= '\u30ff' -> 2
            c >= '\uac00' && c <= '\ud7af' -> 2
            else -> 0
        }
        if (k == 0) { flush(); kind = 0 } else {
            if (kind != k) flush()
            kind = k
            sb.append(c)
        }
    }
    flush()
    return out
}
