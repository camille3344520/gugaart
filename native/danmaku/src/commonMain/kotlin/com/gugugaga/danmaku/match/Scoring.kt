package com.gugugaga.danmaku.match

import com.gugugaga.danmaku.jsRound
import com.gugugaga.danmaku.jsToFixed
import com.gugugaga.danmaku.jsTrim
import com.gugugaga.danmaku.num
import com.gugugaga.danmaku.sgn
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min








class Member(
    val c: MatchCandidate,
    val anime: DanmakuAnime,
    val info: ParsedCandidateTitle,
    val kind: WorkKind,

    val effSeason: Int,

    val explicitSeason: Boolean,
    val sourceRank: Int,

    val noise: Int,
)

class Cluster(
    val key: String,

    val members: List<Member>,

    val score: Double,
)

private class TitleScore(
    val score: Double,
    val relation: TitleRelation,
    val note: String,

    val sequelSeason: Int? = null,

    val rest: String? = null,
)

private val ONE_OR_TWO_DIGITS = Regex("^\\d{1,2}\\z")
private val ENDS_WITH_DIGIT = Regex("\\d\\z")


private fun relate(c: TitleInfo, t: TitleInfo): TitleScore? {
    val cc = c.compact
    val tt = t.compact
    if (cc.isEmpty() || tt.isEmpty()) return null
    if (cc == tt) return TitleScore(50.0, TitleRelation.Exact, "标题与身份名“${t.text}”完全一致")

    if (cc.startsWith(tt)) {
        val rest = cc.substring(tt.length)

        if (ONE_OR_TWO_DIGITS.matches(rest) && !ENDS_WITH_DIGIT.containsMatchIn(tt)) {
            val n = rest.toInt()
            if (n >= 2) return TitleScore(42.0, TitleRelation.SequelNumber, "标题为“${t.text}”+续作序号$n", sequelSeason = n)
        }
    }

    val idx = cc.indexOf(tt)
    if (idx >= 0) {
        val sc = " ${c.spaced} "
        val st = " ${t.spaced} "
        if (sc.contains(st)) {
            val rest = jsTrim(c.spaced.replaceFirst(t.spaced, ""))
            return TitleScore(34.0, TitleRelation.Subtitle, "标题含身份名“${t.text}”并带副标题（${rest.ifEmpty { "—" }}）", rest = rest)
        }
        val ratio = tt.length.toDouble() / cc.length
        val score = min(25.0, 50.0 * ratio * ratio)
        return TitleScore(
            jsRound(score * 10) / 10,
            TitleRelation.Embedded,
            "仅在更长的连续汉字串内部包含“${t.text}”（${tt.length}/${cc.length}字，无词边界）",
        )
    }

    if (min(cc.length, tt.length) >= 4) {
        val d = dice(cc, tt)
        if (d >= 0.8) return TitleScore(jsRound(50 * d * 0.8), TitleRelation.Fuzzy, "标题与“${t.text}”近似(相似度${jsToFixed(d, 2)})")
    }
    return null
}

private fun bestTitleScore(info: ParsedCandidateTitle, aliasInfos: List<TitleInfo>, identity: Identity): TitleScore {
    var best: TitleScore? = null
    fun consider(r: TitleScore?, viaAlias: Boolean) {
        if (r == null) return
        val adj = if (viaAlias) TitleScore(min(r.score, 46.0), if (r.relation == TitleRelation.Exact) TitleRelation.AliasExact else r.relation, r.note, r.sequelSeason, r.rest) else r
        if (viaAlias && r.relation != TitleRelation.Exact) return
        val b = best
        if (b == null || adj.score > b.score) best = adj
    }
    for (t in identity.titles) {
        consider(relate(info.info, t.info), false)
        for (a in aliasInfos) {
            if (a.season != null && info.season != null && a.season != info.season) continue
            consider(relate(a, t.info), true)
        }
    }
    return best ?: TitleScore(0.0, TitleRelation.None, "标题与身份名无关")
}

private enum class IdentityClass(val live: Boolean) { TvLive(true), TvAnime(false), MovieLive(true), MovieAnime(false) }

private fun identityClass(identity: Identity): IdentityClass =
    if (identity.kind == "movie") (if (identity.animation) IdentityClass.MovieAnime else IdentityClass.MovieLive)
    else (if (identity.animation) IdentityClass.TvAnime else IdentityClass.TvLive)


