package com.gugaart.tvbox.spider

import com.gugaart.tvbox.SpiderJarRef
import java.security.MessageDigest
import java.util.Base64

/*
 * spider 包的文件层（爬虫进程里用；纯 JVM，桌面单测也测它）：md5、缓存文件名、从「图片」里取出 jar。
 * 订阅里的 md5 对的是**下载下来的原样字节**（和 FongMi 一样：它核对的是缓存文件）。
 */
object SpiderJarFiles {
    fun md5Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("MD5").digest(bytes).joinToString("") { "%02x".format(it) }

    /** 有 md5 就核对；没有 md5 = 不核对（照收，日志里写一句）。 */
    fun md5Matches(bytes: ByteArray, expected: String?): Boolean =
        expected == null || md5Hex(bytes).equals(expected, ignoreCase = true)

    /** 缓存文件名：有 md5 按 md5（内容寻址，下次直接用）；没有按地址的 md5（每次进程起来重新下）。 */
    fun cacheName(ref: SpiderJarRef): String =
        if (ref.md5 != null) "${ref.md5}.jar" else "url-${md5Hex(ref.url.toByteArray())}.jar"

    private val ZIP_MAGIC = byteArrayOf(0x50, 0x4B, 0x03, 0x04)

    /**
     * 下载下来的字节 → jar（zip）的字节。见过的三种：
     *  1. 本来就是 zip（`PK\x03\x04` 开头，地址后缀是 .jpg 也一样）；
     *  2. 图片后面接 `**` + base64 的 jar；
     *  3. 图片后面直接接 zip。
     * 都不是 = null。
     */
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
