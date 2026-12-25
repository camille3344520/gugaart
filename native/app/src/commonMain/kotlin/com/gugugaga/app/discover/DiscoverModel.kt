package com.gugugaga.app.discover

import com.gugugaga.core.Transport
import com.gugugaga.core.TransportRequest
import com.gugugaga.core.TmdbHosts
import com.gugugaga.core.TmdbUnreachable
import com.gugugaga.core.tmdbCall
import com.gugugaga.danmaku.match.TMDB_IMAGE_LANGUAGES
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlin.math.floor










enum class DiscoverKind(val id: String, val label: String) { Tv("tv", "剧集"), Movie("movie", "电影") }


data class DiscoverWork(

    val key: String,
    val kind: DiscoverKind,
    val title: String,
    val originalTitle: String? = null,
    val year: Int? = null,
    val rating: Double? = null,
    val overview: String? = null,

    val poster: String? = null,

    val backdrop: String? = null,

    val externalUrl: String? = null,

    val embyId: String? = null,




    val logo: String? = null,
)

data class DiscoverCardModel(val title: String, val subtitle: String, val image: String?, val rating: Double?)


fun discoverSubtitle(kind: DiscoverKind, year: Int?, rating: Double?): String =
    listOfNotNull(year?.takeIf { it != 0 }?.toString(), kind.label, rating?.takeIf { it != 0.0 }?.let(::oneDecimal)).joinToString(" · ")


private fun oneDecimal(x: Double): String {
    val scaled = floor(x * 10 + 0.5).toLong()
    return "${scaled / 10}.${scaled % 10}"
}


fun discoverCard(work: DiscoverWork): DiscoverCardModel =
    DiscoverCardModel(work.title.ifEmpty { "未命名" }, discoverSubtitle(work.kind, work.year, work.rating), work.poster ?: work.backdrop, work.rating)

sealed interface DiscoverTarget {
    data class Item(val id: String) : DiscoverTarget
    data class External(val url: String) : DiscoverTarget
}


fun discoverCardTarget(work: DiscoverWork): DiscoverTarget? = when {
    !work.embyId.isNullOrEmpty() -> DiscoverTarget.Item(work.embyId)
    !work.externalUrl.isNullOrEmpty() -> DiscoverTarget.External(work.externalUrl)
    else -> null
}

private val TITLE_NOISE = Regex("[\\s\\u3000·・:：\\-—_()（）\\[\\]【】,.，。!！?？'\"“”‘’]")


fun normalizeTitle(title: String): String = title.lowercase().replace(TITLE_NOISE, "").trim()





fun matchInLibrary(title: String, kind: DiscoverKind, items: List<LibraryRef>): String? {
    val wantType = if (kind == DiscoverKind.Tv) "Series" else "Movie"
    val candidates = items.filter { it.type == wantType }
    candidates.firstOrNull { it.name == title }?.let { return it.id }
    val norm = normalizeTitle(title)
    if (norm.isEmpty()) return null
    return candidates.firstOrNull { normalizeTitle(it.name) == norm }?.id
}


class LibraryRef(val id: String, val name: String, val type: String?)







const val TMDB_API_BASE = TmdbHosts.PRIMARY


const val TMDB_LANG = "zh-CN"


const val TMDB_RETRIES = 1






fun tmdbApiBases(raw: String?): List<String> = TmdbHosts.bases(raw)






fun tmdbApiBase(raw: String?): String = TmdbHosts.base(raw)
const val TMDB_IMAGE_BASE = "https://image.tmdb.org/t/p/"






enum class DiscoverId(
    val id: String,
    val title: String,
    val kind: DiscoverKind,
    val path: String,




    val mixed: Boolean = false,
) {
    TrendingTv("trendingTv", "本周热门剧集", DiscoverKind.Tv, "/trending/tv/week?language=$TMDB_LANG"),
    TrendingMovie("trendingMovie", "本周热门电影", DiscoverKind.Movie, "/trending/movie/week?language=$TMDB_LANG"),
    PopularTv("popularTv", "人气剧集", DiscoverKind.Tv, "/tv/popular?language=$TMDB_LANG&page=1"),
    TodayTrending("todayTrending", "今日热门", DiscoverKind.Tv, "/trending/all/day?language=$TMDB_LANG", mixed = true),
    NowPlaying("nowPlaying", "正在热映", DiscoverKind.Movie, "/movie/now_playing?language=$TMDB_LANG&region=CN"),
    OnTheAir("onTheAir", "热播剧集", DiscoverKind.Tv, "/tv/on_the_air?language=$TMDB_LANG"),
    Upcoming("comingSoon", "即将上映", DiscoverKind.Movie, "/movie/upcoming?language=$TMDB_LANG&region=CN"),
}





val DISCOVER_ROWS: List<DiscoverId> = listOf(
    DiscoverId.TodayTrending, DiscoverId.NowPlaying, DiscoverId.OnTheAir, DiscoverId.Upcoming,
    DiscoverId.TrendingTv, DiscoverId.TrendingMovie, DiscoverId.PopularTv,
)


const val HERO_FROM_TRENDING = 5


fun tmdbId(work: DiscoverWork): Long? {
    val prefix = "tmdb:${work.kind.id}:"
    if (!work.key.startsWith(prefix)) return null
    return work.key.removePrefix(prefix).toLongOrNull()?.takeIf { it > 0 }
}


