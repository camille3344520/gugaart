package com.gugugaga.app.player

import com.gugugaga.app.model.firstPlayableQuery
import com.gugugaga.app.model.isDirectlyPlayable
import com.gugugaga.core.BaseItemDto
import com.gugugaga.core.ItemsRequestOptions
import com.gugugaga.core.LibraryQuery
import kotlinx.coroutines.CancellationException


interface QueueSource {
    suspend fun items(query: LibraryQuery, options: ItemsRequestOptions): List<BaseItemDto>
}


class EmbyQueueSource(private val client: com.gugugaga.core.EmbyClient) : QueueSource {
    override suspend fun items(query: LibraryQuery, options: ItemsRequestOptions): List<BaseItemDto> = client.getItems(query, options).items
}


val QUEUE_FIELDS = ItemsRequestOptions(fields = emptyList(), enableImages = false, enableUserData = false)






suspend fun resolveQueueEntry(source: QueueSource, entry: QueueEntry, random: Boolean = false): BaseItemDto? {
    if (isDirectlyPlayable(entry.type)) return BaseItemDto(id = entry.id, name = entry.name, type = entry.type)
    return source.items(firstPlayableQuery(entry.id, entry.type, random), QUEUE_FIELDS).firstOrNull()
}


const val QUEUE_MAX_SKIPS = 12






suspend fun stepQueue(source: QueueSource, store: PlayQueueStore, delta: Int, random: Boolean = false): BaseItemDto? {
    var skips = 0
    while (skips < QUEUE_MAX_SKIPS) {
        val entry = store.step(delta) ?: return null
        val item = try {
            resolveQueueEntry(source, entry, random)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
        if (item != null) {
            store.nowPlaying(item.id)
            return item
        }
        skips++
    }
    return null
}





suspend fun startQueue(source: QueueSource, store: PlayQueueStore, queue: PlayQueueState, random: Boolean = false): BaseItemDto? {
    store.start(queue)
    val first = store.current?.current ?: return null
    val item = try {
        resolveQueueEntry(source, first, random)
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }
    if (item != null) store.nowPlaying(item.id)
    return item ?: stepQueue(source, store, 1, random)
}