private fun kindScore(cls: IdentityClass, kind: WorkKind): Double = when (cls) {
    IdentityClass.TvLive -> when (kind) { WorkKind.Tv -> 15; WorkKind.Anime -> -20; WorkKind.AnimeMovie -> -20; WorkKind.Movie -> -15; WorkKind.Variety -> -20; WorkKind.Doc -> -20; WorkKind.Other -> -5 }
    IdentityClass.TvAnime -> when (kind) { WorkKind.Tv -> -12; WorkKind.Anime -> 15; WorkKind.AnimeMovie -> -10; WorkKind.Movie -> -15; WorkKind.Variety -> -20; WorkKind.Doc -> -20; WorkKind.Other -> -5 }
    IdentityClass.MovieLive -> when (kind) { WorkKind.Tv -> -10; WorkKind.Anime -> -12; WorkKind.AnimeMovie -> -12; WorkKind.Movie -> 15; WorkKind.Variety -> -20; WorkKind.Doc -> -8; WorkKind.Other -> -5 }
    IdentityClass.MovieAnime -> when (kind) { WorkKind.Tv -> -10; WorkKind.Anime -> 6; WorkKind.AnimeMovie -> 15; WorkKind.Movie -> 12; WorkKind.Variety -> -20; WorkKind.Doc -> -8; WorkKind.Other -> -5 }
}.toDouble()

private fun kindLabel(kind: WorkKind): String = when (kind) {
    WorkKind.Tv -> "电视剧"
    WorkKind.Movie -> "电影"
    WorkKind.Anime -> "动漫"
    WorkKind.AnimeMovie -> "剧场版"
    WorkKind.Variety -> "综艺"
    WorkKind.Doc -> "纪实"
    WorkKind.Other -> "其他"
}

private class YearDelta(val v: Double, val note: String)

private fun yearDelta(cy: Int?, ty: Int?, approx: Boolean): YearDelta? {
    if (cy == null || ty == null) return null
    val d = abs(cy - ty)
    var v: Double = when (d) {
        0 -> 20.0
        1 -> 12.0
        2 -> -3.0
        else -> -25.0
    }
    if (approx) v = if (d <= 3) max(v, 2.0) else v / 2
    return YearDelta(v, if (d == 0) "年份一致($cy)" else "年份相差${d}年($cy vs $ty)")
}

private fun sourceRank(source: String, config: MatchConfig): Int {
    val i = config.sourcePriority.indexOf(source)
    return if (i >= 0) i else config.sourcePriority.size
}

private fun cumulativeBefore(identity: Identity, season: Int): Int? {
    if (identity.seasons.isEmpty()) return null
    var sum = 0
    for (s in identity.seasons) if (s.season < season) sum += s.episodeCount
    return sum
}

private val STRIP_LETTER_S = Regex("s+")