fun tmdbImageUrl(filePath: String?, size: String = "w500"): String? {
    if (filePath.isNullOrEmpty()) return null
    if (!filePath.startsWith("/") || filePath.startsWith("//")) return null
    return "$TMDB_IMAGE_BASE$size$filePath"
}


fun yearOf(date: String?): Int? {
    if (date == null) return null
    val m = Regex("^(\\d{4})-\\d{2}-\\d{2}").find(date) ?: return null
    val y = m.groupValues[1].toInt()
    return if (y in 1900..2100) y else null
}

private fun JsonObject.str(key: String): String? = (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull
private fun JsonObject.num(key: String): Double? = (this[key] as? JsonPrimitive)?.takeIf { !it.isString }?.doubleOrNull


fun entryTitle(item: JsonObject, kind: DiscoverKind): String {
    val primary = if (kind == DiscoverKind.Tv) item.str("name") else item.str("title")
    val original = if (kind == DiscoverKind.Tv) item.str("original_name") else item.str("original_title")
    val t = (primary?.takeIf { it.isNotEmpty() } ?: original ?: "").trim()
    return t.ifEmpty { "未命名" }
}


fun toWork(item: JsonObject, kind: DiscoverKind): DiscoverWork? {
    val id = item.num("id")?.takeIf { it.isFinite() && it > 0 }?.toLong() ?: return null
    val rating = item.num("vote_average")
    val year = yearOf(if (kind == DiscoverKind.Tv) item.str("first_air_date") else item.str("release_date"))
    val overview = (item.str("overview") ?: "").trim()
    return DiscoverWork(
        key = "tmdb:${kind.id}:$id",
        kind = kind,
        title = entryTitle(item, kind),
        year = year,
        rating = if (rating != null && rating > 0) floor(rating * 10 + 0.5) / 10 else null,
        overview = overview.ifEmpty { null },
        poster = tmdbImageUrl(item.str("poster_path"), "w500"),
        backdrop = tmdbImageUrl(item.str("backdrop_path"), "w1280"),
    )
}





fun toWorkMixed(item: JsonObject, fallback: DiscoverKind? = null): DiscoverWork? {
    val kind = when (val media = item.str("media_type")?.lowercase()) {
        null, "" -> inferredKind(item) ?: fallback ?: return null
        "tv" -> DiscoverKind.Tv
        "movie" -> DiscoverKind.Movie
        else -> return null
    }
    return toWork(item, kind)
}


private fun inferredKind(item: JsonObject): DiscoverKind? = when {
    item.str("name") != null || item.str("first_air_date") != null -> DiscoverKind.Tv
    item.str("title") != null || item.str("release_date") != null -> DiscoverKind.Movie
    else -> null
}





fun toWorks(response: JsonObject?, kind: DiscoverKind?, max: Int = 20): List<DiscoverWork> {
    val out = ArrayList<DiscoverWork>()
    val seen = HashSet<String>()
    for (el in (response?.get("results") as? JsonArray).orEmpty()) {
        if (out.size >= max) break
        val item = el as? JsonObject ?: continue
        val w = (if (kind == null) toWorkMixed(item) else toWork(item, kind)) ?: continue
        if (seen.add(w.key)) out += w
    }
    return out
}









private suspend fun tmdbGet(path: String, token: String, transport: Transport, mirror: String?): JsonObject =
    tmdbCall(mirror) { base, budgetMs ->


        val v3 = token.trim().takeIf { com.gugugaga.danmaku.match.isTmdbV3Key(it) }
        val url = if (v3 != null) "$base$path${if ('?' in path) '&' else '?'}api_key=$v3" else "$base$path"
        val headers = if (v3 != null) mapOf("accept" to "application/json") else mapOf("accept" to "application/json", "authorization" to "Bearer $token")
        var lastStatus = 0
        for (attempt in 0..TMDB_RETRIES) {
            val res = try {
                transport.execute(
                    TransportRequest(url = url, method = "GET", headers = headers, timeoutMs = budgetMs),
                )
            } catch (e: TmdbUnreachable) {
                throw e
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {


                throw TmdbUnreachable("TMDB 请求失败（${e::class.simpleName}）", base, reason = e::class.simpleName ?: "连接失败")
            }
            if (res.status in 200..299) return@tmdbCall Json.parseToJsonElement(res.text) as? JsonObject ?: JsonObject(emptyMap())
            lastStatus = res.status

            if (res.status !in 500..599 || attempt == TMDB_RETRIES) break
        }
        throw IllegalStateException("TMDB $lastStatus")
    }


suspend fun fetchDiscover(id: DiscoverId, token: String, transport: Transport, mirror: String? = null): List<DiscoverWork> {
    if (token.isEmpty()) return emptyList()
    val json = tmdbGet(id.path, token, transport, mirror)
    return toWorks(json, if (id.mixed) null else id.kind)
}






suspend fun fetchTmdbLogo(kind: DiscoverKind, id: Long, token: String, transport: Transport, mirror: String? = null): String? {
    if (token.isEmpty() || id <= 0) return null
    val json = tmdbGet("/${kind.id}/$id/images?include_image_language=$TMDB_IMAGE_LANGUAGES", token, transport, mirror)
    return pickHomeLogo(parseHomeLogos(json))?.let { tmdbImageUrl(it.filePath, "w500") }
}
