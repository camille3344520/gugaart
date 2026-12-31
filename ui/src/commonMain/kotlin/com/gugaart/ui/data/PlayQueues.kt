package com.gugaart.ui.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.gugaart.ui.components.AppTip
import com.gugaart.ui.screens.play
import com.gugugaga.app.AppGraph
import com.gugugaga.app.model.isDirectlyPlayable
import com.gugugaga.app.player.QUEUE_LIMIT
import com.gugugaga.app.player.buildQueue
import com.gugugaga.core.BaseItemDto
import com.gugugaga.core.EmbyClient
import com.gugugaga.core.ItemsRequestOptions
import com.gugugaga.core.LibraryQuery
import kotlin.random.Random
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull







object PlayQueues {
    var items: List<BaseItemDto> by mutableStateOf(emptyList())
        private set

    fun active(g: AppGraph): List<BaseItemDto> = if (g.queue.current == null) emptyList() else items


    fun start(g: AppGraph, title: String, all: List<BaseItemDto>, shuffle: Boolean, random: Random = Random): Boolean {
        val line = queueOrder(all, shuffle, random)
        val first = line.items.getOrNull(line.start) ?: return false
        arm(g, title, line.items, first.id)

        g.play(first.id, if (shuffle) null else first.userData?.playbackPositionTicks?.let { it / 10_000 })
        return true
    }


    fun arm(g: AppGraph, title: String, line: List<BaseItemDto>, first: String) {
        items = line
        if (line.size > 1) {
            g.queue.start(buildQueue(title, line))
            g.queue.nowPlaying(first)
        } else g.queue.clear()
    }


    fun load(g: AppGraph, title: String, shuffle: Boolean, fetch: suspend (EmbyClient) -> List<BaseItemDto>) {
        if (loading) return
        val client = g.session.session.value?.client ?: return
        loading = true
        g.scope.launch {
            try {
                val got = withTimeoutOrNull(LOAD_LIMIT_MS) { fetch(client) }
                if (got == null) AppTip.show("服务器没有及时回应，请再试一次")
                else if (!start(g, title, got, shuffle)) AppTip.show("没有可播放的影片")
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                AppTip.show("读取播放列表失败，请再试一次")
            } finally {
                loading = false
            }
        }
    }

    private var loading = false
}


fun wallQueueTypes(kind: String?): List<String> = libraryItemTypes(kind).filter { it != "BoxSet" }


fun canShuffleWall(kind: String?, filtered: Boolean): Boolean = wallQueueTypes(kind).let { it.isNotEmpty() && (!filtered || "Series" !in it) }


fun shuffleWall(g: AppGraph, library: LibraryEntry, shown: List<Title>?, filtered: Boolean) {
    if (!filtered) PlayQueues.load(g, library.name, shuffle = true) { libraryQueue(it, library.id, wallQueueTypes(library.kind)) }
    else if (!PlayQueues.start(g, library.name, shown.orEmpty().map { BaseItemDto(id = it.id, name = it.name, type = "Movie") }, shuffle = true)) AppTip.show("没有可播放的影片")
}


fun playSet(g: AppGraph, set: Title, members: List<Title>, shuffle: Boolean) =
    PlayQueues.load(g, set.name, shuffle) { setQueue(it, set.id, members.map { m -> m.id }) }


fun shuffleSeries(g: AppGraph, series: Title) = PlayQueues.load(g, series.name, shuffle = true) { seriesQueue(it, series.id) }

private const val LOAD_LIMIT_MS = 8_000L


data class QueueOrder(val items: List<BaseItemDto>, val start: Int)





fun queueOrder(all: List<BaseItemDto>, shuffle: Boolean, random: Random = Random): QueueOrder {
    val playable = all.filter { isDirectlyPlayable(it.type) && it.locationType != "Virtual" }.distinctBy { it.id }
    if (shuffle) return QueueOrder(playable.shuffled(random).take(QUEUE_LIMIT), 0)
    val start = playable.indexOfFirst { (it.userData?.playbackPositionTicks ?: 0L) > 0L }.takeIf { it >= 0 }
        ?: playable.indexOfFirst { it.userData?.played != true }.coerceAtLeast(0)
    val from = if (playable.size <= QUEUE_LIMIT) 0 else (start - 100).coerceIn(0, playable.size - QUEUE_LIMIT)
    return QueueOrder(playable.drop(from).take(QUEUE_LIMIT), start - from)
}

private val QUEUE_ITEM_FIELDS = ItemsRequestOptions(fields = listOf("PrimaryImageAspectRatio"))


suspend fun seriesQueue(client: EmbyClient, seriesId: String): List<BaseItemDto> = client.getEpisodes(seriesId, isMissing = false, limit = 2000).items


suspend fun setQueue(client: EmbyClient, setId: String, memberIds: List<String>): List<BaseItemDto> {
    val order = memberIds.withIndex().associate { it.value to it.index }
    val members = client.publicMembers(setId, client.getItems(LibraryQuery(parentId = setId, limit = 300), QUEUE_ITEM_FIELDS).items)
    return members.filter { it.id in order }.sortedBy { order.getValue(it.id) }
        .flatMap { if (it.type == "Series") seriesQueue(client, it.id) else listOf(it) }
}


suspend fun libraryQueue(client: EmbyClient, libraryId: String, types: List<String>): List<BaseItemDto> = client.publicOnly(
    client.getItems(
        LibraryQuery(
            parentId = libraryId, includeItemTypes = types.map { if (it == "Series") "Episode" else it }, recursive = true,
            sortBy = listOf("Random"), limit = QUEUE_LIMIT,
        ),
        QUEUE_ITEM_FIELDS,
    ).items,
    libraryId,
)