fun scoreAnime(anime: DanmakuAnime, identity: Identity, target: Target, config: MatchConfig): Member {
    val info = parseCandidateTitle(anime.title)
    val aliasInfos = anime.aliases.map { analyzeTitle(it) }
    val kind = classifyKind(info.typeLabel, anime.type, anime.typeDescription)
    val source = anime.source.ifEmpty { info.source }
    val f = Features()
    val notes = ArrayList<String>()


    val ts = bestTitleScore(info, aliasInfos, identity)
    f.title = ts.score
    notes.add(ts.note)


    val lastSeason = if (identity.seasons.isNotEmpty()) identity.seasons.maxOf { it.season } else null
    val infoSeason = info.season
    val candSeason: Int? = when {
        infoSeason == SeasonMark.Final -> lastSeason ?: 99
        infoSeason is SeasonMark.Num -> infoSeason.n
        ts.sequelSeason != null -> ts.sequelSeason
        else -> null
    }
    val explicitSeason = candSeason != null
    val effSeason = candSeason ?: 1


    val wantYear = identity.seasonYear ?: identity.year
    var yd = yearDelta(info.year, wantYear, identity.yearApprox)

    val mergedCum = cumulativeBefore(identity, identity.markerSeason + 1)
    val mergedPlausible = identity.kind == "tv" && !explicitSeason && identity.markerSeason > 1 && mergedCum != null && anime.episodeCount >= mergedCum * 0.9
    if (mergedPlausible && identity.year != null) {
        val alt = yearDelta(info.year, identity.year, false)
        if (alt != null && (yd == null || alt.v * 0.5 > yd.v)) yd = YearDelta(jsRound(alt.v * 0.5), "多季合并条目按首季年份比对(${alt.note})")
    }
    if (identity.wantsSpecial && info.year != null && identity.year != null) {

        f.year = if (info.year >= identity.year - 1) 5.0 else -10.0
        notes.add(if (f.year > 0) "特别篇年份(${info.year})不早于正片(${identity.year})" else "年份(${info.year})早于正片(${identity.year})")
    } else if (yd != null) {
        f.year = yd.v
        notes.add(yd.note)
    } else if (info.year == null) notes.add("候选无年份")


    val cls = identityClass(identity)
    var kv = kindScore(cls, kind)
    if (identity.source == "emby" && !identity.animation && (kind == WorkKind.Anime || kind == WorkKind.AnimeMovie) && identity.kind == "tv") kv = max(kv, -10.0)
    f.kind = kv
    notes.add("类型：候选“${kindLabel(kind)}” vs 目标“${if (cls == IdentityClass.MovieLive || cls == IdentityClass.MovieAnime) "电影" else "剧集"}${if (identity.animation) "(动画)" else "(真人)"}”${if (kv >= 10) "，一致" else if (kv < 0) "，不符" else "，部分相符"}")


    val markerSeason = identity.markerSeason

    val arcLike = ts.relation == TitleRelation.Subtitle && !explicitSeason && (ts.rest ?: "").replace(STRIP_LETTER_S, "").let { it.endsWith("篇") || it.endsWith("章") }
    if (identity.wantsSpecial) {

    } else if (identity.kind == "movie") {
        if (explicitSeason && effSeason >= 2) {
            f.season = -35.0
            notes.add("标题带续作/季序号$effSeason，目标为首部")
        }
    } else if (explicitSeason) {
        if (effSeason == markerSeason) {
            f.season = if (markerSeason > 1) 10.0 else 3.0
            notes.add("季号一致(第${markerSeason}季)")
        } else {
            f.season = -35.0
            notes.add("季号不符(候选第${effSeason}季，目标第${markerSeason}季)")
        }
    } else if (arcLike && markerSeason > 1) {

        val e = identity.seasonEpisodeCount
        val yearOk = identity.seasonYear != null && info.year == identity.seasonYear

        val countOk = e != null && e > 0 && anime.episodeCount >= e * 0.9 && anime.episodeCount <= e * 1.3 + 1
        if (yearOk && countOk) {
            f.season = 10.0
            notes.add("篇章名条目（${ts.rest}）：年份与集数都与TMDB第${markerSeason}季吻合")
        } else if (yearOk) {
            f.season = 3.0
            notes.add("篇章名条目（${ts.rest}）：年份与TMDB第${markerSeason}季吻合，集数不吻合")
        } else {
            f.season = -10.0
            notes.add("篇章名条目（${ts.rest}）：年份/集数与TMDB第${markerSeason}季不吻合")
        }
    } else if (markerSeason > 1) {
        val cum = cumulativeBefore(identity, markerSeason + 1)
        if (cum != null && anime.episodeCount >= cum * 0.9) {
            f.season = -4.0
            notes.add("无季标记，集数可能为多季合并条目")
        } else {
            f.season = -15.0
            notes.add("无季标记且集数(${anime.episodeCount})不足以包含第${markerSeason}季")
        }
    }


    val n = anime.episodeCount
    if (identity.kind == "movie") {
        f.episodes = if (n == 1) 10.0 else if (n <= 3) 4.0 else -5.0
        notes.add("条目集数$n${if (n == 1) "(单片)" else ""}")
    } else {
        val e = identity.seasonEpisodeCount
        val partOrMerged = info.part != null || (!explicitSeason && markerSeason > 1 && !arcLike)
        if (!partOrMerged) {
            if (e != null && e > 0) {
                if (n == e) {
                    f.episodes = 10.0
                    notes.add("集数与TMDB一致($n)")
                } else if (abs(n - e) <= max(1.0, e * 0.1)) {
                    f.episodes = 6.0
                    notes.add("集数接近TMDB($n vs $e)")
                } else if (n > e) {
                    f.episodes = if (n <= e * 1.6) 2.0 else 0.0
                    notes.add("集数多于TMDB($n vs $e)，可能含特辑/OP/ED")
                } else {
                    f.episodes = if (n >= e * 0.9) 3.0 else -8.0
                    notes.add("集数少于TMDB($n vs $e)")
                }
            }
            if (n < target.episode) {
                f.episodes = -15.0
                notes.add("集数($n)小于目标集号(${target.episode})")
            }
        } else if (info.part != null) notes.add("分篇条目(part ${info.part})，集数按分篇累计")
    }


    val rank = sourceRank(source, config)
    f.source = max(0.0, jsRound(5 * (1 - rank.toDouble() / max(1, config.sourcePriority.size))))


    var noise = 0
    val seen = LinkedHashSet<String>()
    val noteMarkers = ArrayList<String>()
    for (m in info.markers) {
        if (!seen.add(m.id)) continue
        if (m.id in identity.markerIds) continue
        if (identity.wantsSpecial && m.extra) {
            f.noise += 15
            noteMarkers.add("${m.text}(+15,目标为特别篇)")
            continue
        }
        noise += m.weight
        if (m.weight > 0) noteMarkers.add("${m.text}(-${m.weight})")
    }
    noise = min(30, noise)
    f.noise -= noise
    if (identity.wantsSpecial && info.markers.none { it.extra }) {
        f.noise -= 15
        notes.add("正片条目，目标为特别篇(-15)")
    }
    if (noteMarkers.isNotEmpty()) notes.add("标记: ${noteMarkers.joinToString("、")}")

    val score = totalScore(f, config)

    val candidate = MatchCandidate(
        animeId = anime.animeId,
        bangumiId = anime.bangumiId,
        title = anime.title,
        base = info.base,
        year = info.year,
        kind = kindLabel(kind),
        typeLabel = info.typeLabel.ifEmpty { anime.typeDescription },
        source = source,
        episodeCount = anime.episodeCount,
        score = score,
        features = f,
        relation = ts.relation,
        notes = notes,
        markers = seen.toList(),
        season = info.season ?: ts.sequelSeason?.let { SeasonMark.Num(it) },
        part = info.part,
        eliminated = ts.relation == TitleRelation.None || score < config.minScore,
    )
    return Member(candidate, anime, info, kind, effSeason, explicitSeason, rank, noise)
}


