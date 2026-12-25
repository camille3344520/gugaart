package com.gugugaga.danmaku.match

import com.gugugaga.core.DanmakuMatchInput
import com.gugugaga.danmaku.num
import kotlinx.serialization.Serializable






data class EmbyProviderIds(val tmdb: String? = null, val imdb: String? = null, val tvdb: String? = null)

data class MatchInput(

    val type: String,

    val name: String? = null,

    val seriesName: String? = null,
    val originalTitle: String? = null,

    val productionYear: Int? = null,

    val seriesProductionYear: Int? = null,
    val premiereDate: String? = null,

    val providerIds: EmbyProviderIds? = null,

    val seriesProviderIds: EmbyProviderIds? = null,

    val parentIndexNumber: Int? = null,

    val indexNumber: Int? = null,
    val indexNumberEnd: Int? = null,

    val seasonEpisodeCount: Int? = null,

    val seriesEpisodeCounts: Map<Int, Int>? = null,

    val runTimeTicks: Long? = null,
    val genres: List<String>? = null,
    val path: String? = null,

    val seasonYears: Map<Int, Int>? = null,
)


fun DanmakuMatchInput.toMatchInput(): MatchInput {
    fun ids(tmdb: Int?, imdb: String?, tvdb: Int?): EmbyProviderIds? {
        val t = tmdb?.takeIf { it != 0 }?.toString()
        val i = imdb?.takeIf { it.isNotEmpty() }
        val v = tvdb?.takeIf { it != 0 }?.toString()
        return if (t == null && i == null && v == null) null else EmbyProviderIds(t, i, v)
    }
    val runtimeTicks = runtimeMs?.takeIf { it != 0L }?.let { it * 10_000 }
    val path = fileName?.takeIf { it.isNotEmpty() }
    if (kind == "movie") {
        return MatchInput(
            type = "Movie",
            name = title,
            originalTitle = originalTitle?.takeIf { it.isNotEmpty() },
            productionYear = year?.takeIf { it != 0 },
            premiereDate = premiereDate?.takeIf { it.isNotEmpty() },
            providerIds = ids(tmdbId, imdbId, tvdbId),
            runTimeTicks = runtimeTicks,
            path = path,
            genres = genres,
        )
    }
    return MatchInput(
        type = when (kind) { "series" -> "Series"; "season" -> "Season"; else -> "Episode" },
        name = episodeTitle?.takeIf { it.isNotEmpty() },
        seriesName = title,
        originalTitle = originalTitle?.takeIf { it.isNotEmpty() },
        productionYear = year?.takeIf { it != 0 },
        seriesProductionYear = seriesYear?.takeIf { it != 0 },
        premiereDate = premiereDate?.takeIf { it.isNotEmpty() },
        seriesProviderIds = ids(seriesTmdbId, seriesImdbId, seriesTvdbId),
        parentIndexNumber = if (isSpecial) 0 else (seasonNumber ?: 1),
        indexNumber = episodeNumber,
        indexNumberEnd = episodeNumberEnd,
        runTimeTicks = runtimeTicks,
        path = path,
        genres = genres,
        seasonEpisodeCount = seasonEpisodeCounts?.get(if (isSpecial) 0 else (seasonNumber ?: 1)),
        seriesEpisodeCounts = seasonEpisodeCounts,
        seasonYears = seasonYears,
    )
}

enum class FeatureName(val id: String) { Title("title"), Year("year"), Kind("kind"), Season("season"), Episodes("episodes"), Source("source"), Noise("noise"), Validation("validation") }


class Features {
    var title = 0.0
    var year = 0.0
    var kind = 0.0
    var season = 0.0
    var episodes = 0.0
    var source = 0.0
    var noise = 0.0
    var validation = 0.0

    operator fun get(f: FeatureName): Double = when (f) {
        FeatureName.Title -> title
        FeatureName.Year -> year
        FeatureName.Kind -> kind
        FeatureName.Season -> season
        FeatureName.Episodes -> episodes
        FeatureName.Source -> source
        FeatureName.Noise -> noise
        FeatureName.Validation -> validation
    }

    override fun toString(): String = FeatureName.entries.joinToString(" ", "Features(", ")") { "${it.id}=${num(this[it])}" }
}


enum class TitleRelation(val id: String) {
    Exact("exact"), AliasExact("alias-exact"), SequelNumber("sequel-number"), Subtitle("subtitle"), Embedded("embedded"), Fuzzy("fuzzy"), None("none"),
}


sealed interface SeasonMark {
    data class Num(val n: Int) : SeasonMark
    data object Final : SeasonMark
}

@Serializable
data class FamilyMember(
    val animeId: Long,
    val bangumiId: String,
    val title: String,
    val source: String,
    val part: Int? = null,
    val episodeCount: Int,
)

class MatchCandidate(
    val animeId: Long,
    val bangumiId: String,

    val title: String,

    val base: String,
    val year: Int?,

    val kind: String,
    val typeLabel: String,
    val source: String,

    val episodeCount: Int,

    var score: Double,
    val features: Features,
    val relation: TitleRelation,

    val notes: MutableList<String>,

    var sameWork: List<Long> = emptyList(),

    var family: List<FamilyMember> = emptyList(),

    val markers: List<String>,
    val season: SeasonMark?,
    val part: Int?,

    var eliminated: Boolean,
) {
    override fun toString(): String = "MatchCandidate($title score=${num(score)})"
}

enum class Mapping(val id: String) {
    Direct("direct"), AbsoluteOffset("absolute-offset"), PartChain("part-chain"), TitleSimilarity("title-similarity"), Single("single"), ServerMatch("server-match"),
}

data class MatchEpisode(
    val episodeId: Long,
    val animeId: Long,

    val title: String,

    val number: Int,
    val mapping: Mapping,

    val requestedSeason: Int,
    val requestedEpisode: Int,
)

enum class MatchStatus(val id: String) { Matched("matched"), Ambiguous("ambiguous"), None("none") }

data class IdentitySummary(

    val source: String,

    val kind: String,
    val tmdbId: Int?,
    val title: String,
    val originalTitle: String?,
    val year: Int?,
    val seasonYear: Int?,
    val seasonEpisodeCount: Int?,
    val animation: Boolean,
    val searchTerms: List<String>,
)

data class MatchResult(
    val status: MatchStatus,
    val best: MatchCandidate? = null,

    val candidates: List<MatchCandidate>,

    val rejected: List<MatchCandidate>,
    val episode: MatchEpisode? = null,

    val explain: List<String>,
    val identity: IdentitySummary,

    val fromBinding: Boolean = false,

    val bindingKey: String,

    val lead: Double? = null,






    val fromCache: Boolean = false,
)

data class MatchTtl(
    val identityMs: Long = 7 * 24 * 3600_000L,
    val searchMs: Long = 6 * 3600_000L,

    val noneMs: Long = 10 * 60_000L,

    val bangumiMs: Long = 90_000L,
)

data class MatchConfig(

    val sourcePriority: List<String> = listOf("bilibili", "tencent", "iqiyi", "youku", "mgtv", "dandan", "migu", "360"),

    val adoptScore: Double = 70.0,

    val adoptLead: Double = 10.0,

    val minScore: Double = 45.0,

    val maxSearchTerms: Int = 3,

    val widenSearch: Boolean = true,

    val topChoices: Int = 3,

    val sameWorkTolerance: Double = 12.0,

    val weights: Map<FeatureName, Double> = emptyMap(),

    val useServerMatch: Boolean = true,

    val validate: Boolean = true,
    val ttl: MatchTtl = MatchTtl(),
)


val DEFAULT_MATCH_CONFIG = MatchConfig()
