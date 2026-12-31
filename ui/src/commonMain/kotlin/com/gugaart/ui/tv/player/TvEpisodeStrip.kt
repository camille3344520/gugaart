package com.gugaart.ui.tv.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.gugaart.ui.player.PlayerEpisodes
import com.gugaart.ui.player.seasonWord
import com.gugaart.ui.screens.LocalChrome
import com.gugaart.ui.screens.detail.pageOf
import com.gugaart.ui.theme.Guga
import com.gugaart.ui.tv.TvSpec
import com.gugaart.ui.tv.detail.LocalTvGroups
import com.gugaart.ui.tv.detail.TvChip
import com.gugaart.ui.tv.detail.TvChipRow
import com.gugaart.ui.tv.detail.TvDir
import com.gugaart.ui.tv.detail.TvEpisodeCard
import com.gugaart.ui.tv.detail.TvGroups
import com.gugaart.ui.tv.detail.TvLeadRow
import com.gugaart.ui.tv.detail.tvEpisodeSub
import com.gugaart.ui.tvbox.TvBoxEpisodeGrid
import com.gugaart.ui.tvbox.TvBoxEpisodeGridState
import com.gugaart.ui.tvbox.tvEpisodesUnit
import com.gugugaga.app.player.PlayerSnapshot
import com.gugugaga.app.ui.LocalGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull












fun tvStripEdge(from: String, dir: TvDir, has: (String) -> Boolean): String = when (from) {
    "ps-seasons" -> if (dir == TvDir.Down) listOf("ps-pages", "ps-eps").firstOrNull(has) ?: TvGroups.STAY else TvGroups.STAY
    "ps-pages" -> when (dir) {
        TvDir.Up -> if (has("ps-seasons")) "ps-seasons" else TvGroups.STAY
        TvDir.Down -> if (has("ps-eps")) "ps-eps" else TvGroups.STAY
        else -> TvGroups.STAY
    }
    "ps-eps" -> if (dir == TvDir.Up) listOf("ps-pages", "ps-seasons").firstOrNull(has) ?: TvGroups.STAY else TvGroups.STAY
    else -> TvGroups.STAY
}





internal suspend fun PlayerEpisodes.turnToNext(itemId: String) {

    suspend fun drawn(there: () -> Boolean) {
        withTimeoutOrNull(3_000) { snapshotFlow(there).first { it } }
        repeat(2) { withFrameNanos { } }
    }

    fun reading() = !failed && (loading || slice == null || episodes.none { it.id == itemId } && pageOf(slice, itemId) == page)
    if (reading()) drawn { !reading() }
    if (episodes.isEmpty() || episodes.last().id != itemId || pages.none { it.index == page + 1 }) return
    val before = slice
    pickPage(page + 1)
    drawn { slice !== before || failed }
}


internal fun tvStripDefault(ids: List<String>, current: String, unaired: Set<String> = emptySet()): String? {
    val i = ids.indexOf(current)
    if (i < 0) return null
    return ids.getOrNull(i + 1)?.takeIf { it !in unaired } ?: current
}


@Composable
private fun BoxScope.StripFrame(note: String, content: @Composable ColumnScope.() -> Unit) {
    val colors = Guga.colors
    Box(
        Modifier.align(Alignment.BottomStart).fillMaxWidth().height(760.dp)
            .background(Brush.verticalGradient(0f to Color.Transparent, 0.22f to TvPlayerSpec.DARK.copy(alpha = 0.82f), 0.5f to TvPlayerSpec.DARK.copy(alpha = 0.95f), 1f to TvPlayerSpec.DARK)),
    )
    Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(bottom = 54.dp).testTag("tv-episode-strip")) {
        Row(Modifier.fillMaxWidth().padding(start = TvSpec.LEFT, end = TvSpec.RIGHT), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            BasicText("选集", style = Guga.song(44.sp, FontWeight.Black, letterSpacing = 0.1.em), maxLines = 1)
            BasicText("EPISODES", Modifier.padding(bottom = 8.dp), style = Guga.numeral(20.sp, colors.spot, letterSpacing = 0.24.em), maxLines = 1)
            if (note.isNotEmpty()) BasicText(note, Modifier.padding(bottom = 6.dp), style = Guga.song(26.sp, FontWeight.SemiBold, colors.dim), maxLines = 1)
            Spacer(Modifier.weight(1f))
        }
        Spacer(Modifier.height(22.dp))
        content()
    }
}


