package com.gugaart.ui.player

import com.gugugaga.danmaku.match.DanmakuEpisode
import com.gugugaga.danmaku.match.cnToInt
import com.gugugaga.danmaku.match.dice
import com.gugugaga.danmaku.match.labelEpisodes
import com.gugugaga.danmaku.match.norm
import com.gugugaga.danmaku.match.regularEpisodes
import kotlin.math.abs













private val EXTRA_KINDS = listOf(
    "先导" to Regex("先导|超前企划|启动会"),
    "加更" to Regex("加更"),
    "纯享" to Regex("纯享"),
    "预告" to Regex("预告|抢先看|导视|片花"),
    "花絮" to Regex("花絮|彩蛋|幕后|番外|特辑|衍生"),
    "reaction" to Regex("(?i)reaction|vlog"),
)


private val WEAK_EXTRA = Regex("(?i)直播|回顾|精彩|高光|采访|直拍|合集|见面会|(?<![a-z])cut(?![a-z])")


private val LONG_CUT = Regex("会员版|加长版|完整版|未删减|超长版|plus版", RegexOption.IGNORE_CASE)

private const val CN = "[零〇一二两三四五六七八九十百\\d]+"
private val TAGS = Regex("^(?:【[^】]*】\\s*)+")
private val DATE_SEP = Regex("(?<!\\d)(20\\d{2})\\s*[-./年]\\s*(\\d{1,2})\\s*[-./月]\\s*(\\d{1,2})(?!\\d)\\s*日?\\s*期?")
private val DATE_8 = Regex("第?\\s*(?<!\\d)(20\\d{2})(0[1-9]|1[0-2])(0[1-9]|[12]\\d|3[01])(?!\\d)\\s*期?")
private val DATE_6 = Regex("第?\\s*(?<!\\d)(2\\d)(0[1-9]|1[0-2])(0[1-9]|[12]\\d|3[01])(?!\\d)\\s*期?")
private val ISSUE_UNIT = Regex("第\\s*($CN)\\s*([期集话話回])|(?<!\\d)(\\d{1,4})\\s*([期集话話])")
private val ISSUE_EP = Regex("(?i)(?:^|[\\s_\\-.])(?:s\\d{1,2}\\s*)?ep?\\.?\\s*(\\d{1,4})(?!\\d)")
private val ISSUE_BARE = Regex("^\\s*(\\d{1,4})(?=\\s*[上中下]?\\s*(?:$|[\\s（(：:、.\\-_]))|(?<=\\s)(\\d{1,4})\\s*$")


private val PART_NEAR = Regex("^\\s*[（(\\[【:：·\\-]?\\s*([上中下])(?:半?[期集篇部]|半场|半)?\\s*(?=$|[\\s）)\\]】:：,，、·.\\-_|])")
private val PART_PAREN = Regex("[（(]\\s*([上中下])\\s*[）)]|(?:^|\\s)([上中下])[集篇半](?=$|[\\s:：）)])")
private val PART_NUM = Regex("(?i)(?:part|pt|p)\\s*\\.?\\s*([1-9])(?!\\d)")


data class IssueTag(
    val number: Int?,

    val part: Int?,

    val date: Int?,

    val extra: String?,
    val longCut: Boolean,

    val byIssue: Boolean,

    val name: String,
)

private fun fold(s: String): String = buildString {
    for (ch in s) append(if (ch in '！'..'～') ch - 0xFEE0 else if (ch == '　') ' ' else ch)
}

private fun ymd(y: Int, m: Int, d: Int): Int? = if (m in 1..12 && d in 1..31) y * 10000 + m * 100 + d else null

private fun partOf(c: String): Int? = when (c) { "上" -> 1; "中" -> 2; "下" -> 3; else -> null }


fun issueTagOf(title: String, airDate: String? = null): IssueTag {
    var s = fold(title).replace(TAGS, "").trim()
    var date: Int? = null
    for (re in listOf(DATE_SEP, DATE_8, DATE_6)) {
        val m = re.find(s) ?: continue
        val y = m.groupValues[1].toInt().let { if (it < 100) 2000 + it else it }
        date = ymd(y, m.groupValues[2].toInt(), m.groupValues[3].toInt()) ?: continue
        s = s.removeRange(m.range).let { it.substring(0, m.range.first) + " " + it.substring(m.range.first) }.trim()
        break
    }
    var number: Int? = null
    var byIssue = false
    var part: Int? = null
    val m = ISSUE_UNIT.find(s) ?: ISSUE_EP.find(s) ?: ISSUE_BARE.find(s)
    if (m != null) {
        val raw = m.groupValues.drop(1).firstOrNull { it.isNotEmpty() && it !in "期集话話回" }.orEmpty()
        number = cnToInt(raw)?.takeIf { it in 0..3000 }?.toInt()
        if (number != null) {
            byIssue = m.value.trimEnd().endsWith("期")
            var tail = s.substring(m.range.last + 1)
            PART_NEAR.find(tail)?.let { p ->
                part = partOf(p.groupValues[1])
                tail = tail.substring(p.range.last + 1)
            }
            s = s.substring(0, m.range.first) + " " + tail
        }
    } else if (date != null) {
        PART_NEAR.find(s)?.let { p ->
            part = partOf(p.groupValues[1])
            s = s.substring(p.range.last + 1)
        }
    }
    if (part == null) PART_PAREN.find(s)?.let { p ->
        part = partOf(p.groupValues[1].ifEmpty { p.groupValues[2] })
        s = s.replaceRange(p.range, " ")
    }
    if (part == null) PART_NUM.find(s)?.let { p ->
        part = p.groupValues[1].toInt()
        s = s.replaceRange(p.range, " ")
    }
    val extra = EXTRA_KINDS.firstOrNull { it.second.containsMatchIn(s) }?.first
        ?: "别的".takeIf { number == null && date == null && WEAK_EXTRA.containsMatchIn(s) }
    val long = LONG_CUT.containsMatchIn(s)
    return IssueTag(number, part, date ?: airDate?.let(::dayOf), extra, long, byIssue, norm(s.replace(LONG_CUT, " ")))
}





