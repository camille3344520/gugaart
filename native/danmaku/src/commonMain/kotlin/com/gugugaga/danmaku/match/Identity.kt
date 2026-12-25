package com.gugugaga.danmaku.match

import com.gugugaga.danmaku.JS_WS
import com.gugugaga.danmaku.S
import com.gugugaga.danmaku.jsParseInt
import com.gugugaga.danmaku.jsRound
import com.gugugaga.danmaku.jsTrim
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min







class Target(

    val kind: String,

    val season: Int,

    val episode: Int,

    val episodeName: String?,
    val fileName: String?,
    val runtimeMin: Int?,
)

enum class TitleOrigin { Primary, Original, Alt, Translation, Emby }

class IdentityTitle(val text: String, val info: TitleInfo, val origin: TitleOrigin)

class SeasonInfo(val season: Int, val episodeCount: Int, val year: Int?)

class Identity(

    val source: String,

    val kind: String,
    val tmdbId: Int?,
    val title: String,
    val originalTitle: String?,
    val titles: List<IdentityTitle>,

    val searchTerms: List<String>,

    val year: Int?,

    val yearApprox: Boolean,
    val seasons: List<SeasonInfo>,

    val markerSeason: Int,

    val seasonYear: Int?,

    val seasonEpisodeCount: Int?,
    val animation: Boolean,
    val countries: List<String>,
    val language: String,

    val markerIds: Set<String>,

    val wantsSpecial: Boolean,
)

private const val ANIMATION_GENRE_ID = 16

private val RE_SXXEXX = Regex("s(\\d{1,2})[$JS_WS._-]*e(\\d{1,3})", RegexOption.IGNORE_CASE)
private val RE_DI_JI = Regex("第$S*(\\d{1,3})$S*[集话話]")
private val RE_EP = Regex("(?:^|[^a-z\\d])ep?[$JS_WS._-]?(\\d{1,3})(?![\\d])", RegexOption.IGNORE_CASE)

class EpisodeHint(val season: Int?, val episode: Int?)


fun parseEpisodeFromFileName(name: String): EpisodeHint {
    var m = RE_SXXEXX.find(name)
    if (m != null) return EpisodeHint(jsParseInt(m.groupValues[1]), jsParseInt(m.groupValues[2]))
    m = RE_DI_JI.find(name)
    if (m != null) return EpisodeHint(null, jsParseInt(m.groupValues[1]))
    m = RE_EP.find(name)
    if (m != null) return EpisodeHint(null, jsParseInt(m.groupValues[1]))
    return EpisodeHint(null, null)
}

private val PATH_SEP = Regex("[\\\\/]")

fun buildTarget(input: MatchInput): Target {
    val isMovie = input.type == "Movie"
    val fileName = input.path?.takeIf { it.isNotEmpty() }?.split(PATH_SEP)?.last()
    val hint = if (!isMovie && !fileName.isNullOrEmpty()) parseEpisodeFromFileName(fileName) else EpisodeHint(null, null)
    val season = if (isMovie) 1 else (input.parentIndexNumber ?: (if (input.type == "Season") (input.indexNumber ?: 1) else (hint.season ?: 1)))
    val episode = if (isMovie) 1 else if (input.type == "Series" || input.type == "Season") 1 else max(1, input.indexNumber ?: hint.episode ?: 1)
    return Target(
        kind = if (isMovie) "movie" else "tv",
        season = season,
        episode = episode,
        episodeName = if (isMovie) null else input.name,
        fileName = fileName,
        runtimeMin = input.runTimeTicks?.takeIf { it != 0L }?.let { jsRound(it / 600_000_000.0).toInt() },
    )
}

fun parseId(value: String?): Int? {
    if (value.isNullOrEmpty()) return null
    val n = jsParseInt(value)
    return if (n != null && n > 0) n else null
}

class SeriesIds(val tmdb: Int?, val imdb: String?, val tvdb: Int?) {
    val any: Boolean get() = tmdb != null || imdb != null || tvdb != null
}


fun seriesIds(input: MatchInput, trustProviderIdsForEpisodes: Boolean = false): SeriesIds {
    fun pick(ids: EmbyProviderIds?) = SeriesIds(parseId(ids?.tmdb), ids?.imdb?.takeIf { it.isNotEmpty() }, parseId(ids?.tvdb))
    if (input.type == "Movie") return pick(input.providerIds)
    val series = pick(input.seriesProviderIds)
    if (series.any) return series

    if (input.type == "Series" || input.type == "Season" || trustProviderIdsForEpisodes) return pick(input.providerIds)
    return SeriesIds(null, null, null)
}

fun embyTitle(input: MatchInput): String =
    (if (input.type == "Movie") input.name else (input.seriesName ?: input.name)) ?: ""

private fun yearOf(date: String?): Int? {
    if (date.isNullOrEmpty()) return null
    return jsParseInt(date.take(4))
}

