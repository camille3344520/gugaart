package com.gugugaga.danmaku.match

import com.gugugaga.danmaku.S
import com.gugugaga.danmaku.jsParseInt
import com.gugugaga.danmaku.jsTrim
import com.gugugaga.danmaku.nfkc










data class Marker(
    val id: String,

    val text: String,

    val weight: Int,

    val extra: Boolean,
)

class TitleInfo(

    val text: String,

    val spaced: String,

    val compact: String,

    val season: SeasonMark?,

    val part: Int?,
    val markers: List<Marker>,
)

private class MarkerRule(val id: String, val re: Regex, val weight: Int, val extra: Boolean)


private const val NB = "(?<![a-z])"
private const val NA = "(?![a-z])"


private val MARKER_RULES: List<MarkerRule> = listOf(
    MarkerRule("audio", Regex("有声书|有声剧|有声小说|广播剧|听书|畅听版|听剧"), 40, true),
    MarkerRule("motion", Regex("动态漫画?|漫动画|动画漫|漫剧|条漫|动漫版|漫画版"), 30, true),
    MarkerRule("commentary", Regex("解说|吐槽|点评|赏析|混剪|精剪|高光|纯享|集锦|名场面|盘点|揭秘|react(?:ion)?$NA"), 30, true),
    MarkerRule("extra", Regex("花絮|彩蛋|幕后|专访|访谈|纪实|预告|先导|片花|探班|后记|番外|会员(?:专享|彩蛋)|发布会|宣传片|深度推荐|主题曲"), 30, true),
    MarkerRule("recap", Regex("总集篇|合集篇?|精华版?|剪辑版"), 25, true),
    MarkerRule("finale-special", Regex("完结篇|大结局篇?"), 22, true),
    MarkerRule("ova", Regex("$NB(?:ova|oad|ona)$NA"), 25, true),
    MarkerRule("movie-edition", Regex("剧场版|电影版|大电影|${NB}the movie$NA"), 20, false),
    MarkerRule("live-action", Regex("真人版|真人剧|真人电视剧|真人电影"), 20, false),
    MarkerRule("special", Regex("特别篇|特别版|特别编|特别放送|特辑|特典|${NB}sp\\d*$NA|${NB}specials?$NA"), 15, true),
    MarkerRule("dub-yue", Regex("粤语版?|粤配|广东话"), 10, false),
    MarkerRule("dub-other", Regex("日语版|日配|英语版|英配|韩语版|泰语版|俄语版|原声版|中配|配音版"), 8, false),
    MarkerRule("dub-mandarin", Regex("普通话版?|国语版?|华语版"), 0, false),
    MarkerRule(
        "edition",
        Regex("周年纪念版|纪念版|重制版|修复版|导演剪辑版|加长版|未删减版|无删减版|完整版|高清版|蓝光版|珍藏版|典藏版|终极版|$NB(?:hd|4k|dvd)版"),
        6,
        false,
    ),
)

private const val SEASON_NUM = "[零〇一二两三四五六七八九十百\\d]+"
private const val NOT_WORD = "(?<![A-Za-z0-9_])"
private const val NOT_WORD_AFTER = "(?![A-Za-z0-9_])"

private class SeasonRule(val re: Regex, val final: Boolean, val words: Boolean = false)


private val ORDINAL_WORDS = listOf("first", "second", "third", "fourth", "fifth", "sixth", "seventh", "eighth", "ninth", "tenth")

private val SEASON_RULES: List<SeasonRule> = listOf(
    SeasonRule(Regex("第$S*($SEASON_NUM)$S*[季期辑]"), false),
    SeasonRule(Regex("第$S*($SEASON_NUM)$S*部(?!分)"), false),
    SeasonRule(Regex("${NB}season$S*(\\d{1,2})(?![a-z\\d])"), false),
    SeasonRule(Regex("(?<![a-z\\d])(\\d{1,2})(?:st|nd|rd|th)$S+season"), false),
    SeasonRule(Regex("(?<![a-z\\d])s(\\d{1,2})(?![a-z\\d])"), false),
    SeasonRule(Regex("(?:the$S+)?final$S+season|最终季|最终章"), true),


    SeasonRule(Regex("${NB}(first|second|third|fourth|fifth|sixth|seventh|eighth|ninth|tenth)$S*stage$NA"), false, words = true),
    SeasonRule(Regex("(?<![a-z\\d])(\\d{1,2})(?:st|nd|rd|th)$S*stage$NA"), false),
    SeasonRule(Regex("${NB}final$S+stage$NA"), true),
)

private class PartRule(val re: Regex, val fixed: Int?)

private val PART_RULES: List<PartRule> = listOf(
    PartRule(Regex("part\\.?$S*(\\d)(?![\\d])"), null),
    PartRule(Regex("第$S*($SEASON_NUM)$S*部分"), null),
    PartRule(Regex("前篇|上篇|前半(?:季|部)?|上半(?:季|部)?|上部|\\($S*上$S*\\)|${NOT_WORD}part${S}*one$NOT_WORD_AFTER"), 1),
    PartRule(Regex("后篇|下篇|后半(?:季|部)?|下半(?:季|部)?|下部|\\($S*下$S*\\)|${NOT_WORD}part${S}*two$NOT_WORD_AFTER"), 2),
)