@Composable
internal fun BoxScope.TvEpisodeGridStrip(grid: TvPanelGrid, state: TvBoxEpisodeGridState, onPlay: (Int) -> Unit) {
    StripFrame("共 ${grid.episodes.size} ${tvEpisodesUnit(grid.episodes)}") {
        Box(Modifier.padding(start = TvSpec.LEFT, end = TvSpec.RIGHT)) {
            TvBoxEpisodeGrid(grid.episodes, grid.current, onPlay, needs = grid.needs, state = state, autoFocus = false, wrapLeft = true)
        }
    }
    LaunchedEffect(state) {

        state.focus()
        val after = grid.current?.let { com.gugaart.ui.tvbox.tvboxOrder(it) } ?: Int.MAX_VALUE
        val next = grid.episodes.firstOrNull { !it.missing && com.gugaart.ui.tvbox.tvboxOrder(it.number) > after }?.number ?: return@LaunchedEffect
        repeat(grid.episodes.size) { if (state.at != next) state.move(TvDir.Right) }
    }
}


@Composable
fun BoxScope.TvEpisodeStrip(eps: PlayerEpisodes, snap: PlayerSnapshot, onPlay: (String) -> Unit) {
    val g = LocalGraph.current
    val colors = Guga.colors
    val groups = LocalTvGroups.current
    val chrome = LocalChrome.current
    val seriesStills = com.gugaart.ui.screens.detail.rememberItemStills(eps.seriesId)
    StripFrame(listOfNotNull(eps.season?.let(::seasonWord), eps.slice?.total?.let { "共 $it 集" }).joinToString(" · ")) {
        if (eps.seasons.size > 1) {
            val keys = eps.seasons.map { "ps-season-${it.id}" }
            TvChipRow("ps-seasons", keys, default = eps.seasonId?.let { "ps-season-$it" }) { i, key ->
                val s = eps.seasons[i]
                TvChip(key, seasonWord(s), s.id == eps.seasonId, { groups.enter("ps-eps", g.focus) }, count = s.episodes?.toString())
            }
            Spacer(Modifier.height(18.dp))
        } else {
            groups.remove("ps-seasons")
        }
        val pages = eps.pages
        if (pages.isNotEmpty()) {
            TvChipRow("ps-pages", pages.map { "ps-page-${it.index}" }, default = "ps-page-${eps.page}") { i, key ->
                TvChip(key, pages[i].label.replace("–", " – "), pages[i].index == eps.page, { groups.enter("ps-eps", g.focus) }, numeral = true)
            }
            Spacer(Modifier.height(18.dp))
        } else {
            groups.remove("ps-pages")
        }
        Spacer(Modifier.height(12.dp))
        val list = eps.episodes
        if (list.isEmpty()) {
            groups.remove("ps-eps")
            BasicText(
                when {
                    eps.loading -> "正在加载…"
                    eps.failed -> "加载失败"
                    else -> "暂无分集"
                },
                Modifier.padding(start = TvSpec.LEFT).height(320.dp),
                style = Guga.song(28.sp, color = colors.dim),
            )
        } else {
            val landing = tvStripDefault(list.map { it.id }, snap.itemId, list.filter { it.unaired }.mapTo(HashSet()) { it.id })?.let { "pe-$it" }
            TvLeadRow("ps-eps", list, { "pe-${it.id}" }, TvSpec.EPISODE_W, 330.dp, default = landing, visible = 5) { e, key, _ ->
                val current = e.id == snap.itemId
                val played = chrome.isPlayed(e.id, e.played && e.progress <= 0f)
                TvEpisodeCard(e, key, played, current, subtitle = if (current) "播放中" else tvEpisodeSub(e, played, false), onClick = { if (!current) onPlay(e.id) }, onLongClick = {}, fallback = com.gugaart.ui.screens.detail.episodeStillFallback(e.episodeNo, seriesStills, e.art.thumb))
            }
        }
    }
}