fun dayOf(iso: String?): Int? {
    val m = Regex("^(\\d{4})-?(\\d{2})-?(\\d{2})(?:[T ](\\d{2}))?").find(iso?.trim().orEmpty()) ?: return null
    val day = ymd(m.groupValues[1].toInt(), m.groupValues[2].toInt(), m.groupValues[3].toInt()) ?: return null
    if (m.groupValues[1].toInt() < 1900) return null
    val hour = m.groupValues[4].toIntOrNull() ?: 0
    return if (hour >= 16) dayFromEpoch(epochDay(day) + 1) else day
}


internal fun epochDay(ymd: Int): Int {
    val y0 = ymd / 10000
    val m = ymd / 100 % 100
    val d = ymd % 100
    val y = if (m <= 2) y0 - 1 else y0
    val era = y / 400
    val yoe = y - era * 400
    val doy = (153 * (m + (if (m > 2) -3 else 9)) + 2) / 5 + d - 1
    return era * 146097 + yoe * 365 + yoe / 4 - yoe / 100 + doy - 719468
}

private fun dayFromEpoch(days: Int): Int {
    val z = days + 719468
    val era = z / 146097
    val doe = z - era * 146097
    val yoe = (doe - doe / 1460 + doe / 36524 - doe / 146096) / 365
    val doy = doe - (365 * yoe + yoe / 4 - yoe / 100)
    val mp = (5 * doy + 2) / 153
    val m = if (mp < 10) mp + 3 else mp - 9
    return (yoe + era * 400 + (if (m <= 2) 1 else 0)) * 10000 + m * 100 + doy - (153 * mp + 2) / 5 + 1
}


data class EpisodeWanted(
    val season: Int,
    val episode: Int,
    val title: String? = null,

    val date: Int? = null,

    val count: Int? = null,

    val before: Int? = null,
)


data class EpisodePick(val episode: DanmakuEpisode, val why: String, val byDay: Boolean = false)


fun looksLikeIssue(name: String?): Boolean = name != null && issueTagOf(name).let { it.byIssue || it.date != null }


fun issueListed(eps: List<DanmakuEpisode>): Boolean {
    val tags = eps.map { issueTagOf(it.title, it.airDate) }.filter { it.extra == null }
    if (tags.isEmpty()) return false
    return tags.count { it.byIssue || (it.number == null && it.date != null) || it.part != null } * 2 > tags.size
}





