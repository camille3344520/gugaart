package com.gugugaga.app.data

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.core.BaseItemDto
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.delay
import kotlin.time.TimeSource







@Stable
class QueryClient {
    private class Entry(val data: Any, var mark: TimeSource.Monotonic.ValueTimeMark, var stale: Boolean = false)

    private val entries = HashMap<String, Entry>()
    private val itemCache = HashMap<String, BaseItemDto>()


    var generation by mutableIntStateOf(0)
        private set

    @Suppress("UNCHECKED_CAST")
    internal fun <T> peek(key: String): Pair<T, Boolean>? {
        val e = entries[key] ?: return null
        return (e.data as T) to (e.stale)
    }

    internal fun ageMs(key: String): Long = entries[key]?.mark?.elapsedNow()?.inWholeMilliseconds ?: Long.MAX_VALUE

    internal fun put(key: String, data: Any) {
        entries[key] = Entry(data, TimeSource.Monotonic.markNow())
        if (entries.size > 600) trim()
    }


    fun set(key: String, data: Any) {
        put(key, data)
        generation++
    }


    fun invalidate(prefix: String) {
        for ((k, e) in entries) if (k.startsWith(prefix)) e.stale = true
        generation++
    }

    fun invalidateAll() = invalidate("")

    fun clear() {
        entries.clear()
        itemCache.clear()
        generation++
    }

    private fun trim() {
        val old = entries.entries.sortedByDescending { it.value.mark.elapsedNow() }.take(entries.size - 400)
        for (o in old) entries.remove(o.key)
    }




    fun noteItems(items: List<BaseItemDto>) {
        for (it in items) {
            val have = itemCache[it.id]
            if (have == null || richness(it) >= richness(have)) itemCache[it.id] = it
        }
        if (itemCache.size > 4000) {
            val keep = itemCache.entries.toList().takeLast(2000)
            itemCache.clear()
            for (k in keep) itemCache[k.key] = k.value
        }
    }

    fun cachedItem(id: String): BaseItemDto? = itemCache[id]

    private fun richness(i: BaseItemDto): Int =
        (if (i.people.isNotEmpty()) 4 else 0) + (if (i.mediaSources.isNotEmpty()) 4 else 0) + (if (!i.overview.isNullOrEmpty()) 2 else 0) + (if (i.genres.isNotEmpty()) 1 else 0) + (if (i.chapters.isNotEmpty()) 1 else 0)
}


@Stable
class Query<T>(
    val data: T?,

    val loading: Boolean,

    val fetching: Boolean,
    val placeholder: Boolean,
    val error: Throwable?,
    val refetch: () -> Unit,
)


private class Held<T>(val key: String?, val data: T?, val error: Throwable?, val fetching: Boolean, val dataKey: String? = key)





@Composable
fun <T : Any> rememberQuery(key: String?, staleMs: Long = 30_000, keepPrevious: Boolean = true, fetch: suspend () -> T): Query<T> {
    val client = LocalGraph.current.queries
    var held by remember { mutableStateOf(Held<T>(null, null, null, false, null)) }
    var tick by remember { mutableIntStateOf(0) }
    val latest = rememberUpdatedState(fetch)
    val generation = client.generation

    LaunchedEffect(key, tick, generation) {
        if (key == null) {
            held = Held(null, null, null, false, null)
            return@LaunchedEffect
        }
        val cached = client.peek<T>(key)
        if (cached != null) {
            held = Held(key, cached.first, null, false)
            if (!cached.second && client.ageMs(key) < staleMs) return@LaunchedEffect
        }
        held = if (cached != null) Held(key, cached.first, null, true, key) else if (keepPrevious && held.data != null) Held(key, held.data, null, true, held.dataKey) else Held(key, null, null, true, null)
        try {
            val v = withContext(Dispatchers.Default) { latest.value() }
            client.put(key, v)
            held = Held(key, v, null, false)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            val keepOwn = held.dataKey == key
            held = Held(key, if (keepOwn) held.data else null, e, false, if (keepOwn) key else null)
        }
    }

    val refetch: () -> Unit = {
        if (key != null) client.invalidate(key)
        tick++
    }
    val h = held
    if (key == null) return Query(null, false, false, false, null, refetch)

    val cachedNow = if (h.key == key) null else client.peek<T>(key)
    return when {
        h.key == key -> Query(h.data, loading = h.data == null && h.error == null, fetching = h.fetching, placeholder = h.data != null && h.dataKey != key, error = h.error, refetch = refetch)
        cachedNow != null -> Query(cachedNow.first, loading = false, fetching = true, placeholder = false, error = null, refetch = refetch)
        keepPrevious && h.data != null -> Query(h.data, loading = false, fetching = true, placeholder = true, error = null, refetch = refetch)
        else -> Query(null, loading = true, fetching = true, placeholder = false, error = null, refetch = refetch)
    }
}






@Composable
fun rememberDelayedFlag(active: Boolean, delayMs: Long = 150, holdMs: Long = 250): Boolean {
    var on by remember { mutableStateOf(false) }
    var since by remember { mutableLongStateOf(0L) }
    LaunchedEffect(active) {
        if (active) {
            if (!on) {
                delay(delayMs)
                since = withFrameMillis { it }
                on = true
            }
        } else if (on) {
            val now = withFrameMillis { it }
            val left = holdMs - (now - since)
            if (left > 0) delay(left)
            on = false
        }
    }
    return on
}
