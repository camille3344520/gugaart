package com.gugugaga.app.platform

import com.gugugaga.core.KeyValueStore






interface LocalStore {
    fun get(key: String): String?
    fun set(key: String, value: String)
    fun remove(key: String)
}

class MemoryLocalStore(initial: Map<String, String> = emptyMap()) : LocalStore {
    private val data = LinkedHashMap(initial)
    override fun get(key: String): String? = data[key]
    override fun set(key: String, value: String) {
        data[key] = value
    }

    override fun remove(key: String) {
        data.remove(key)
    }

    fun snapshot(): Map<String, String> = LinkedHashMap(data)
}


class LocalKeyValueStore(private val local: LocalStore) : KeyValueStore {
    override suspend fun get(key: String): String? = local.get(key)
    override suspend fun set(key: String, value: String) = local.set(key, value)
    override suspend fun remove(key: String) = local.remove(key)
}

object LocalKeys {
    const val SETTINGS = "gugu.settings.v1"
    const val DEVICE_ID = "gugu.deviceId"
}
