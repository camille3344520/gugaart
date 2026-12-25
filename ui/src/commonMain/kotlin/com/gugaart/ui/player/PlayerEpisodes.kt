package com.gugaart.ui.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import com.gugaart.ui.data.Season
import com.gugaart.ui.data.Title
import com.gugaart.ui.data.toSeason
import com.gugaart.ui.screens.detail.EPISODE_PAGE
import com.gugaart.ui.screens.detail.pageOf
import com.gugaart.ui.data.EpisodePage
import com.gugaart.ui.screens.detail.EpisodeSlice
import com.gugaart.ui.screens.detail.loadEpisodes
import com.gugaart.ui.screens.detail.pagesOf
import com.gugugaga.app.AppGraph
import com.gugugaga.app.nav.Route
import com.gugugaga.app.player.PlayerSnapshot
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.core.BaseItemDto
import kotlinx.coroutines.CancellationException










@Stable
class PlayerEpisodes(val seriesId: String, initialSeason: String?) {
    var seasons: List<Season> by mutableStateOf(emptyList())
    var seasonId: String? by mutableStateOf(initialSeason)
        private set
    var page: Int by mutableIntStateOf(0)
    var slice: EpisodeSlice? by mutableStateOf(null)
    var loading: Boolean by mutableStateOf(true)
    var failed: Boolean by mutableStateOf(false)


    internal var jumped = false

    val episodes: List<Title> get() = slice?.episodes.orEmpty()
    val pages: List<EpisodePage> get() = pagesOf(slice)
    val season: Season? get() = seasons.firstOrNull { it.id == seasonId }


    fun pickSeason(id: String) {
        if (id == seasonId) return
        seasonId = id
        page = 0
        slice = null
        jumped = true
    }

    fun pickPage(p: Int) {
        if (p == page) return
        page = p
        jumped = true
    }


    internal fun follow(item: BaseItemDto) {
        val s = item.seasonId
        if (s != null && s != seasonId) {
            seasonId = s
            page = 0
            slice = null
        }
        jumped = false
    }
}


val LocalPlayerEpisodes = staticCompositionLocalOf<PlayerEpisodes?> { null }


fun seriesIdOf(item: BaseItemDto?): String? =
    item?.seriesId?.takeIf { item.type == "Episode" && it.isNotEmpty() }


fun AppGraph.playEpisode(id: String) {
    queue.nowPlaying(id)
    nav.replace(Route.Play(com.gugaart.ui.data.RemoteBrowse.wrap(nav, id)))
}


@Composable
fun rememberPlayerEpisodes(snap: PlayerSnapshot): PlayerEpisodes? {
    if (com.gugaart.ui.tvbox.TvBoxRef.isTvBox(snap.itemId)) return null
    val item = snap.item
    val seriesId = seriesIdOf(item) ?: return null
    val g = LocalGraph.current
    val client = g.session.session.collectAsState().value?.client ?: return null
    val eps = remember(seriesId) { PlayerEpisodes(seriesId, item?.seasonId) }
    LaunchedEffect(eps, client) {
        eps.seasons = try {
            client.getSeasons(seriesId).items.map { it.toSeason() }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            emptyList()
        }
        if (eps.seasonId == null || eps.seasons.none { it.id == eps.seasonId }) eps.seasons.firstOrNull()?.let { eps.pickSeason(it.id) }
    }
    LaunchedEffect(snap.itemId) { item?.let { eps.follow(it) } }
    LaunchedEffect(eps, client, eps.seasonId, eps.page) {
        eps.loading = true
        try {
            val s = loadEpisodes(client, seriesId, eps.seasonId, eps.page)
            eps.slice = s
            eps.failed = false
            val no = item?.indexNumber
            val first = s.firstNumber
            if (!eps.jumped && s.episodes.none { it.id == snap.itemId } && s.total > EPISODE_PAGE && (pageOf(s, snap.itemId) != null || no != null && first != null)) {
                eps.jumped = true

                val p = pageOf(s, snap.itemId) ?: ((no!! - first!!) / EPISODE_PAGE).coerceAtLeast(0)
                if (p != eps.page) eps.page = p
            } else {
                eps.jumped = true
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            eps.failed = true
        } finally {
            eps.loading = false
        }
    }
    return eps
}







fun playerBackTarget(routes: List<Route>, item: BaseItemDto?, routeItemId: String): Route.Item? {
    val below = routes.getOrNull(routes.size - 2)
    if (below is Route.Item) return null
    if (com.gugaart.ui.tvbox.TvBoxRef.parse(routeItemId)?.site?.startsWith(com.gugaart.ui.tvbox.LIVE_SITE) == true) return null
    val id = seriesIdOf(item) ?: item?.id ?: routeItemId
    return Route.Item(id)
}