private class RawTitle(val text: String, val origin: TitleOrigin)

private val LEADING_TRAILING_DIGITS = Regex("^\\d{1,4}|\\d{1,4}\\z")





private fun dedupeTitles(raw: List<RawTitle>, markerSeason: Int, dropExtensions: Boolean = false): List<IdentityTitle> {
    val seen = HashSet<String>()
    val out = ArrayList<IdentityTitle>()
    val primaryInfo = raw.firstOrNull()?.let { analyzeTitle(it.text) }
    val primaryCompact = primaryInfo?.compact ?: ""
    val primaryMarkers = (primaryInfo?.markers ?: emptyList()).map { it.id }.toSet()
    for (r in raw) {
        val text = jsTrim(r.text)
        if (text.isEmpty()) continue
        val info = analyzeTitle(text)
        if (info.compact.length < 2) continue
        if (r.origin != TitleOrigin.Primary && r.origin != TitleOrigin.Emby) {

            if (primaryCompact.isNotEmpty() && info.compact != primaryCompact && info.compact.replace(LEADING_TRAILING_DIGITS, "") == primaryCompact) continue

            if (info.markers.any { it.weight > 0 && it.id !in primaryMarkers }) continue
            if (dropExtensions && r.origin != TitleOrigin.Original && primaryCompact.isNotEmpty() && info.compact.length > primaryCompact.length && info.compact.startsWith(primaryCompact)) continue
        }

        val s = info.season
        if (s is SeasonMark.Num && s.n != markerSeason) continue

        val key = info.compact
        if (!seen.add(key)) continue
        out.add(IdentityTitle(text, info, r.origin))
    }
    return out
}

private fun computeSearchTerms(titles: List<IdentityTitle>): List<String> {
    val terms = ArrayList<String>()
    val seen = HashSet<String>()
    fun push(t: IdentityTitle) {
        val k = t.info.compact
        if (k.isEmpty() || !seen.add(k)) return
        terms.add(t.info.spaced)
    }

    for (t in titles) if (hasCjk(t.info.spaced)) push(t)
    for (t in titles) if (!hasCjk(t.info.spaced)) push(t)
    return terms
}

private val ZH_TAGS = listOf("zh-CN", "zh-SG", "zh-TW", "zh-HK")
private val ZH_COUNTRIES = listOf("CN", "TW", "HK", "SG")


fun identityFromTmdb(d: TmdbTitleDetails, target: Target, source: String, input: MatchInput): Identity {
    val primary = analyzeTitle(d.name)
    val ps = primary.season
    val markerSeason = if (ps is SeasonMark.Num) ps.n else target.season
    val raw = ArrayList<RawTitle>()
    raw.add(RawTitle(d.name, TitleOrigin.Primary))
    if (d.originalName.isNotEmpty()) raw.add(RawTitle(d.originalName, TitleOrigin.Original))

    for (t in d.translations) if (t.tag in ZH_TAGS) raw.add(RawTitle(t.name, TitleOrigin.Translation))
    for (a in d.altTitles) if (a.country in ZH_COUNTRIES && hasCjk(a.title)) raw.add(RawTitle(a.title, TitleOrigin.Alt))

    for (t in d.translations) if (t.tag == "en-US" || t.tag == "ja-JP") raw.add(RawTitle(t.name, TitleOrigin.Translation))
    for (a in d.altTitles) if (a.country !in ZH_COUNTRIES && a.country == "US") raw.add(RawTitle(a.title, TitleOrigin.Alt))
    if (input.type != "Movie") {
        val et = embyTitle(input)
        if (et.isNotEmpty()) raw.add(RawTitle(et, TitleOrigin.Emby))
    } else if (!input.name.isNullOrEmpty()) raw.add(RawTitle(input.name, TitleOrigin.Emby))

    val multiSeason = d.kind == "tv" && d.seasons.count { it.seasonNumber > 0 } > 1
    val titles = dedupeTitles(raw, markerSeason, multiSeason)
    val seasons = d.seasons.filter { it.seasonNumber > 0 }.map { SeasonInfo(it.seasonNumber, it.episodeCount, yearOf(it.airDate)) }
    val year = yearOf(d.date)
    val tSeason = seasons.firstOrNull { it.season == target.season }
    val seasonYear = if (target.kind == "movie") year else (tSeason?.year ?: (if (target.season == 1) year else null))
    val markerIds = HashSet<String>()
    for (t in titles) if (t.origin == TitleOrigin.Primary || t.origin == TitleOrigin.Emby) for (m in t.info.markers) markerIds.add(m.id)
    return Identity(
        source = source,
        kind = d.kind,
        tmdbId = d.id,
        title = d.name,
        originalTitle = d.originalName.ifEmpty { null },
        titles = titles,
        searchTerms = computeSearchTerms(titles),
        year = year,
        yearApprox = false,
        seasons = seasons,
        markerSeason = markerSeason,
        seasonYear = seasonYear,
        seasonEpisodeCount = if (target.kind == "movie") 1 else (tSeason?.episodeCount ?: input.seasonEpisodeCount),
        animation = d.genres.any { it.id == ANIMATION_GENRE_ID },
        countries = d.originCountry,
        language = d.originalLanguage,
        markerIds = markerIds,
        wantsSpecial = target.season == 0,
    )
}

