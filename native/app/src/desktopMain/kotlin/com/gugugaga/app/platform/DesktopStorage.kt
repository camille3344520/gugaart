package com.gugugaga.app.platform

import com.gugugaga.core.KeyValueStore
import com.sun.jna.Platform
import com.sun.jna.platform.win32.Crypt32Util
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
import java.io.IOException
import java.util.Base64


object AppDirs {
    fun dataDir(): File {
        System.getProperty("gugu.dataDir")?.takeIf { it.isNotBlank() }?.let { return File(it) }
        val appData = System.getenv("APPDATA")
        return if (!appData.isNullOrBlank()) File(appData, "GuguGaga-native") else File(System.getProperty("user.home"), ".gugugaga-native")
    }
}


internal fun writeFileAtomic(file: File, text: String) {
    file.absoluteFile.parentFile?.mkdirs()
    val tmp = File(file.absolutePath + ".tmp")
    tmp.writeText(text, Charsets.UTF_8)
    if (!tmp.renameTo(file)) {
        file.delete()
        if (!tmp.renameTo(file)) throw IOException("cannot replace ${file.name}")
    }
}





class FileLocalStore(private val file: File) : LocalStore {
    private val data: MutableMap<String, String> = LinkedHashMap<String, String>().also { m ->
        try {
            if (file.exists()) (Json.parseToJsonElement(file.readText(Charsets.UTF_8)) as? JsonObject)?.forEach { (k, v) -> if (v is JsonPrimitive && v.isString) m[k] = v.content }
        } catch (_: Exception) {

        }
    }

    @Synchronized
    override fun get(key: String): String? = data[key]

    @Synchronized
    override fun set(key: String, value: String) {
        data[key] = value
        flush()
    }

    @Synchronized
    override fun remove(key: String) {
        if (data.remove(key) != null) flush()
    }

    private fun flush() {
        try {
            writeFileAtomic(file, buildJsonObject { for ((k, v) in data) put(k, v) }.toString())
        } catch (_: IOException) {

        }
    }
}


interface SecretProtector {

    val mode: String


    fun protect(name: String, data: ByteArray): ByteArray
    fun unprotect(name: String, data: ByteArray): ByteArray?

    companion object {

        fun system(): SecretProtector = if (Platform.isWindows()) DpapiProtector else PlainProtector
    }
}


object DpapiProtector : SecretProtector {
    override val mode = "DPAPI"
    override fun protect(name: String, data: ByteArray): ByteArray = Crypt32Util.cryptProtectData(data, name.toByteArray(Charsets.UTF_8), 0, null, null)
    override fun unprotect(name: String, data: ByteArray): ByteArray? = try {
        Crypt32Util.cryptUnprotectData(data, name.toByteArray(Charsets.UTF_8), 0, null)
    } catch (_: Exception) {
        null
    }
}


object PlainProtector : SecretProtector {
    override val mode = "plain-fallback"
    override fun protect(name: String, data: ByteArray): ByteArray = data
    override fun unprotect(name: String, data: ByteArray): ByteArray? = data
}







class DpapiKeyValueStore(private val file: File, private val protector: SecretProtector = SecretProtector.system()) : KeyValueStore {
    private val lock = Mutex()
    val mode: String get() = protector.mode

    private fun readEntries(): MutableMap<String, String> {
        if (!file.exists()) return LinkedHashMap()
        val root = try {
            Json.parseToJsonElement(file.readText(Charsets.UTF_8)) as? JsonObject
        } catch (_: Exception) {
            null
        } ?: return LinkedHashMap()
        if ((root["mode"] as? JsonPrimitive)?.content != protector.mode) return LinkedHashMap()
        val out = LinkedHashMap<String, String>()
        (root["entries"] as? JsonObject)?.forEach { (k, v) -> if (v is JsonPrimitive && v.isString) out[k] = v.content }
        return out
    }

    private fun writeEntries(entries: Map<String, String>) {
        val json = buildJsonObject {
            put("v", 1)
            put("mode", protector.mode)
            put("entries", buildJsonObject { for ((k, v) in entries) put(k, v) })
        }
        writeFileAtomic(file, json.toString())
    }

    override suspend fun get(key: String): String? = lock.withLock {
        withContext(Dispatchers.IO) {
            val raw = readEntries()[key] ?: return@withContext null
            val bytes = try {
                Base64.getDecoder().decode(raw)
            } catch (_: IllegalArgumentException) {
                return@withContext null
            }
            protector.unprotect(key, bytes)?.toString(Charsets.UTF_8)
        }
    }

    override suspend fun set(key: String, value: String) {
        lock.withLock {
            withContext(Dispatchers.IO) {
                val e = readEntries()
                e[key] = Base64.getEncoder().encodeToString(protector.protect(key, value.toByteArray(Charsets.UTF_8)))
                writeEntries(e)
            }
        }
    }

    override suspend fun remove(key: String) {
        lock.withLock {
            withContext(Dispatchers.IO) {
                val e = readEntries()
                if (e.remove(key) != null) writeEntries(e)
            }
        }
    }
}
