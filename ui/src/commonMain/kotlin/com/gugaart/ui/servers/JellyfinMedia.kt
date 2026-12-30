package com.gugaart.ui.servers

import com.gugugaga.app.player.OnlineMarkersSource
import com.gugugaga.core.BaseItemDto
import com.gugugaga.core.ChapterInfo
import com.gugugaga.core.EmbyClient
import com.gugugaga.core.EmbyException
import com.gugugaga.core.MarkerType
import com.gugugaga.core.OnlineMarkerQuery
import com.gugugaga.core.OnlineSegments
import com.gugugaga.core.RequestOptions
import com.gugugaga.core.RetryMode
import com.gugugaga.core.seg
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import kotlin.time.TimeSource







private fun JsonObject.text(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull
private fun JsonObject.int(key: String): Int? = (this[key] as? JsonPrimitive)?.intOrNull
private fun JsonObject.ticks(key: String): Long? = (this[key] as? JsonPrimitive)?.longOrNull



private const val RANGE_TYPE = "VideoRangeType"
private const val EMBY_TYPE = "ExtendedVideoType"
private const val EMBY_SUB_TYPE = "ExtendedVideoSubType"


private val ITEM_LISTS = setOf("Resume", "Latest", "Counts", "Root", "Filters", "Filters2", "Suggestions")


internal fun answersOneItem(path: String): Boolean {
    val segs = path.trim('/').split('/').let { if (it.first() == "Users") it.drop(2) else it }
    if (segs.firstOrNull() != "Items") return false
    return (segs.size == 2 && segs[1] !in ITEM_LISTS) || (segs.size == 3 && segs[2] == "PlaybackInfo")
}






internal fun embyVideoType(rangeType: String?, profile: Int?, compatibility: Int?): Pair<String, String?>? = when (rangeType?.uppercase()) {
    "HDR10" -> "Hdr10" to null
    "HDR10PLUS" -> "Hdr10Plus" to null
    "HLG" -> "HyperLogGamma" to null
    "DOVI", "DOVIWITHHDR10", "DOVIWITHHLG", "DOVIWITHSDR", "DOVIWITHEL", "DOVIWITHHDR10PLUS", "DOVIWITHELHDR10PLUS" ->
        "DolbyVision" to profile?.let { "DoviProfile$it${compatibility ?: 0}" }
    else -> null
}


private const val BLUR_HASHES = "ImageBlurHashes"


internal fun looksLikeJellyfin(text: String): Boolean = "\"$BLUR_HASHES\"" in text || "\"$RANGE_TYPE\"" in text


internal fun withEmbyVideoTypes(json: String): String? {
    if ("\"$RANGE_TYPE\"" !in json) return null
    val root = try {
        Json.parseToJsonElement(json) as? JsonObject
    } catch (_: Exception) {
        null
    } ?: return null
    val out = withStreamTypes(root)
    return if (out === root) null else out.toString()
}

private fun withStreamTypes(o: JsonObject): JsonObject {
    val streams = (o["MediaStreams"] as? JsonArray)?.changed(::withEmbyType)
    val sources = (o["MediaSources"] as? JsonArray)?.changed(::withStreamTypes)
    if (streams == null && sources == null) return o
    return JsonObject(o + listOfNotNull(streams?.let { "MediaStreams" to it }, sources?.let { "MediaSources" to it }))
}

private fun withEmbyType(stream: JsonObject): JsonObject {
    if (stream.text("Type") != "Video" || stream.text(EMBY_TYPE) != null) return stream
    val (type, sub) = embyVideoType(stream.text(RANGE_TYPE), stream.int("DvProfile"), stream.int("DvBlSignalCompatibilityId")) ?: return stream
    return JsonObject(stream + listOfNotNull(EMBY_TYPE to JsonPrimitive(type), sub?.let { EMBY_SUB_TYPE to JsonPrimitive(it) }))
}


private fun JsonArray.changed(to: (JsonObject) -> JsonObject): JsonArray? {
    val next: List<JsonElement> = map { if (it is JsonObject) to(it) else it }
    return if (indices.all { next[it] === this[it] }) null else JsonArray(next)
}



private const val SEGMENTS = "/MediaSegments"


internal const val SEGMENTS_WAIT_MS = 800L


internal const val SEGMENTS_WITHIN_MS = 3_500L

private const val TICKS_PER_SECOND = 10_000_000L


private const val AFTER_CREDITS_TICKS = 30 * TICKS_PER_SECOND


internal data class JellyfinSegment(val type: String, val start: Long, val end: Long)


internal fun parseSegments(json: String): List<JellyfinSegment> {
    val items = try {
        (Json.parseToJsonElement(json) as? JsonObject)?.get("Items") as? JsonArray
    } catch (_: Exception) {
        null
    } ?: return emptyList()
    return items.mapNotNull { e ->
        val o = e as? JsonObject ?: return@mapNotNull null
        val start = o.ticks("StartTicks") ?: return@mapNotNull null
        val end = o.ticks("EndTicks") ?: return@mapNotNull null
        JellyfinSegment(o.text("Type") ?: return@mapNotNull null, start, end).takeIf { start >= 0 && end > start }
    }
}





internal fun segmentMarkers(segments: List<JellyfinSegment>, runtime: Long?): List<ChapterInfo> {
    val length = runtime?.takeIf { it > 0 }
    val known = segments.filter { length == null || it.start < length }.sortedBy { it.start }
    fun mark(type: String, at: Long) = ChapterInfo(startPositionTicks = at, markerType = type)


    fun filmAfter(from: JellyfinSegment, length: Long): Long {
        var at = from.end
        var left = 0L
        for (s in known) if (s.end > at && s.start >= from.start && (s.type == "Outro" || s.type == "Preview")) {
            left += (s.start - at).coerceAtLeast(0)
            at = s.end
        }
        return left + (length - at).coerceAtLeast(0)
    }
    val intro = known.firstOrNull { it.type == "Intro" }
    val credits = known.firstOrNull { it.type == "Outro" && (length == null || filmAfter(it, length) <= AFTER_CREDITS_TICKS) }
    return listOfNotNull(intro?.let { mark(MarkerType.IntroStart, it.start) }, intro?.let { mark(MarkerType.IntroEnd, it.end) }, credits?.let { mark(MarkerType.CreditsStart, it.start) })
}


internal fun withSegments(item: BaseItemDto, segments: List<JellyfinSegment>): BaseItemDto {
    val own = item.chapters.mapNotNullTo(HashSet()) { it.markerType }
    val intro = MarkerType.IntroStart in own || MarkerType.IntroEnd in own
    val add = segmentMarkers(segments, item.runTimeTicks).filter { if (it.markerType == MarkerType.CreditsStart) MarkerType.CreditsStart !in own else !intro }
    return if (add.isEmpty()) item else item.copy(chapters = item.chapters + add)
}


private class Segments(val list: List<JellyfinSegment>, val absent: Boolean = false)





internal suspend fun EmbyClient.itemWithSegments(
    itemId: String,
    waitMs: Long = SEGMENTS_WAIT_MS,
    withinMs: Long = SEGMENTS_WITHIN_MS,
    load: suspend () -> BaseItemDto,
): BaseItemDto {
    val server = transport as? JellyfinTransport ?: return load()
    if (!isJellyfin) {
        val item = load()

        return if (isJellyfin) itemWithSegments(itemId, waitMs, withinMs) { item } else item
    }
    if (server.lacks(apiBase, SEGMENTS)) return load()
    return coroutineScope {
        val started = TimeSource.Monotonic.markNow()
        val asked = async { askSegments(itemId) }
        val item = load()
        val left = minOf(waitMs, withinMs - started.elapsedNow().inWholeMilliseconds)
        val got = when {

            item.type == "Series" -> null
            asked.isCompleted -> asked.await()
            left <= 0 -> null
            else -> withTimeoutOrNull(left) { asked.await() }
        }
        asked.cancel()
        if (got?.absent == true) server.notFound(apiBase, SEGMENTS)
        if (got == null || got.list.isEmpty()) return@coroutineScope item
        if (filmAfterCredits(got.list, item.runTimeTicks)) server.keepFilmAfterCredits(apiBase, itemId)
        withSegments(item, got.list)
    }
}


internal fun filmAfterCredits(segments: List<JellyfinSegment>, runtime: Long?): Boolean =
    segments.any { it.type == "Outro" } && segmentMarkers(segments, runtime).none { it.markerType == MarkerType.CreditsStart }





internal fun onlineMarkers(
    itemId: () -> String?,
    client: () -> EmbyClient?,
    fetch: suspend (OnlineMarkerQuery, Long) -> OnlineSegments = OnlineMarkersSource::fetch,
): suspend (OnlineMarkerQuery, Long) -> OnlineSegments = { query, runtime ->
    val id = itemId()
    val from = client()
    val got = fetch(query, runtime)
    val lost = id != null && from != null && (from.transport as? JellyfinTransport)?.hasFilmAfterCredits(from.apiBase, id) == true
    if (lost) got.copy(credits = null) else got
}


private suspend fun EmbyClient.askSegments(itemId: String): Segments? = try {
    val res = EmbyClient(transport, address, identity, session).http.request("GET", "$SEGMENTS/${seg(itemId)}", RequestOptions(retry = RetryMode.Never))
    Segments(withContext(Dispatchers.Default) { parseSegments(res.text) })
} catch (e: CancellationException) {
    throw e
} catch (e: EmbyException) {
    if (e.status == 404 || e.status == 405) Segments(emptyList(), absent = true) else null
} catch (_: Exception) {
    null
}
