package com.gugugaga.core

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.io.File






class FileKeyValueStore(private val file: File) : KeyValueStore {
    private val lock = Mutex()

    private fun read(): MutableMap<String, String> {
        if (!file.exists()) return LinkedHashMap()
        val root = try {
            Json.parseToJsonElement(file.readText(Charsets.UTF_8))
        } catch (_: Exception) {
            return LinkedHashMap()
        }
        val out = LinkedHashMap<String, String>()
        if (root is JsonObject) for ((k, v) in root) if (v is JsonPrimitive && v.isString) out[k] = v.content
        return out
    }

    private fun write(data: Map<String, String>) {
        file.absoluteFile.parentFile?.mkdirs()
        val tmp = File(file.absolutePath + ".tmp")
        tmp.writeText(buildJsonObject { for ((k, v) in data) put(k, v) }.toString(), Charsets.UTF_8)
        if (!tmp.renameTo(file)) {
            file.delete()
            if (!tmp.renameTo(file)) throw java.io.IOException("cannot replace ${file.name}")
        }
    }

    override suspend fun get(key: String): String? = lock.withLock { withContext(Dispatchers.IO) { read()[key] } }

    override suspend fun set(key: String, value: String) {
        lock.withLock {
            withContext(Dispatchers.IO) {
                val data = read()
                data[key] = value
                write(data)
            }
        }
    }

    override suspend fun remove(key: String) {
        lock.withLock {
            withContext(Dispatchers.IO) {
                val data = read()
                if (data.remove(key) != null) write(data)
            }
        }
    }
}
