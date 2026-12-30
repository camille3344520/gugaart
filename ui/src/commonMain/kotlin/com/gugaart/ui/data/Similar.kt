package com.gugaart.ui.data

import com.gugugaga.core.BaseItemDto
import com.gugugaga.core.EmbyClient
import com.gugugaga.core.ItemsRequestOptions
import kotlinx.coroutines.CancellationException


private val SIMILAR_FIELDS = ItemsRequestOptions(fields = listOf("PrimaryImageAspectRatio", "Genres", "Overview", "ProductionYear", "CommunityRating"))


suspend fun loadSimilar(client: EmbyClient, id: String, limit: Int = 12): List<Title> = try {
    client.publicOnly(client.getSimilar(id, limit = client.roomFor(limit, limit * 3), o = SIMILAR_FIELDS).items).map { client.titleOf(it) }.filter { it.id != id }.distinctBy { it.id }.take(limit)
} catch (e: CancellationException) {
    throw e
} catch (_: Exception) {
    emptyList()
}


fun similarSource(item: BaseItemDto?): String? = when (item?.type) {
    "Movie" -> item.id
    "Episode" -> item.seriesId
    else -> null
}?.takeIf { it.isNotEmpty() }


const val ENDED_SIMILAR_LEAST = 3


fun endedSimilar(list: List<Title>, played: (Title) -> Boolean): List<Title> =
    if (list.size < ENDED_SIMILAR_LEAST) emptyList() else list.sortedBy(played)
