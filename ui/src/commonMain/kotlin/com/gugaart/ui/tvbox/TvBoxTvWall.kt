package com.gugaart.ui.tvbox

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import com.gugaart.tvbox.TvVod
import com.gugaart.ui.data.Art
import com.gugaart.ui.data.Kind
import com.gugaart.ui.data.Title
import com.gugaart.ui.tv.TvBrowseSpec
import com.gugaart.ui.tv.TvGrid
import com.gugaart.ui.tv.TvGridTail
import com.gugaart.ui.tv.cardRows
import com.gugaart.ui.tv.rememberTvPosterPx
import com.gugugaga.app.AppGraph
import com.gugugaga.app.nav.Route
import com.gugugaga.app.ui.LocalGraph
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged


internal fun TvVod.asTitle(sub: String, fallbackSite: String): Title = card(sub, fallbackSite, wallPic(pic))


private fun TvVod.card(sub: String, fallbackSite: String, poster: String?): Title = Title(
    id = TvBoxRef(sub, siteKey.ifEmpty { fallbackSite }, id).routeId,
    kind = if (isFolder || isAction) Kind.Other else Kind.Movie,
    name = name,
    art = Art(poster = poster),
)

internal fun TvBoxFavorite.asTitle(): Title = Title(id = item, kind = Kind.Movie, name = name, art = Art(poster = wallPic(pic)))

internal fun TvBoxWatch.asTitle(): Title = Title(id = item, kind = Kind.Movie, name = name, art = Art(poster = wallPic(pic)))

private fun wallPic(raw: String?): String? = tvboxNormalizePic(raw, null).also { TvBoxPicHeaders.registerPics(listOf(it)) }.url


private const val LOOKUPS = 5


private class MadeTitle(val vod: TvVod, val title: Title)





@Composable
internal fun rememberTvBoxWallTitles(g: AppGraph, shown: List<TvVod>, sub: String, siteKey: String): List<Title> {
    val base = TvBoxHub.config(sub)?.sites?.firstOrNull { it.key == siteKey }?.api
    val made = remember(sub, siteKey, base) { HashMap<Pair<String, String>, MadeTitle>() }
    return remember(shown, made) {
        val pics = ArrayList<TvBoxPic>()
        val out = shown.map { v ->
            val key = v.siteKey to v.id
            made[key]?.takeIf { it.vod == v }?.title ?: tvboxNormalizePic(v.pic, base).let { p ->
                pics += p
                v.card(sub, siteKey, p.url).also { made[key] = MadeTitle(v, it) }
            }
        }
        TvBoxPicHeaders.registerPics(pics)

        out.distinctBy { it.id }
    }
}


@Composable
internal fun rememberTvBoxWatchTitles(g: AppGraph, recent: List<TvBoxWatch>): List<Title> {
    val titles = remember(recent) {
        val pics = recent.map { tvboxNormalizePic(it.pic, null) }
        TvBoxPicHeaders.registerPics(pics)
        recent.mapIndexed { i, w -> Title(id = w.item, kind = Kind.Movie, name = w.name, art = Art(poster = pics[i].url)) }
    }
    var found by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    LaunchedEffect(titles) { lookUpPosters(g, titles.filter { it.art.poster == null && it.id !in found }) { id, url -> if (url != null) found = found + (id to url) } }
    return remember(titles, found) { titles.map { t -> if (t.art.poster != null) t else found[t.id]?.let { t.copy(art = Art(poster = it)) } ?: t } }
}


private suspend fun lookUpPosters(g: AppGraph, titles: List<Title>, give: (id: String, url: String?) -> Unit) = coroutineScope {
    val next = titles.iterator()
    repeat(minOf(LOOKUPS, titles.size)) {
        launch { while (next.hasNext()) next.next().let { t -> give(t.id, TvBoxPosters.resolve(g, tvboxPosterQuery(t.name), t.year ?: tvboxTitleFacts(t.name).year, "tv")) } }
    }
}





@Composable
internal fun rememberFoundPosters(g: AppGraph, grid: LazyGridState, titles: List<Title>, head: Int = 0): Map<String, String> {
    val columns = TvBrowseSpec.COLUMNS
    val found = remember(grid) { mutableStateMapOf<String, String>() }
    val asked = remember(grid) { HashSet<String>() }
    LaunchedEffect(grid, titles, head) {
        snapshotFlow { grid.cardRows(head, titles.size, columns) }.distinctUntilChanged().collectLatest { rows ->
            if (rows == null) return@collectLatest
            val near = titles.subList(rows.first * columns, ((rows.last + 2) * columns).coerceAtMost(titles.size))
            lookUpPosters(g, near.filter { it.art.poster == null && it.kind != Kind.Other && it.id !in asked }) { id, url ->
                asked += id
                if (url != null) found[id] = url
            }
        }
    }
    return found
}

















@Composable
internal fun TvBoxWall(
    titles: List<Title>,
    remarks: Map<String, String?>,
    onNearEnd: () -> Unit,
    defaultFirst: Boolean = true,
    tail: (@Composable () -> Unit)? = null,
    onOpen: ((Title) -> Unit)? = null,
    more: Boolean = false,
    header: (@Composable () -> Unit)? = null,
    up: (() -> String?)? = null,
    wall: Any? = null,
    board: TvGridTail? = null,
    toTop: Int = 0,
    dim: () -> Float = { 1f },
    keys: String = "tvb-",
    onLong: ((Title) -> Unit)? = null,
) {
    val g = LocalGraph.current
    val grid = com.gugaart.ui.tv.rememberTvWallState()

    val was = remember { arrayOf(wall) }
    SideEffect {
        if (was[0] != wall) grid.requestScrollToItem(0)
        was[0] = wall
    }
    val box = rememberTvPosterPx()

    val open by rememberUpdatedState(onOpen)
    val near by rememberUpdatedState(onNearEnd)
    val exit by rememberUpdatedState(up)
    val moreNow by rememberUpdatedState(more)
    val fade by rememberUpdatedState(dim)
    val longNow by rememberUpdatedState(onLong)
    val end = remember(tail) { tail?.let { TvGridTail(TAIL_KEY, wide = false, content = it) } }
    val found = rememberFoundPosters(g, grid, titles, head = if (header != null) 1 else 0)
    TvGrid(
        titles,
        TvBrowseSpec.COLUMNS,
        keyPrefix = keys,
        tag = "tvbox-tv-wall",
        state = grid,
        done = tail == null,
        more = { moreNow },
        header = header,
        up = remember { { exit?.invoke() } },
        onNearEnd = remember { { near() } },
        tail = board ?: end,
        wall = wall,
        toTop = toTop,
        poster = { it.art.poster ?: found[it.id] },
    ) { i, t ->
        val click = remember(t, g) {
            {
                TvBoxRef.parse(t.id)?.let { TvBoxDetails.rememberName(it, t.name) }

                val pic = t.art.poster?.let { TvBoxPosters.insteadOf(it) ?: it } ?: found[t.id]
                open?.invoke(if (pic == t.art.poster) t else t.copy(art = Art(poster = pic))) ?: g.nav.navigate(Route.Item(t.id))
            }
        }
        val hold: (() -> Unit)? = if (onLong == null) null else remember(t) { { longNow?.invoke(t) } }
        Box(Modifier.graphicsLayer { alpha = fade() }) { TvBoxPosterCard(t, t.art.poster ?: found[t.id], remarks[t.id], box, key = keys + t.id, onClick = click, default = defaultFirst && i == 0, onLongClick = hold) }
    }
}

private const val TAIL_KEY = "tvb-more"
