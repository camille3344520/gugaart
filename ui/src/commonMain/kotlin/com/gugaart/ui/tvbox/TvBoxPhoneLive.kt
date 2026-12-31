package com.gugaart.ui.tvbox

import com.gugaart.ui.presswork.meltingRail
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.gugaart.ui.Today
import com.gugaart.ui.components.CHIP_SIDE
import com.gugaart.ui.components.Chip
import com.gugaart.ui.components.LoadingView
import com.gugaart.ui.components.Rule
import com.gugaart.ui.components.StateView
import com.gugaart.ui.components.chipStyle
import com.gugaart.ui.theme.Guga
import com.gugugaga.app.nav.Route
import com.gugugaga.app.ui.LocalGraph
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull




private val CHIP_GAP = 8.dp
private val CHIPS_TOP = 14.dp


private const val ROWS_AHEAD = 40





internal class ChipRows(private val count: Int, private val max: Int, private val gap: Int, private val width: (Int) -> Int) {
    private val ends = ArrayList<Int>()


    var size by mutableIntStateOf(0)
        private set

    fun upTo(rows: Int) {
        while (ends.size < rows) {
            var i = ends.lastOrNull() ?: 0
            if (i >= count) break
            var x = width(i++)
            while (i < count) {
                x += gap + width(i)
                if (x > max) break
                i++
            }
            ends += i
        }
        size = ends.size
    }

    fun row(i: Int): IntRange = (if (i == 0) 0 else ends[i - 1]) until ends[i]
}


@Composable
private fun rememberChipRows(names: List<String>, max: Int, list: LazyListState): ChipRows {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val style = chipStyle(false)
    val rows = remember(names, max, density, style, measurer) {
        val side = with(density) { CHIP_SIDE.roundToPx() }
        ChipRows(names.size, max, with(density) { CHIP_GAP.roundToPx() } * 2) { measurer.measure(names[it], style, maxLines = 1).size.width + side * 2 }
            .also { it.upTo(Snapshot.withoutReadObservation { list.firstVisibleItemIndex } + ROWS_AHEAD) }
    }
    LaunchedEffect(rows, list) {
        snapshotFlow { list.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }.collect { rows.upTo(it + ROWS_AHEAD) }
    }
    return rows
}

@Composable
fun TvBoxPhoneLive(today: Today) {
    val sub = TvBoxHub.active ?: return
    val live = rememberTvBoxLivePick(sub)
    val from = live.from
    val index = live.index
    val config = TvBoxHub.config(from)
    val g = LocalGraph.current
    var groups by remember(from, index) { mutableStateOf(TvBoxLives.cached(from, index)) }
    var error by remember(from, index) { mutableStateOf<String?>(null) }
    var attempt by remember(from, index) { mutableIntStateOf(0) }
    var group by rememberSaveable(from, index) { mutableIntStateOf(0) }
    LaunchedEffect(from, index, attempt, config) {
        if (config == null || groups != null || config.lives.isEmpty()) return@LaunchedEffect
        error = null
        groups = try {
            withTimeoutOrNull(20_000) { TvBoxLives.load(from, index) } ?: run { error = "直播源无响应"; null }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = tvboxPlainError(e.message, "无法访问直播源")
            null
        }
    }
    val list = rememberLazyListState()
    val gs = groups.takeIf { config?.lives?.isNotEmpty() == true }
    val cur = gs?.let { it.getOrNull(group) ?: it.firstOrNull() }
    val names = remember(cur) { cur?.channels.orEmpty().map { it.name } }
    val margin = Guga.dimens.margin
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val rows = rememberChipRows(names, constraints.maxWidth - with(LocalDensity.current) { margin.roundToPx() } * 2, list)
        PhoneListPage(
            "直播", "LIVE", list,
            head = {
                when {
                    live.choices.isEmpty() && config == null -> LoadingView(seed = today.day)
                    live.choices.isEmpty() -> StateView("tvbox-live-none", "摊手", "此订阅没有直播源", null)
                    else -> {
                        if (live.choices.size > 1) Row(Modifier.fillMaxWidth().meltingRail().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            for ((i, l) in live.choices.withIndex()) Chip(l.name, i == live.at, { live.pick(i) })
                        }

                        val next = nextLiveSource(live.at, live.choices.size)
                        val nextWord = NEXT_LIVE_SOURCE.takeIf { next != null }
                        val failed = TvBoxHub.states[from] as? TvBoxState.Failed
                        when {
                            config == null && failed != null ->
                                StateView("tvbox-live-error", "摊手", "订阅加载失败", failed.reason, action = "重试", onAction = { TvBoxHub.load(from, force = true) }, second = nextWord, onSecond = { next?.let(live.pick) })
                            config == null -> LoadingView(seed = today.day)
                            gs == null && error != null ->
                                StateView("tvbox-live-error", "摊手", "直播源加载失败", error, action = "重试", onAction = { attempt++ }, second = nextWord, onSecond = { next?.let(live.pick) })
                            gs == null -> LoadingView(seed = today.day)

                            cur == null -> StateView("tvbox-live-empty", "摊手", "直播源暂无频道", null, action = "重试", onAction = { groups = null; attempt++ }, second = nextWord, onSecond = { next?.let(live.pick) })
                            else -> {
                                PhoneTabs(gs.mapIndexed { i, x -> "${x.name}（${x.channels.size}）" to (x === cur) }) { group = it }
                                Rule(strong = true)
                            }
                        }
                    }
                }
            },
        ) {
            items(rows.size, contentType = { "channels" }) { r ->
                Row(Modifier.padding(horizontal = margin).padding(top = if (r == 0) CHIPS_TOP else CHIP_GAP), horizontalArrangement = Arrangement.spacedBy(CHIP_GAP)) {
                    for (i in rows.row(r)) {
                        val name = names[i]
                        Chip(name, false, { g.nav.navigate(Route.Play(TvBoxRef(from, LIVE_SITE + index, name, line = 0, episode = 0).routeId)) }, Modifier.testTag("tvbox-phone-channel"))

                    }
                }
            }
        }
    }
}
