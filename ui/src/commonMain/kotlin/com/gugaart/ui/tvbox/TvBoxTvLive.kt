package com.gugaart.ui.tvbox

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gugaart.tvbox.TvLiveChannel
import com.gugaart.ui.Today
import com.gugaart.ui.theme.Guga
import com.gugaart.ui.tv.TvChip
import com.gugaart.ui.tv.TvFocusKind
import com.gugaart.ui.tv.TvFocusable
import com.gugaart.ui.tv.TvKeepInView
import com.gugaart.ui.tv.fadeEnds
import com.gugaart.ui.tv.TvPageHeader
import com.gugaart.ui.tv.TvSpec
import com.gugaart.ui.tv.TvStateView
import com.gugaart.ui.tv.rememberTvLitChip
import com.gugaart.ui.wide.LocalWideNav
import com.gugaart.ui.wide.WideTab
import com.gugugaga.app.nav.Route
import com.gugugaga.app.ui.LocalGraph
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull



private val CHANNEL_H = 86.dp
private const val COLUMNS = 4


private fun Modifier.onArrow(key: Key, go: () -> Boolean): Modifier = onPreviewKeyEvent { e -> e.type == KeyEventType.KeyDown && e.key == key && go() }


@Composable
private fun TvChannelCell(no: Int, ch: TvLiveChannel, key: String, default: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val colors = Guga.colors
    TvFocusable(onClick, modifier.fillMaxWidth().height(CHANNEL_H).testTag("tvbox-channel"), TvFocusKind.Row, key, default, label = ch.name) { focused ->
        val ink = if (focused) colors.onInk else colors.ink
        val sub = if (focused) ink.copy(alpha = 0.7f) else colors.dim
        Row(
            Modifier.fillMaxSize().drawBehind { if (!focused) drawLine(colors.line, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx()) }.padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            BasicText(no.toString().padStart(3, '0'), style = Guga.numeral(23.sp, sub), maxLines = 1)
            BasicText(ch.name, Modifier.weight(1f), style = Guga.song(28.sp, FontWeight.Bold, ink), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (ch.urls.size > 1) BasicText("${ch.urls.size} 条线路", style = Guga.note(21.sp, sub), maxLines = 1)
        }
    }
}

@Composable
fun TvBoxTvLive(today: Today) {
    val sub = TvBoxHub.active ?: return
    val config = TvBoxHub.config(sub.id)
    val g = LocalGraph.current
    val nav = LocalWideNav.current
    val subState = TvBoxHub.states[sub.id]
    var index by rememberSaveable(sub.id) { mutableIntStateOf(0) }
    var groups by remember(sub.id, index) { mutableStateOf(TvBoxLives.cached(sub.id, index)) }
    var error by remember(sub.id, index) { mutableStateOf<String?>(null) }
    var attempt by remember(sub.id, index) { mutableIntStateOf(0) }
    var group by rememberSaveable(sub.id, index) { mutableIntStateOf(0) }
    LaunchedEffect(sub.id, index, attempt, config) {
        if (config == null || groups != null || config.lives.isEmpty()) return@LaunchedEffect
        error = null
        groups = try {
            withTimeoutOrNull(20_000) { TvBoxLives.load(sub.id, index) } ?: run { error = "直播源无响应"; null }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = tvboxPlainError(e.message, "无法访问直播源")
            null
        }
    }
    Column(Modifier.fillMaxSize().testTag("tvbox-tv-live")) {
        TvPageHeader("直播", "LIVE", today, trailing = groups?.sumOf { it.channels.size }?.let { "$it 个频道" })
        when {
            subState is TvBoxState.Failed -> TvStateView("tvbox-tv-live-sub-failed", "摊手", "订阅加载失败", subState.reason, action = "重试", onAction = { TvBoxHub.load(sub.id, force = true) })
            subState is TvBoxState.Depot -> TvStateView("tvbox-tv-live-depot", "摊手", "多仓订阅", null, action = "返回首页", onAction = { nav.tab = WideTab.Home })
            config == null -> TvStateView("tvbox-tv-live-loading", "摆稿纸", "正在加载订阅", null, action = "切换订阅", onAction = { com.gugaart.ui.tv.TvServerPanel.show() })
            config.lives.isEmpty() -> TvStateView("tvbox-tv-live-none", "摊手", "此订阅没有直播源", null, action = "返回首页", onAction = { nav.tab = WideTab.Home })
            else -> {
                val gs = groups
                val next = nextLiveSource(index, config.lives.size)
                fun toNext() { next?.let { index = it } }
                val nextWord = NEXT_LIVE_SOURCE.takeIf { next != null }
                val cur = gs?.let { it.getOrNull(group) ?: it.firstOrNull() }

                val sources = rememberTvLitChip(rememberLazyListState())
                val shelf = rememberTvLitChip(key(index) { rememberLazyListState() })
                fun toSource() = config.lives.size > 1 && sources.go(index, "live-src-$index")
                fun toGroup() = gs != null && cur != null && gs.indexOf(cur).let { shelf.go(it, "grp-$it") }
                if (config.lives.size > 1) LazyRow(Modifier.fillMaxWidth().padding(top = 18.dp).onArrow(Key.DirectionDown, ::toGroup), sources.row, contentPadding = PaddingValues(start = TvSpec.LEFT, end = TvSpec.RIGHT), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    itemsIndexed(config.lives) { i, l -> TvChip(l.name, i == index, { index = i }, key = "live-src-$i") }
                }
                when {

                    gs == null && error != null -> TvStateView("tvbox-tv-live-error", "摊手", "直播源加载失败", error, action = "重试", onAction = { attempt++ }, second = nextWord, onSecond = ::toNext)
                    gs == null -> TvStateView("tvbox-tv-live-loading", "摆稿纸", "正在加载频道", null, action = "返回首页", onAction = { nav.tab = WideTab.Home })
                    gs.isEmpty() -> TvStateView("tvbox-tv-live-empty", "摊手", "直播源暂无频道", null, action = "重试", onAction = {

                        groups = null
                        attempt++
                    }, second = nextWord, onSecond = ::toNext)
                    else -> {
                        LazyRow(Modifier.fillMaxWidth().padding(top = 14.dp).onArrow(Key.DirectionUp, ::toSource), shelf.row, contentPadding = PaddingValues(start = TvSpec.LEFT, end = TvSpec.RIGHT), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            itemsIndexed(gs) { i, x -> TvChip(x.name, x === cur, { group = i }, key = "grp-$i", trailing = x.channels.size.toString()) }
                        }

                        key(index, group) {
                            val grid = rememberLazyGridState()
                            val before = gs.takeWhile { it !== cur }.sumOf { it.channels.size }
                            TvKeepInView(CHANNEL_H) {
                                LazyVerticalGrid(
                                    GridCells.Fixed(COLUMNS), Modifier.fillMaxSize().padding(top = 16.dp).fadeEnds(grid, Guga.colors.paper).testTag("tvbox-tv-channels"), grid,
                                    contentPadding = PaddingValues(start = TvSpec.LEFT, end = TvSpec.RIGHT, top = 10.dp, bottom = 60.dp),
                                    horizontalArrangement = Arrangement.spacedBy(28.dp),
                                ) {
                                    itemsIndexed(cur?.channels.orEmpty()) { i, ch ->
                                        TvChannelCell(before + i + 1, ch, "ch-$i", i == 0, if (i < COLUMNS) Modifier.onArrow(Key.DirectionUp, ::toGroup) else Modifier) {
                                            g.nav.navigate(Route.Play(TvBoxRef(sub.id, LIVE_SITE + index, ch.name, line = 0, episode = 0).routeId))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
