package com.gugaart.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gugaart.ui.components.CoverImage
import com.gugaart.ui.data.Framing
import com.gugaart.ui.data.Rules
import com.gugaart.ui.data.Season
import com.gugaart.ui.data.Title
import com.gugaart.ui.screens.LocalChrome
import com.gugaart.ui.theme.Guga
import com.gugugaga.app.player.PlayerSnapshot
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.ds.physics.pressGraphics
import com.gugugaga.ds.physics.pressable
import com.gugugaga.ds.physics.rememberPressState








@Composable
fun EpisodePanel(snap: PlayerSnapshot, chapters: (@Composable () -> Unit)? = null) {
    val g = LocalGraph.current
    val colors = Guga.colors
    val t = Guga.player
    val eps = LocalPlayerEpisodes.current
    Column(Modifier.fillMaxSize().testTag("panel-eps")) {
        val season = eps?.season?.number?.let { "第 $it 季 · " }.orEmpty()
        var onChapters by remember { mutableStateOf(false) }

        LaunchedEffect(chapters == null) { if (chapters == null) onChapters = false }
        val tab = if (onChapters && chapters != null) PlayerPanel.Chapters else PlayerPanel.Eps

        val leaving = changingItem(snap)
        val had = remember { booleanArrayOf(false) }
        SideEffect { if (!leaving) had[0] = chapters != null }
        val both = chapters != null || leaving && had[0]
        val kicker = if (tab == PlayerPanel.Eps) season else snap.item?.let { e -> e.indexNumber?.let { episodeWord(it, e.name) + " · " } }.orEmpty()
        PanelHeader(tab, kicker = kicker + tab.english, titles = if (!both) null else ({
            Row(Modifier.testTag("panel-eps-tabs"), horizontalArrangement = Arrangement.spacedBy(TITLES_APART * t.k)) {
                for (p in listOf(PlayerPanel.Eps, PlayerPanel.Chapters)) TitleTab(p.word, p == tab, "eps-tab-${p.id}") { onChapters = p == PlayerPanel.Chapters && chapters != null }
            }
        }))
        if (tab == PlayerPanel.Chapters) {
            chapters?.invoke()
            return@Column
        }
        if (eps == null) {

            val current = snap.episodes.indexOfFirst { it.id == snap.itemId }.coerceAtLeast(0)
            val state = rememberLazyListState((current - 2).coerceAtLeast(0))
            LazyColumn(Modifier.fillMaxSize().softEnds(state), state = state) {
                items(snap.episodes.size, key = { snap.episodes[it].id }) { i ->
                    val e = snap.episodes[i]
                    PanelOption(e.name, e.id == snap.itemId, { if (e.id != snap.itemId) g.playEpisode(e.id) }, number = episodeRowNumber(e.indexNumber, e.name.orEmpty(), i + 1))
                }
            }
            return@Column
        }
        if (eps.seasons.size > 1) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(bottom = 8.dp * t.k).testTag("panel-eps-seasons"),
                horizontalArrangement = Arrangement.spacedBy(6.dp * t.k),
            ) {
                for (s in eps.seasons) PanelChip(seasonWord(s), s.id == eps.seasonId, "eps-season-${s.id}") { eps.pickSeason(s.id) }
            }
        }
        val pages = eps.pages
        if (pages.isNotEmpty()) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(bottom = 8.dp * t.k).testTag("panel-eps-pages"),
                horizontalArrangement = Arrangement.spacedBy(6.dp * t.k),
            ) {
                for (p in pages) PanelChip(p.label, p.index == eps.page, "eps-page-${p.index}") { eps.pickPage(p.index) }
            }
        }
        val list = eps.episodes
        when {
            list.isEmpty() -> BasicText(
                when {
                    eps.loading -> "正在加载…"
                    eps.failed -> "加载失败"
                    else -> "暂无分集"
                },
                Modifier.padding(top = 12.dp * t.k),
                style = Guga.song(t.body, color = colors.dim),
            )
            else -> {
                val current = list.indexOfFirst { it.id == snap.itemId }
                val state = rememberLazyListState((current - 1).coerceAtLeast(0))

                LaunchedEffect(eps.seasonId, eps.page) { state.scrollToItem((list.indexOfFirst { it.id == snap.itemId } - 1).coerceAtLeast(0)) }
                BoxWithConstraints(Modifier.fillMaxSize()) {
                    val narrow = maxWidth < NARROW * t.k
                    LazyColumn(Modifier.fillMaxSize().softEnds(state).testTag("panel-eps-list"), state = state) {
                        items(list.size, key = { list[it].id }) { i ->
                            val e = list[i]
                            EpisodeRow(e, e.id == snap.itemId, narrow) { if (e.id != snap.itemId && !e.unaired) g.playEpisode(e.id) }
                        }
                    }
                }
            }
        }
    }
}


