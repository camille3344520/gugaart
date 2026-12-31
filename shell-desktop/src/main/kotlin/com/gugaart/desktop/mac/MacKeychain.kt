package com.gugaart.desktop.mac

import com.gugugaga.app.platform.DpapiKeyValueStore
import com.gugugaga.app.platform.PlainProtector
import com.gugugaga.core.KeyValueStore
import com.sun.jna.Function
import com.sun.jna.Memory
import com.sun.jna.NativeLibrary
import com.sun.jna.Pointer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import java.io.File
import java.security.MessageDigest











internal object SecStatus {
    const val OK = 0
    const val ITEM_NOT_FOUND = -25300
    const val DUPLICATE_ITEM = -25299
}


internal interface KeychainApi {
    fun add(service: String, account: String, data: ByteArray): Int


    fun copy(service: String, account: String): Pair<Int, ByteArray?>
    fun update(service: String, account: String, data: ByteArray): Int
    fun delete(service: String, account: String): Int
}

internal class KeychainException(val status: Int, op: String) : Exception("keychain $op: OSStatus $status")





internal class MacKeychainStore(
    private val api: KeychainApi,
    dataDir: File,
    private val service: String = SERVICE,
    private val log: (String) -> Unit = {},
) {

    val accountPrefix: String = accountPrefixOf(dataDir)

    fun account(key: String): String = "$accountPrefix:$key"

    suspend fun get(key: String): String? = withContext(Dispatchers.IO) {
        val (status, data) = runCatching { api.copy(service, account(key)) }.getOrElse { -1 to null }
        when (status) {
            SecStatus.OK -> data?.toString(Charsets.UTF_8)
            SecStatus.ITEM_NOT_FOUND -> null
            else -> {
                log("keychain: read of $key refused (OSStatus $status)")
                null
            }
        }
    }

    suspend fun put(key: String, value: String) = withContext(Dispatchers.IO) {
        val bytes = value.toByteArray(Charsets.UTF_8)
        val a = account(key)
        var status = api.add(service, a, bytes)
        if (status == SecStatus.DUPLICATE_ITEM) status = api.update(service, a, bytes)
        if (status != SecStatus.OK) throw KeychainException(status, "write of $key")
    }

    suspend fun delete(key: String) = withContext(Dispatchers.IO) {
        val status = api.delete(service, account(key))
        if (status != SecStatus.OK && status != SecStatus.ITEM_NOT_FOUND) throw KeychainException(status, "delete of $key")
    }

    companion object {

        const val SERVICE = "com.gugugaga.art"


        fun accountPrefixOf(dataDir: File): String {
            val path = dataDir.absoluteFile.normalize().path
            val d = MessageDigest.getInstance("SHA-256").digest(path.toByteArray(Charsets.UTF_8))
            return d.joinToString("") { "%02x".format(it) }.take(12)
        }
    }
}











internal class MacSecureStore(
    private val keychain: MacKeychainStore,
    private val plainFile: File,
    private val log: (String) -> Unit = {},
) : KeyValueStore {
    private val lock = Mutex()
    private var checked = false


    private var fallback: DpapiKeyValueStore? = null


    val mode: String get() = MODE

    override suspend fun get(key: String): String? = lock.withLock {
        ensureMigrated()
        keychain.get(key) ?: fallback?.let { runCatching { it.get(key) }.getOrNull() }
    }

    override suspend fun set(key: String, value: String) {
        lock.withLock {
            ensureMigrated()
            try {
                keychain.put(key, value)
            } catch (e: KeychainException) {
                log("${e.message}; the value is not kept")
            }
            fallback?.let { runCatching { it.remove(key) } }
        }
    }

    override suspend fun remove(key: String) {
        lock.withLock {
            ensureMigrated()
            try {
                keychain.delete(key)
            } catch (e: KeychainException) {
                log(e.message ?: "keychain delete failed")
            }
            fallback?.let { runCatching { it.remove(key) } }
        }
    }


    suspend fun plainFileGone(): Boolean = lock.withLock {
        ensureMigrated()
        !plainFile.exists()
    }

    private suspend fun ensureMigrated() {
        if (checked) return
        checked = true
        if (!plainFile.exists()) return
        val plain = DpapiKeyValueStore(plainFile, PlainProtector)
        val keys = withContext(Dispatchers.IO) { plainKeys(plainFile) }
        if (keys == null) {

            log("keychain migration: ${plainFile.name} is not a plain-fallback store; left alone")
            return
        }
        var failed = 0
        var moved = 0
        for (key in keys) {
            val ok = runCatching {
                if (keychain.get(key) != null) return@runCatching true
                val value = plain.get(key) ?: return@runCatching false
                keychain.put(key, value)
                (keychain.get(key) == value).also { if (it) moved++ }
            }.getOrElse { e ->
                log("keychain migration of $key: ${e.message ?: e::class.simpleName}")
                false
            }
            if (!ok) failed++
        }
        if (failed == 0) {
            val deleted = withContext(Dispatchers.IO) { plainFile.delete() }
            if (deleted) {
                log("keychain migration: $moved key(s) moved, plain store deleted")
                return
            }
            log("keychain migration: $moved key(s) moved, but the plain store could not be deleted")
        } else {
            log("keychain migration: $failed of ${keys.size} key(s) failed; plain store kept, retried on the next start")
        }
        fallback = plain
    }

    companion object {
        const val MODE = "Keychain"


        const val PLAIN_FILE = "gugu-secure-store.json"




        fun plainKeys(file: File): List<String>? = runCatching {
            val root = Json.parseToJsonElement(file.readText(Charsets.UTF_8)) as? JsonObject ?: return null
            val mode = (root["mode"] as? kotlinx.serialization.json.JsonPrimitive)?.content
            if (mode != PlainProtector.mode) return null
            (root["entries"] as? JsonObject)?.keys?.toList() ?: emptyList()
        }.getOrNull()
    }
}









