package com.gugugaga.danmaku.match

import com.gugugaga.core.KeyValueStore
import com.gugugaga.danmaku.currentTimeMillis
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement







@Serializable
data class CacheRecord(val value: JsonElement, val expiresAt: Long? = null)

interface MatchCacheStore {
    suspend fun get(key: String): CacheRecord?
    suspend fun set(key: String, record: CacheRecord)
    suspend fun delete(key: String)


    suspend fun keys(prefix: String): List<String> = emptyList()
}

class MemoryCacheStore : MatchCacheStore {
    private val map = LinkedHashMap<String, CacheRecord>()
    private val lock = Mutex()

    override suspend fun get(key: String): CacheRecord? = lock.withLock { map[key] }
    override suspend fun set(key: String, record: CacheRecord) {
        lock.withLock { map[key] = record }
    }

    override suspend fun delete(key: String) {
        lock.withLock { map.remove(key) }
    }

    override suspend fun keys(prefix: String): List<String> = lock.withLock { map.keys.filter { it.startsWith(prefix) } }

    suspend fun size(): Int = lock.withLock { map.size }
}






class KeyValueMatchCacheStore(
    private val kv: KeyValueStore,
    private val prefix: String = "gugu.dm.",
) : MatchCacheStore {
    private val mem = HashMap<String, CacheRecord>()
    private var index: MutableSet<String>? = null
    private val lock = Mutex()
    private val json = Json { ignoreUnknownKeys = true; explicitNulls = false }

    private suspend fun loadIndex(): MutableSet<String> {
        index?.let { return it }
        val loaded = try {
            kv.get(prefix + INDEX_KEY)?.let { json.decodeFromString(ListSerializer(kotlinx.serialization.serializer<String>()), it) }.orEmpty().toMutableSet()
        } catch (_: Exception) {
            mutableSetOf()
        }
        index = loaded
        return loaded
    }

    private suspend fun saveIndex(idx: Set<String>) {
        try {
            kv.set(prefix + INDEX_KEY, json.encodeToString(ListSerializer(kotlinx.serialization.serializer<String>()), idx.toList()))
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {

        }
    }

    override suspend fun get(key: String): CacheRecord? = lock.withLock {
        mem[key]?.let { return@withLock it }
        try {
            val raw = kv.get(prefix + key) ?: return@withLock null
            json.decodeFromString(CacheRecord.serializer(), raw).also { mem[key] = it }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    override suspend fun set(key: String, record: CacheRecord) {
        lock.withLock {
            mem[key] = record
            try {
                kv.set(prefix + key, json.encodeToString(CacheRecord.serializer(), record))
                val idx = loadIndex()
                if (idx.add(key)) saveIndex(idx)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {

            }
        }
    }

    override suspend fun delete(key: String) {
        lock.withLock {
            mem.remove(key)
            try {
                kv.remove(prefix + key)
                val idx = loadIndex()
                if (idx.remove(key)) saveIndex(idx)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {

            }
        }
    }

    override suspend fun keys(prefix: String): List<String> = lock.withLock {
        val out = LinkedHashSet<String>()
        out.addAll(loadIndex().filter { it.startsWith(prefix) })
        out.addAll(mem.keys.filter { it.startsWith(prefix) })
        out.toList()
    }

    private companion object {
        const val INDEX_KEY = "__index"
    }
}

private val CacheJson = Json { ignoreUnknownKeys = true; explicitNulls = false; encodeDefaults = true }


class Hit<out T>(val value: T)


class TtlCache(val store: MatchCacheStore, private val now: () -> Long = ::currentTimeMillis) {
    private val inflight = HashMap<String, CompletableDeferred<Any?>>()
    private val lock = Mutex()

    suspend fun <T> get(key: String, ser: KSerializer<T>): Hit<T>? {
        val rec = store.get(key) ?: return null
        val exp = rec.expiresAt
        if (exp != null && exp <= now()) {
            store.delete(key)
            return null
        }
        return try {
            Hit(CacheJson.decodeFromJsonElement(ser, rec.value))
        } catch (_: Exception) {

            null
        }
    }

    suspend fun <T> set(key: String, value: T, ser: KSerializer<T>, ttlMs: Long?) {
        store.set(key, CacheRecord(CacheJson.encodeToJsonElement(ser, value), if (ttlMs == null) null else now() + ttlMs))
    }

    suspend fun delete(key: String) {
        store.delete(key)
    }





    suspend fun <T> getOrCompute(key: String, ser: KSerializer<T>, compute: suspend () -> T, ttlFor: (T) -> Long?): T =
        getOrComputeTraced(key, ser, compute, ttlFor).first






    suspend fun <T> getOrComputeTraced(key: String, ser: KSerializer<T>, compute: suspend () -> T, ttlFor: (T) -> Long?): Pair<T, Boolean> {
        while (true) {
            get(key, ser)?.let { return it.value to false }
            val mine = CompletableDeferred<Any?>()
            val running = lock.withLock { inflight[key] ?: run { inflight[key] = mine; null } }
            if (running != null) {
                try {
                    @Suppress("UNCHECKED_CAST")
                    return (running.await() as T) to false
                } catch (e: CancellationException) {

                    if (currentCoroutineContext().isActive) continue
                    throw e
                }
            }
            try {
                val v = compute()
                val ttl = ttlFor(v)
                if (ttl != null) set(key, v, ser, ttl)
                mine.complete(v)
                return v to true
            } catch (e: Throwable) {
                mine.completeExceptionally(e)
                throw e
            } finally {
                withContext(NonCancellable) { lock.withLock { if (inflight[key] === mine) inflight.remove(key) } }
            }
        }
    }
}



typealias BoundMember = FamilyMember

@Serializable
data class MatchBinding(

    val animeId: Long,
    val bangumiId: String,
    val title: String,
    val source: String,

    val members: List<BoundMember>,

    val by: String,
    val createdAt: Long,
)

const val BINDING_PREFIX = "bind:"

fun bindingStoreKey(bindingKey: String): String = BINDING_PREFIX + bindingKey


suspend fun bindMatch(store: MatchCacheStore, bindingKey: String, binding: MatchBinding) {
    store.set(bindingStoreKey(bindingKey), CacheRecord(CacheJson.encodeToJsonElement(MatchBinding.serializer(), binding), null))
}

suspend fun getBinding(store: MatchCacheStore, bindingKey: String): MatchBinding? {
    val rec = store.get(bindingStoreKey(bindingKey)) ?: return null
    return try {
        CacheJson.decodeFromJsonElement(MatchBinding.serializer(), rec.value)
    } catch (_: Exception) {
        null
    }
}

suspend fun removeBinding(store: MatchCacheStore, bindingKey: String) {
    store.delete(bindingStoreKey(bindingKey))
}

suspend fun listBindings(store: MatchCacheStore): List<Pair<String, MatchBinding>> {
    val out = ArrayList<Pair<String, MatchBinding>>()
    for (k in store.keys(BINDING_PREFIX)) {
        val rec = store.get(k) ?: continue
        try {
            out.add(k.removePrefix(BINDING_PREFIX) to CacheJson.decodeFromJsonElement(MatchBinding.serializer(), rec.value))
        } catch (_: Exception) {

        }
    }
    return out
}


suspend fun clearMatchCache(store: MatchCacheStore, keepBindings: Boolean = true) {
    for (k in store.keys("")) if (!(keepBindings && k.startsWith(BINDING_PREFIX))) store.delete(k)
}
