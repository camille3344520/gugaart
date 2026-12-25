package com.gugugaga.danmaku.match

import com.gugugaga.core.Transport
import com.gugugaga.core.encodeURIComponent
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject







@Serializable
data class TmdbGenre(val id: Int, val name: String)

class TmdbSearchHit(
    val id: Int,

    val name: String,
    val originalName: String,

    val date: String,
    val originCountry: List<String>,
    val originalLanguage: String,
    val genreIds: List<Int>,
    val popularity: Double,
    val overview: String,
)

@Serializable
data class TmdbSeasonSummary(
    val id: Int,
    val seasonNumber: Int,
    val name: String,
    val episodeCount: Int,
    val airDate: String?,
)

@Serializable
data class TmdbEpisode(
    val id: Int,
    val episodeNumber: Int,
    val seasonNumber: Int,
    val name: String,
    val airDate: String?,
    val runtime: Int?,
)

class TmdbSeasonDetail(val summary: TmdbSeasonSummary, val episodes: List<TmdbEpisode>)

@Serializable
data class TmdbAltTitle(
    val title: String,

    val country: String,
    val type: String,
)

@Serializable
data class TmdbTranslation(

    val tag: String,
    val name: String,
)

@Serializable
data class TmdbExternalIds(val imdbId: String?, val tvdbId: Int?)

@Serializable
data class TmdbTitleDetails(

    val kind: String,
    val id: Int,
    val name: String,
    val originalName: String,

    val date: String,
    val genres: List<TmdbGenre>,
    val originCountry: List<String>,
    val originalLanguage: String,

    val runtime: Int?,
    val numberOfSeasons: Int,
    val numberOfEpisodes: Int,
    val seasons: List<TmdbSeasonSummary>,
    val altTitles: List<TmdbAltTitle>,
    val translations: List<TmdbTranslation>,
    val externalIds: TmdbExternalIds,
    val status: String,
)






val TMDB_DEFAULT_BASE: String = com.gugugaga.core.TmdbHosts.PRIMARY


internal fun formEncode(s: String): String {
    val sb = StringBuilder(s.length + 8)
    for (b in s.encodeToByteArray()) {
        val v = b.toInt() and 0xff
        val c = v.toChar()
        when {
            c in 'a'..'z' || c in 'A'..'Z' || c in '0'..'9' || c == '*' || c == '-' || c == '.' || c == '_' -> sb.append(c)
            v == 0x20 -> sb.append('+')
            else -> {
                sb.append('%')
                sb.append("0123456789ABCDEF"[v shr 4])
                sb.append("0123456789ABCDEF"[v and 0xf])
            }
        }
    }
    return sb.toString()
}


fun isTmdbV3Key(s: String): Boolean = s.length == 32 && s.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }

