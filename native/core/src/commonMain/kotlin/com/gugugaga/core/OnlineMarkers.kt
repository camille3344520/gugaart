package com.gugugaga.core

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.longOrNull














data class OnlineMarkerQuery(

    val tmdbId: Int?,

    val imdbId: String?,
    val season: Int? = null,
    val episode: Int? = null,
) {
    val key: String get() = "${tmdbId ?: ""}|${imdbId ?: ""}|${season ?: ""}|${episode ?: ""}"
}

data class OnlineSegments(
    val intro: TimeRange? = null,
    val credits: TimeRange? = null,

    val recap: TimeRange? = null,

    val preview: TimeRange? = null,
) {
    val isEmpty: Boolean get() = intro == null && credits == null && recap == null && preview == null


    fun orElse(other: OnlineSegments): OnlineSegments =
        OnlineSegments(intro ?: other.intro, credits ?: other.credits, recap ?: other.recap, preview ?: other.preview)
}





fun onlineMarkerQuery(item: BaseItemDto, series: BaseItemDto?): OnlineMarkerQuery? = when (item.type) {
    "Movie" -> OnlineMarkerQuery(getTmdbId(item), getImdbId(item)).takeIf { it.tmdbId != null || it.imdbId != null }
    "Episode" -> {
        val season = getSeasonNumber(item)
        val episode = getEpisodeNumber(item)
        val end = getEpisodeNumberEnd(item)
        if (series == null || season == null || season <= 0 || episode == null || episode <= 0 || (end != null && end != episode)) null
        else OnlineMarkerQuery(getTmdbId(series), getImdbId(series), season, episode).takeIf { it.tmdbId != null || it.imdbId != null }
    }
    else -> null
}

private fun JsonElement?.ms(): Long? = (this as? JsonPrimitive)?.takeIf { it !is JsonNull && !it.isString }?.longOrNull?.takeIf { it >= 0 }

private fun JsonElement?.firstSegment(): JsonObject? = when (this) {
    is JsonArray -> firstOrNull() as? JsonObject
    is JsonObject -> this
    else -> null
}






fun parseOnlineSegments(json: String, runtimeMs: Long): OnlineSegments {
    val root = runCatching { EmbyJson.parseToJsonElement(json) }.getOrNull() as? JsonObject ?: return OnlineSegments()
    return OnlineSegments(
        intro = root["intro"].firstSegment()?.let { firstHalf(it, runtimeMs) },
        credits = (root["credits"] ?: root["outro"]).firstSegment()?.let { secondHalf(it, runtimeMs) },
        recap = root["recap"].firstSegment()?.let { firstHalf(it, runtimeMs) },
        preview = root["preview"].firstSegment()?.let { secondHalf(it, runtimeMs) },
    )
}


private fun firstHalf(o: JsonObject, runtimeMs: Long): TimeRange? {
    val start = o["start_ms"].ms() ?: 0L
    val end = o["end_ms"].ms() ?: return null
    return TimeRange(start, end).takeIf { end > start && (runtimeMs <= 0 || end <= runtimeMs / 2) }
}


private fun secondHalf(o: JsonObject, runtimeMs: Long): TimeRange? {
    val start = o["start_ms"].ms() ?: return null
    if (runtimeMs > 0 && (start < runtimeMs / 2 || start >= runtimeMs)) return null
    val end = o["end_ms"].ms()?.let { if (runtimeMs > 0) minOf(it, runtimeMs) else it }
    val to = end ?: if (runtimeMs > start) runtimeMs else TimeRange.UNBOUNDED
    return TimeRange(start, to).takeIf { to > start }
}


fun SkipMarkers.fillFrom(online: OnlineSegments): SkipMarkers =
    copy(intro = intro ?: online.intro, credits = credits ?: online.credits, recap = recap ?: online.recap, preview = preview ?: online.preview)





class OnlineMarkerFetcher(
    private val transport: Lazy<Transport>,
    private val timeoutMs: Long = 6_000,
    private val theIntroDbBase: String = "https://api.theintrodb.org",
    private val introDbBase: String = "https://api.introdb.app",
) {
    private val mutex = Mutex()

    private val cache = LinkedHashMap<String, String>()

    suspend fun fetch(q: OnlineMarkerQuery, runtimeMs: Long): OnlineSegments {
        var got = OnlineSegments()
        q.tmdbId?.let { id ->
            val ep = if (q.season != null && q.episode != null) "&season=${q.season}&episode=${q.episode}" else ""
            get("$theIntroDbBase/v2/media?tmdb_id=$id$ep")?.let { got = parseOnlineSegments(it, runtimeMs) }
        }

        val wantRecap = q.season != null && got.recap == null
        if ((got.intro == null || got.credits == null || wantRecap) && q.imdbId != null) {
            val ep = if (q.season != null && q.episode != null) "&season=${q.season}&episode=${q.episode}" else ""
            get("$introDbBase/segments?imdb_id=${q.imdbId}$ep")?.let { got = got.orElse(parseOnlineSegments(it, runtimeMs).copy(preview = null)) }
        }
        return got
    }


    private suspend fun get(url: String): String? {
        mutex.withLock { cache[url] }?.let { return it }
        val body = try {
            withTimeoutOrNull(timeoutMs) {
                val r = transport.value.execute(TransportRequest(url, "GET", mapOf("Accept" to "application/json", "User-Agent" to "gugaart"), timeoutMs = timeoutMs))
                when (r.status) {
                    200 -> r.text
                    404 -> ""
                    else -> null
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        } ?: return null
        mutex.withLock {
            cache.remove(url)
            cache[url] = body
            while (cache.size > CACHE_MAX) cache.remove(cache.keys.first())
        }
        return body
    }

    private companion object {
        const val CACHE_MAX = 128
    }
}
