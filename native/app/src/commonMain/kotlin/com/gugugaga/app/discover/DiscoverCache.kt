package com.gugugaga.app.discover

import com.gugugaga.app.platform.LocalStore
import com.gugugaga.core.currentTimeMillis
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull









const val DISCOVER_CACHE_KEY = "gugu.tmdbDiscover.v1"


const val TMDB_CACHE_MAX_AGE_MS = 30L * 24 * 60 * 60 * 1000


const val TMDB_CACHE_FRESH_MS = 30L * 60 * 1000


private const val CLOCK_SLACK_MS = 24L * 60 * 60 * 1000


data class CachedRow(val id: DiscoverId, val works: List<DiscoverWork>, val at: Long)


class DiscoverCache(val lang: String, val rows: List<CachedRow>) {
    val at: Long get() = rows.maxOfOrNull { it.at } ?: 0L
    val isEmpty: Boolean get() = rows.isEmpty()

    fun row(id: DiscoverId): CachedRow? = rows.firstOrNull { it.id == id }


    fun ordered(): List<Pair<DiscoverId, List<DiscoverWork>>> =
        DISCOVER_ROWS.mapNotNull { id -> row(id)?.let { id to it.works } }

    companion object {

        val None = DiscoverCache(TMDB_LANG, emptyList())
    }
}




fun cacheAgeLabel(ageMs: Long): String {
    val ms = ageMs.coerceAtLeast(0)
    val minutes = ms / 60_000
    val hours = ms / 3_600_000
    val days = ms / 86_400_000
    return when {
        minutes < 1 -> "刚刚"
        hours < 1 -> "$minutes 分钟前"
        days < 1 -> "$hours 小时前"
        else -> "$days 天前"
    }
}


fun staleNotice(ageMs: Long): String = "暂时连不上 TMDB，显示上次的推荐（${cacheAgeLabel(ageMs)}）"





class DiscoverCacheStore(
    private val local: LocalStore,
    private val clock: () -> Long = ::currentTimeMillis,
) {

    fun load(lang: String = TMDB_LANG): DiscoverCache? {
        val raw = local.get(DISCOVER_CACHE_KEY) ?: return null
        val now = clock()
        val cache = decode(raw, now) ?: return null
        if (cache.lang != lang) return null
        return cache.takeUnless { it.isEmpty }
    }





    fun save(rows: List<Pair<DiscoverId, List<DiscoverWork>>>, at: Long = clock(), lang: String = TMDB_LANG): DiscoverCache? {
        val kept = rows.filter { it.second.isNotEmpty() }
        if (kept.isEmpty()) return null
        val cache = DiscoverCache(lang, kept.map { CachedRow(it.first, it.second, at) })
        local.set(DISCOVER_CACHE_KEY, encode(cache))
        return cache
    }

    fun clear() = local.remove(DISCOVER_CACHE_KEY)
}



internal fun encode(cache: DiscoverCache): String {
    val rows = JsonArray(
        cache.rows.map { row ->
            val o = linkedMapOf<String, JsonElement>(
                "id" to JsonPrimitive(row.id.id),
                "at" to JsonPrimitive(row.at),
                "works" to JsonArray(row.works.map(::encodeWork)),
            )
            JsonObject(o)
        },
    )
    return JsonObject(linkedMapOf<String, JsonElement>("v" to JsonPrimitive(1), "lang" to JsonPrimitive(cache.lang), "rows" to rows)).toString()
}

private fun encodeWork(w: DiscoverWork): JsonObject {
    val o = linkedMapOf<String, JsonElement>(
        "key" to JsonPrimitive(w.key),
        "kind" to JsonPrimitive(w.kind.id),
        "title" to JsonPrimitive(w.title),
    )
    w.originalTitle?.let { o["originalTitle"] = JsonPrimitive(it) }
    w.year?.let { o["year"] = JsonPrimitive(it) }
    w.rating?.let { o["rating"] = JsonPrimitive(it) }
    w.overview?.let { o["overview"] = JsonPrimitive(it) }
    w.poster?.let { o["poster"] = JsonPrimitive(it) }
    w.backdrop?.let { o["backdrop"] = JsonPrimitive(it) }
    w.externalUrl?.let { o["externalUrl"] = JsonPrimitive(it) }
    w.embyId?.let { o["embyId"] = JsonPrimitive(it) }
    w.logo?.let { o["logo"] = JsonPrimitive(it) }
    return JsonObject(o)
}


internal fun decode(raw: String, now: Long): DiscoverCache? {
    val root = try {
        Json.parseToJsonElement(raw) as? JsonObject
    } catch (_: Exception) {
        null
    } ?: return null
    val lang = (root["lang"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotEmpty() } ?: return null
    val rows = ArrayList<CachedRow>()
    for (el in (root["rows"] as? JsonArray).orEmpty()) {
        val o = el as? JsonObject ?: continue
        val id = (o["id"] as? JsonPrimitive)?.contentOrNull?.let { name -> DiscoverId.entries.firstOrNull { it.id == name } } ?: continue
        val at = (o["at"] as? JsonPrimitive)?.longOrNull ?: continue
        if (at <= 0 || at - now > CLOCK_SLACK_MS) continue
        if (now - at > TMDB_CACHE_MAX_AGE_MS) continue
        val works = (o["works"] as? JsonArray).orEmpty().mapNotNull { decodeWork(it as? JsonObject ?: return@mapNotNull null) }
        if (works.isEmpty()) continue
        rows.add(CachedRow(id, works, at))
    }
    if (rows.isEmpty()) return null
    val ordered = rows.sortedBy { r -> DISCOVER_ROWS.indexOf(r.id).let { if (it < 0) Int.MAX_VALUE else it } }
    return DiscoverCache(lang, ordered)
}

private fun decodeWork(o: JsonObject): DiscoverWork? {
    fun str(k: String): String? = (o[k] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull?.takeIf { it.isNotEmpty() }
    fun int(k: String): Int? = (o[k] as? JsonPrimitive)?.takeIf { !it.isString }?.intOrNull
    fun num(k: String): Double? = (o[k] as? JsonPrimitive)?.takeIf { !it.isString }?.doubleOrNull
    val key = str("key") ?: return null
    val kind = when (str("kind")) {
        DiscoverKind.Tv.id -> DiscoverKind.Tv
        DiscoverKind.Movie.id -> DiscoverKind.Movie
        else -> return null
    }
    return DiscoverWork(
        key = key,
        kind = kind,
        title = str("title") ?: return null,
        originalTitle = str("originalTitle"),
        year = int("year"),
        rating = num("rating"),
        overview = str("overview"),
        poster = str("poster"),
        backdrop = str("backdrop"),
        externalUrl = str("externalUrl"),
        embyId = str("embyId"),
        logo = str("logo"),
    )
}