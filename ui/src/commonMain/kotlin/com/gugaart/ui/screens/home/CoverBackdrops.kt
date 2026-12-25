package com.gugaart.ui.screens.home

import com.gugaart.ui.data.Title
import com.gugugaga.app.media.imageIdentityKey
import com.gugugaga.core.EmbyClient
import com.gugugaga.core.ImageType
import com.gugugaga.core.ImageUrlOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlin.random.Random















const val COVER_POSTER_W = 600


const val COVER_BACKDROP_W = 1920


private const val LIST_TIMEOUT_MS = 3_000L


data class BackdropInfo(val index: Int, val tag: String?, val width: Int, val height: Int)


fun backdropTier(width: Int, height: Int): Int = when {
    width >= 3840 || height >= 2160 -> 4
    width >= 2560 || height >= 1440 -> 3
    width >= 1920 || height >= 1080 -> 2
    width >= 1280 || height >= 720 -> 1
    else -> 0
}


fun pickBackdrop(list: List<BackdropInfo>, random: Random): BackdropInfo? {
    if (list.isEmpty()) return null
    val best = list.maxOf { backdropTier(it.width, it.height) }
    return list.filter { backdropTier(it.width, it.height) == best }.random(random)
}


fun parseBackdrops(json: JsonElement): List<BackdropInfo> = parseImages(json, "Backdrop")


fun parseImages(json: JsonElement, type: String): List<BackdropInfo> = (json as? JsonArray).orEmpty().mapNotNull { e ->
    val o = e as? JsonObject ?: return@mapNotNull null
    fun str(k: String) = (o[k] as? JsonPrimitive)?.contentOrNull
    fun int(k: String) = (o[k] as? JsonPrimitive)?.intOrNull
    if (str("ImageType") != type) return@mapNotNull null
    BackdropInfo(index = int("ImageIndex") ?: 0, tag = str("ImageTag"), width = int("Width") ?: 0, height = int("Height") ?: 0)
}


object CoverBackdrops {
    private val chosen = HashMap<String, String>()
    private val posters = HashMap<String, String>()


    suspend fun apply(client: EmbyClient, covers: List<Title>, fresh: Boolean, random: Random = Random.Default): List<Title> {
        if (fresh) {
            val picks = coroutineScope { covers.map { t -> async { coverKey(t) to pickFor(client, t, random) } }.awaitAll() }
            chosen.clear()
            posters.clear()
            for ((key, pick) in picks) {
                pick.first?.let { chosen[key] = it }
                pick.second?.let { posters[key] = it }
            }
        }
        return covers.map { t ->
            val key = coverKey(t)
            val backdrop = chosen[key]
            val poster = posters[key]
            if (backdrop == null && poster == null) t else t.copy(art = t.art.copy(backdrop = backdrop ?: t.art.backdrop, poster = poster ?: t.art.poster))
        }
    }


    private suspend fun pickFor(client: EmbyClient, t: Title, random: Random): Pair<String?, String?> {
        val id = t.seriesId ?: t.id
        return try {
            val json = withTimeoutOrNull(LIST_TIMEOUT_MS) { client.getJson("/Items/$id/Images") } ?: return null to null
            val backdrop = parseImages(json, "Backdrop").takeIf { it.size >= 2 }?.let { pickBackdrop(it, random) }
                ?.let { p ->
                    val built = client.imageUrl(id, ImageType.Backdrop, ImageUrlOptions(tag = p.tag, index = p.index, maxWidth = COVER_BACKDROP_W))


                    val existing = t.art.backdrop
                    if (existing != null && imageIdentityKey(existing) == imageIdentityKey(built)) existing else built
                }
            val poster = parseImages(json, "Primary").takeIf { it.size >= 2 }?.let { pickBackdrop(it, random) }
                ?.let { p -> client.imageUrl(id, ImageType.Primary, ImageUrlOptions(tag = p.tag, index = p.index, maxWidth = COVER_POSTER_W)) }
            backdrop to poster
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null to null
        }
    }


    fun reset() {
        chosen.clear()
        posters.clear()
    }
}
