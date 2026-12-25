package com.gugugaga.app.data

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import com.gugugaga.app.platform.BlobCacheSize
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.core.platformHttpClient
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.readRawBytes
import io.ktor.http.isSuccess
import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext


expect fun decodeImage(bytes: ByteArray): ImageBitmap?













class ImageLoader(
    private val scope: CoroutineScope,
    private val maxBytes: Long = 96L shl 20,
    parallel: Int = 8,
    private val disk: ImageDiskCache? = null,
    fetcher: HttpFetcher = HttpFetcher(),
    private val fetch: suspend (String) -> ByteArray? = fetcher::fetch,
) : SynchronizedObject() {
    private class Pending(
        val url: String,
        var priority: ImagePriority,
        val ticket: PriorityGate.Ticket,
        val job: Deferred<ImageBitmap?>,
    ) {
        var waiters = 1
    }

    private val cache = LinkedHashMap<String, ImageBitmap>()
    private var bytes = 0L
    private val inflight = HashMap<String, Pending>()
    private val gate = PriorityGate(parallel)
    private val diskIo = Dispatchers.IO.limitedParallelism(4)








    fun peek(url: String): ImageBitmap? = synchronized(this) {
        val b = cache.remove(url) ?: return null
        cache[url] = b
        b
    }




    fun raise(url: String, priority: ImagePriority): Unit = synchronized(this) {
        val p = inflight[url] ?: return
        if (priority.rank < p.priority.rank) {
            p.priority = priority
            gate.raise(p.ticket, priority)
        }
    }





    private suspend fun readFromDisk(url: String): ImageBitmap? {
        if (disk == null) return null
        return withContext(diskIo) {
            try {
                val bytes = disk.get(url) ?: return@withContext null
                val bmp = decodeImage(bytes)
                if (bmp != null) {
                    remember(url, bmp)
                    bmp
                } else {
                    disk.remove(url)
                    null
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                null
            }
        }
    }





    private fun obtainPending(url: String, priority: ImagePriority): Pending? = synchronized(this) {
        if (!scope.isActive) return null
        var p = inflight[url]
        if (p != null && (p.job.isCancelled || (!p.job.isActive && p.waiters == 0))) {
            inflight.remove(url)
            p = null
        }
        if (p == null) {
            val ticket = gate.createTicket(priority)
            val job = scope.async(Dispatchers.Default) {
                gate.withTicket(ticket) {
                    fetchAndDecode(url)
                }
            }
            val created = Pending(url, priority, ticket, job)
            inflight[url] = created
            created
        } else {
            p.waiters++
            if (priority.rank < p.priority.rank) {
                p.priority = priority
                gate.raise(p.ticket, priority)
            }
            p
        }
    }

    private fun releasePending(url: String, pending: Pending): Unit = synchronized(this) {
        pending.waiters--
        if (pending.waiters > 0 || inflight[url] !== pending) return
        inflight.remove(url)
        if (pending.job.isActive) pending.job.cancel()
    }

    suspend fun load(url: String, priority: ImagePriority = ImagePriority.Visible): ImageBitmap? {
        peek(url)?.let { return it }


        val onDisk = readFromDisk(url)
        if (onDisk != null) return onDisk

        var retried = false
        while (currentCoroutineContext().isActive) {
            val pending = obtainPending(url, priority) ?: return null
            val bmp = try {
                pending.job.await()
            } catch (e: CancellationException) {
                if (currentCoroutineContext().isActive && !retried) {
                    retried = true
                    continue
                } else {
                    throw e
                }
            } finally {
                releasePending(url, pending)
            }
            if (bmp != null) remember(url, bmp)
            return bmp
        }
        return null
    }









    private suspend fun fetchAndDecode(url: String): ImageBitmap? {
        try {
            val fresh = fetch(url) ?: return null
            withContext(NonCancellable) { disk?.put(url, fresh) }
            return decodeImage(fresh)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            return null
        }
    }


    suspend fun loadFirst(urls: List<String>, priority: ImagePriority = ImagePriority.Visible): ImageBitmap? {
        for (u in urls) load(u, priority)?.let { return it }
        return null
    }

    private fun remember(url: String, bmp: ImageBitmap): Unit = synchronized(this) {
        if (cache.containsKey(url)) return
        cache[url] = bmp
        bytes += cost(bmp)
        while (bytes > maxBytes && cache.size > 1) {
            val eldest = cache.entries.first()
            bytes -= cost(eldest.value)
            cache.remove(eldest.key)
        }
    }

    private fun cost(b: ImageBitmap): Long = b.width.toLong() * b.height * 4


    fun clear(): Unit = synchronized(this) {
        cache.clear()
        bytes = 0
    }


    suspend fun diskSize(): BlobCacheSize = disk?.size() ?: BlobCacheSize(0, 0)


    suspend fun clearDisk(): BlobCacheSize {
        val freed = disk?.clear() ?: BlobCacheSize(0, 0)
        clear()
        return freed
    }

    val cachedCount: Int
        get() = synchronized(this) { cache.size }
}


class HttpFetcher(private val make: () -> HttpClient = ::platformHttpClient) {
    private val client by lazy(make)

    suspend fun fetch(url: String): ByteArray? {
        val r = client.get(url) { header("Accept", "image/*,*/*;q=0.5") }
        return if (r.status.isSuccess()) r.readRawBytes() else null
    }
}
private class ImageSlot(var token: Any? = null, var bitmap: ImageBitmap? = null)

@Composable
private fun rememberImageSlot(
    key: Any?,
    cached: ImageBitmap?,
    keepPrevious: Boolean,
    priority: ImagePriority,
    hasSource: Boolean,
    load: suspend () -> ImageBitmap?,
    raise: suspend () -> Unit,
): ImageBitmap? {
    val token = remember(key) { Any() }
    var shown by remember { mutableStateOf<Pair<Any, ImageBitmap?>>(token to cached) }
    val previous = remember { ImageSlot() }
    if (hasSource && cached == null) {
        LaunchedEffect(key) {
            shown = token to load()
        }
        LaunchedEffect(key, priority) {
            raise()
        }
    }
    val result = when {
        cached != null -> cached
        shown.first === token -> shown.second
        previous.token === token -> previous.bitmap
        keepPrevious -> previous.bitmap
        else -> null
    }
    SideEffect {
        if (cached != null) {
            previous.token = token
            previous.bitmap = cached
        } else if (shown.first === token) {
            previous.token = token
            previous.bitmap = shown.second
        }
    }
    return result
}






@Composable
fun rememberImage(url: String?, keepPrevious: Boolean = false, priority: ImagePriority = ImagePriority.Visible): ImageBitmap? {
    val loader = LocalGraph.current.images
    val cached = if (url != null) loader.peek(url) else null
    return rememberImageSlot(
        key = url,
        cached = cached,
        keepPrevious = keepPrevious,
        priority = priority,
        hasSource = url != null,
        load = { loader.load(url!!, priority) },
        raise = { loader.raise(url!!, priority) },
    )
}


@Composable
fun rememberImage(urls: List<String>, keepPrevious: Boolean = false, priority: ImagePriority = ImagePriority.Visible): ImageBitmap? {
    val loader = LocalGraph.current.images
    val cached = urls.firstOrNull()?.let { loader.peek(it) }
    return rememberImageSlot(
        key = urls,
        cached = cached,
        keepPrevious = keepPrevious,
        priority = priority,
        hasSource = urls.isNotEmpty(),
        load = { loader.loadFirst(urls, priority) },
        raise = { for (u in urls) loader.raise(u, priority) },
    )
}








@Composable
fun rememberImageWithSource(urls: List<String>, priority: ImagePriority = ImagePriority.Visible): Pair<String, ImageBitmap>? {
    val loader = LocalGraph.current.images
    var picked by remember { mutableStateOf<Pair<String, ImageBitmap>?>(null) }
    val cached = remember(urls) { urls.firstOrNull()?.let { u -> loader.peek(u)?.let { u to it } } }
    LaunchedEffect(urls) {
        if (cached != null) {
            picked = cached
            return@LaunchedEffect
        }
        for (u in urls) {
            val bmp = loader.load(u, priority) ?: continue
            picked = u to bmp
            return@LaunchedEffect
        }
    }
    LaunchedEffect(urls, priority) {
        for (u in urls) loader.raise(u, priority)
    }
    return cached ?: picked
}