internal object SecurityFrameworkKeychain : KeychainApi {

    private val secItemCalls = java.util.concurrent.atomic.AtomicInteger()


    val callCount: Int get() = secItemCalls.get()

    private val sec by lazy { NativeLibrary.getInstance("/System/Library/Frameworks/Security.framework/Security") }
    private val cf by lazy { NativeLibrary.getInstance("/System/Library/Frameworks/CoreFoundation.framework/CoreFoundation") }

    private fun constant(lib: NativeLibrary, name: String): Pointer = lib.getGlobalVariableAddress(name).getPointer(0)
    private fun fn(lib: NativeLibrary, name: String): Function = lib.getFunction(name)

    private val kSecClass by lazy { constant(sec, "kSecClass") }
    private val kSecClassGenericPassword by lazy { constant(sec, "kSecClassGenericPassword") }
    private val kSecAttrService by lazy { constant(sec, "kSecAttrService") }
    private val kSecAttrAccount by lazy { constant(sec, "kSecAttrAccount") }
    private val kSecAttrLabel by lazy { constant(sec, "kSecAttrLabel") }
    private val kSecValueData by lazy { constant(sec, "kSecValueData") }
    private val kSecReturnData by lazy { constant(sec, "kSecReturnData") }
    private val kSecMatchLimit by lazy { constant(sec, "kSecMatchLimit") }
    private val kSecMatchLimitOne by lazy { constant(sec, "kSecMatchLimitOne") }
    private val kCFBooleanTrue by lazy { constant(cf, "kCFBooleanTrue") }
    private val keyCallBacks by lazy { cf.getGlobalVariableAddress("kCFTypeDictionaryKeyCallBacks") }
    private val valueCallBacks by lazy { cf.getGlobalVariableAddress("kCFTypeDictionaryValueCallBacks") }

    private const val UTF8 = 0x08000100

    private fun cfString(s: String): Pointer {
        val b = s.toByteArray(Charsets.UTF_8)
        val m = Memory(maxOf(1, b.size).toLong()).apply { write(0, b, 0, b.size) }
        return fn(cf, "CFStringCreateWithBytes").invokePointer(arrayOf<Any?>(null, m, b.size.toLong(), UTF8, 0.toByte()))
            ?: error("CFStringCreateWithBytes")
    }

    private fun cfData(b: ByteArray): Pointer {
        val m = Memory(maxOf(1, b.size).toLong()).apply { write(0, b, 0, b.size) }
        return fn(cf, "CFDataCreate").invokePointer(arrayOf<Any?>(null, m, b.size.toLong())) ?: error("CFDataCreate")
    }

    private fun release(p: Pointer?) {
        if (p != null) fn(cf, "CFRelease").invokeVoid(arrayOf<Any?>(p))
    }


    private fun <T> dict(entries: List<Pair<Pointer, Pointer>>, block: (Pointer) -> T): T {
        val d = fn(cf, "CFDictionaryCreateMutable").invokePointer(arrayOf<Any?>(null, 0L, keyCallBacks, valueCallBacks)) ?: error("CFDictionaryCreateMutable")
        try {
            val set = fn(cf, "CFDictionarySetValue")
            for ((k, v) in entries) set.invokeVoid(arrayOf<Any?>(d, k, v))
            return block(d)
        } finally {
            release(d)
        }
    }


    private fun <T> query(service: String, account: String, extra: List<Pair<Pointer, Pointer>> = emptyList(), block: (Pointer) -> T): T {
        secItemCalls.incrementAndGet()
        val s = cfString(service)
        val a = cfString(account)
        try {
            return dict(listOf(kSecClass to kSecClassGenericPassword, kSecAttrService to s, kSecAttrAccount to a) + extra, block)
        } finally {
            release(s)
            release(a)
        }
    }

    override fun add(service: String, account: String, data: ByteArray): Int {
        val d = cfData(data)
        val label = cfString("gugaart")
        try {
            return query(service, account, listOf(kSecValueData to d, kSecAttrLabel to label)) { q ->
                fn(sec, "SecItemAdd").invokeInt(arrayOf<Any?>(q, null))
            }
        } finally {
            release(d)
            release(label)
        }
    }

    override fun copy(service: String, account: String): Pair<Int, ByteArray?> =
        query(service, account, listOf(kSecReturnData to kCFBooleanTrue, kSecMatchLimit to kSecMatchLimitOne)) { q ->
            val out = Memory(8).apply { clear() }
            val status = fn(sec, "SecItemCopyMatching").invokeInt(arrayOf<Any?>(q, out))
            val ref = out.getPointer(0)
            if (status != SecStatus.OK || ref == null) {
                release(ref)
                return@query status to null
            }
            try {
                val n = fn(cf, "CFDataGetLength").invokeLong(arrayOf<Any?>(ref))
                val p = fn(cf, "CFDataGetBytePtr").invokePointer(arrayOf<Any?>(ref))
                status to (if (n <= 0 || p == null) ByteArray(0) else p.getByteArray(0, n.toInt()))
            } finally {
                release(ref)
            }
        }

    override fun update(service: String, account: String, data: ByteArray): Int {
        val d = cfData(data)
        try {
            return query(service, account) { q ->
                dict(listOf(kSecValueData to d)) { attrs -> fn(sec, "SecItemUpdate").invokeInt(arrayOf<Any?>(q, attrs)) }
            }
        } finally {
            release(d)
        }
    }

    override fun delete(service: String, account: String): Int = query(service, account) { q -> fn(sec, "SecItemDelete").invokeInt(arrayOf<Any?>(q)) }
}
