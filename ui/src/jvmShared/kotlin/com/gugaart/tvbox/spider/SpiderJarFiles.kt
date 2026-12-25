package com.gugaart.tvbox.spider

import com.gugaart.tvbox.SpiderJarRef
import java.security.MessageDigest
import java.util.Base64





object SpiderJarFiles {
    fun md5Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("MD5").digest(bytes).joinToString("") { "%02x".format(it) }


    fun md5Matches(bytes: ByteArray, expected: String?): Boolean =
        expected == null || md5Hex(bytes).equals(expected, ignoreCase = true)


    fun cacheName(ref: SpiderJarRef): String =
        if (ref.md5 != null) "${ref.md5}.jar" else "url-${md5Hex(ref.url.toByteArray())}.jar"

    private val ZIP_MAGIC = byteArrayOf(0x50, 0x4B, 0x03, 0x04)








    fun extractJar(bytes: ByteArray): ByteArray? {
        if (startsWith(bytes, ZIP_MAGIC, 0)) return bytes
        val marker = lastIndexOf(bytes, byteArrayOf('*'.code.toByte(), '*'.code.toByte()))
        if (marker >= 0) {
            val tail = String(bytes, marker + 2, bytes.size - marker - 2, Charsets.US_ASCII).trim()
            val decoded = runCatching { Base64.getMimeDecoder().decode(tail) }.getOrNull()
            if (decoded != null && startsWith(decoded, ZIP_MAGIC, 0)) return decoded
        }
        val at = indexOf(bytes, ZIP_MAGIC)
        if (at > 0) return bytes.copyOfRange(at, bytes.size)
        return null
    }

    private fun startsWith(b: ByteArray, p: ByteArray, at: Int): Boolean {
        if (at < 0 || b.size - at < p.size) return false
        for (i in p.indices) if (b[at + i] != p[i]) return false
        return true
    }

    private fun indexOf(b: ByteArray, p: ByteArray): Int {
        for (i in 0..b.size - p.size) if (startsWith(b, p, i)) return i
        return -1
    }

    private fun lastIndexOf(b: ByteArray, p: ByteArray): Int {
        for (i in b.size - p.size downTo 0) if (startsWith(b, p, i)) return i
        return -1
    }
}
