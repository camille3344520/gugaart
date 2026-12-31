package com.gugaart.ui.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import com.gugaart.ui.servers.isJellyfin
import com.gugugaga.app.data.decodeImage
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.core.appendQuery
import com.gugugaga.core.joinUrl
import com.gugugaga.core.seg
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext








class BifIndex(private val bytes: ByteArray, val intervalMs: Long, private val stamps: LongArray, private val offsets: IntArray) {
    val count: Int get() = stamps.size


    fun frameAt(ms: Double): Int {
        if (count == 0) return -1
        val t = (ms / intervalMs).toLong()
        var lo = 0
        var hi = count - 1
        while (lo < hi) {
            val mid = (lo + hi + 1) / 2
            if (stamps[mid] <= t) lo = mid else hi = mid - 1
        }
        return lo
    }


    fun frame(i: Int): ByteArray? = if (i !in 0 until count) null else bytes.copyOfRange(offsets[i], offsets[i + 1])
}

private val BIF_MAGIC = byteArrayOf(0x89.toByte(), 0x42, 0x49, 0x46, 0x0D, 0x0A, 0x1A, 0x0A)

private fun ByteArray.u32(at: Int): Long =
    (this[at].toLong() and 0xFF) or ((this[at + 1].toLong() and 0xFF) shl 8) or ((this[at + 2].toLong() and 0xFF) shl 16) or ((this[at + 3].toLong() and 0xFF) shl 24)





fun parseBif(bytes: ByteArray): BifIndex? {
    if (bytes.size < 64 || (0 until 8).any { bytes[it] != BIF_MAGIC[it] }) return null
    val declared = bytes.u32(12)
    val unit = bytes.u32(16).let { if (it == 0L) 1000L else it }
    val stamps = ArrayList<Long>()
    val offsets = ArrayList<Int>()
    var p = 64
    while (p + 8 <= bytes.size) {
        val ts = bytes.u32(p)
        val off = bytes.u32(p + 4)
        if (off > bytes.size) return null
        if (ts == 0xFFFFFFFFL) {
            offsets += off.toInt()
            break
        }
        if (offsets.isNotEmpty() && off < offsets.last()) return null
        stamps += ts
        offsets += off.toInt()
        p += 8
        if (stamps.size > 100_000) return null
    }
    if (offsets.size != stamps.size + 1 || stamps.isEmpty()) return null
    if (declared != 0L && declared != stamps.size.toLong()) return null
    return BifIndex(bytes, unit, stamps.toLongArray(), offsets.toIntArray())
}


fun bifUrl(apiBase: String, token: String?, itemId: String, mediaSourceId: String?, width: Int = BIF_WIDTH): String =
    appendQuery(joinUrl(apiBase, "/Videos/${seg(itemId)}/index.bif"), linkedMapOf("Width" to width, "MediaSourceId" to mediaSourceId, "api_key" to token))

const val BIF_WIDTH = 320





@Stable
class SeekThumbs internal constructor(private val scope: CoroutineScope, private val fetch: suspend (String) -> ByteArray?, private val decode: (ByteArray) -> ImageBitmap?) {
    private var key: String? = null
    private var index by mutableStateOf<BifIndex?>(null)
    private val decoded = LinkedHashMap<Int, ImageBitmap?>()


    val available: Boolean get() = index != null


    fun request(itemId: String, mediaSourceId: String?, url: String) {
        val k = "$itemId|$mediaSourceId|${url.substringBefore('?')}"
        if (k == key) return
        key = k
        index = null
        decoded.clear()
        val known = cache[k]
        if (known != null) {
            index = known.index
            return
        }
        scope.launch {
            val bif = withContext(Dispatchers.Default) { runCatching { fetch(url) }.getOrNull()?.let(::parseBif) }
            cache[k] = Cached(bif)
            while (cache.size > CACHE_MAX) cache.remove(cache.keys.first())
            if (key == k) index = bif
        }
    }

    private fun clear() {
        key = null
        index = null
        decoded.clear()
    }


    fun prepare(play: PlaySession, g: com.gugugaga.app.AppGraph) {
        val snap = play.controller.value
        val client = play.remote?.client ?: g.session.session.value?.client ?: return
        prepareFor(client, snap.itemId, snap.sourceId)
    }

    internal fun prepareFor(client: com.gugugaga.core.EmbyClient, itemId: String, sourceId: String?) {

        if (client.isJellyfin) return clear()
        if (itemId.isEmpty()) return
        request(itemId, sourceId, bifUrl(client.apiBase, client.accessToken, itemId, sourceId))
    }


    fun image(ms: Double): ImageBitmap? {
        val bif = index ?: return null
        val i = bif.frameAt(ms)
        if (i < 0) return null
        if (decoded.containsKey(i)) return decoded[i]
        val img = bif.frame(i)?.let { runCatching { decode(it) }.getOrNull() }
        decoded[i] = img
        while (decoded.size > DECODED_MAX) decoded.remove(decoded.keys.first())
        return img
    }

    private class Cached(val index: BifIndex?)

    companion object {

        private val cache = LinkedHashMap<String, Cached>()
        private const val CACHE_MAX = 3
        private const val DECODED_MAX = 12


        var fetchOverride: (suspend (String) -> ByteArray?)? = null

        internal fun clearCache() = cache.clear()
    }
}





internal fun seekThumbFetcher(shell: (suspend (String) -> ByteArray?)?, plain: suspend (String) -> ByteArray?): suspend (String) -> ByteArray? =
    if (shell == null) plain else { url -> shell(url) ?: plain(url) }


@Composable
fun rememberSeekThumbs(): SeekThumbs {
    val g = LocalGraph.current
    val scope = rememberCoroutineScope()
    return remember(g) {
        val fetcher = SeekThumbs.fetchOverride ?: seekThumbFetcher(g.deps.fetchImageBytes, com.gugugaga.app.data.HttpFetcher()::fetch)
        SeekThumbs(scope, fetcher) { bytes -> decodeImage(bytes) }
    }
}
