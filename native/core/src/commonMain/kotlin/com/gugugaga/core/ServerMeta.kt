package com.gugugaga.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.put
import kotlin.math.floor






data class ServerMeta(
    val libraries: Int? = null,
    val movies: Int? = null,
    val series: Int? = null,
    val episodes: Int? = null,

    val syncedAt: Long,
)

private fun nonNegative(v: Double?): Int? = v?.takeIf { it.isFinite() && it >= 0 }?.let { floor(it).toInt() }


fun metaFromCounts(raw: ItemCounts?, libraries: Int?, now: Long): ServerMeta = ServerMeta(
    libraries = nonNegative(libraries?.toDouble()),
    movies = nonNegative(raw?.movieCount?.toDouble()),
    series = nonNegative(raw?.seriesCount?.toDouble()),
    episodes = nonNegative(raw?.episodeCount?.toDouble()),
    syncedAt = now,
)


fun totalItems(meta: ServerMeta?): Int? {
    if (meta == null) return null
    val parts = listOfNotNull(meta.movies, meta.series, meta.episodes)
    return if (parts.isEmpty()) null else parts.sum()
}


fun groupThousands(n: Int): String {
    val s = n.toString()
    val neg = s.startsWith("-")
    val digits = if (neg) s.substring(1) else s
    val sb = StringBuilder()
    for ((i, c) in digits.withIndex()) {
        if (i > 0 && (digits.length - i) % 3 == 0) sb.append(',')
        sb.append(c)
    }
    return (if (neg) "-" else "") + sb
}


fun describeCounts(meta: ServerMeta?): String {
    if (meta == null) return ""
    val items = totalItems(meta)
    return listOfNotNull(
        meta.libraries?.let { "$it 个媒体库" },
        items?.let { "${groupThousands(it)} 项" },
    ).joinToString(" · ")
}

fun parseMetaBlob(raw: String?): Map<String, ServerMeta> {
    if (raw.isNullOrEmpty()) return emptyMap()
    val root = try {
        Json.parseToJsonElement(raw)
    } catch (_: Exception) {
        return emptyMap()
    }
    if (root !is JsonObject) return emptyMap()
    val out = LinkedHashMap<String, ServerMeta>()
    fun num(o: JsonObject, k: String): Int? = nonNegative((o[k] as? JsonPrimitive)?.takeIf { !it.isString }?.doubleOrNull)
    for ((id, m) in root) {
        val o = m as? JsonObject ?: continue
        val synced = (o["syncedAt"] as? JsonPrimitive)?.takeIf { !it.isString }?.doubleOrNull ?: continue
        out[id] = ServerMeta(num(o, "libraries"), num(o, "movies"), num(o, "series"), num(o, "episodes"), synced.toLong())
    }
    return out
}

fun encodeMetaBlob(all: Map<String, ServerMeta>): String = buildJsonObject {
    for ((id, m) in all) {
        put(
            id,
            buildJsonObject {
                m.libraries?.let { put("libraries", it) }
                m.movies?.let { put("movies", it) }
                m.series?.let { put("series", it) }
                m.episodes?.let { put("episodes", it) }
                put("syncedAt", m.syncedAt)
            },
        )
    }
}.toString()


class MetaStore(private val kv: KeyValueStore, private val key: String = StorageKeys.SERVER_META) {
    suspend fun loadAll(): Map<String, ServerMeta> = parseMetaBlob(kv.get(key))

    suspend fun save(serverId: String, meta: ServerMeta) {
        val all = LinkedHashMap(loadAll())
        all[serverId] = meta
        kv.set(key, encodeMetaBlob(all))
    }

    suspend fun remove(serverId: String) {
        val all = LinkedHashMap(loadAll())
        all.remove(serverId)
        kv.set(key, encodeMetaBlob(all))
    }
}
