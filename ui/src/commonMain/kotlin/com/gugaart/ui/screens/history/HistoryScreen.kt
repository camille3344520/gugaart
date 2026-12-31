package com.gugaart.ui.screens.history

import com.gugaart.ui.presswork.IssueCover
import com.gugaart.ui.presswork.issueSlot
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gugaart.ui.components.ErrorView
import com.gugaart.ui.components.LoadingView
import com.gugaart.ui.components.PictureLine
import com.gugaart.ui.components.Rule
import com.gugaart.ui.components.Skeleton
import com.gugaart.ui.components.StateView
import com.gugaart.ui.components.Thumb
import com.gugaart.ui.data.Kind
import com.gugaart.ui.data.Rules
import com.gugaart.ui.data.Title
import com.gugaart.ui.data.publicOnly
import com.gugaart.ui.data.roomFor
import com.gugaart.ui.data.rememberLoad
import com.gugaart.ui.data.titleOf
import com.gugaart.ui.screens.GroupLabel
import com.gugaart.ui.screens.LocalPageState
import com.gugaart.ui.screens.PageTab
import com.gugaart.ui.screens.TabsRow
import com.gugaart.ui.screens.TitlePage
import com.gugaart.ui.screens.open
import com.gugaart.ui.screens.pageStateOf
import com.gugaart.ui.screens.rememberPresetScroll
import com.gugaart.ui.theme.Guga
import com.gugugaga.app.history.HistoryGroupId
import com.gugugaga.app.history.historyGroupFor
import com.gugugaga.app.nav.Route
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.core.EmbyClient
import com.gugugaga.core.ItemsRequestOptions
import com.gugugaga.core.currentTimeMillis
import com.gugugaga.core.lastPlayedMs
import com.gugugaga.core.mergeHistory
import com.gugugaga.ds.physics.pressGraphics
import com.gugugaga.ds.physics.pressable
import com.gugugaga.ds.physics.rememberPressState


@Immutable
data class HistoryEntry(val title: Title, val playedMs: Long) : com.gugaart.ui.data.HoldsTitles {
    override fun without(hidden: (Title) -> Boolean): HistoryEntry? = takeIf { !hidden(title) }
}


enum class HistoryFilter(val id: String, val label: String) {
    All("all", "全部"), Series("series", "剧集"), Movies("movies", "电影");

    fun accepts(t: Title): Boolean = when (this) {
        All -> true
        Series -> t.kind == Kind.Episode
        Movies -> t.kind == Kind.Movie
    }

    companion object {
        fun of(id: String?): HistoryFilter = entries.firstOrNull { it.id == id } ?: All
    }
}

private val FIELDS = ItemsRequestOptions(fields = listOf("PrimaryImageAspectRatio", "Overview"))




suspend fun loadHistory(client: EmbyClient): List<HistoryEntry> {
    val resume = client.publicOnly(client.getResume(limit = client.roomFor(40, 100), o = FIELDS).items).take(40)
    val played = client.publicOnly(client.getPlayedHistory(0, client.roomFor(60, 200), FIELDS).items).take(60)
    return mergeHistory(resume, played).map { HistoryEntry(client.titleOf(it), lastPlayedMs(it)) }
}


fun groupEntries(entries: List<HistoryEntry>, now: Long, zone: (Long) -> Long): List<Pair<HistoryGroupId, List<HistoryEntry>>> {
    val buckets = LinkedHashMap<HistoryGroupId, MutableList<HistoryEntry>>()
    for (e in entries) buckets.getOrPut(historyGroupFor(e.playedMs, now, zone)) { ArrayList() }.add(e)
    return HistoryGroupId.entries.filter { it in buckets }.map { it to buckets.getValue(it) }
}


fun historyLine(t: Title): String {
    val ep = if (t.kind == Kind.Episode) t.episodeNo?.let { "第 $it 集" } else null
    val state = when {
        t.progress > 0f -> Rules.remaining(t.progress, t.runtimeSec)?.let { "$it · ${t.pct ?: 0}%" } ?: "已看 ${t.pct ?: 0}%"
        t.played -> "已看"
        else -> "未看"
    }
    return listOfNotNull(ep, state).joinToString(" · ")
}


fun kindMark(t: Title): String = if (t.kind == Kind.Movie) "影" else "剧"





@Composable
fun HistoryScreen() {
    val graph = LocalGraph.current
    val colors = Guga.colors
    val dimens = Guga.dimens
    val load = rememberLoad("history") { loadHistory(it) }
    val preset = pageStateOf(LocalPageState.current, "tab")
    var filter by remember { mutableStateOf(HistoryFilter.of(preset)) }
    val all = load.value
    val scroll = rememberPresetScroll()
    TitlePage("记录 · HISTORY", "记录", onBack = { graph.nav.backOrHome() }, barTitle = "记录", scroll = scroll, tag = "history-page") {
        TabsRow(HistoryFilter.entries.map { f -> PageTab(f.id, f.label, all?.count { f.accepts(it.title) }) }, filter.id, { filter = HistoryFilter.of(it) })
        Column(Modifier.padding(horizontal = dimens.margin)) {
            com.gugaart.ui.components.OfflineWord(load, Modifier.padding(top = 14.dp))
            when {
                all == null && load.error != null -> ErrorView(load.error!!, load::retry)
                all == null -> if (load.showSkeleton) {
                    LoadingView()
                    repeat(3) {
                        Skeleton(Modifier.padding(vertical = 14.dp).fillMaxWidth().height(58.dp))
                        Rule()
                    }
                }
                all.isEmpty() -> StateView("state-history-empty", "捧白纸", "暂无观看记录", null, action = "返回首页", onAction = { graph.nav.reset(Route.Home) })
                else -> {
                    val shown = all.filter { filter.accepts(it.title) }
                    if (shown.isEmpty()) {
                        BasicText("暂无记录", Modifier.padding(vertical = 28.dp), style = Guga.song(Guga.type.caption, color = colors.dim))
                    }
                    val now = remember { currentTimeMillis() }
                    groupEntries(shown, now) { com.gugugaga.app.platform.localUtcOffsetMs(it) }.forEachIndexed { i, (group, list) ->
                        GroupLabel(group.label, first = i == 0)
                        for (e in list) {
                            PictureLine(scroll) { HistoryRow(e.title) { graph.open(e.title.id) } }
                            Rule()
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoryRow(t: Title, onClick: () -> Unit) {
    val colors = Guga.colors
    val type = Guga.type
    val press = rememberPressState()
    Row(
        Modifier.fillMaxWidth().heightIn(min = 86.dp).pressGraphics(press).pressable(press, label = t.displayName, onClick = onClick).padding(vertical = 14.dp).testTag("history-row"),
        verticalAlignment = Alignment.CenterVertically,
    ) {

        Box(Modifier.size(30.dp).border(1.dp, colors.spot), contentAlignment = Alignment.Center) {
            BasicText(kindMark(t), style = Guga.song(type.caption * 1.1f, FontWeight.Black, colors.spot), maxLines = 1)
        }
        Column(Modifier.weight(1f).padding(start = 34.dp, end = 12.dp)) {
            BasicText(t.displayName, style = Guga.song(type.row * 1.06f, FontWeight.Bold), maxLines = 2, overflow = TextOverflow.Ellipsis)
            BasicText(historyLine(t), Modifier.padding(top = 5.dp), style = Guga.song(type.caption, color = colors.dim), maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Thumb(t.art.thumb ?: t.art.backdrop, Rules.monogram(t.displayName, person = false), 104.dp, Modifier.issueSlot(remember(t) { IssueCover(t.id, t) }), progress = t.progress)
    }
}
