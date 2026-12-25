package com.gugaart.ui.screens.search

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import com.gugaart.ui.data.Person
import com.gugaart.ui.data.Title
import com.gugaart.ui.search.LibraryEngine
import com.gugaart.ui.search.SearchMatch
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext


const val SEARCH_DEBOUNCE_MS = 150L


const val REMOTE_DEBOUNCE_MS = 250L


@Immutable
data class SearchSnapshot(
    val query: String = "",
    val hits: List<TitleHit> = emptyList(),
    val episodes: List<Title> = emptyList(),
    val episodeRanges: Map<String, IntRange?> = emptyMap(),
    val people: List<PersonHit> = emptyList(),
    val peopleFirst: Boolean = false,
    val suggestions: List<Suggestion> = emptyList(),
)


internal fun computeSearchSnapshot(
    query: String,
    index: SearchIndex?,
    peopleIndex: List<Person>?,
    remote: RemoteHits?,
    titleLimit: Int = 30,
    peopleLimit: Int = 12,
    episodeLimit: Int = 30,
): SearchSnapshot {
    val q = query.trim()
    if (q.isEmpty()) return SearchSnapshot()
    val localTitles = if (index != null) searchTitles(index, q, titleLimit) else emptyList()
    val remoteTitles = remote?.titles.orEmpty()
    val hits = if (remoteTitles.isEmpty()) localTitles else {
        val seen = localTitles.mapTo(HashSet(localTitles.size)) { it.title.id }
        localTitles + remoteTitles.filter { it.id !in seen }.map { TitleHit(it, SearchMatch.range(it.name, q)) }
    }
    val localEps = if (episodeLimit > 0 && index != null) searchEpisodesLocal(index, q, episodeLimit) else emptyList()
    val episodes = if (episodeLimit > 0) mergeEpisodes(localEps, remote?.episodes.orEmpty()) else emptyList()
    val episodeRanges = if (episodes.isEmpty()) emptyMap() else episodes.associate { e -> e.id to SearchMatch.range(e.name, q) }
    val localPeople = if (peopleIndex != null) searchPeopleLocal(peopleIndex, q, peopleLimit) else emptyList()
    val people = mergePeople(localPeople, remote?.people.orEmpty(), q)
    val first = peopleFirst(q, hits, people)
    val suggestions = suggestionsOf(hits, people)
    return SearchSnapshot(
        query = q,
        hits = hits,
        episodes = episodes,
        episodeRanges = episodeRanges,
        people = people,
        peopleFirst = first,
        suggestions = suggestions,
    )
}


@Immutable
data class SearchRuntime(
    val debounceMs: Long = SEARCH_DEBOUNCE_MS,
    val dispatcher: CoroutineDispatcher = Dispatchers.Default,
)

val LocalSearchRuntime = staticCompositionLocalOf { SearchRuntime() }






internal object SearchResultMemo {
    private class Entry(
        val query: String,
        val engine: LibraryEngine?,
        val titlesSize: Int,
        val people: List<Person>?,
        val remote: RemoteHits?,
        val titleLimit: Int,
        val peopleLimit: Int,
        val episodeLimit: Int,
        val snapshot: SearchSnapshot,
    ) {
        fun matches(
            q: String,
            idx: SearchIndex?,
            ppl: List<Person>?,
            rem: RemoteHits?,
            tl: Int,
            pl: Int,
            el: Int,
        ): Boolean = query == q &&
            engine === idx?.engine &&
            titlesSize == (idx?.titles?.size ?: -1) &&
            people === ppl &&
            remote == rem &&
            titleLimit == tl &&
            peopleLimit == pl &&
            episodeLimit == el
    }

    private const val MAX = 4
    private val entries = ArrayList<Entry>(MAX)

    fun get(
        query: String,
        index: SearchIndex?,
        peopleIndex: List<Person>?,
        remote: RemoteHits?,
        titleLimit: Int,
        peopleLimit: Int,
        episodeLimit: Int,
    ): SearchSnapshot? {
        val hit = entries.firstOrNull { it.matches(query, index, peopleIndex, remote, titleLimit, peopleLimit, episodeLimit) } ?: return null
        entries.remove(hit)
        entries.add(hit)
        return hit.snapshot
    }

    fun put(
        query: String,
        index: SearchIndex?,
        peopleIndex: List<Person>?,
        remote: RemoteHits?,
        titleLimit: Int,
        peopleLimit: Int,
        episodeLimit: Int,
        snapshot: SearchSnapshot,
    ) {
        entries.removeAll { it.matches(query, index, peopleIndex, remote, titleLimit, peopleLimit, episodeLimit) }
        entries.add(Entry(query, index?.engine, index?.titles?.size ?: -1, peopleIndex, remote, titleLimit, peopleLimit, episodeLimit, snapshot))
        while (entries.size > MAX) entries.removeAt(0)
    }

