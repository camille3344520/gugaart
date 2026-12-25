package com.gugugaga.app.data

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import com.gugugaga.app.model.PAGE_SIZE
import com.gugugaga.app.model.flattenPages
import com.gugugaga.app.model.isRandomSort
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.app.ui.identity
import com.gugugaga.app.ui.rememberSession
import com.gugugaga.core.BaseItemDto
import com.gugugaga.core.ItemFields
import com.gugugaga.core.ItemsRequestOptions
import com.gugugaga.core.LibraryQuery
import com.gugugaga.core.queryKey
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch


class PagesData(val pages: List<List<BaseItemDto>>, val total: Int?)


@Stable
class ItemPages(
    val items: List<BaseItemDto>,
    val total: Int?,

    val loading: Boolean,

    val stale: Boolean,
    val error: Throwable?,
    val hasNext: Boolean,
    val loadingMore: Boolean,
    val random: Boolean,
    val fetchNext: () -> Unit,
    val refetch: () -> Unit,
)






@Composable
fun rememberItemPages(query: LibraryQuery, enabled: Boolean = true): ItemPages {
    val g = LocalGraph.current
    val session = rememberSession()
    val scope = rememberCoroutineScope()
    var loadingMore by remember { mutableStateOf(false) }
    val key = if (enabled && session != null) "items|${session.identity}|${queryKey(query)}" else null
    val q = rememberQuery<PagesData>(key, staleMs = 30_000L, keepPrevious = true) {
        val res = session!!.client.getItems(query.copy(startIndex = 0, limit = PAGE_SIZE), ItemsRequestOptions(fields = ItemFields.list + "ChildCount"))
        g.queries.noteItems(res.items)
        PagesData(listOf(res.items), res.totalRecordCount)
    }
    val data = q.data
    val random = isRandomSort(query)
    val items = remember(data) { if (data == null) emptyList() else flattenPages(data.pages) }
    val loaded = data?.pages?.sumOf { it.size } ?: 0
    val last = data?.pages?.lastOrNull()
    val hasNext = !random && data != null && last != null && last.isNotEmpty() && loaded < (data.total ?: 0)
    val fetchNext: () -> Unit = fetchNext@{
        if (key == null || session == null || data == null || loadingMore || q.placeholder || !hasNext) return@fetchNext
        scope.launch {
            loadingMore = true
            try {
                val res = session.client.getItems(query.copy(startIndex = loaded, limit = PAGE_SIZE), ItemsRequestOptions(fields = ItemFields.list + "ChildCount"))
                g.queries.noteItems(res.items)
                g.queries.set(key, PagesData(data.pages + listOf(res.items), data.total))
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {

            } finally {
                loadingMore = false
            }
        }
    }
    return ItemPages(items, data?.total, q.loading, q.placeholder, if (data == null) q.error else null, hasNext, loadingMore, random, fetchNext, q.refetch)
}
