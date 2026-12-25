package com.gugugaga.app.media

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import com.gugugaga.core.platformHttpClient
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.statement.readRawBytes
import io.ktor.http.isSuccess
import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.decodeToImageBitmap
import kotlin.concurrent.Volatile


fun interface ImageFetcher {
    suspend fun fetch(url: String): ByteArray?
}





private class KtorImageFetcher : ImageFetcher {
    private val client: HttpClient by lazy { platformHttpClient() }

    override suspend fun fetch(url: String): ByteArray? = try {
        val r = client.get(url)
        if (r.status.isSuccess()) r.readRawBytes() else null
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }
}


internal fun looksLikeSvg(bytes: ByteArray): Boolean {
    val head = bytes.copyOfRange(0, minOf(bytes.size, 256)).decodeToString().trimStart('﻿', ' ', '\n', '\r', '\t')
    return head.startsWith("<svg") || (head.startsWith("<?xml") && head.contains("<svg"))
}

private val HSL = Regex("hsl\\(\\s*([0-9.]+)[\\s,]+([0-9.]+)%[\\s,]+([0-9.]+)%\\s*\\)")





internal fun svgWithHexColors(bytes: ByteArray): ByteArray {
    val text = bytes.decodeToString()
    if (!text.contains("hsl(")) return bytes
    return HSL.replace(text) { m ->
        com.gugugaga.ds.theme.ColorMath.hslToHex(m.groupValues[1].toDouble(), m.groupValues[2].toDouble() / 100, m.groupValues[3].toDouble() / 100)
    }.encodeToByteArray()
}






internal expect fun rasterizeSvg(bytes: ByteArray, maxSide: Int = 1280): ImageBitmap?


internal fun decodeImage(bytes: ByteArray): ImageBitmap? = try {
    if (bytes.isEmpty()) null else if (looksLikeSvg(bytes)) rasterizeSvg(bytes) else bytes.decodeToImageBitmap()
} catch (e: CancellationException) {
    throw e
} catch (_: Throwable) {
    null
}










object RemoteImages {

    @Volatile
    var fetcher: ImageFetcher = KtorImageFetcher()





    @Volatile
    var disk: com.gugugaga.app.data.ImageDiskCache? = null







    @Volatile
    internal var decodeDispatcher: kotlinx.coroutines.CoroutineDispatcher = Dispatchers.Default.limitedParallelism(8)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)








    private val gate = Semaphore(8)


    private val decodeIo: kotlinx.coroutines.CoroutineDispatcher get() = decodeDispatcher



    private val lock = SynchronizedObject()


    private val cache = LinkedHashMap<String, ImageBitmap>(64)
    private var cachedBytes = 0L
    private val pending = HashMap<String, Pending>()
    var budgetBytes: Long = 96L * 1024 * 1024

    private class Pending(val job: Deferred<ImageBitmap?>) {
        var waiters = 0
    }

    fun peek(url: String): ImageBitmap? = synchronized(lock) { cache.remove(url)?.also { cache[url] = it } }

    fun clear() {
        synchronized(lock) {
            cache.clear()
            cachedBytes = 0
        }
    }

    val cachedCount: Int get() = synchronized(lock) { cache.size }

    private fun remember(url: String, image: ImageBitmap) = synchronized(lock) {
        cache.remove(url)?.let { cachedBytes -= it.width.toLong() * it.height * 4 }
        cache[url] = image
        cachedBytes += image.width.toLong() * image.height * 4
        val it = cache.entries.iterator()
        while (cachedBytes > budgetBytes && it.hasNext()) {
            val e = it.next()
            if (e.key == url) continue
            cachedBytes -= e.value.width.toLong() * e.value.height * 4
            it.remove()
        }
    }

    suspend fun load(url: String): ImageBitmap? {
        peek(url)?.let { return it }


        val d = disk
        if (d != null) {
            val onDisk = withContext(decodeIo) {
                try {
                    d.get(url)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Throwable) {
                    null
                }
            }
            if (onDisk != null) {
                val img = withContext(decodeIo) { decodeImage(onDisk) }
                if (img != null) {
                    remember(url, img)
                    return img
                }
                d.remove(url)
            }
        }

        val p = synchronized(lock) { pending.getOrPut(url) {
            Pending(scope.async {


                val bytes = try {
                    gate.withPermit { fetcher.fetch(url) }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Throwable) {
                    null
                } ?: return@async null
                val image = withContext(decodeIo) { decodeImage(bytes) } ?: return@async null
                withContext(NonCancellable) {
                    try {
                        disk?.put(url, bytes)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Throwable) {

                    }
                }
                image
            })
        }.also { it.waiters++ } }
        try {
            val image = p.job.await()
            if (image != null) remember(url, image)
            return image
        } finally {
            val last = synchronized(lock) {
                p.waiters--
                (p.waiters == 0).also { if (it && pending[url] === p) pending.remove(url) }
            }
            if (last && p.job.isActive) p.job.cancel()
        }
    }





    suspend fun loadFirst(urls: List<String>): ImageBitmap? {
        for (u in urls) load(u)?.let { return it }
        return null
    }
}












@Composable
fun rememberRemoteImage(url: String?, enabled: Boolean = true): ImageBitmap? {
    var image by remember(url) { mutableStateOf(if (url == null) null else RemoteImages.peek(url)) }
    LaunchedEffect(url, enabled) {
        if (enabled && url != null && image == null) image = RemoteImages.load(url)
    }
    return image
}





@Composable
fun rememberRemoteImage(urls: List<String>, enabled: Boolean = true): ImageBitmap? {
    var image by remember(urls) { mutableStateOf(urls.firstOrNull()?.let { RemoteImages.peek(it) }) }
    LaunchedEffect(urls, enabled) {
        if (enabled && image == null && urls.isNotEmpty()) image = RemoteImages.loadFirst(urls)
    }
    return image
}
