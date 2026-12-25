package com.gugugaga.app.data

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import com.gugugaga.app.model.TMDB_IMAGE_BASE
import com.gugugaga.app.model.TmdbTarget
import com.gugugaga.app.model.tmdbTarget
import com.gugugaga.app.platform.BlobCache
import com.gugugaga.app.platform.LocalStore
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.core.BaseItemDto
import com.gugugaga.core.currentTimeMillis
import com.gugugaga.danmaku.match.TmdbLogo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
















const val TMDB_LOGO_SIZE = "w300"


fun tmdbLogoUrl(filePath: String): String = TMDB_IMAGE_BASE + TMDB_LOGO_SIZE + filePath





private fun indexKey(kind: String, id: Int) = "gugu.tmdbLogo.v1.$kind:$id"


const val NEGATIVE_TTL_MS: Long = 7L * 24 * 3600 * 1000


private fun blobKey(kind: String, id: Int, url: String) = "tmdb-logo:$kind:$id:$url"


internal class LogoIndex(val url: String, val at: Long)








class TmdbLogoCache(
    private val local: LocalStore,
    private val blobs: BlobCache?,
    private val remote: suspend (kind: String, id: Int) -> List<TmdbLogo>?,
    private val fetch: suspend (String) -> ByteArray?,
    private val now: () -> Long = { currentTimeMillis() },
) {
    private val lock = Mutex()

    private val memo = HashMap<String, ImageBitmap?>()
    private val known = HashSet<String>()

    private fun key(kind: String, id: Int) = "$kind:$id"


    private fun stored(kind: String, id: Int): LogoIndex? {
        val raw = local.get(indexKey(kind, id)) ?: return null
        val obj = try {
            Json.parseToJsonElement(raw) as? JsonObject
        } catch (_: Exception) {
            null
        }
        if (obj == null) {
            local.remove(indexKey(kind, id))
            return null
        }
        if (obj["b64"] != null) {

            local.remove(indexKey(kind, id))
            return null
        }
        val url = (obj["url"] as? JsonPrimitive)?.takeIf { it.isString }?.content.orEmpty()
        val at = (obj["at"] as? JsonPrimitive)?.takeIf { !it.isString }?.content?.toLongOrNull() ?: 0L
        return LogoIndex(url, at)
    }

    private fun store(kind: String, id: Int, url: String) {
        val json = buildJsonObject {
            put("v", 2)
            put("url", url)
            put("at", now())
        }
        local.set(indexKey(kind, id), json.toString())
    }


    suspend fun get(kind: String, id: Int): ImageBitmap? {
        val k = key(kind, id)
        lock.withLock { if (k in known) return memo[k] }
        val index = stored(kind, id)
        if (index != null) {
            if (index.url.isNotEmpty()) {
                val bytes = blobs?.get(blobKey(kind, id, index.url))
                val decoded = bytes?.let { decodeOffThread(it) }
                if (decoded != null) {
                    lock.withLock { memo[k] = decoded; known += k }
                    return decoded
                }

            } else if (now() - index.at < NEGATIVE_TTL_MS) {
                lock.withLock { memo[k] = null; known += k }
                return null
            }
        }
        val fetched = try {
            remote(kind, id)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            null
        } ?: return null
        val pick = com.gugugaga.danmaku.match.pickTmdbLogo(fetched)
        if (pick == null) {

            runCatching { store(kind, id, "") }
            lock.withLock { memo[k] = null; known += k }
            return null
        }
        val url = tmdbLogoUrl(pick.filePath)
        val bytes = try {
            fetch(url)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            null
        } ?: return null
        val bitmap = decodeOffThread(bytes) ?: return null
        val pictureCache = blobs
        if (pictureCache != null) {
            runCatching { pictureCache.put(blobKey(kind, id, url), bytes) }
            runCatching { store(kind, id, url) }
        }
        lock.withLock { memo[k] = bitmap; known += k }
        return bitmap
    }


    private suspend fun decodeOffThread(bytes: ByteArray): ImageBitmap? = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
        try {
            decodeImage(bytes)
        } catch (_: Throwable) {
            null
        }
    }
}







class TmdbTargetResolver(

    private val client: () -> com.gugugaga.core.EmbyClient?,
) {
    private val lock = Mutex()
    private val series = HashMap<String, TmdbTarget?>()


    internal var override: (suspend (BaseItemDto) -> TmdbTarget?)? = null

    suspend fun target(item: BaseItemDto): TmdbTarget? {
        override?.let { return it(item) }
        tmdbTarget(item)?.let { return it }
        if (item.type != "Episode" && item.type != "Season") return null
        val seriesId = item.seriesId?.takeIf { it.isNotBlank() } ?: return null
        return seriesTarget(seriesId)
    }

    private suspend fun seriesTarget(seriesId: String): TmdbTarget? {
        lock.withLock { if (series.containsKey(seriesId)) return series[seriesId] }
        val c = client() ?: return null
        val hit = try {
            tmdbTarget(c.getItem(seriesId))
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            return null
        }
        lock.withLock { series[seriesId] = hit }
        return hit
    }
}





@Composable
fun rememberTmdbLogo(item: BaseItemDto?): ImageBitmap? {
    val g = LocalGraph.current
    var target by remember(item?.id, item?.type, item?.providerIds, item?.seriesId) { mutableStateOf<TmdbTarget?>(null) }
    var logo by remember(item?.id) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(item?.id) {
        val it = item ?: return@LaunchedEffect
        target = g.tmdbTargets.target(it)
    }
    val kind = target?.kind
    val id = target?.id
    LaunchedEffect(kind, id) {
        if (kind != null && id != null) logo = g.logos.get(kind, id)
    }
    return logo
}