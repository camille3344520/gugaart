package com.gugugaga.app.platform

import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.UByteVar
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.allocArray
import kotlinx.cinterop.convert
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.readBytes
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import platform.CoreCrypto.CC_SHA256
import platform.CoreCrypto.CC_SHA256_DIGEST_LENGTH
import platform.Foundation.NSData
import platform.Foundation.NSDate
import platform.Foundation.NSFileManager
import platform.Foundation.NSFileModificationDate
import platform.Foundation.NSFileSize
import platform.Foundation.NSNumber
import platform.Foundation.create
import platform.Foundation.dataWithContentsOfFile
import platform.Foundation.dateWithTimeIntervalSince1970
import platform.Foundation.timeIntervalSince1970
import platform.Foundation.writeToFile
import platform.posix.rename
import platform.zlib.crc32
















@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
class FileBlobCache(
    private val dir: String,
    private val maxEntries: Int = 200,
    private val maxBytes: Long = 20L shl 20,
    private val io: CoroutineDispatcher = Dispatchers.IO,
    private val clock: () -> Long = { (NSDate().timeIntervalSince1970 * 1000.0).toLong() },
) : BlobCache {
    private val lock = Mutex()
    private val fm get() = NSFileManager.defaultManager

    private class Entry(val size: Long, var lastAccess: Long)

    private val index = HashMap<String, Entry>()
    private var totalBytes = 0L
    private var indexed = false


    internal var scanCount: Int = 0

    private fun path(fileName: String) = "$dir/$fileName"

    private fun ensureIndexLocked() {
        if (indexed) return
        indexed = true
        scanCount++
        val names = fm.contentsOfDirectoryAtPath(dir, null) ?: return
        for (n in names) {
            val name = n as? String ?: continue
            if (!name.endsWith(".bin")) continue
            val attrs = fm.attributesOfItemAtPath(path(name), null) ?: continue
            val len = (attrs[NSFileSize] as? NSNumber)?.longLongValue ?: continue
            val mtime = (attrs[NSFileModificationDate] as? NSDate)?.let { (it.timeIntervalSince1970 * 1000.0).toLong() } ?: 0L
            index[name] = Entry(len, mtime)
            totalBytes += len
        }
    }

    private fun name(key: String): String {
        val bytes = key.encodeToByteArray()
        val digest = memScoped {
            val out = allocArray<UByteVar>(CC_SHA256_DIGEST_LENGTH)
            bytes.usePinned { pinned ->
                CC_SHA256(if (bytes.isEmpty()) null else pinned.addressOf(0), bytes.size.convert(), out)
            }
            out.readBytes(CC_SHA256_DIGEST_LENGTH)
        }
        val sb = StringBuilder(digest.size * 2 + 4)
        for (b in digest) {
            val v = b.toInt() and 0xff
            sb.append(HEX[v shr 4])
            sb.append(HEX[v and 0xf])
        }
        return sb.append(".bin").toString()
    }

    override suspend fun get(key: String): ByteArray? = withContext(io) {
        lock.withLock {
            ensureIndexLocked()
            val fileName = name(key)
            val entry = index[fileName] ?: return@withLock null
            val raw = readFile(path(fileName))
            if (raw == null) {

                index.remove(fileName)
                totalBytes = maxOf(0L, totalBytes - entry.size)
                return@withLock null
            }
            val payload = decode(raw)
            if (payload == null) {

                fm.removeItemAtPath(path(fileName), null)
                index.remove(fileName)
                totalBytes = maxOf(0L, totalBytes - entry.size)
                return@withLock null
            }

            val now = clock()
            touch(path(fileName), now)
            entry.lastAccess = now
            payload
        }
    }

    override suspend fun put(key: String, bytes: ByteArray) {
        withContext(io) {
            lock.withLock {
                if (!fm.fileExistsAtPath(dir) && !fm.createDirectoryAtPath(dir, true, null, null)) return@withLock
                ensureIndexLocked()
                val fileName = name(key)
                val target = path(fileName)
                val tmp = "$target.tmp"
                val encoded = encode(bytes)

                if (!writeFile(tmp, encoded)) return@withLock
                if (rename(tmp, target) != 0) {
                    fm.removeItemAtPath(tmp, null)
                    return@withLock
                }
                val now = clock()
                touch(target, now)
                val fileLen = encoded.size.toLong()
                val old = index.put(fileName, Entry(fileLen, now))
                totalBytes += fileLen - (old?.size ?: 0L)
                trimLocked()
            }
        }
    }

    override suspend fun remove(key: String) {
        withContext(io) {
            lock.withLock {
                ensureIndexLocked()
                val fileName = name(key)
                val entry = index.remove(fileName)
                if (entry != null) totalBytes = maxOf(0L, totalBytes - entry.size)
                fm.removeItemAtPath(path(fileName), null)
            }
        }
    }


    override suspend fun clear(): BlobCacheSize = withContext(io) {
        lock.withLock {
            ensureIndexLocked()
            var entries = 0
            var bytes = 0L
            val iterator = index.entries.iterator()
            while (iterator.hasNext()) {
                val (fileName, entry) = iterator.next()
                if (deleted(path(fileName))) {
                    entries++
                    bytes += entry.size
                    iterator.remove()
                }
            }
            totalBytes = maxOf(0L, totalBytes - bytes)
            BlobCacheSize(entries, bytes)
        }
    }

    override suspend fun size(): BlobCacheSize = withContext(io) {
        lock.withLock {
            ensureIndexLocked()
            BlobCacheSize(index.size, totalBytes)
        }
    }


    private fun trimLocked() {
        if (index.size <= maxEntries && totalBytes <= maxBytes) return
        val targetEntries = (maxEntries * 9L / 10L).toInt().coerceAtLeast(1)
        val targetBytes = (maxBytes * 9L / 10L).coerceAtLeast(1L)

        val sorted = index.map { (name, entry) -> name to entry }.sortedBy { it.second.lastAccess }
        for ((name, entry) in sorted) {
            if (index.size <= targetEntries && totalBytes <= targetBytes) break
            if (index.size <= 1) break
            if (deleted(path(name))) {
                index.remove(name)
                totalBytes = maxOf(0L, totalBytes - entry.size)
            }
        }
    }


    private fun deleted(p: String): Boolean = fm.removeItemAtPath(p, null) || !fm.fileExistsAtPath(p)

    private fun touch(p: String, ms: Long) {
        fm.setAttributes(mapOf<Any?, Any?>(NSFileModificationDate to NSDate.dateWithTimeIntervalSince1970(ms / 1000.0)), p, null)
    }

    private fun readFile(p: String): ByteArray? {
        val data = NSData.dataWithContentsOfFile(p) ?: return null
        val n = data.length.toInt()
        if (n == 0) return ByteArray(0)
        return data.bytes!!.reinterpret<UByteVar>().readBytes(n)
    }

    private fun writeFile(p: String, bytes: ByteArray): Boolean = bytes.usePinned { pinned ->
        val data = NSData.create(bytes = if (bytes.isEmpty()) null else pinned.addressOf(0), length = bytes.size.convert())
        data.writeToFile(p, atomically = false)
    }

    private fun crcOf(payload: ByteArray): Long {
        if (payload.isEmpty()) return 0L
        return payload.usePinned { pinned -> crc32(0u, pinned.addressOf(0).reinterpret(), payload.size.convert()).toLong() and 0xFFFFFFFFL }
    }

    private fun encode(payload: ByteArray): ByteArray {
        val crc = crcOf(payload)
        val out = ByteArray(8 + payload.size + 4)
        out[0] = 'G'.code.toByte()
        out[1] = 'G'.code.toByte()
        out[2] = 'B'.code.toByte()
        out[3] = '1'.code.toByte()
        out[4] = (payload.size ushr 24).toByte()
        out[5] = (payload.size ushr 16).toByte()
        out[6] = (payload.size ushr 8).toByte()
        out[7] = payload.size.toByte()
        payload.copyInto(out, 8)
        out[8 + payload.size] = (crc ushr 24).toByte()
        out[9 + payload.size] = (crc ushr 16).toByte()
        out[10 + payload.size] = (crc ushr 8).toByte()
        out[11 + payload.size] = crc.toByte()
        return out
    }

    private fun decode(raw: ByteArray): ByteArray? {
        if (raw.size < 12) return null
        if (raw[0] != 'G'.code.toByte() || raw[1] != 'G'.code.toByte() || raw[2] != 'B'.code.toByte() || raw[3] != '1'.code.toByte()) return null
        val len = ((raw[4].toInt() and 0xff) shl 24) or ((raw[5].toInt() and 0xff) shl 16) or
            ((raw[6].toInt() and 0xff) shl 8) or (raw[7].toInt() and 0xff)
        if (len < 0 || raw.size != len + 12) return null
        val payload = raw.copyOfRange(8, 8 + len)

        val stored = ((raw[8 + len].toLong() and 0xff) shl 24) or ((raw[9 + len].toLong() and 0xff) shl 16) or
            ((raw[10 + len].toLong() and 0xff) shl 8) or (raw[11 + len].toLong() and 0xff)
        return if (stored == crcOf(payload)) payload else null
    }

    private companion object {
        const val HEX = "0123456789abcdef"
    }
}