fun analyzeTitle(text: String): TitleInfo {
    var s = t2s(nfkc(text).lowercase())
    val markers = ArrayList<Marker>()

    for (rule in MARKER_RULES) {
        s = rule.re.replace(s) { m ->
            markers.add(Marker(rule.id, m.value, rule.weight, rule.extra))
            " "
        }
    }

    var season: SeasonMark? = null
    for (rule in SEASON_RULES) {
        s = rule.re.replace(s) { m ->
            if (season == null) {
                if (rule.final) season = SeasonMark.Final
                else if (rule.words) {
                    val n = ORDINAL_WORDS.indexOf(m.groupValues.getOrElse(1) { "" }) + 1
                    if (n > 0) season = SeasonMark.Num(n)
                } else {
                    val n = cnToInt(m.groupValues.getOrElse(1) { "" })
                    if (n != null && n > 0 && n < 100) season = SeasonMark.Num(n.toInt())
                }
            }
            " "
        }
    }

    var part: Int? = null
    for (rule in PART_RULES) {
        s = rule.re.replace(s) { m ->
            if (part == null) {
                if (rule.fixed != null) part = rule.fixed
                else {
                    val n = cnToInt(m.groupValues.getOrElse(1) { "" })
                    if (n != null && n > 0 && n < 20) part = n.toInt()
                }
            }
            " "
        }
    }

    val spaced = foldTitle(s)

    return TitleInfo(text, spaced, spaced.replace(" ", ""), season, part, markers)
}

enum class WorkKind { Tv, Movie, Anime, AnimeMovie, Variety, Doc, Other }

private val RE_ANIME_MOVIE = Regex("剧场版|劇場版|动画电影|动漫电影")
private val RE_VARIETY = Regex("综艺|真人秀|脱口秀")
private val RE_DOC = Regex("纪实|纪录|documentary")
private val RE_ANIME = Regex("动漫|动画|网络放送|tv特别|ova|tvseries|tvspecial|${NOT_WORD}web$NOT_WORD_AFTER|${NOT_WORD}ova$NOT_WORD_AFTER|anime")
private val RE_TV = Regex("电视剧|短剧|剧集|连续剧")
private val RE_MOVIE = Regex("电影|movie")


fun classifyKind(vararg labels: String): WorkKind {
    val t = labels.joinToString("|").lowercase()
    if (RE_ANIME_MOVIE.containsMatchIn(t)) return WorkKind.AnimeMovie
    if (RE_VARIETY.containsMatchIn(t)) return WorkKind.Variety
    if (RE_DOC.containsMatchIn(t)) return WorkKind.Doc
    if (RE_ANIME.containsMatchIn(t)) return WorkKind.Anime
    if (RE_TV.containsMatchIn(t)) return WorkKind.Tv
    if (RE_MOVIE.containsMatchIn(t)) return WorkKind.Movie
    return WorkKind.Other
}

class ParsedCandidateTitle(
    val info: TitleInfo,
    val raw: String,

    val base: String,

    val year: Int?,
    val typeLabel: String,
    val source: String,
) {
    val spaced: String get() = info.spaced
    val compact: String get() = info.compact
    val season: SeasonMark? get() = info.season
    val part: Int? get() = info.part
    val markers: List<Marker> get() = info.markers
}

private val RE_FROM = Regex("$S*(?<![A-Za-z0-9_])from$S+([A-Za-z0-9_.-]+)$S*\\z")
private val RE_TYPE = Regex("[【\\[]([^【\\]】]*)[】\\]]$S*\\z")
private val RE_YEAR = Regex("[（(]$S*(\\d{4}|n/a|未知)$S*[)）]$S*\\z", RegexOption.IGNORE_CASE)


fun parseCandidateTitle(raw: String): ParsedCandidateTitle {
    var rest = jsTrim(raw)
    var source = ""

    val from = RE_FROM.find(rest)
    if (from != null) {
        source = from.groupValues[1].lowercase()
        rest = jsTrim(rest.substring(0, from.range.first))
    }
    var typeLabel = ""
    val type = RE_TYPE.find(rest)
    if (type != null) {
        typeLabel = jsTrim(type.groupValues[1])
        rest = jsTrim(rest.substring(0, type.range.first))
    }
    var year: Int? = null
    val yr = RE_YEAR.find(rest)
    if (yr != null) {
        val y = jsParseInt(yr.groupValues[1])
        if (y != null && y in 1900..2100) year = y
        rest = jsTrim(rest.substring(0, yr.range.first))
    }
    return ParsedCandidateTitle(analyzeTitle(rest), raw, rest, year, typeLabel, source)
}