private val RE_ANIMATION_GENRE = Regex("animation|anime|动画|动漫|アニメ", RegexOption.IGNORE_CASE)


fun identityFromEmby(input: MatchInput, target: Target): Identity {
    val title = embyTitle(input)
    val primary = analyzeTitle(title)
    val ps = primary.season
    val markerSeason = if (ps is SeasonMark.Num) ps.n else target.season
    val raw = ArrayList<RawTitle>()
    raw.add(RawTitle(title, TitleOrigin.Emby))
    if (!input.originalTitle.isNullOrEmpty()) raw.add(RawTitle(input.originalTitle, TitleOrigin.Original))
    val titles = dedupeTitles(raw, markerSeason)
    val year = if (target.kind == "movie") input.productionYear else (input.seriesProductionYear ?: input.productionYear)
    val animation = (input.genres ?: emptyList()).any { RE_ANIMATION_GENRE.containsMatchIn(it) }
    val markerIds = HashSet<String>()
    for (t in titles) for (m in t.info.markers) markerIds.add(m.id)
    val countEntry = input.seriesEpisodeCounts?.get(target.season)


    val seasonYears = input.seasonYears.orEmpty()
    val seasons = if (target.kind == "movie") emptyList() else input.seriesEpisodeCounts.orEmpty().entries
        .filter { it.key > 0 && it.value > 0 }
        .sortedBy { it.key }
        .map { SeasonInfo(it.key, it.value, seasonYears[it.key]) }
    val seasonYear = if (target.kind == "movie") year else (seasonYears[target.season] ?: (if (target.season <= 1) year else null))
    return Identity(
        source = "emby",
        kind = target.kind,
        tmdbId = null,
        title = title,
        originalTitle = input.originalTitle,
        titles = titles,
        searchTerms = computeSearchTerms(titles),
        year = year,
        yearApprox = target.kind == "tv" && input.seriesProductionYear == null && target.season > 1 && seasonYears[target.season] == null,
        seasons = seasons,
        markerSeason = markerSeason,
        seasonYear = seasonYear,
        seasonEpisodeCount = if (target.kind == "movie") 1 else (input.seasonEpisodeCount ?: countEntry),
        animation = animation,
        countries = emptyList(),
        language = "",
        markerIds = markerIds,
        wantsSpecial = target.season == 0,
    )
}

fun summarizeIdentity(id: Identity): IdentitySummary = IdentitySummary(
    source = id.source,
    kind = id.kind,
    tmdbId = id.tmdbId,
    title = id.title,
    originalTitle = id.originalTitle,
    year = id.year,
    seasonYear = id.seasonYear,
    seasonEpisodeCount = id.seasonEpisodeCount,
    animation = id.animation,
    searchTerms = id.searchTerms,
)

class PickedHit(val hit: TmdbSearchHit, val confident: Boolean)

private const val PEAK_NONE = Double.NEGATIVE_INFINITY





fun pickTmdbHit(hits: List<TmdbSearchHit>, input: MatchInput, target: Target): PickedHit? {
    if (hits.isEmpty()) return null
    val wanted = listOf(embyTitle(input), input.originalTitle ?: "").filter { it.isNotEmpty() }.map { analyzeTitle(it).compact }
    val year = if (target.kind == "movie") input.productionYear else input.seriesProductionYear
    var best: TmdbSearchHit? = null
    var bestScore = PEAK_NONE
    var second = -1.0
    for (h in hits.take(8)) {
        val names = listOf(h.name, h.originalName).filter { it.isNotEmpty() }.map { analyzeTitle(it).compact }
        var titleScore = 0.0
        for (w in wanted) for (n in names) titleScore = max(titleScore, if (w == n) 1.0 else if (norm(w) == norm(n)) 1.0 else dice(w, n) * 0.7)
        if (titleScore < 0.55) continue
        val hy = jsParseInt(h.date.take(4))
        var yearScore = 0.0
        if (year != null && year != 0 && hy != null) {
            yearScore = if (hy == year) 0.4 else if (abs(hy - year) == 1) 0.2 else if (target.kind == "tv" && hy < year) 0.0 else -0.3
        }
        val pop = min(0.15, log10(1 + h.popularity) / 20)
        val score = titleScore + yearScore + pop
        if (best == null || score > bestScore) {
            if (best != null) second = max(second, bestScore)
            best = h
            bestScore = score
        } else second = max(second, score)
    }
    val b = best ?: return null
    return PickedHit(b, bestScore >= 1.0 && bestScore - max(second, 0.0) >= 0.15)
}
