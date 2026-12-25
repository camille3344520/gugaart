package com.gugaart.ui.tvbox

import com.gugaart.tvbox.TvPlayLine
import com.gugaart.tvbox.TvVodDetail








private const val VERSION_MARK = "\u2009·\u2009"


internal fun tvboxSiteFlag(flag: String): String = flag.substringBefore(VERSION_MARK)


internal fun tvboxVersionOf(flag: String): String? = flag.substringAfter(VERSION_MARK, "").takeIf { it.isNotEmpty() }


internal fun tvboxSeriesLike(d: TvVodDetail): Boolean =
    d.lines.any { l -> tvboxRegularCount(l.episodes.map { it.name }) > 1 } || tvboxLooksSeries(d.typeName, d.remarks)

private const val MAX_VERSIONS = 12


internal fun tvboxSplitVersions(d: TvVodDetail): TvVodDetail {
    if (tvboxLooksSeries(d.typeName, d.remarks) || tvboxTotalEpisodes(d.name) != null) return d
    fun films(l: TvPlayLine) = l.episodes.filter { !EXTRA_EPISODE.containsMatchIn(it.name) && !tvboxIsShare(it.url) }
    val many = d.lines.map(::films).filter { it.size > 1 }
    if (many.isEmpty() || many.any { l -> !sameFilm(l.map { it.name }, d.name) }) return d
    return d.copy(
        lines = d.lines.flatMap { l ->
            val films = films(l)
            if (films.size <= 1) return@flatMap listOf(l)
            val names = films.mapIndexed { i, e -> versionName(e.name) ?: "版本 ${i + 1}" }
            films.mapIndexed { i, e ->
                val twin = names.take(i + 1).count { it == names[i] }
                val name = if (names.count { it == names[i] } > 1) "${names[i]} ($twin)" else names[i]

                TvPlayLine(l.flag + VERSION_MARK + name, listOf(e) + if (i == 0) l.episodes - films.toSet() else emptyList())
            }
        },
    )
}


internal fun tvboxUnsplitNote(raw: TvVodDetail, now: TvVodDetail): String? {
    if (now.lines.size != raw.lines.size) return null
    val l = raw.lines.firstOrNull { it.episodes.size in 2..4 } ?: return null
    return "TVBox 没拆成版本：「${raw.name}」${raw.typeName.orEmpty()} ${raw.remarks.orEmpty()}｜${l.flag}｜" + l.episodes.joinToString(" ／ ") { it.name.take(120) + if (tvboxIsShare(it.url)) "（分享链接）" else "" }
}

private fun sameFilm(names: List<String>, title: String): Boolean {
    if (names.size > MAX_VERSIONS || names.any { tvboxEpisodeMarked(it) != null }) return false
    val rest = names.map { versionRest(it, title) }
    if (rest.any { PART.matches(it) }) return false

    if (rest.distinct().size > 1) {
        if (rest.any { r -> r.isNotEmpty() && r.all { it.isDigit() } }) return false
        val han = title.any { it.isHan() }
        val named = tvboxCleanTitle(title).let { t -> t.length >= 2 && names.any { t in it } }
        if (named && rest.any { r -> r.any { it.isLetter() && it.isHan() == han } }) return false
    }

    val years = names.mapNotNull { n -> YEAR.find(n)?.value?.toInt() }
    if (years.isNotEmpty() && years.max() - years.min() > 1) return false

    fun kinds(script: Int) = rest.map { r -> r.filter { it.script() == script } }.filter { it.isNotEmpty() }.distinct().size
    return (0..3).all { kinds(it) <= 1 }
}

private val YEAR = Regex("""(?<!\d)(?:19[3-9]|20[0-4])\d(?![\dpPiIxX×])""")

private fun Char.isHan() = this in '\u4e00'..'\u9fa5'


private fun Char.script(): Int = when {
    isHan() -> 0
    this in '\uac00'..'\ud7a3' || this in '\u1100'..'\u11ff' -> 1
    this in '\u3040'..'\u30ff' -> 2
    else -> 3
}


private fun versionRest(raw: String, title: String): String {
    var s = tvboxFileTitle(raw).replace(BRACKETS, " ")
    for (t in listOf(title.trim(), tvboxCleanTitle(title))) if (t.length >= 2) s = s.replace(t, " ")
    s = s.trim { !it.isLetterOrDigit() }
    while (true) {
        val m = RELEASE.find(s) ?: break
        if (m.range.first > 0) {
            s = s.substring(0, m.range.first)
            break
        }
        s = s.substring(m.range.last + 1).trim { !it.isLetterOrDigit() }
    }
    return s.lowercase().filter { it.isLetterOrDigit() }
}

private val BRACKETS = Regex("""[\[\]【】()（）{}]""")


private val PART = Regex("""[上下中前后][集部篇半]?""")


private val RELEASE = Regex(
    """(?i)(?<![a-z0-9])(?:(?:19|20)\d{2}(?!\d)|(?:2160|1080|720|480)[pi]?(?!\d)|(?:[48]k|uhd|fhd|hd|hdr(?:10\+?)?|sdr|dv|dovi|dolby|vision|web|webrip|blu-?ray|bdrip|bd|remux|hdtv|dvdrip|dvd|tc|ts|hc|cam|imax|3d|[xh][. ]?26[45]|hevc|avc|aac|ddp?[0-9.]*|dts|truehd|atmos|\d+bit|\d+fps|repack|proper|extended|uncut|unrated|ma|nf|amzn|dsnp|dl|hq)(?![a-z]))""" +
        """|国语|国配|粤语|英语|原声|中字|中文|双语|双字|双音|简体|繁体|简繁|中英|内封|内嵌|字幕|蓝光|原盘|原画|杜比|视界|臻彩|真彩|高码|高清|超清|标清|无删减|未删减|导演剪辑版?|剪辑版|加长版?|抢先版?|正片|正式版|全片|完整版|清晰版?|院线版?|特效|修复版?|重制版?|珍藏版?|收藏版?""",
)

private val SIZE = Regex("""([0-9]+(?:\.[0-9]+)?)\s*(T|G|M)i?B?(?![A-Za-z])""", RegexOption.IGNORE_CASE)
private val EDITIONS = Regex("""国语|国配|粤语|双语|导演剪辑|加长|无删减|未删减|抢先|IMAX|3D""", RegexOption.IGNORE_CASE)


private fun versionName(raw: String): String? {
    val s = raw.lowercase()
    val words = listOfNotNull(
        when {
            Regex("(?<![0-9a-z])(4k|2160p?)(?![0-9])").containsMatchIn(s) -> "4K"
            Regex("(?<![0-9])1080[pi]?(?![0-9])").containsMatchIn(s) -> "1080p"
            Regex("(?<![0-9])720p?(?![0-9])").containsMatchIn(s) -> "720p"
            else -> null
        },
        when {
            Regex("杜比视界|(?<![a-z])(dv|dovi)(?![a-z])|dolby.?vision").containsMatchIn(s) -> "杜比视界"
            Regex("(?<![a-z])hdr").containsMatchIn(s) -> "HDR"
            else -> null
        },
        if ("remux" in s || "原盘" in s) "原盘" else null,
        EDITIONS.find(raw)?.value,
    )
    val size = SIZE.find(raw)?.let { it.groupValues[1] + it.groupValues[2].uppercase() + "B" }
    return listOfNotNull(words.joinToString(" ").ifEmpty { null }, size).joinToString(" · ").ifEmpty { null }
}
