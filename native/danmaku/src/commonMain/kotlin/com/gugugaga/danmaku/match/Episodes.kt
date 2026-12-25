package com.gugugaga.danmaku.match

import com.gugugaga.danmaku.JS_WS
import com.gugugaga.danmaku.S
import com.gugugaga.danmaku.jsParseInt
import com.gugugaga.danmaku.jsToFixed
import com.gugugaga.danmaku.jsTrim
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min






enum class EpisodeKind(val id: String) { Regular("regular"), Special("special"), Extra("extra") }

class EpisodeLabel(
    val ep: DanmakuEpisode,
    val kind: EpisodeKind,

    var number: Int?,

    val name: String,
)

private val EXTRA_WORDS = Regex("预告|花絮|彩蛋|抢先看|纯享|回顾|幕后|导视|片花|直播|加更|特辑|番外|先导|精彩|高光|cut(?![a-z])|reaction", RegexOption.IGNORE_CASE)
private val SPECIAL_PREFIX = Regex("^(?:s|sp|c|o|t|p|pv|cm|op|ed)$S*(\\d+)(?![a-z\\d])", RegexOption.IGNORE_CASE)
private val SOURCE_TAGS = Regex("^(?:【[^】]*】$S*)+")
private val ONLY_DIGITS = Regex("^\\d+\\z")

private const val CN_NUM = "[零〇一二两三四五六七八九十百\\d]+"
private const val DASHES = "_\\-－—"





fun labelEpisodes(eps: List<DanmakuEpisode>): List<EpisodeLabel> {
    val labels = eps.map { ep ->
        val clean = jsTrim(ep.title.replace(SOURCE_TAGS, ""))
        val sp = SPECIAL_PREFIX.find(clean)
        if (sp != null) return@map EpisodeLabel(ep, EpisodeKind.Special, jsParseInt(sp.groupValues[1]), clean)
        val extra = EXTRA_WORDS.containsMatchIn(clean)
        val num = numberFromTitle(clean)
        if (extra) return@map EpisodeLabel(ep, EpisodeKind.Extra, num, clean)
        if (num != null) return@map EpisodeLabel(ep, EpisodeKind.Regular, num, stripNumbering(clean))
        EpisodeLabel(ep, EpisodeKind.Regular, null, clean)
    }

    val numbered = labels.count { it.kind == EpisodeKind.Regular && it.number != null }
    val regularTotal = labels.count { it.kind == EpisodeKind.Regular }
    if (regularTotal > 0 && numbered < regularTotal * 0.5) {
        for (l in labels) {
            if (l.kind != EpisodeKind.Regular || l.number != null) continue
            if (ONLY_DIGITS.matches(l.ep.number)) l.number = jsParseInt(l.ep.number)
        }
    }
    return labels
}

private val RE_NUM_BEFORE_UNIT = Regex("第$S*($CN_NUM)$S*[集话話回期]")
private val RE_NUM_AT_END = Regex("(?:^|[$JS_WS$DASHES])(?:ep?\\.?$S*)?(\\d{1,4})\\z", RegexOption.IGNORE_CASE)
private val RE_EP_PREFIX = Regex("(?:^|[$JS_WS$DASHES])ep?\\.?$S*(\\d{1,4})(?![\\d])", RegexOption.IGNORE_CASE)
private val RE_NUM_AT_START = Regex("^(\\d{1,4})[$JS_WS.、:：\\-]")

private fun numberFromTitle(t: String): Int? {
    RE_NUM_BEFORE_UNIT.find(t)?.let { return cnToInt(it.groupValues[1])?.coerceAtMost(Int.MAX_VALUE.toLong())?.toInt() }
    RE_NUM_AT_END.find(t)?.let { return jsParseInt(it.groupValues[1]) }
    RE_EP_PREFIX.find(t)?.let { return jsParseInt(it.groupValues[1]) }
    RE_NUM_AT_START.find(t)?.let { return jsParseInt(it.groupValues[1]) }
    return null
}

