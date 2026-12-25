package com.gugugaga.core

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock












object PublicInfoCache {

    const val DEFAULT_TTL_MS = 30_000L

    var ttlMs: Long = DEFAULT_TTL_MS


    var clock: () -> Long = ::currentTimeMillis

    private class Entry(val info: PublicSystemInfo, val latencyMs: Int, val at: Long)

    private val mutex = Mutex()
    private val map = HashMap<String, Entry>()

    private fun fresh(url: String): Entry? {
        val e = map[url] ?: return null
        if (clock() - e.at > ttlMs) {
            map.remove(url)
            return null
        }
        return e
    }


    suspend fun get(url: String): PublicSystemInfo? = mutex.withLock { fresh(url)?.info }


    suspend fun latencyOf(url: String): Int? = mutex.withLock { fresh(url)?.latencyMs }


    suspend fun put(url: String, info: PublicSystemInfo, latencyMs: Int = 0) {
        mutex.withLock { map[url] = Entry(info, latencyMs, clock()) }
    }


    suspend fun reset() {
        mutex.withLock { map.clear() }
    }
}
