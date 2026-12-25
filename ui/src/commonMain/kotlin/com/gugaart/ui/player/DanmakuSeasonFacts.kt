package com.gugaart.ui.player

import com.gugugaga.core.BaseItemDto
import com.gugugaga.core.DanmakuMatchInput
import com.gugugaga.core.EmbyClient
import com.gugugaga.core.ItemsRequestOptions
import com.gugugaga.core.getReleaseYear







data class SeasonFacts(
    val year: Int? = null,
    val episodes: Int? = null,
    val lastSeason: Int? = null,
    val name: String? = null,
)





fun seasonFactsOf(seasons: List<BaseItemDto>, season: Int, episodeYear: Int?): SeasonFacts {
    val mine = seasons.firstOrNull { it.indexNumber == season }
    return SeasonFacts(

        year = mine?.let { getReleaseYear(it) } ?: episodeYear,
        episodes = mine?.childCount,
        lastSeason = seasons.mapNotNull { it.indexNumber }.filter { it > 0 }.maxOrNull(),
        name = mine?.name?.trim()?.takeIf { it.isNotEmpty() },
    )
}









object DanmakuSeasonFacts {
    private val cache = HashMap<String, List<BaseItemDto>?>()

    suspend fun of(client: EmbyClient, input: DanmakuMatchInput): SeasonFacts? = of(client.address.baseUrl, input, fetcher(client))


    suspend fun seasons(client: EmbyClient, seriesId: String): List<BaseItemDto>? = list(client.address.baseUrl, seriesId, fetcher(client))

    private fun fetcher(client: EmbyClient): suspend (String) -> List<BaseItemDto> = {
        client.getSeasons(
            it,
            o = ItemsRequestOptions(fields = listOf("PremiereDate", "ChildCount", "IndexNumber"), enableImages = false, enableUserData = false),
        ).items
    }


    internal suspend fun of(server: String, input: DanmakuMatchInput, fetch: suspend (String) -> List<BaseItemDto>): SeasonFacts? {
        val seriesId = input.seriesId ?: return null
        val season = input.seasonNumber ?: return null
        return list(server, seriesId, fetch)?.let { seasonFactsOf(it, season, input.year) }
    }

    private suspend fun list(server: String, seriesId: String, fetch: suspend (String) -> List<BaseItemDto>): List<BaseItemDto>? {
        val key = "$server|$seriesId"
        return if (cache.containsKey(key)) {
            cache[key]
        } else {

            val got = try {
                fetch(seriesId)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
            got.also { cache[key] = it }
        }
    }


    fun reset() {
        cache.clear()
    }
}