private val STRIP_UNIT = Regex("第$S*[零〇一二两三四五六七八九十百\\d]+$S*[集话話回期]")
private val STRIP_TAIL = Regex("(?:^|[$JS_WS$DASHES])(?:ep?\\.?$S*)?\\d{1,4}\\z", RegexOption.IGNORE_CASE)
private val WS_RUN = Regex("$S+")

private fun stripNumbering(t: String): String =
    jsTrim(t.replace(STRIP_UNIT, " ").replaceFirst(STRIP_TAIL, " ").replace(WS_RUN, " "))

class RegularList(

    val list: List<EpisodeLabel>,
    val byNumber: Map<Int, EpisodeLabel>,
)

fun regularEpisodes(labels: List<EpisodeLabel>): RegularList {
    val byNumber = LinkedHashMap<Int, EpisodeLabel>()
    val unnumbered = ArrayList<EpisodeLabel>()
    for (l in labels) {
        if (l.kind != EpisodeKind.Regular) continue
        val n = l.number
        if (n == null) unnumbered.add(l) else if (!byNumber.containsKey(n)) byNumber[n] = l
    }
    val list = ArrayList(byNumber.values.sortedBy { it.number ?: 0 })

    if (list.isEmpty()) list.addAll(unnumbered)
    return RegularList(list, byNumber)
}

class MapContext(
    val identity: Identity,
    val target: Target,

    val tmdbEpisodeNames: Map<Int, String>? = null,
)

class MapOutcome(
    val ok: Boolean,
    val episode: MatchEpisode? = null,

    val notes: List<String>,
)

private fun toEpisode(l: EpisodeLabel, animeId: Long, number: Int, mapping: Mapping, target: Target) =
    MatchEpisode(l.ep.episodeId, animeId, l.ep.title, number, mapping, target.season, target.episode)


fun mapMovie(member: Member, bangumi: DanmakuBangumi, ctx: MapContext): MapOutcome {
    val labels = labelEpisodes(bangumi.episodes)
    val regular = labels.filter { it.kind == EpisodeKind.Regular }
    val pool = regular.ifEmpty { labels }
    if (pool.isEmpty()) return MapOutcome(false, notes = listOf("该条目没有分集"))
    if (pool.size == 1) {
        return MapOutcome(true, toEpisode(pool[0], member.anime.animeId, 1, Mapping.Single, ctx.target), listOf("电影条目只有 1 个分集，直接采用"))
    }
    val want = norm(ctx.identity.title)
    var best: EpisodeLabel? = null
    var bestSim = -1.0
    for (l in pool) {
        val sim = dice(norm(l.name), want) + (if (norm(l.name).contains(want)) 0.3 else 0.0)
        if (sim > bestSim) {
            bestSim = sim
            best = l
        }
    }
    val chosen = best ?: pool[0]
    return MapOutcome(true, toEpisode(chosen, member.anime.animeId, 1, Mapping.Single, ctx.target), listOf("电影条目含 ${pool.size} 个分集，按标题相似度选“${chosen.name}”"))
}

private val RE_SPECIAL_TYPE = Regex("ova|特别|tv特别", RegexOption.IGNORE_CASE)


