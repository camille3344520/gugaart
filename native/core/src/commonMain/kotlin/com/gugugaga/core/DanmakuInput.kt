package com.gugugaga.core

import kotlinx.serialization.Serializable





@Serializable
data class DanmakuMatchInput(

    val kind: String,
    val embyItemId: String? = null,

    val title: String,
    val originalTitle: String? = null,

    val episodeTitle: String? = null,
    val year: Int? = null,

    val seriesYear: Int? = null,
    val premiereDate: String? = null,

    val seasonNumber: Int? = null,
    val episodeNumber: Int? = null,
    val episodeNumberEnd: Int? = null,
    val isSpecial: Boolean = false,

    val tmdbId: Int? = null,

    val seriesTmdbId: Int? = null,
    val imdbId: String? = null,
    val seriesImdbId: String? = null,
    val tvdbId: Int? = null,
    val seriesTvdbId: Int? = null,
    val runtimeMs: Long? = null,

    val fileName: String? = null,
    val seriesId: String? = null,
    val seasonId: String? = null,

    val genres: List<String>? = null,

    val seasonEpisodeCounts: Map<Int, Int>? = null,

    val seasonYears: Map<Int, Int>? = null,
)


fun getProviderId(item: BaseItemDto, provider: String): String? {
    val want = provider.lowercase()
    for ((k, v) in item.providerIds) {
        val key = k.lowercase()
        if ((key == want || (want == "tmdb" && key == "themoviedb")) && !v.isNullOrEmpty()) return jsTrim(v).ifEmpty { null }
    }
    return null
}

private fun positiveInt(s: String?): Int? {
    if (s.isNullOrEmpty()) return null
    val n = s.toDoubleOrNull() ?: return null
    return if (n == kotlin.math.floor(n) && n > 0 && n <= Int.MAX_VALUE) n.toInt() else null
}

fun getTmdbId(item: BaseItemDto): Int? = positiveInt(getProviderId(item, "Tmdb"))
fun getTvdbId(item: BaseItemDto): Int? = positiveInt(getProviderId(item, "Tvdb"))
fun getImdbId(item: BaseItemDto): String? {
    val v = getProviderId(item, "Imdb")
    return if (v != null && Regex("^tt\\d+$", RegexOption.IGNORE_CASE).matches(v)) v.lowercase() else null
}

fun getItemKind(item: BaseItemDto): String = when (item.type) {
    "Movie" -> "movie"
    "Episode" -> "episode"
    "Series" -> "series"
    "Season" -> "season"
    else -> "other"
}


fun getSeasonNumber(item: BaseItemDto): Int? = when (item.type) {
    "Season" -> item.indexNumber
    "Episode" -> item.parentIndexNumber
    else -> null
}

fun getEpisodeNumber(item: BaseItemDto): Int? = if (item.type == "Episode") item.indexNumber else null
fun getEpisodeNumberEnd(item: BaseItemDto): Int? = if (item.type == "Episode") item.indexNumberEnd else null

fun isSpecialEpisode(item: BaseItemDto): Boolean = (item.type == "Episode" || item.type == "Season") && getSeasonNumber(item) == 0


fun getSeriesTitle(item: BaseItemDto): String =
    if (item.type == "Episode" || item.type == "Season") jsTrim(item.seriesName ?: item.name) else jsTrim(item.name)

fun getReleaseYear(item: BaseItemDto): Int? {
    val py = item.productionYear
    if (py != null && py > 1800) return py
    val y = item.premiereDate?.take(4)?.toIntOrNull()
    return if (y != null && y > 1800) y else null
}

fun getRuntimeMsOf(item: BaseItemDto): Long? = item.runTimeTicks?.takeIf { it > 0 }?.let { (it + 5_000) / 10_000 }


fun getFileStem(item: BaseItemDto): String? {
    val path = item.path ?: item.mediaSources.firstOrNull()?.path ?: return null
    if (path.isEmpty()) return null
    val clean = path.split('?', '#')[0]
    val base = clean.split('\\', '/').filter { it.isNotEmpty() }.lastOrNull() ?: return null
    val decoded = decodeURIComponentOrNull(base) ?: base
    val stem = decoded.replace(Regex("\\.[A-Za-z0-9]{1,5}$"), "")
    return stem.ifEmpty { null }
}





fun toDanmakuMatchInput(item: BaseItemDto, series: BaseItemDto? = null): DanmakuMatchInput {
    val kind = getItemKind(item)
    val episodeLike = kind == "episode" || kind == "season"
    val seriesYear = when {
        series != null -> getReleaseYear(series)
        kind == "series" -> getReleaseYear(item)
        else -> null
    }
    return DanmakuMatchInput(
        kind = kind,
        embyItemId = item.id.takeIf { it.isNotEmpty() },
        title = getSeriesTitle(item),

        originalTitle = (if (episodeLike && series != null) series.originalTitle else item.originalTitle)?.takeIf { it.isNotEmpty() },
        episodeTitle = if (kind == "episode") item.name.takeIf { it.isNotEmpty() } else null,
        year = getReleaseYear(item),
        seriesYear = seriesYear,
        premiereDate = item.premiereDate?.takeIf { it.isNotEmpty() },
        seasonNumber = getSeasonNumber(item),
        episodeNumber = getEpisodeNumber(item),
        episodeNumberEnd = getEpisodeNumberEnd(item),
        isSpecial = isSpecialEpisode(item),
        tmdbId = getTmdbId(item),
        imdbId = getImdbId(item),
        tvdbId = getTvdbId(item),
        seriesTmdbId = if (kind == "series") getTmdbId(item) else series?.let(::getTmdbId),
        seriesImdbId = if (kind == "series") getImdbId(item) else series?.let(::getImdbId),
        seriesTvdbId = if (kind == "series") getTvdbId(item) else series?.let(::getTvdbId),
        runtimeMs = getRuntimeMsOf(item),
        fileName = getFileStem(item),
        seriesId = (item.seriesId ?: if (kind == "series") item.id else null)?.takeIf { it.isNotEmpty() },
        seasonId = (item.seasonId ?: if (kind == "season") item.id else null)?.takeIf { it.isNotEmpty() },
        genres = ((if (episodeLike && series != null) series.genres else item.genres).ifEmpty { item.genres }).takeIf { it.isNotEmpty() },
    )
}


fun DanmakuMatchInput.withSeasonFacts(f: SeriesSeasonFacts): DanmakuMatchInput = copy(
    genres = genres ?: f.genres.takeIf { it.isNotEmpty() },
    seasonEpisodeCounts = f.episodes.takeIf { it.isNotEmpty() },
    seasonYears = f.years.takeIf { it.isNotEmpty() },
)







data class SeriesSeasonFacts(val episodes: Map<Int, Int>, val years: Map<Int, Int>, val genres: List<String> = emptyList())


fun seriesSeasonFactsOf(episodes: List<BaseItemDto>): SeriesSeasonFacts {
    val real = episodes.filter { it.type == "Episode" && !it.locationType.equals("Virtual", ignoreCase = true) }
    val bySeason = real.groupBy { it.parentIndexNumber ?: 1 }
    return SeriesSeasonFacts(
        episodes = bySeason.mapValues { it.value.size },
        years = bySeason.mapNotNull { (s, list) ->
            list.mapNotNull { it.premiereDate?.take(4)?.toIntOrNull()?.takeIf { y -> y > 1800 } }.minOrNull()?.let { s to it }
        }.toMap(),
    )
}