fun seasonWord(s: Season): String = if (s.number != null && s.number > 0) "第 ${s.number} 季" else s.name.ifBlank { "特别篇" }


private val NARROW = 220.dp





@Composable
private fun EpisodeRow(e: Title, current: Boolean, narrow: Boolean, onClick: () -> Unit) {
    val colors = Guga.colors
    val t = Guga.player
    val chrome = LocalChrome.current
    val played = chrome.isPlayed(e.id, e.played && e.progress <= 0f)
    val press = rememberPressState()
    val number: @Composable () -> Unit = { e.episodeNo?.let { BasicText(Rules.episodeNo(it), style = Guga.numeral(t.number, if (current) colors.spot else colors.dim), maxLines = 1) } }
    val name: @Composable (Modifier) -> Unit = { m ->
        BasicText(
            e.name.ifEmpty { e.episodeNo?.let { "第 $it 集" } ?: "" }, m,
            style = Guga.song(t.option, if (current) FontWeight.Bold else FontWeight.Normal, if (current) colors.spot else colors.ink),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
    val shot = if (narrow) 72.dp else 88.dp
    Column {
        Column(
            Modifier.fillMaxWidth().heightIn(min = 58.dp * t.k).alpha(if (e.unaired) com.gugaart.ui.theme.GugaColors.UNAVAILABLE_ALPHA else 1f).pressGraphics(press).pressable(press, enabled = !e.unaired, label = e.name, onClick = onClick)
                .padding(vertical = 6.dp * t.k).testTag(if (e.unaired) "panel-ep-unaired" else if (current) "panel-ep-current" else "panel-ep"),
        ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp * t.k)) {
            Box(Modifier.width(shot * t.k).height(shot * 9 / 16 * t.k).background(colors.inkWell).then(if (current) Modifier.border(2.dp, colors.spot) else Modifier)) {
                val still = e.art.still ?: e.art.thumb ?: e.art.backdrop
                if (still != null) CoverImage(still, Modifier.fillMaxSize(), Framing(0.5f, 0.3f))
                if (e.progress > 0f) {
                    Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(3.dp).background(colors.paper.copy(alpha = 0.6f)))
                    Box(Modifier.align(Alignment.BottomStart).fillMaxWidth(e.progress.coerceIn(0f, 1f)).height(3.dp).background(colors.spot))
                }
            }
            Column(Modifier.weight(1f)) {
                if (narrow) number()
                else Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp * t.k)) {
                    number()
                    name(Modifier)
                }
                val sub = listOfNotNull(
                    "播放中".takeIf { current },
                    e.runtimeSec?.let { Rules.minutesOnly(it) },
                    e.pct?.takeIf { !current }?.let { "已看 $it%" } ?: "已看".takeIf { played && !current },
                ).joinToString(" · ")
                if (e.unaired) com.gugaart.ui.components.OutlineTag("未播出", t.note, 1.dp, colors.dim, Modifier.padding(top = 4.dp))
                else if (sub.isNotEmpty()) BasicText(sub, Modifier.padding(top = 2.dp), style = Guga.note(t.note, if (current) colors.spot else colors.faint), maxLines = 1)
            }
        }
        if (narrow) name(Modifier.padding(top = 5.dp * t.k))
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(colors.line))
    }
}


private val TITLES_APART = 16.dp


@Composable
private fun TitleTab(text: String, selected: Boolean, tag: String, onClick: () -> Unit) {
    val press = rememberPressState()
    Box(Modifier.pressGraphics(press).pressable(press, label = text, onClick = onClick).testTag(if (selected) "$tag-on" else tag)) {
        PanelTitle(text, if (selected) Guga.colors.ink else Guga.colors.faint)
    }
}


@Composable
internal fun PanelChip(text: String, selected: Boolean, tag: String, onClick: () -> Unit) {
    val colors = Guga.colors
    val t = Guga.player
    val press = rememberPressState()
    Box(
        Modifier.pressGraphics(press).pressable(press, label = text, onClick = onClick)
            .then(if (selected) Modifier.background(colors.ink) else Modifier.border(1.dp, colors.dim))
            .heightIn(min = 30.dp * t.k).padding(horizontal = 10.dp * t.k).testTag(if (selected) "$tag-on" else tag),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(text, style = Guga.song(t.label, FontWeight.Bold, if (selected) colors.onInk else colors.ink), maxLines = 1)
    }
}