private fun mapSpecial(member: Member, labels: List<EpisodeLabel>, ctx: MapContext): MapOutcome {
    val target = ctx.target
    val entryIsSpecial = member.info.markers.any { it.extra } || RE_SPECIAL_TYPE.containsMatchIn(member.c.typeLabel)
    var pool = if (entryIsSpecial) labels else labels.filter { it.kind != EpisodeKind.Regular }
    if (pool.isEmpty()) pool = labels
    if (pool.isEmpty()) return MapOutcome(false, notes = listOf("该条目没有分集"))
    val wanted = ctx.tmdbEpisodeNames?.get(target.episode) ?: target.episodeName
    if (wanted != null && wanted.isNotEmpty() && norm(wanted).length >= 2) {
        val w = norm(wanted)
        val scored = pool.map { it to dice(norm(it.name), w) }.sortedByDescending { it.second }
        val top = scored.firstOrNull()
        if (top != null && top.second >= 0.5) {
            return MapOutcome(
                true,
                toEpisode(top.first, member.anime.animeId, top.first.number ?: target.episode, Mapping.TitleSimilarity, target),
                listOf("特别篇：按集名相似度(${jsToFixed(top.second, 2)})选“${top.first.name}”"),
            )
        }
    }
    val pick = pool.getOrNull(target.episode - 1) ?: return MapOutcome(false, notes = listOf("特别篇池只有 ${pool.size} 个分集，不含第 ${target.episode} 个"))
    return MapOutcome(true, toEpisode(pick, member.anime.animeId, target.episode, Mapping.Direct, target), listOf("特别篇：按顺序取第 ${target.episode} 个（池内 ${pool.size} 个）"))
}


fun mapEpisodeInEntry(member: Member, bangumi: DanmakuBangumi, ctx: MapContext): MapOutcome {
    val identity = ctx.identity
    val target = ctx.target
    val labels = labelEpisodes(bangumi.episodes)
    if (target.season == 0) return mapSpecial(member, labels, ctx)
    val (list, byNumber) = regularEpisodes(labels).let { it.list to it.byNumber }
    val notes = ArrayList<String>()
    val e = target.episode
    val eCount = identity.seasonEpisodeCount
    notes.add("条目共 ${labels.size} 个分集，其中正片 ${list.size} 集${if (eCount != null && eCount != 0) "（TMDB 该季 $eCount 集）" else ""}")

    if (list.isEmpty()) return MapOutcome(false, notes = notes + "没有可识别的正片分集")

    val markerSeason = identity.markerSeason
    val seasonMatches = if (member.explicitSeason) member.effSeason == markerSeason else markerSeason == 1


    if (seasonMatches || identity.seasons.size <= 1) {
        val hit = byNumber[e]
        if (hit != null) return MapOutcome(true, toEpisode(hit, member.anime.animeId, e, Mapping.Direct, target), notes + "按集号直接映射 → 第 $e 集")
        if (byNumber.isEmpty() && list.getOrNull(e - 1) != null) {
            val l = list[e - 1]
            return MapOutcome(true, toEpisode(l, member.anime.animeId, e, Mapping.Direct, target), notes + "分集无编号，按顺序取第 $e 个")
        }
    }


    if (!member.explicitSeason && markerSeason > 1 && identity.seasons.size > 1) {
        var offset = 0
        for (s in identity.seasons) if (s.season < markerSeason) offset += s.episodeCount
        val abs = offset + e
        val hit = byNumber[abs]
        if (hit != null && list.size >= abs) {
            return MapOutcome(
                true,
                toEpisode(hit, member.anime.animeId, abs, Mapping.AbsoluteOffset, target),
                notes + "多季合并条目：前 ${markerSeason - 1} 季共 $offset 集，绝对集号 = $offset + $e = $abs",
            )
        }

        if (eCount != null && eCount != 0 && list.size >= eCount * 0.9 && list.size <= eCount * 1.3 + 1) {
            val direct = byNumber[e]
            if (direct != null) return MapOutcome(true, toEpisode(direct, member.anime.animeId, e, Mapping.Direct, target), notes + "无季标记但集数与该季一致，按集号直接映射")
        }
    }


    val wanted = ctx.tmdbEpisodeNames?.get(e) ?: target.episodeName
    if (wanted != null && wanted.isNotEmpty() && norm(wanted).length >= 2) {
        val w = norm(wanted)
        val scored = list.map { it to dice(norm(it.name), w) }.sortedByDescending { it.second }
        val top = scored.getOrNull(0)
        val next = scored.getOrNull(1)
        if (top != null && top.second >= 0.8 && (next == null || top.second - next.second >= 0.2)) {
            return MapOutcome(
                true,
                toEpisode(top.first, member.anime.animeId, top.first.number ?: e, Mapping.TitleSimilarity, target),
                notes + "集号映射失败，按集名相似度(${jsToFixed(top.second, 2)})选“${top.first.name}”",
            )
        }
    }
    return MapOutcome(false, notes = notes + "条目中没有第 $e 集（正片 ${list.size} 集）")
}

