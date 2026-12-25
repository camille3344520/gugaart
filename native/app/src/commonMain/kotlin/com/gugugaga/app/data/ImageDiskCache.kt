package com.gugugaga.app.data

import com.gugugaga.app.platform.BlobCache
import com.gugugaga.app.platform.BlobCacheSize
import kotlinx.coroutines.CancellationException














class ImageDiskCache(private val blobs: BlobCache?) {
    val enabled: Boolean get() = blobs != null

    suspend fun get(url: String): ByteArray? = quietly { blobs?.get(imageCacheKey(url)) }

    suspend fun put(url: String, bytes: ByteArray) {
        quietly { blobs?.put(imageCacheKey(url), bytes) }
    }

    suspend fun remove(url: String) {
        quietly { blobs?.remove(imageCacheKey(url)) }
    }


    suspend fun clear(): BlobCacheSize = quietly { blobs?.clear() } ?: BlobCacheSize(0, 0)


    suspend fun size(): BlobCacheSize = quietly { blobs?.size() } ?: BlobCacheSize(0, 0)


    private suspend fun <T> quietly(block: suspend () -> T?): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Throwable) {
        null
    }

    companion object {

        const val MAX_BYTES: Long = 256L * 1024 * 1024







        const val MAX_ENTRIES: Int = 8_000
    }
}






fun imageCacheKey(url: String): String {
    val q = url.indexOf('?')
    if (q < 0) return url
    val end = url.indexOf('#', q).let { if (it < 0) url.length else it }
    fun isToken(part: String): Boolean {
        val name = part.substringBefore('=')
        return name.equals("api_key", ignoreCase = true) || name.equals("X-Emby-Token", ignoreCase = true)
    }
    val parts = url.substring(q + 1, end).split('&')
    if (parts.none(::isToken)) return url
    val kept = parts.filter { it.isNotEmpty() && !isToken(it) }
    val rebuilt = if (kept.isEmpty()) "" else "?" + kept.joinToString("&")
    return url.substring(0, q) + rebuilt + url.substring(end)
}