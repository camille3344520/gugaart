package com.gugaart.ui.data

import com.gugaart.ui.player.AvCaps
import com.gugaart.ui.player.DeviceAv
import com.gugaart.ui.player.doviDualLayer
import com.gugaart.ui.player.doviFallback
import com.gugaart.ui.player.hdrKind
import com.gugaart.ui.screens.detail.specLine
import com.gugugaga.app.platform.LocalStore
import com.gugugaga.core.BaseItemDto
import com.gugugaga.core.MediaSourceInfo
import com.gugugaga.core.defaultVideoStream
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put







data class ScreenSpec(val widthPx: Int, val heightPx: Int)

private fun providerValue(ids: Map<String, String?>, key: String): String? =
    ids.entries.firstOrNull { it.key.equals(key, ignoreCase = true) }?.value?.trim()?.takeIf { it.isNotEmpty() }


fun providerKeyOf(ids: Map<String, String?>): String? =
    providerValue(ids, "tmdb")?.let { "tmdb.$it" } ?: providerValue(ids, "imdb")?.let { "imdb.$it" }


fun sharesProviderId(a: Map<String, String?>, b: Map<String, String?>): Boolean {
    for (k in listOf("tmdb", "imdb")) {
        val x = providerValue(a, k)?.lowercase() ?: continue
        if (x == providerValue(b, k)?.lowercase()) return true
    }
    return false
}


fun isDuplicateItem(item: BaseItemDto, other: BaseItemDto): Boolean =
    item.id != other.id && item.type != null && item.type == other.type && sharesProviderId(item.providerIds, other.providerIds)


fun versionSignature(source: MediaSourceInfo): String {
    val res = specLine(source)?.substringBefore(" · ") ?: "?"
    return "$res|${hdrKind(defaultVideoStream(source.mediaStreams)) ?: "SDR"}"
}


data class VersionPick(val serverId: String, val itemId: String, val sourceId: String, val signature: String)





class VersionPickStore(private val local: LocalStore) {
    companion object {
        const val KEY = "gugaart.versionPick.v1"
    }

    private fun read(): JsonObject = try {
        local.get(KEY)?.let { Json.parseToJsonElement(it) as? JsonObject } ?: JsonObject(emptyMap())
    } catch (_: Exception) {
        JsonObject(emptyMap())
    }

    private fun str(o: JsonObject, k: String): String? = (o[k] as? JsonPrimitive)?.takeIf { it.isString }?.content?.takeIf { it.isNotEmpty() }

    fun pickFor(providerIds: Map<String, String?>): VersionPick? {
        val key = providerKeyOf(providerIds) ?: return null
        val o = read()[key] as? JsonObject ?: return null
        return VersionPick(
            serverId = str(o, "serverId") ?: return null,
            itemId = str(o, "itemId") ?: return null,
            sourceId = str(o, "sourceId") ?: return null,
            signature = str(o, "signature") ?: return null,
        )
    }

    fun remember(providerIds: Map<String, String?>, source: PlaySource) {
        val key = providerKeyOf(providerIds) ?: return
        val map = read().toMutableMap()
        map[key] = buildJsonObject {
            put("serverId", source.serverId)
            put("itemId", source.itemId)
            put("sourceId", source.mediaSource.id)
            put("signature", versionSignature(source.mediaSource))
        }
        local.set(KEY, JsonObject(map).toString())
    }
}


fun pickMatchLevel(pick: VersionPick, source: PlaySource): Int = when {
    pick.serverId == source.serverId && pick.itemId == source.itemId && pick.sourceId == source.mediaSource.id -> 3
    pick.itemId == source.itemId && pick.sourceId == source.mediaSource.id -> 2
    pick.signature == versionSignature(source.mediaSource) -> 1
    else -> 0
}






fun effectiveHdrRank(source: MediaSourceInfo, caps: AvCaps?): Int {
    val video = defaultVideoStream(source.mediaStreams)
    val kind = hdrKind(video)
    if (caps == null) return when (kind) {
        "Dolby Vision" -> 4
        "HDR10+" -> 3
        "HDR10", "HDR" -> 2
        "HLG" -> 1
        else -> 0
    }
    return when (kind) {
        "Dolby Vision" -> when {
            caps.dolbyVision && (caps.dolbyVisionDualLayer || !doviDualLayer(video)) -> 4
            doviFallback(video) == "HDR10" && caps.hdr10 -> 2
            doviFallback(video) == "HLG" && caps.hlg -> 1
            else -> 0
        }
        "HDR10+" -> if (caps.hdr10Plus) 3 else if (caps.hdr10) 2 else 0
        "HDR10", "HDR" -> if (caps.hdr10) 2 else 0
        "HLG" -> if (caps.hlg) 1 else 0
        else -> 0
    }
}

private fun playableRank(p: Playable): Int = when (p) {
    Playable.Direct -> 2
    Playable.Unknown -> 1
    Playable.Transcode -> 0
}


private fun resFits(source: PlaySource, screen: ScreenSpec?): Int {
    val v = defaultVideoStream(source.mediaSource.mediaStreams) ?: return 1
    if (screen == null) return 1
    val w = v.width ?: return 1
    val h = v.height ?: return 1
    return if (w <= screen.widthPx && h <= screen.heightPx) 1 else 0
}


private fun resScore(source: PlaySource, screen: ScreenSpec?): Long {
    val v = defaultVideoStream(source.mediaSource.mediaStreams) ?: return 0
    val pixels = (v.width ?: 0).toLong() * (v.height ?: 0)
    return if (screen != null && resFits(source, screen) == 0) -pixels else pixels
}


private fun bitrateFits(source: PlaySource, maxBitrateBps: Long?): Int {
    if (maxBitrateBps == null || maxBitrateBps <= 0) return 1
    val b = source.mediaSource.bitrate ?: return 1
    return if (b <= maxBitrateBps) 1 else 0
}


private fun tieBreak(list: List<PlaySource>, currentServerId: String?): PlaySource? =
    list.maxWithOrNull(
        compareBy<PlaySource> { if (it.serverId == currentServerId) 1 else 0 }
            .thenBy { -(it.latencyMs ?: Int.MAX_VALUE) },
    )











fun defaultSource(
    sources: List<PlaySource>,
    pick: VersionPick? = null,
    caps: AvCaps? = DeviceAv.caps,
    screen: ScreenSpec? = null,
    maxBitrateBps: Long? = null,
    currentServerId: String? = null,
): PlaySource? {
    if (sources.isEmpty()) return null
    if (pick != null) {
        val matched = sources.map { it to pickMatchLevel(pick, it) }.filter { it.second > 0 }
        if (matched.isNotEmpty()) {
            val top = matched.maxOf { it.second }
            return tieBreak(matched.filter { it.second == top }.map { it.first }, currentServerId)
        }
    }
    val pool = sources.filter { it.kind != SourceKind.OtherServer }.ifEmpty { sources }
    val cmp = compareBy<PlaySource> { playableRank(it.playable) }
        .thenBy { effectiveHdrRank(it.mediaSource, caps) }
        .thenBy { resFits(it, screen) }
        .thenBy { resScore(it, screen) }
        .thenBy { bitrateFits(it, maxBitrateBps) }
        .thenBy { if (it.serverId == currentServerId) 1 else 0 }
        .thenBy { -(it.latencyMs ?: Int.MAX_VALUE) }
    return pool.maxWithOrNull(cmp)
}