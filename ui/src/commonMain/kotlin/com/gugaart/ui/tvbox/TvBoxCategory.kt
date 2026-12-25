package com.gugaart.ui.tvbox

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.gugaart.tvbox.SpiderFresh
import com.gugaart.tvbox.TvPage
import com.gugaart.tvbox.TvVod
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull


enum class TvBoxShelf {

    Loading,


    Content,


    Empty,


    Failed,


    Partial,
}


fun interface TvBoxSift {
    suspend fun sift(tid: String, vods: List<TvVod>, part: (List<TvVod>) -> Unit): List<TvVod>
}









@Stable
class TvBoxCategory(
    private val scope: CoroutineScope,
    private val timeoutMs: Long = TvBoxHub.HOME_WAIT_MS,
    private val sift: TvBoxSift? = null,
    private val fetch: suspend (tid: String, page: Int) -> TvPage,
) {

    var tid: String by mutableStateOf("")
        private set

    var shelf: TvBoxShelf by mutableStateOf(TvBoxShelf.Loading)
        private set


    var items: List<TvVod> by mutableStateOf(emptyList())
        private set
    var shownTid: String by mutableStateOf("")
        private set


    val shownHere: Boolean get() = shownTid.isNotEmpty()


    var siftedOut: Boolean by mutableStateOf(false)
        private set


    var moreBusy: Boolean by mutableStateOf(false)
        private set

    private var page = 0
    private var pageCount = 1
    private var job: Job? = null


    private val raw = HashSet<String>()


    fun open(next: String) {
        if (next == tid && !(next.isNotEmpty() && (shelf == TvBoxShelf.Failed || shelf == TvBoxShelf.Empty))) return
        tid = next
        if (next.isEmpty()) {
            job?.cancel()
            job = null
            moreBusy = false
            items = emptyList()
            shownTid = ""
            shelf = TvBoxShelf.Loading
            return
        }
        first()
    }


    fun more() {
        if (tid.isEmpty() || shelf != TvBoxShelf.Content || page >= pageCount || job?.isActive == true) return
        next()
    }


    fun retry() {
        when (shelf) {
            TvBoxShelf.Failed, TvBoxShelf.Empty -> first(fresh = true)
            TvBoxShelf.Partial -> next()
            else -> {}
        }
    }


    fun refresh() {
        if (tid.isNotEmpty()) first()
    }

    private fun first(fresh: Boolean = false) {
        val want = tid

        val keep = shownTid == want && (shelf == TvBoxShelf.Content || shelf == TvBoxShelf.Partial)
        if (!keep) shelf = TvBoxShelf.Loading
        job?.cancel()
        moreBusy = false
        job = scope.launch {
            val got = if (fresh) withContext(SpiderFresh()) { ask(want, 1) } else ask(want, 1)
            if (got == null) {
                if (!keep) shelf = TvBoxShelf.Failed
                return@launch
            }
            page = got.page.coerceAtLeast(1)
            pageCount = if (got.list.isEmpty()) page else got.pageCount.coerceAtLeast(page)
            raw.clear()

            settle(want, emptyList(), sifted(want, got.list.filter { raw.add(it.id) }) { if (!keep) show(want, it, more = true) }, keep)
        }
    }

    private fun next() {
        val want = tid
        val from = page
        shelf = TvBoxShelf.Content
        moreBusy = true
        job = scope.launch {
            val got = ask(want, from + 1)
            moreBusy = false
            if (got == null) {
                shelf = TvBoxShelf.Partial
                return@launch
            }
            val had = items
            settle(want, had, sifted(want, turn(got, from)) { show(want, had + it, more = true) })
        }
    }


    private fun turn(got: TvPage, from: Int): List<TvVod> {
        val fresh = got.list.filter { raw.add(it.id) }
        page = got.page.coerceAtLeast(from + 1)
        pageCount = if (fresh.isEmpty()) page else got.pageCount.coerceAtLeast(page)
        return fresh
    }

    private suspend fun sifted(want: String, vods: List<TvVod>, part: (List<TvVod>) -> Unit): List<TvVod> = if (sift == null || vods.isEmpty()) vods else sift.sift(want, vods, part)

    private fun show(want: String, list: List<TvVod>, more: Boolean) {
        items = list
        shownTid = want
        siftedOut = list.isEmpty() && raw.isNotEmpty()
        shelf = if (list.isEmpty()) TvBoxShelf.Empty else TvBoxShelf.Content
        moreBusy = more
    }


    private suspend fun settle(want: String, had: List<TvVod>, first: List<TvVod>, keep: Boolean = false) {
        var list = first
        var left = MORE_PAGES
        while (sift != null && list.size < ENOUGH && page < pageCount && left-- > 0) {
            if (!keep && had.size + list.size > 0) show(want, had + list, more = true)
            val from = page
            val got = ask(want, from + 1)
            if (got == null) {
                show(want, had + list, more = false)
                shelf = if (items.isEmpty()) TvBoxShelf.Failed else TvBoxShelf.Partial
                return
            }
            list = list + sifted(want, turn(got, from)) {}
        }
        show(want, had + list, more = false)
    }

    private companion object {
        const val ENOUGH = 14
        const val MORE_PAGES = 3
    }


    private suspend fun ask(tid: String, page: Int): TvPage? = try {
        withTimeoutOrNull(timeoutMs) { fetch(tid, page) }
    } catch (_: CancellationException) {

        currentCoroutineContext().ensureActive()
        null
    } catch (_: Exception) {
        null
    }
}
