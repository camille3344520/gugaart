package com.gugugaga.core

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock







interface KeyValueStore {
    suspend fun get(key: String): String?
    suspend fun set(key: String, value: String)
    suspend fun remove(key: String)
}

class MemoryKeyValueStore(initial: Map<String, String> = emptyMap()) : KeyValueStore {
    private val data = LinkedHashMap(initial)
    private val lock = Mutex()
    override suspend fun get(key: String): String? = lock.withLock { data[key] }
    override suspend fun set(key: String, value: String) {
        lock.withLock { data[key] = value }
    }

    override suspend fun remove(key: String) {
        lock.withLock { data.remove(key) }
    }


    suspend fun snapshot(): Map<String, String> = lock.withLock { LinkedHashMap(data) }
}


object StorageKeys {
    const val SERVERS = "gugu.servers.v1"
    const val SERVER_LINES = "gugu.server-lines.v1"
    const val SERVER_META = "gugu.server-meta.v1"
}
