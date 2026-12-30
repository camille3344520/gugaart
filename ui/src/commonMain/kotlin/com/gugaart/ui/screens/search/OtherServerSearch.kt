package com.gugaart.ui.screens.search

import com.gugaart.ui.data.publicOnly
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import com.gugaart.ui.data.Kind
import com.gugaart.ui.data.OtherServer
import com.gugaart.ui.data.OtherServerHealth
import com.gugaart.ui.data.OtherServerPool
import com.gugaart.ui.data.OtherServers
import com.gugaart.ui.data.RemoteBrowse
import com.gugaart.ui.data.RemoteRef
import com.gugaart.ui.data.Title
import com.gugaart.ui.data.titleOf
import com.gugaart.ui.search.SearchFold
import com.gugaart.ui.search.SearchIndexStore
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.core.EmbyException
import com.gugugaga.core.ItemsRequestOptions
import com.gugugaga.core.LibraryQuery
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout











@Immutable
data class OtherPlace(val serverId: String, val serverName: String, val itemId: String)


@Immutable
data class OtherHit(val title: Title, val places: List<OtherPlace>, val range: IntRange? = null) {

    val label: String get() = OtherSearchRules.placeLabel(places)


    val routeId: String get() = RemoteRef.encode(places.first().serverId, places.first().itemId)
}


@Immutable
data class OtherSearchResult(val query: String, val hits: List<OtherHit> = emptyList(), val pending: Int = 0)


object OtherSearchRules {

    const val FEW = 5


    const val TIMEOUT_MS = 5_000L


    const val PER_SERVER = 20


    fun shouldAsk(homeTitles: Int, reachedEnd: Boolean): Boolean = homeTitles < FEW || reachedEnd


    fun keyOf(t: Title): String = "${t.kind}|${SearchFold.foldPlain(t.name).text}|${t.year ?: ""}"

    fun placeLabel(places: List<OtherPlace>): String = if (places.size > 1) "${places.size} 台" else places.firstOrNull()?.serverName.orEmpty()


    fun isTitle(t: Title): Boolean = t.kind != Kind.Episode && t.kind != Kind.Person && t.kind != Kind.Season




    fun merge(acc: List<OtherHit>, server: OtherServer, titles: List<Title>, query: String): List<OtherHit> {
        val out = acc.toMutableList()
        val at = HashMap<String, Int>()
        out.forEachIndexed { i, h -> at[keyOf(h.title)] = i }
        for (t in titles) {
            if (!isTitle(t)) continue
            val k = keyOf(t)
            val place = OtherPlace(server.serverId, server.name, t.id)
            val i = at[k]
            if (i == null) {
                at[k] = out.size
                out += OtherHit(t, listOf(place), com.gugaart.ui.search.SearchMatch.range(t.name, query))
            } else if (out[i].places.none { it.serverId == server.serverId }) {
                out[i] = out[i].copy(places = out[i].places + place)
            }
        }
        return out
    }


    fun withoutHome(hits: List<OtherHit>, home: List<Title>): List<OtherHit> {
        if (home.isEmpty()) return hits
        val keys = home.mapTo(HashSet()) { keyOf(it) }
        return hits.filter { keyOf(it.title) !in keys }
    }
}


fun interface OtherTitleSearch {
    suspend fun search(server: OtherServer, query: String): List<Title>?
}


val LocalOtherTitleSearch = staticCompositionLocalOf<Pair<List<OtherServer>, OtherTitleSearch>?> { null }

private val OTHER_FIELDS = ItemsRequestOptions(fields = listOf("PrimaryImageAspectRatio", "Genres", "Overview", "CommunityRating", "ProductionYear"))