class TmdbClient(
    transport: Transport,
    readAccessToken: String? = null,
    apiKey: String? = null,




    baseUrl: String = TMDB_DEFAULT_BASE,
    val language: String = "zh-CN",
    timeoutMs: Long = 15_000,
    retries: Int = 2,

    maxRequestsPerSecond: Int = 20,
    maxConcurrent: Int = 6,
    sleep: suspend (Long) -> Unit = { kotlinx.coroutines.delay(it) },

    userAgent: String? = null,

    diag: ((String) -> Unit)? = null,
) {


    private val token: String? = readAccessToken?.trim()?.takeIf { it.isNotEmpty() && !isTmdbV3Key(it) }
    private val apiKey: String? = apiKey?.takeIf { it.isNotEmpty() } ?: readAccessToken?.trim()?.takeIf { isTmdbV3Key(it) }
    private val baseUrl: String = baseUrl.trimEnd('/')
    private val http: MatchHttp

    init {
        require(token != null || this.apiKey != null) { "TmdbClient needs readAccessToken or apiKey" }
        val rps = maxOf(1, maxRequestsPerSecond)
        http = MatchHttp(
            transport = transport,
            timeoutMs = timeoutMs,
            retries = retries,
            limiter = Limiter(maxConcurrent = maxConcurrent, minIntervalMs = (1000 / rps).toLong(), sleep = sleep),
            secrets = listOfNotNull(token, this.apiKey),
            sleep = sleep,
            userAgent = userAgent,
            diag = diag,
        )
    }









    private suspend fun get(path: String, query: List<Pair<String, String?>> = emptyList()): JsonElement {
        val q = ArrayList<Pair<String, String>>()
        for ((k, v) in query) if (v != null && v != "") q.add(k to v)
        if (apiKey != null && token == null) q.add("api_key" to apiKey)
        val qstr = q.joinToString("&") { (k, v) -> "${formEncode(k)}=${formEncode(v)}" }
        val headers = LinkedHashMap<String, String>()
        headers["accept"] = "application/json"
        if (token != null) headers["authorization"] = "Bearer $token"
        return com.gugugaga.core.tmdbCall(baseUrl) { base, budgetMs ->
            val url = "$base$path${if (qstr.isNotEmpty()) "?$qstr" else ""}"
            try {
                http.json(url, RequestOptions(headers = headers, timeoutMs = budgetMs))
            } catch (e: HttpError) {
                throw e
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: TimeoutError) {

                throw com.gugugaga.core.TmdbUnreachable(e.message ?: "TMDB 请求超时", base, reason = "超时")
            } catch (e: NetworkError) {
                throw com.gugugaga.core.TmdbUnreachable(e.message ?: "TMDB 请求失败", base, reason = e::class.simpleName ?: "连接失败")
            }
        }
    }



    suspend fun searchTv(query: String, year: Int? = null, page: Int? = null, language: String? = null): List<TmdbSearchHit> {
        val j = get(
            "/search/tv",
            listOf("query" to query, "language" to (language ?: this.language), "first_air_date_year" to year?.toString(), "page" to page?.toString(), "include_adult" to "false"),
        )
        return j.obj()?.get("results").listOrEmpty().map(::mapHit)
    }

    suspend fun searchMovie(query: String, year: Int? = null, page: Int? = null, language: String? = null): List<TmdbSearchHit> {
        val j = get(
            "/search/movie",
            listOf("query" to query, "language" to (language ?: this.language), "year" to year?.toString(), "page" to page?.toString(), "include_adult" to "false"),
        )
        return j.obj()?.get("results").listOrEmpty().map(::mapHit)
    }




    suspend fun getDetails(kind: String, id: Int, language: String? = null): TmdbTitleDetails {
        val raw = get("/$kind/$id", listOf("language" to (language ?: this.language), "append_to_response" to "alternative_titles,translations,external_ids"))
        return mapDetails(kind, raw.obj() ?: JsonObject(emptyMap()))
    }

    suspend fun tvDetails(id: Int, language: String? = null): TmdbTitleDetails = getDetails("tv", id, language)
    suspend fun movieDetails(id: Int, language: String? = null): TmdbTitleDetails = getDetails("movie", id, language)

    suspend fun alternativeTitles(kind: String, id: Int): List<TmdbAltTitle> {
        val j = get("/$kind/$id/alternative_titles").obj()
        return mapAlt((j?.get("results") ?: j?.get("titles")).takeUnless { it.isNullish() }.listOrEmpty())
    }

    suspend fun translations(kind: String, id: Int): List<TmdbTranslation> {
        val j = get("/$kind/$id/translations").obj()
        return mapTranslations(j?.get("translations").listOrEmpty())
    }

    suspend fun externalIds(kind: String, id: Int): TmdbExternalIds {
        val j = get("/$kind/$id/external_ids").obj()
        return TmdbExternalIds(j?.get("imdb_id").strOrNullOrNull(), j?.get("tvdb_id").intOrNull())
    }





    suspend fun images(kind: String, id: Int, includeImageLanguage: String = TMDB_IMAGE_LANGUAGES): List<TmdbImage> =
        mapTmdbImages(get("/$kind/$id/images", listOf("include_image_language" to includeImageLanguage)).obj() ?: JsonObject(emptyMap()))





    suspend fun logos(kind: String, id: Int, includeImageLanguage: String = TMDB_LOGO_LANGUAGES): List<TmdbLogo> =
        mapTmdbLogos(get("/$kind/$id/images", listOf("include_image_language" to includeImageLanguage)).obj() ?: JsonObject(emptyMap()))

    suspend fun seasonDetails(tvId: Int, season: Int, language: String? = null): TmdbSeasonDetail {
        val j = get("/tv/$tvId/season/$season", listOf("language" to (language ?: this.language))).obj() ?: JsonObject(emptyMap())
        val episodes = j["episodes"].listOrEmpty().mapNotNull { it.obj() }.map { e ->
            TmdbEpisode(
                id = e["id"].asIntOr0(),
                episodeNumber = e["episode_number"].asIntOr0(),
                seasonNumber = e["season_number"].asIntOr0(),
                name = e["name"].strOr(""),
                airDate = e["air_date"].strOrNullOrNull(),
                runtime = e["runtime"].intOrNull(),
            )
        }
        return TmdbSeasonDetail(mapSeason(j), episodes)
    }


    suspend fun findByExternalId(externalId: String, source: String): Pair<List<TmdbSearchHit>, List<TmdbSearchHit>> {
        val j = get("/find/${encodeURIComponent(externalId)}", listOf("external_source" to source, "language" to language)).obj()
        return j?.get("tv_results").listOrEmpty().map(::mapHit) to j?.get("movie_results").listOrEmpty().map(::mapHit)
    }

    companion object {

        fun isNotFound(e: Throwable): Boolean = e is HttpError && e.status == 404
    }
}

