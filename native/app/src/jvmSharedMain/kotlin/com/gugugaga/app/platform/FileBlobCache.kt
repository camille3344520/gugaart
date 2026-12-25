package com.gugugaga.app.platform

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.zip.CRC32













class FileBlobCache(
    private val dir: File,
    private val maxEntries: Int = 200,
    private val maxBytes: Long = 20L shl 20,
    private val io: CoroutineDispatcher = Dispatchers.IO,
    private val clock: () -> Long = { System.currentTimeMillis() },
) : BlobCache {
    private val lock = Mutex()

    private class Entry(val size: Long, var lastAccess: Long)

    private val index = HashMap<String, Entry>()
    private var totalBytes = 0L
    private var indexed = false


    internal var scanCount: Int = 0

    private fun ensureIndexLocked() {
        if (indexed) return
        indexed = true
        scanCount++
        val files = dir.listFiles { f -> f.isFile && f.name.endsWith(".bin") }
        if (files != null) {
            for (f in files) {
                val len = f.length()
                val mtime = f.lastModified()
                index[f.name] = Entry(len, mtime)
                totalBytes += len
            }
        }
    }

    private fun name(key: String): String {
        val md = MessageDigest.getInstance("SHA-256")
        val digest = md.digest(key.toByteArray(Charsets.UTF_8))
        val sb = StringBuilder(digest.size * 2)
        for (b in digest) {
            val v = b.toInt() and 0xff
            sb.append("0123456789abcdef"[v shr 4])
            sb.append("0123456789abcdef"[v and 0xf])
        }
        return sb.append(".bin").toString()
    }

    override suspend fun get(key: String): ByteArray? = withContext(io) {
        lock.withLock {
            ensureIndexLocked()
            val fileName = name(key)
            val entry = index[fileName] ?: return@withLock null
            val file = File(dir, fileName)
            if (!file.isFile) {

                index.remove(fileName)
                totalBytes = maxOf(0L, totalBytes - entry.size)
                return@withLock null
            }
            val payload = try {
                decode(file.readBytes())
            } catch (_: IOException) {
                null
            }
            if (payload == null) {

                file.delete()
                index.remove(fileName)
                totalBytes = maxOf(0L, totalBytes - entry.size)
                return@withLock null
            }

            val now = clock()
            file.setLastModified(now)
            entry.lastAccess = now
            payload
        }
    }

    override suspend fun put(key: String, bytes: ByteArray) {
        withContext(io) {
            lock.withLock {
                try {
                    if (!dir.isDirectory && !dir.mkdirs()) return@withLock
                    ensureIndexLocked()
                    val fileName = name(key)
                    val target = File(dir, fileName)
                    val tmp = File(dir, "$fileName.tmp")
                    val encoded = encode(bytes)
                    tmp.writeBytes(encoded)
                    try {
                        Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
                    } catch (_: IOException) {

                        Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
                    }
                    val now = clock()
                    target.setLastModified(now)
                    val fileLen = encoded.size.toLong()
                    val old = index.put(fileName, Entry(fileLen, now))
                    totalBytes += fileLen - (old?.size ?: 0L)
                    trimLocked()
                } catch (_: IOException) {

                }
            }
        }
    }

    override suspend fun remove(key: String) {
        withContext(io) {
            lock.withLock {
                ensureIndexLocked()
                val fileName = name(key)
                val entry = index.remove(fileName)
                if (entry != null) {
                    totalBytes = maxOf(0L, totalBytes - entry.size)
                }
                File(dir, fileName).delete()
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
                val f = File(dir, fileName)
                if (f.delete() || !f.exists()) {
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
        val sorted = index.entries.sortedBy { it.value.lastAccess }
        for (e in sorted) {
            if (index.size <= targetEntries && totalBytes <= targetBytes) break
            if (index.size <= 1) break
            val f = File(dir, e.key)
            if (f.delete() || !f.exists()) {
                index.remove(e.key)
                totalBytes = maxOf(0L, totalBytes - e.value.size)
            }
        }
    }

    private fun encode(payload: ByteArray): ByteArray {
        val crc = CRC32().apply { update(payload) }.value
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
        val actual = CRC32().apply { update(payload) }.value
        return if (stored == actual) payload else null
    }
}