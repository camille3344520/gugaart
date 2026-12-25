package com.gugugaga.danmaku.match

import com.gugugaga.danmaku.DanmakuItem
import com.gugugaga.danmaku.DanmakuMode
import com.gugugaga.danmaku.currentTimeMillis
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json




















const val COMMENT_CACHE_TTL_MS = 24L * 3600_000L


const val COMMENT_CACHE_MAX_BYTES = 64L shl 20


class CommentStoreSize(val entries: Int, val bytes: Long)






interface CommentStore {
    suspend fun get(key: String): ByteArray?

    suspend fun put(key: String, bytes: ByteArray)

    suspend fun remove(key: String)

    suspend fun size(): CommentStoreSize


    suspend fun clear(): CommentStoreSize
}


class MemoryCommentStore(
    private val maxEntries: Int = Int.MAX_VALUE,
    private val maxBytes: Long = COMMENT_CACHE_MAX_BYTES,
) : CommentStore {
    private val entries = LinkedHashMap<String, ByteArray>()
    private val lock = Mutex()

    override suspend fun get(key: String): ByteArray? = lock.withLock {
        val hit = entries.remove(key) ?: return@withLock null
        entries[key] = hit
        hit
    }

    override suspend fun put(key: String, bytes: ByteArray) {
        lock.withLock {
            entries.remove(key)
            entries[key] = bytes
            trim()
        }
    }

    override suspend fun remove(key: String) {
        lock.withLock { entries.remove(key) }
    }

    override suspend fun size(): CommentStoreSize = lock.withLock { CommentStoreSize(entries.size, entries.values.sumOf { it.size.toLong() }) }

    override suspend fun clear(): CommentStoreSize = lock.withLock {
        val was = CommentStoreSize(entries.size, entries.values.sumOf { it.size.toLong() })
        entries.clear()
        was
    }

    private fun trim() {
        var total = entries.values.sumOf { it.size.toLong() }
        while ((entries.size > maxEntries || total > maxBytes) && entries.size > 1) {
            val eldest = entries.entries.first()
            total -= eldest.value.size
            entries.remove(eldest.key)
        }
    }
}








fun serverCacheKey(url: String): String {
    var h = -3750763034362895579L
    for (b in url.trim().trimEnd('/').encodeToByteArray()) {
        h = (h xor (b.toLong() and 0xff)) * 1099511628211L
    }
    val out = StringBuilder(16)
    for (i in 15 downTo 0) out.append("0123456789abcdef"[((h ushr (i * 4)) and 0xf).toInt()])
    return out.toString()
}





fun embyLocalKey(embyServerId: String, embyItemId: String): String =
    if (embyServerId.isEmpty() || embyItemId.isEmpty()) "" else "$embyServerId:$embyItemId"

@Serializable
private class CachedComment(

    val id: String,
    val t: Long,

    val m: String,
    val c: Int,
    val x: String,
    val s: Double? = null,
    val u: String? = null,
)

@Serializable
private class CachedEntry(

    val at: Long,

    val title: String? = null,

    val episode: String? = null,
    val source: String? = null,

    val fromBinding: Boolean = false,

    val bindingKey: String? = null,
    val bindingAt: Long? = null,





    val workTitle: String? = null,

    val animeId: Long? = null,
    val episodeId: Long? = null,
    val items: List<CachedComment> = emptyList(),
)

private val CommentJson = Json { ignoreUnknownKeys = true; explicitNulls = false }





class CachedEpisodeComments(

    val title: String?,

    val episode: String?,
    val source: String?,
    val fromBinding: Boolean,
    val items: List<DanmakuItem>,

    val at: Long,

    val bindingAt: Long?,

    val workTitle: String?,

    val animeId: Long?,
    val episodeId: Long?,

    val bindingKey: String? = null,

    val readMs: Long = 0,
    val decodeMs: Long = 0,
    val mapMs: Long = 0,
) {
    val count: Int get() = items.size
}








class LocalCommentCache(
    private val store: CommentStore,

    val serverKey: String,
    private val now: () -> Long = ::currentTimeMillis,
    private val ttlMs: Long = COMMENT_CACHE_TTL_MS,
) {

    fun key(localKey: String): String = "$serverKey:$localKey"


    suspend fun get(localKey: String): CachedEpisodeComments? {
        val key = key(localKey)
        val t0 = kotlin.time.TimeSource.Monotonic.markNow()
        val raw = store.get(key) ?: return null
        val readMs = t0.elapsedNow().inWholeMilliseconds
        val t1 = kotlin.time.TimeSource.Monotonic.markNow()
        val parsed = try {

            com.gugugaga.danmaku.DanmakuCompute.run(com.gugugaga.danmaku.DanmakuCompute.heavy(raw.size, bytes = true)) {
                CommentJson.decodeFromString(CachedEntry.serializer(), raw.decodeToString())
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            store.remove(key)
            return null
        }
        if (parsed.at <= now() - ttlMs) {
            store.remove(key)
            return null
        }
        val decodeMs = t1.elapsedNow().inWholeMilliseconds
        val t2 = kotlin.time.TimeSource.Monotonic.markNow()
        val items = com.gugugaga.danmaku.DanmakuCompute.run(com.gugugaga.danmaku.DanmakuCompute.heavy(parsed.items.size)) {
            parsed.items.mapNotNull { c ->
                val mode = DanmakuMode.fromId(c.m) ?: return@mapNotNull null
                DanmakuItem(id = c.id, timeMs = c.t, mode = mode, color = c.c, text = c.x, size = c.s, user = c.u)
            }
        }
        if (items.isEmpty()) return null
        return CachedEpisodeComments(
            title = parsed.title,
            episode = parsed.episode,
            source = parsed.source,
            fromBinding = parsed.fromBinding,
            items = items,
            at = parsed.at,
            bindingAt = parsed.bindingAt,
            workTitle = parsed.workTitle,
            animeId = parsed.animeId,
            episodeId = parsed.episodeId,
            bindingKey = parsed.bindingKey,
            readMs = readMs,
            decodeMs = decodeMs,
            mapMs = t2.elapsedNow().inWholeMilliseconds,
        )
    }


    suspend fun put(localKey: String, entry: CachedEpisodeComments) {
        if (entry.items.isEmpty()) return

        val bytes = com.gugugaga.danmaku.DanmakuCompute.run(com.gugugaga.danmaku.DanmakuCompute.heavy(entry.items.size)) { encode(entry) }
        store.put(key(localKey), bytes)
    }

    private fun encode(entry: CachedEpisodeComments): ByteArray {
        val payload = CachedEntry(
            at = entry.at,
            title = entry.title,
            episode = entry.episode,
            source = entry.source,
            fromBinding = entry.fromBinding,
            bindingKey = entry.bindingKey,
            bindingAt = entry.bindingAt,
            workTitle = entry.workTitle,
            animeId = entry.animeId,
            episodeId = entry.episodeId,
            items = entry.items.map { CachedComment(it.id, it.timeMs, it.mode.id, it.color, it.text, it.size, it.user) },
        )
        return CommentJson.encodeToString(CachedEntry.serializer(), payload).encodeToByteArray()
    }

    suspend fun size(): CommentStoreSize = store.size()

    suspend fun clear(): CommentStoreSize = store.clear()
}