class PartEntry(val member: Member, val bangumi: DanmakuBangumi)


fun mapPartChain(parts: List<PartEntry>, ctx: MapContext): MapOutcome {
    val target = ctx.target
    val notes = ArrayList<String>()
    var before = 0
    val counts = ArrayList<Int>()
    for (p in parts) counts.add(regularEpisodes(labelEpisodes(p.bangumi.episodes)).list.size)
    val eCount = ctx.identity.seasonEpisodeCount
    notes.add("分篇条目共 ${parts.size} 篇，正片集数 ${counts.joinToString(" + ")} = ${counts.sum()}${if (eCount != null && eCount != 0) "（TMDB 该季 $eCount 集）" else ""}")
    for (i in parts.indices) {
        val count = counts[i]
        if (target.episode <= before + count) {
            val local = target.episode - before
            val p = parts[i]
            val rl = regularEpisodes(labelEpisodes(p.bangumi.episodes))
            val hit = rl.byNumber[local] ?: rl.list.getOrNull(local - 1)
            if (hit != null) {
                return MapOutcome(
                    true,
                    toEpisode(hit, p.member.anime.animeId, local, Mapping.PartChain, target),
                    notes + "第 ${target.episode} 集落在第 ${i + 1} 篇（“${p.member.info.base}”）的第 $local 集",
                )
            }
        }
        before += count
    }
    return MapOutcome(false, notes = notes + "分篇合计 $before 集，不含第 ${target.episode} 集")
}

class ValidationDelta(val delta: Double, val notes: List<String>)


fun validationDelta(labels: List<EpisodeLabel>, ctx: MapContext, part: Boolean, merged: Boolean): ValidationDelta {
    val notes = ArrayList<String>()
    var delta = 0.0
    val rl = regularEpisodes(labels)
    val list = rl.list
    val byNumber = rl.byNumber
    val eCount = ctx.identity.seasonEpisodeCount
    if (eCount != null && eCount != 0 && !part && !merged && ctx.identity.kind == "tv") {
        if (list.size == eCount) {
            delta += 5
            notes.add("正片集数 ${list.size} 与 TMDB 一致")
        } else if (abs(list.size - eCount) <= max(1.0, eCount * 0.1)) {
            delta += 3
            notes.add("正片集数 ${list.size} 接近 TMDB($eCount)")
        } else if (list.size < eCount * 0.8) {
            delta -= 5
            notes.add("正片集数 ${list.size} 明显少于 TMDB($eCount)")
        }
    }
    val names = ctx.tmdbEpisodeNames
    if (names != null && names.isNotEmpty() && byNumber.isNotEmpty()) {
        val sample = listOf(1, ceil(names.size / 2.0).toInt(), names.size).distinct()
        var compared = 0
        var hits = 0
        for (n in sample) {
            val tmdbName = names[n]
            val cand = byNumber[n]
            if (tmdbName == null || tmdbName.isEmpty() || cand == null || norm(cand.name).length < 2 || norm(tmdbName).length < 2) continue
            compared++
            val a = norm(tmdbName)
            val b = norm(cand.name)
            if (dice(a, b) >= 0.6 || a.contains(b) || b.contains(a)) hits++
        }
        if (compared >= 2) {
            if (hits >= 2) {
                delta += 5
                notes.add("抽样 $compared 集中 $hits 集的集名与 TMDB 吻合")
            } else if (hits == 1) {
                delta += 2
                notes.add("抽样 $compared 集中 1 集的集名与 TMDB 吻合")
            } else {
                delta -= 2
                notes.add("抽样 $compared 集的集名与 TMDB 均不吻合")
            }
        }
    }
    return ValidationDelta(max(-10.0, min(10.0, delta)), notes)
}