    fun clear() = entries.clear()
}

@Stable
class AsyncSearchState internal constructor(initialSettled: String, initialSnapshot: SearchSnapshot) {

    var snapshot by mutableStateOf(initialSnapshot)
        internal set


    var settled by mutableStateOf(initialSettled)
        internal set


    var computing by mutableStateOf(false)
        internal set

    internal var flushSeq by mutableIntStateOf(0)


    fun isSearching(query: String, hasSource: Boolean): Boolean {
        val q = query.trim()
        return q.isNotEmpty() && (settled != query || computing || (hasSource && snapshot.query != q))
    }


    fun flush(target: String) {
        settled = target
        flushSeq++
    }


    fun clear() {
        settled = ""
        snapshot = SearchSnapshot()
        computing = false
        flushSeq++
    }
}







@Composable
fun rememberAsyncSearch(
    query: String,
    index: SearchIndex?,
    peopleIndex: List<Person>?,
    remote: RemoteHits? = null,
    titleLimit: Int = 30,
    peopleLimit: Int = 12,
    episodeLimit: Int = 30,
): AsyncSearchState {
    val runtime = LocalSearchRuntime.current
    var savedSettled by rememberSaveable { mutableStateOf(query) }
    val qInit = savedSettled.trim()
    val state = remember {
        val seed = if (qInit.isNotEmpty() && (index != null || peopleIndex != null || remote != null)) {
            SearchResultMemo.get(qInit, index, peopleIndex, remote, titleLimit, peopleLimit, episodeLimit) ?: SearchSnapshot()
        } else {
            SearchSnapshot()
        }
        AsyncSearchState(savedSettled, seed)
    }


    LaunchedEffect(query, state.flushSeq, runtime.debounceMs) {
        if (query.isBlank()) {
            state.settled = ""
            savedSettled = ""
            state.snapshot = SearchSnapshot()
            state.computing = false
            return@LaunchedEffect
        }
        if (state.settled != query) {
            if (runtime.debounceMs > 0L) delay(runtime.debounceMs)
            state.settled = query
        }
        savedSettled = state.settled
    }


    val settledQ = state.settled.trim()
    LaunchedEffect(settledQ, index, peopleIndex, remote, titleLimit, peopleLimit, episodeLimit, runtime.dispatcher) {
        if (settledQ.isEmpty()) {
            state.snapshot = SearchSnapshot()
            state.computing = false
            return@LaunchedEffect
        }
        if (index == null && peopleIndex == null && remote == null) {
            state.computing = false
            return@LaunchedEffect
        }
        val cached = SearchResultMemo.get(settledQ, index, peopleIndex, remote, titleLimit, peopleLimit, episodeLimit)
        if (cached != null) {
            state.snapshot = cached
            state.computing = false
            return@LaunchedEffect
        }
        state.computing = true
        try {
            val computed = withContext(runtime.dispatcher) {
                computeSearchSnapshot(settledQ, index, peopleIndex, remote, titleLimit, peopleLimit, episodeLimit)
            }
            SearchResultMemo.put(settledQ, index, peopleIndex, remote, titleLimit, peopleLimit, episodeLimit, computed)
            state.snapshot = computed
        } finally {
            state.computing = false
        }
    }

    return state
}


@Composable
internal fun rememberRecentCounts(
    index: SearchIndex?,
    peopleIndex: List<Person>,
    terms: List<String>,
): Map<String, Int> {
    val runtime = LocalSearchRuntime.current
    var counts by remember { mutableStateOf<Map<String, Int>>(emptyMap()) }
    LaunchedEffect(index, peopleIndex, terms, runtime.dispatcher) {
        if (index == null || terms.isEmpty()) {
            counts = emptyMap()
            return@LaunchedEffect
        }
        counts = withContext(runtime.dispatcher) {
            terms.associateWith { term ->
                searchTitles(index, term).size + searchPeopleLocal(peopleIndex, term, 50).size
            }
        }
    }
    return counts
}


@Composable
internal fun rememberRecentTops(
    index: SearchIndex?,
    terms: List<String>,
): Map<String, String?> {
    val runtime = LocalSearchRuntime.current
    var tops by remember { mutableStateOf<Map<String, String?>>(emptyMap()) }
    LaunchedEffect(index, terms, runtime.dispatcher) {
        if (index == null || terms.isEmpty()) {
            tops = emptyMap()
            return@LaunchedEffect
        }
        tops = withContext(runtime.dispatcher) {
            terms.associateWith { term ->
                searchTitles(index, term, 1).firstOrNull()?.title?.name
            }
        }
    }
    return tops
}
