package com.gugaart.ui.data

import com.gugugaga.core.BaseItemDto
import com.gugugaga.core.EmbyClient
import com.gugugaga.core.EmbyJson
import com.gugugaga.core.MediaSourceInfo
import com.gugugaga.core.PlaybackInfoResponse
import com.gugugaga.core.PlaybackMode
import com.gugugaga.core.PlaybackPrefs
import com.gugugaga.core.QueryResult
import kotlinx.coroutines.CancellationException















fun estimatePlayable(client: EmbyClient, itemId: String, ms: MediaSourceInfo, prefs: PlaybackPrefs?): Playable {
    val p = prefs ?: return Playable.Unknown
    return try {
        val r = client.resolvePlayback(
            PlaybackInfoResponse(mediaSources = listOf(ms), playSessionId = null),
            p.copy(itemId = itemId, mediaSourceId = ms.id),
        )
        if (r.mode == PlaybackMode.Transcode) Playable.Transcode else Playable.Direct
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        Playable.Unknown
    }
}

class EmbySourceRepository(
    private val client: EmbyClient,
    private val serverId: String,
    private val serverName: String,

    private val prefs: (itemId: String, mediaSourceId: String) -> PlaybackPrefs? = { _, _ -> null },

    private val latencyMs: () -> Int? = { null },
) : SourceRepository {

    override suspend fun sourcesFor(item: BaseItemDto): List<PlaySource> {
        val out = ArrayList<PlaySource>()
        val own = item.mediaSources.ifEmpty { fetchSources(item.id) }
        for (ms in own) out += toSource(item.id, ms, SourceKind.SameItem)

        if (item.type == "Movie") {
            val q = providerQueryValue(item.providerIds)
            if (q != null) {
                for (d in client.publicMembers(item.id, queryByProvider(q))) {
                    if (!isDuplicateItem(item, d)) continue
                    val sources = d.mediaSources.ifEmpty { fetchSources(d.id) }
                    for (ms in sources) out += toSource(d.id, ms, SourceKind.Duplicate)
                }
            }
        }
        return out
    }

    private suspend fun fetchSources(itemId: String): List<MediaSourceInfo> = try {
        client.getItemShared(itemId).mediaSources
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        emptyList()
    }


    private suspend fun queryByProvider(anyProviderIdEquals: String): List<BaseItemDto> = try {
        val el = client.getJson(
            "/Users/${client.requireUserId()}/Items",
            mapOf(
                "Recursive" to true,
                "IncludeItemTypes" to "Movie",
                "AnyProviderIdEquals" to anyProviderIdEquals,
                "Fields" to "MediaSources,ProviderIds",
                "EnableImages" to false,
                "EnableUserData" to false,
                "Limit" to 20,
            ),
        )
        EmbyJson.decodeFromJsonElement(QueryResult.serializer(BaseItemDto.serializer()), el).items
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        emptyList()
    }

    private fun toSource(itemId: String, ms: MediaSourceInfo, kind: SourceKind): PlaySource =
        PlaySource(serverId, serverName, itemId, ms, kind, latencyMs(), playableOf(itemId, ms))

    private fun playableOf(itemId: String, ms: MediaSourceInfo): Playable = estimatePlayable(client, itemId, ms, prefs(itemId, ms.id))

    companion object {

        fun providerQueryValue(ids: Map<String, String?>): String? {
            val parts = ArrayList<String>(2)
            for (k in listOf("tmdb", "imdb")) {
                ids.entries.firstOrNull { it.key.equals(k, ignoreCase = true) }?.value?.trim()?.takeIf { it.isNotEmpty() }?.let { parts += "$k.$it" }
            }
            return parts.joinToString(",").takeIf { it.isNotEmpty() }
        }
    }
}