fun pickIssue(eps: List<DanmakuEpisode>, want: EpisodeWanted): EpisodePick? {
    val w = issueTagOf(want.title.orEmpty())
    val day = w.date ?: want.date
    val all = eps.map { it to issueTagOf(it.title, it.airDate) }

    if (w.date != null && w.number == null && w.part == null && w.extra == null && w.name.length < 2) {
        val that = all.filter { it.second.date == w.date }
        val main = that.filter { it.second.extra == null }
        (if (main.isEmpty()) that.singleOrNull() else main.singleOrNull())?.let { return EpisodePick(it.first, "按日期对上", byDay = true) }
    }
    val pool = all.filter { it.second.extra == w.extra }
    if (pool.isEmpty()) return null
    val issue = w.number.takeIf { w.byIssue || w.date != null || w.extra != null }

    fun score(t: IssueTag): Int {
        var s = 0
        if (day != null && t.date != null) {
            val off = abs(epochDay(day) - epochDay(t.date))
            s += when {
                off == 0 -> 60
                off == 1 -> 25
                off <= 3 -> 0
                else -> -30
            }
        }
        if (issue != null && t.number != null) s += if (issue == t.number) 50 else -60
        if (w.part != null && t.part != null) s += if (w.part == t.part) 30 else -40
        if (w.part != null && t.part == null) s -= 10
        if (w.part == null && (t.part ?: 1) > 1) s -= 12
        if (w.name.length >= 2 && t.name.length >= 2) {
            val sim = dice(w.name, t.name)
            if (sim >= 0.5) s += (sim * 50).toInt() else if (t.name.contains(w.name) || w.name.contains(t.name)) s += 25
        }
        if (t.longCut != w.longCut) s -= 8
        return s
    }

    val ranked = pool.map { it to score(it.second) }.sortedByDescending { it.second }
    val (top, points) = ranked.first()

    val next = ranked.getOrNull(1)?.second ?: -1000
    if (points >= 35 && points - next >= 5) {
        val how = listOfNotNull(
            "日期".takeIf { day != null && top.second.date == day },
            "期数".takeIf { issue != null && top.second.number == issue },
            "标题".takeIf { w.name.length >= 2 && top.second.name.length >= 2 && dice(w.name, top.second.name) >= 0.5 },
        ).joinToString("、").ifEmpty { "日期相近" }
        return EpisodePick(top.first, "按${how}对上", byDay = day != null && top.second.date == day)
    }

    if (issue != null || w.date != null || w.extra != null) return null

    val regular = pool.filter { !it.second.longCut }.ifEmpty { pool }
    val dated = regular.all { it.second.number == null && it.second.date != null }
    val order = regular.distinctBy { Triple(it.second.number, it.second.part, if (it.second.number == null) it.second.date ?: it.second.name else 0) }
        .let { l -> if (dated) l.sortedBy { it.second.date } else if (l.all { it.second.number != null }) l.sortedWith(compareBy({ it.second.number }, { it.second.part ?: 1 })) else l }
    val issues = order.groupBy { it.second.number }.filterKeys { it != null }
    val n = want.episode
    return when {
        n < 1 -> null
        order.size == want.count -> order.getOrNull(n - 1)?.let { EpisodePick(it.first, "一共 ${order.size} 个，按顺序第 $n 个") }
        issues.size == want.count && issues.isNotEmpty() ->
            issues.entries.sortedBy { it.key }.getOrNull(n - 1)?.value?.first()?.let { EpisodePick(it.first, "一共 ${issues.size} 期，按顺序第 $n 期") }
        dated -> order.getOrNull(n - 1)?.let { EpisodePick(it.first, "条目只写日期，按顺序第 $n 个") }
        else -> null
    }
}


private class Regulars(eps: List<DanmakuEpisode>) {
    private val r = regularEpisodes(labelEpisodes(eps))
    val list = r.list
    val byNumber = r.byNumber
    val first: Int? = r.list.firstOrNull()?.number
    val size: Int get() = list.size
}





fun pickInSeason(eps: List<DanmakuEpisode>, want: EpisodeWanted): EpisodePick? {
    val r = Regulars(eps)
    if (r.size == 0) return null
    val e = want.episode

    val rel = if (want.count != null && want.before != null && want.before > 0 && e > want.count && e > want.before) e - want.before else e
    val first = r.first
    if (first == null) return r.list.getOrNull(rel - 1)?.let { EpisodePick(it.ep, "条目没写集号，按顺序第 $rel 个") }
    if (first <= 1) return r.byNumber[rel]?.let { EpisodePick(it.ep, if (rel == e) "第 $rel 集" else "从头数第 $e 集 = 这一季第 $rel 集") }

    r.byNumber[e]?.takeIf { rel != e || want.before == null }?.let { return EpisodePick(it.ep, "集号一样（第 $e 集）") }
    want.before?.takeIf { it > 0 }?.let { b -> r.byNumber[b + rel]?.let { return EpisodePick(it.ep, "条目接着上一季数，第 ${b + rel} 集") } }
    return r.list.getOrNull(rel - 1)?.takeIf { it.number == first + rel - 1 }?.let { EpisodePick(it.ep, "条目从第 $first 集写起，取第 $rel 个") }
}


internal fun regularCount(eps: List<DanmakuEpisode>): Int = Regulars(eps).size


fun pickInWhole(eps: List<DanmakuEpisode>, want: EpisodeWanted): EpisodePick? {
    val abs = absoluteOf(want) ?: return null
    val r = Regulars(eps)
    if (r.size < abs) return null
    return r.byNumber[abs]?.let { EpisodePick(it.ep, "整部一条，从头数第 $abs 集") }
}


fun absoluteOf(want: EpisodeWanted): Int? {
    val before = want.before ?: return if (want.season <= 1) want.episode else null
    return if (before > 0 && want.count != null && want.episode > want.count && want.episode > before) want.episode else before + want.episode
}





fun pickInChain(seasons: List<List<DanmakuEpisode>>, absolute: Int): Pair<Int, EpisodePick>? {
    var before = 0
    for ((i, eps) in seasons.withIndex()) {
        val r = Regulars(eps)
        if (r.size == 0) return null
        if (absolute <= before + r.size) {
            val at = absolute - before
            val hit = (if ((r.first ?: 1) <= 1) r.byNumber[at] else r.byNumber[absolute]) ?: r.list.getOrNull(at - 1) ?: return null
            return i to EpisodePick(hit.ep, "从头数第 $absolute 集 = 第 ${i + 1} 条的第 $at 集")
        }
        before += r.size
    }
    return null
}