private fun JsonElement?.strOr(d: String): String = if (isNullish()) d else jsString()
private fun JsonElement?.strOrNullOrNull(): String? = if (isNullish()) null else jsString()
private fun JsonElement?.intOrNull(): Int? = if (isNullish()) null else jsNumber().takeIf { it.isFinite() }?.toInt()

private fun mapHit(el: JsonElement): TmdbSearchHit {
    val h = el.obj() ?: JsonObject(emptyMap())
    return TmdbSearchHit(
        id = h["id"].asIntOr0(),
        name = (h["name"].takeUnless { it.isNullish() } ?: h["title"]).strOr(""),
        originalName = (h["original_name"].takeUnless { it.isNullish() } ?: h["original_title"]).strOr(""),
        date = (h["first_air_date"].takeUnless { it.isNullish() } ?: h["release_date"]).strOr(""),
        originCountry = h["origin_country"].listOrEmpty().map { it.jsString() },
        originalLanguage = h["original_language"].strOr(""),
        genreIds = h["genre_ids"].listOrEmpty().map { it.asIntOr0() },
        popularity = if (h["popularity"].isNullish()) 0.0 else h["popularity"].jsNumber().takeIf { it.isFinite() } ?: 0.0,
        overview = h["overview"].strOr(""),
    )
}

private fun mapSeason(s: JsonObject): TmdbSeasonSummary = TmdbSeasonSummary(
    id = s["id"].asIntOr0(),
    seasonNumber = s["season_number"].asIntOr0(),
    name = s["name"].strOr(""),
    episodeCount = if (!s["episode_count"].isNullish()) s["episode_count"].asIntOr0() else (s["episodes"].arr()?.size ?: 0),
    airDate = s["air_date"].strOrNullOrNull(),
)

private fun mapAlt(list: List<JsonElement>): List<TmdbAltTitle> = list.mapNotNull { it.obj() }
    .filter { (it["title"].strOrNull() ?: "").isNotEmpty() }
    .map { TmdbAltTitle(it["title"].strOrNull()!!, it["iso_3166_1"].strOr(""), it["type"].strOr("")) }

private fun mapTranslations(list: List<JsonElement>): List<TmdbTranslation> {
    val out = ArrayList<TmdbTranslation>()
    for (el in list) {
        val t = el.obj() ?: continue
        val data = t["data"].obj()

        val name = truthyString(data?.get("name")) ?: truthyString(data?.get("title"))
        if (!name.isNullOrEmpty()) out.add(TmdbTranslation("${t["iso_639_1"].strOr("")}-${t["iso_3166_1"].strOr("")}", name))
    }
    return out
}

private fun truthyString(el: JsonElement?): String? {
    if (el.isNullish()) return null
    val s = el.jsString()
    return if (s.isEmpty() || s == "0" || s == "false" || s == "NaN") null else s
}

private fun mapDetails(kind: String, g: JsonObject): TmdbTitleDetails {
    val alt = g["alternative_titles"].obj()
    val altList = (alt?.get("results").takeUnless { it.isNullish() } ?: alt?.get("titles").takeUnless { it.isNullish() }).listOrEmpty()
    val ext = g["external_ids"].obj()
    val seasons = g["seasons"].listOrEmpty().mapNotNull { it.obj() }.map(::mapSeason)
    val originCountry = if (!g["origin_country"].isNullish()) g["origin_country"].listOrEmpty().map { it.jsString() }
    else g["production_countries"].listOrEmpty().mapNotNull { it.obj() }.map { it["iso_3166_1"].strOr("") }
    return TmdbTitleDetails(
        kind = kind,
        id = g["id"].asIntOr0(),
        name = (g["name"].takeUnless { it.isNullish() } ?: g["title"]).strOr(""),
        originalName = (g["original_name"].takeUnless { it.isNullish() } ?: g["original_title"]).strOr(""),
        date = (g["first_air_date"].takeUnless { it.isNullish() } ?: g["release_date"]).strOr(""),
        genres = g["genres"].listOrEmpty().mapNotNull { it.obj() }.map { TmdbGenre(it["id"].asIntOr0(), it["name"].strOr("")) },
        originCountry = originCountry,
        originalLanguage = g["original_language"].strOr(""),
        runtime = if (kind == "tv") g["episode_run_time"].arr()?.firstOrNull().intOrNull() else g["runtime"].intOrNull(),
        numberOfSeasons = g["number_of_seasons"].asIntOr0(),
        numberOfEpisodes = g["number_of_episodes"].asIntOr0(),
        seasons = seasons,
        altTitles = mapAlt(altList),
        translations = mapTranslations(g["translations"].obj()?.get("translations").listOrEmpty()),
        externalIds = TmdbExternalIds(ext?.get("imdb_id").strOrNullOrNull(), ext?.get("tvdb_id").intOrNull()),
        status = g["status"].strOr(""),
    )
}
