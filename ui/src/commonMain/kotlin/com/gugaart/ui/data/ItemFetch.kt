package com.gugaart.ui.data

import com.gugugaga.core.BaseItemDto
import com.gugugaga.core.EmbyClient
import com.gugugaga.core.ItemFields
import com.gugugaga.core.ItemsRequestOptions
import com.gugugaga.core.currentTimeMillis
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock















object ItemFetch {

    const val TTL_MS = 3_000L


    var now: () -> Long = { currentTimeMillis() }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val lock = Mutex()
    private class Entry(val job: CompletableDeferred<BaseItemDto>, var doneAt: Long = Long.MIN_VALUE)
    private val map = HashMap<String, Entry>()





    fun keyOf(client: EmbyClient, id: String): String =
        "${client.session?.serverId ?: client.address.baseUrl}@${client.address.baseUrl}/${client.userId.orEmpty()}|$id"


    suspend fun get(key: String, loader: suspend () -> BaseItemDto): BaseItemDto {
        val entry = lock.withLock {
            val e = map[key]
            val reusable = e != null && (e.doneAt == Long.MIN_VALUE || now() - e.doneAt <= TTL_MS)
            if (reusable) {
                e!!
            } else {
                val ne = Entry(CompletableDeferred())
                map[key] = ne
                scope.launch {
                    try {
                        val v = loader()
                        lock.withLock { ne.doneAt = now() }
                        ne.job.complete(v)
                    } catch (e: Throwable) {
                        lock.withLock { if (map[key] === ne) map.remove(key) }
                        ne.job.completeExceptionally(e)
                    }
                }
                ne
            }
        }
        return entry.job.await()
    }


    suspend fun forget() = lock.withLock { map.clear() }


    fun clear() {
        map.clear()
    }
}





private val SHARED_FIELDS = ItemsRequestOptions(fields = ItemFields.detail + listOf("ChildCount", "RecursiveItemCount"))


suspend fun EmbyClient.getItemShared(id: String): BaseItemDto =
    ItemFetch.get(ItemFetch.keyOf(this, id)) { getItem(id, SHARED_FIELDS) }
