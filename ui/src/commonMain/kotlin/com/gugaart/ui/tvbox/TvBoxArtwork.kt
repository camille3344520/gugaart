package com.gugaart.ui.tvbox

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.gugaart.ui.data.Art
import com.gugugaga.app.AppGraph
import com.gugugaga.app.model.TMDB_IMAGE_BASE
import com.gugugaga.app.settings.SecretsStore
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.core.Transport
import com.gugugaga.core.TransportRequest
import com.gugugaga.core.TransportResponse
import com.gugugaga.danmaku.match.mapTmdbImages
import com.gugugaga.danmaku.match.pickTmdbBackdrops
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull









@Immutable
data class TvBoxArtwork(val wide: String? = null, val poster: String? = null, val logo: String? = null, val chinese: Boolean = true)

private fun JsonObject.text(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotEmpty() }
private fun JsonObject.number(key: String): Double = (this[key] as? JsonPrimitive)?.doubleOrNull ?: 0.0


private fun best(list: JsonArray?): JsonObject? {
    fun rank(o: JsonObject) = when (o.text("iso_639_1")?.lowercase()) {
        "zh" -> if (o.text("iso_3166_1").let { it == null || it == "CN" || it == "SG" }) 0 else 1
        "en" -> 2
        null -> 3
        else -> 9
    }
    return list.orEmpty().mapNotNull { it as? JsonObject }.filter { it.text("file_path") != null && rank(it) < 9 }
        .sortedWith(compareBy<JsonObject> { rank(it) }.thenByDescending { it.number("vote_average") }.thenByDescending { it.number("width") })
        .firstOrNull()
}


internal fun tvboxArtworkOf(json: JsonObject): TvBoxArtwork {
    val logo = best(json["logos"] as? JsonArray)
    return TvBoxArtwork(
        wide = pickTmdbBackdrops(mapTmdbImages(json), max = 1).firstOrNull()?.let { TMDB_IMAGE_BASE + "w1280" + it.filePath },
        poster = best(json["posters"] as? JsonArray)?.text("file_path")?.let { TMDB_IMAGE_BASE + "w500" + it },
        logo = logo?.text("file_path")?.let { TMDB_IMAGE_BASE + "w500" + if (it.endsWith(".svg")) it.dropLast(4) + ".png" else it },
        chinese = logo == null || logo.text("iso_639_1")?.lowercase() == "zh",
    )
}


private class Overheard(private val to: Transport) : Transport {
    var text: String? = null
    override suspend fun execute(req: TransportRequest): TransportResponse = to.execute(req).also { if (it.status in 200..299) text = it.text }
}


object TvBoxArtworks {
    private val lock = Mutex()
    private val known = HashMap<String, TvBoxArtwork>()
    private val busy = HashMap<String, Deferred<TvBoxArtwork?>>()


    internal var answerForTest: ((kind: String, id: Int) -> TvBoxArtwork?)? = null

    internal fun resetForTest() {
        answerForTest = null
        known.clear()
        busy.clear()
    }


    fun peek(kind: String, id: Int): TvBoxArtwork? = known["$kind/$id"]


    suspend fun resolve(g: AppGraph, kind: String, id: Int): TvBoxArtwork? {
        val key = "$kind/$id"
        val job = lock.withLock {
            known[key]?.let { return it }
            busy.getOrPut(key) { g.scope.async { ask(g, kind, id) } }
        }
        val got = job.await()
        lock.withLock {
            if (busy[key] === job) busy.remove(key)
            if (got != null) {
                if (known.size > 400) known.clear()
                known[key] = got
            }
        }
        return got
    }

    private suspend fun ask(g: AppGraph, kind: String, id: Int): TvBoxArtwork? {
        answerForTest?.let { return it(kind, id) }
        return try {
            val token = SecretsStore(g.deps.secure, g.deps.debug.defaultSecrets).load().tmdbToken?.takeIf { it.isNotEmpty() } ?: return null
            val heard = Overheard(tvboxTmdbTransport)
            tvboxTmdbClient(token, heard).images(kind, id)
            (Json.parseToJsonElement(heard.text ?: return null) as? JsonObject)?.let(::tvboxArtworkOf)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }
}


@Composable
internal fun rememberTvBoxArtwork(id: TvBoxIdentity?): TvBoxArtwork? {
    if (id == null) return null
    val g = LocalGraph.current
    var art by remember(id.kind, id.tmdbId) { mutableStateOf(TvBoxArtworks.peek(id.kind, id.tmdbId)) }
    LaunchedEffect(id.kind, id.tmdbId) {
        for (again in AGAIN_MS) {
            art = TvBoxArtworks.resolve(g, id.kind, id.tmdbId)
            if (art != null) break
            delay(again)
        }
    }
    return art
}

private val AGAIN_MS = longArrayOf(4_000, 15_000, 0)


@Composable
internal fun rememberTvBoxPlayerArt(itemId: String, art: Art): Art {
    val ref = remember(itemId) { TvBoxRef.parse(itemId) } ?: return art
    val logo = rememberTvBoxArtwork(TvBoxIdentities.lookOf(ref))?.logo
    return remember(art, logo) { if (art.logo != null || logo == null) art else art.copy(logo = logo) }
}
