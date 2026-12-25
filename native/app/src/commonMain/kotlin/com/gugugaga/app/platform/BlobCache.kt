package com.gugugaga.app.platform

import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized












interface BlobCache {

    suspend fun get(key: String): ByteArray?


    suspend fun put(key: String, bytes: ByteArray)

    suspend fun remove(key: String)


    suspend fun clear(): BlobCacheSize


    suspend fun size(): BlobCacheSize
}


class BlobCacheSize(val entries: Int, val bytes: Long)










class MemoryBlobCache(private val maxEntries: Int = 200, private val maxBytes: Long = 20L shl 20) : BlobCache {
    private val entries = LinkedHashMap<String, ByteArray>()

    private val lock = SynchronizedObject()

    override suspend fun get(key: String): ByteArray? = synchronized(lock) {
        val hit = entries.remove(key) ?: return@synchronized null
        entries[key] = hit
        hit
    }

    override suspend fun put(key: String, bytes: ByteArray) {
        synchronized(lock) {
            entries.remove(key)
            entries[key] = bytes
            var total = entries.values.sumOf { it.size.toLong() }
            while ((entries.size > maxEntries || total > maxBytes) && entries.size > 1) {
                val eldest = entries.entries.first()
                total -= eldest.value.size
                entries.remove(eldest.key)
            }
        }
    }

    override suspend fun remove(key: String) {
        synchronized(lock) { entries.remove(key) }
    }

    override suspend fun clear(): BlobCacheSize = synchronized(lock) {
        val was = BlobCacheSize(entries.size, entries.values.sumOf { it.size.toLong() })
        entries.clear()
        was
    }

    override suspend fun size(): BlobCacheSize = synchronized(lock) { BlobCacheSize(entries.size, entries.values.sumOf { it.size.toLong() }) }


    fun keys(): List<String> = synchronized(lock) { entries.keys.toList() }
}