class EmbyOtherTitleSearch(private val pool: OtherServerPool, private val homeEmbyId: () -> String?) : OtherTitleSearch {
    override suspend fun search(server: OtherServer, query: String): List<Title>? {
        val id = server.serverId
        if (pool.health.value[id] == OtherServerHealth.NeedsLogin) return null
        val c = pool.client(id) ?: return null
        return try {
            withTimeout(OtherSearchRules.TIMEOUT_MS) {
                val own = c.session?.serverId
                val index = if (own != null && own == homeEmbyId()) null else SearchIndexStore.cachedOnly(c)
                if (index != null) {
                    searchTitles(SearchIndex(index.titles, index.titles.size, index.engine), query, OtherSearchRules.PER_SERVER).map { it.title }
                } else {
                    c.publicOnly(c.searchItems(query, LibraryQuery(includeItemTypes = listOf("Movie", "Series"), limit = OtherSearchRules.PER_SERVER), OTHER_FIELDS).items).map { c.titleOf(it) }
                }
            }
        } catch (_: TimeoutCancellationException) {
            null
        } catch (e: CancellationException) {
            throw e
        } catch (e: EmbyException) {
            if (e.kind == EmbyException.Kind.Network) pool.report(id, null)
            null
        } catch (_: Exception) {
            null
        }
    }
}


fun otherSearchFlow(servers: List<OtherServer>, query: String, search: OtherTitleSearch): Flow<OtherSearchResult> = channelFlow {
    if (servers.isEmpty()) {
        send(OtherSearchResult(query))
        return@channelFlow
    }
    val lock = Mutex()
    var acc = OtherSearchResult(query, pending = servers.size)
    send(acc)
    for (s in servers) launch {
        val titles = try {
            search.search(s, query)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
        val next = lock.withLock {
            acc = acc.copy(hits = if (titles.isNullOrEmpty()) acc.hits else OtherSearchRules.merge(acc.hits, s, titles, query), pending = acc.pending - 1)
            acc
        }
        send(next)
    }
}


internal object OtherSearchMemo {
    private const val MAX = 4
    private val map = LinkedHashMap<String, OtherSearchResult>()

    fun get(key: String): OtherSearchResult? = map[key]

    fun put(key: String, r: OtherSearchResult) {
        map.remove(key)
        map[key] = r
        while (map.size > MAX) map.remove(map.keys.first())
    }

    fun clear() = map.clear()
}


@Immutable
data class OtherSearchView(val hits: List<OtherHit> = emptyList(), val searching: Boolean = false)





@Composable
fun rememberOtherServerSearch(query: String, ask: Boolean, home: List<Title>): OtherSearchView {
    val g = LocalGraph.current
    val q = query.trim()
    val override = LocalOtherTitleSearch.current
    val account = g.session.session.value?.let { "${it.serverId}/${it.userId}" }.orEmpty()
    var asked by rememberSaveable { mutableStateOf("") }

    val stamp = com.gugaart.ui.data.Privacy.stamp()
    var result by remember(stamp) { mutableStateOf(OtherSearchMemo.get("$account|$asked")) }
    LaunchedEffect(q, ask) { if (ask && q.isNotEmpty()) asked = q }
    LaunchedEffect(asked, account, stamp) {
        if (asked.isEmpty()) return@LaunchedEffect
        val memo = OtherSearchMemo.get("$account|$asked")
        if (memo != null && memo.pending == 0) {
            result = memo
            return@LaunchedEffect
        }
        val pool = OtherServers.poolFor(g)
        val servers = override?.first ?: try {
            pool.participants()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            emptyList()
        }
        servers.forEach { RemoteBrowse.rememberName(it.serverId, it.name) }
        val search = override?.second ?: EmbyOtherTitleSearch(pool) { g.session.session.value?.client?.session?.serverId }
        otherSearchFlow(servers, asked, search).collect { r ->
            result = r
            OtherSearchMemo.put("$account|${r.query}", r)
        }
    }
    val r = result?.takeIf { it.query == q } ?: return OtherSearchView(searching = ask && q.isNotEmpty() && asked != q)
    return OtherSearchView(OtherSearchRules.withoutHome(r.hits, home), searching = r.pending > 0)
}


@Composable
fun rememberReachedEnd(scroll: androidx.compose.foundation.ScrollState, slackPx: Int = 48): Boolean {
    val s = remember(scroll, slackPx) { androidx.compose.runtime.derivedStateOf { scroll.maxValue in 1..Int.MAX_VALUE - 1 && scroll.value >= scroll.maxValue - slackPx } }
    return s.value
}