fun totalScore(f: Features, config: MatchConfig): Double {
    var total = 0.0
    for (k in FeatureName.entries) total += f[k] * (config.weights[k] ?: 1.0)
    return max(0.0, min(100.0, jsRound(total * 10) / 10))
}

private class ClusterBuild(val key: String, val members: ArrayList<Member>, val rep: Member)





fun clusterMembers(members: List<Member>, config: MatchConfig): List<Cluster> {
    val sorted = members.sortedByDescending { it.c.score }
    val clusters = ArrayList<ClusterBuild>()
    for (m in sorted) {
        val key = "${m.info.compact}|s${m.effSeason}|${kindName(m.kind)}"
        val home = clusters.firstOrNull { cl ->
            if (cl.key != key) return@firstOrNull false
            val ry = cl.rep.info.year
            val my = m.info.year
            if (ry == null || my == null) return@firstOrNull true
            val limit = if (m.info.part != null || cl.rep.info.part != null) 3 else 1
            abs(ry - my) <= limit
        }
        if (home != null) home.members.add(m) else clusters.add(ClusterBuild(key, arrayListOf(m), m))
    }
    val out = clusters.map { cl ->
        val best = cl.members[0]

        val ordered = cl.members.sortedWith { a, b ->
            val aNear = best.c.score - a.c.score <= config.sameWorkTolerance
            val bNear = best.c.score - b.c.score <= config.sameWorkTolerance
            if (aNear != bNear) return@sortedWith if (aNear) -1 else 1
            if (aNear && bNear) {
                if (a.noise != b.noise) return@sortedWith a.noise - b.noise
                if (a.sourceRank != b.sourceRank) return@sortedWith a.sourceRank - b.sourceRank
            }

            if (b.c.score > a.c.score) 1 else if (b.c.score < a.c.score) -1 else 0
        }
        val ids = ordered.map { it.c.animeId }
        val family = ordered.map { m -> FamilyMember(m.c.animeId, m.c.bangumiId, m.c.title, m.c.source, m.c.part, m.c.episodeCount) }
        for (m in ordered) {
            m.c.sameWork = ids.filter { it != m.c.animeId }
            m.c.family = listOf(family.first { it.animeId == m.c.animeId }) + family.filter { it.animeId != m.c.animeId }
        }
        Cluster(cl.key, ordered, ordered[0].c.score)
    }
    return out.sortedByDescending { it.score }
}

private fun kindName(kind: WorkKind): String = when (kind) {
    WorkKind.Tv -> "tv"
    WorkKind.Movie -> "movie"
    WorkKind.Anime -> "anime"
    WorkKind.AnimeMovie -> "anime-movie"
    WorkKind.Variety -> "variety"
    WorkKind.Doc -> "doc"
    WorkKind.Other -> "other"
}

class Decision(
    val status: MatchStatus,

    val viable: List<Cluster>,
    val lead: Double,
)

fun decide(clusters: List<Cluster>, config: MatchConfig): Decision {
    val viable = clusters.filter { !it.members[0].c.eliminated }
    if (viable.isEmpty()) return Decision(MatchStatus.None, viable, 0.0)
    val top = viable[0]
    val second = viable.getOrNull(1)
    val lead = top.score - (second?.score ?: 0.0)
    if (top.score >= config.adoptScore && lead >= config.adoptLead) return Decision(MatchStatus.Matched, viable, lead)
    return Decision(MatchStatus.Ambiguous, viable, lead)
}

internal fun featuresLine(c: MatchCandidate): String =
    "[标题${num(c.features.title)} 年份${sgn(c.features.year)} 类型${sgn(c.features.kind)} 季${sgn(c.features.season)} 集数${sgn(c.features.episodes)} 来源${sgn(c.features.source)} 噪声${sgn(c.features.noise)}${if (c.features.validation != 0.0) " 校验${sgn(c.features.validation)}" else ""}]"
