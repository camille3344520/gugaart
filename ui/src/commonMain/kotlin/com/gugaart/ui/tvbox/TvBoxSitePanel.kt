package com.gugaart.ui.tvbox

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import com.gugaart.ui.tv.fadeEnds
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
import com.gugaart.tvbox.TvBoxSite
import com.gugaart.tvbox.TvBoxSiteKind
import com.gugaart.ui.theme.Guga
import com.gugaart.ui.theme.GugaColors
import com.gugaart.ui.tv.TvBack
import com.gugaart.ui.tv.TvFocusKind
import com.gugaart.ui.tv.TvFocusable
import com.gugaart.ui.tv.TvModal
import com.gugaart.ui.tv.TvServerSpec
import com.gugaart.ui.tv.TvSidePanel
import com.gugaart.ui.tv.TvSpec
import com.gugaart.ui.tv.detail.TvSecHead
import com.gugaart.ui.tv.tv
import com.gugaart.ui.wide.LocalWideNav
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.ds.focus.FocusZoneScope
import com.gugugaga.ds.focus.ZoneRestore
import com.gugugaga.ds.focus.focusZone
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch







const val TV_SITES_ZONE = "tv-sites"


internal object TvBoxSiteLog {
    private val opened = ArrayList<String>()
    private val failed = mutableStateMapOf<String, Boolean>()

    fun open(sub: String, site: String) {
        opened.remove("$sub|$site")
        opened.add(0, "$sub|$site")
        while (opened.size > 40) opened.removeAt(opened.lastIndex)
    }

    fun result(sub: String, site: String, ok: Boolean) {
        if (ok) failed.remove("$sub|$site") else failed["$sub|$site"] = true
    }

    fun failed(sub: String, site: String): Boolean = failed["$sub|$site"] == true
    fun opened(sub: String): List<String> = opened.filter { it.startsWith("$sub|") }.map { it.removePrefix("$sub|") }

    internal fun clear() {
        opened.clear()
        failed.clear()
    }
}


internal class TvBoxSiteGroup(val title: String, val sites: List<TvBoxSite>, val note: String? = null, val lines: List<String> = emptyList())

private val NOTE_DATE = Regex("""(更新|发布|维护).{0,6}20\d{2}[-./年]?\d{1,2}""")
private val NOTE_HEAD = Regex("""^(公告|声明|温馨提示|使用说明|注意事项|订阅说明)""")


internal fun tvboxSiteNote(name: String): Boolean {
    val n = name.trim().dropWhile { !it.isLetterOrDigit() }
    return NOTE_DATE.containsMatchIn(n) || NOTE_HEAD.containsMatchIn(n)
}


private val GROUP_ORDER = listOf("4K", "秒播", "1080P", "磁力", "采集", "网盘", "动漫", "短剧", "听书")
private const val RECENT_MAX = 5
internal const val GROUP_RECENT = "最近"
internal const val GROUP_OTHER = "其他"
internal const val GROUP_NOTES = "订阅里的说明"




internal fun tvboxSiteGroups(sites: List<TvBoxSite>, names: TvBoxNames, recent: List<String>, failed: (String) -> Boolean = { false }): List<TvBoxSiteGroup> {
    val (notes, real) = sites.partition { tvboxSiteNote(it.name) }
    val byKey = real.associateBy { it.key }
    val groups = LinkedHashMap<String, MutableList<TvBoxSite>>()
    for (s in real) {
        val g = names.group(s.name)?.let { if (it.uppercase() in GROUP_ORDER) it.uppercase() else it }
            ?: if (s.kind == TvBoxSiteKind.MyDrive || tvboxSiteVia(s, null) == VIA_DRIVE) VIA_DRIVE else GROUP_OTHER
        groups.getOrPut(g) { ArrayList() } += s
    }
    val lone = groups.filter { (g, list) -> list.size == 1 && g != GROUP_OTHER && g !in GROUP_ORDER }
    for ((g, list) in lone) {
        groups.remove(g)
        groups.getOrPut(GROUP_OTHER) { ArrayList() } += list
    }
    val order = groups.keys.sortedBy { g -> if (g == GROUP_OTHER) Int.MAX_VALUE else GROUP_ORDER.indexOf(g).let { if (it < 0) GROUP_ORDER.size else it } }
    return buildList {
        recent.distinct().mapNotNull(byKey::get).take(RECENT_MAX).takeIf { it.isNotEmpty() }?.let { add(TvBoxSiteGroup(GROUP_RECENT, it)) }
        for (g in order) add(TvBoxSiteGroup(g, groups.getValue(g).sortedBy { failed(it.key) }, note = if (g == "4K") VIA_DRIVE else null))
        if (notes.isNotEmpty()) add(TvBoxSiteGroup(GROUP_NOTES, emptyList(), lines = notes.map { names.display(it.name) }))
    }
}


private sealed interface SiteLine {
    val id: String

    class Head(val group: TvBoxSiteGroup, first: Boolean) : SiteLine {
        override val id = "h-" + group.title
        val top = if (first) 0.dp else 14.dp
    }


    class Cells(val group: String, val at: Int, val sites: List<TvBoxSite>) : SiteLine {
        override val id = "c-$group-$at"
        fun key(i: Int) = "$group-${sites[i].key}"
    }

    class Words(val text: String) : SiteLine {
        override val id = "w-$text"
    }

    data object All : SiteLine {
        override val id = "all"
        const val KEY = "all"
    }
}

private const val PER_LINE = 3

private fun linesOf(groups: List<TvBoxSiteGroup>): List<SiteLine> = buildList {
    for ((n, g) in groups.withIndex()) {
        add(SiteLine.Head(g, n == 0))
        g.sites.chunked(PER_LINE).forEachIndexed { i, row -> add(SiteLine.Cells(g.title, i, row)) }
        g.lines.forEach { add(SiteLine.Words(it)) }
    }
    add(SiteLine.All)
}


@Composable
internal fun BoxScope.TvBoxSitePanel(
    open: Boolean, sub: String, sites: List<TvBoxSite>, names: TvBoxNames, current: String, recent: List<String>,
    onPick: (TvBoxSite) -> Unit, onAll: () -> Unit, onClose: () -> Unit,
) {
    if (open) {
        TvModal()
        TvBack { onClose() }
    }
    TvSidePanel(open, scrim = true) {
        val g = LocalGraph.current
        val colors = Guga.colors
        val scope = rememberCoroutineScope()

        val groups = remember { tvboxSiteGroups(sites, names, recent) { TvBoxSiteLog.failed(sub, it) } }
        val lines = remember(groups) { linesOf(groups) }
        val stops = remember(lines) { lines.indices.filter { lines[it] is SiteLine.Cells || lines[it] is SiteLine.All } }
        fun keys(line: Int): List<String> = when (val l = lines[line]) {
            is SiteLine.Cells -> l.sites.indices.map { "$TV_SITES_ZONE/" + l.key(it) }
            is SiteLine.All -> listOf("$TV_SITES_ZONE/" + SiteLine.All.KEY)
            else -> emptyList()
        }
        val first = remember(lines) { stops.first() }
        val list = rememberLazyListState()
        var at by remember { mutableIntStateOf(0) }
        var column by remember { mutableIntStateOf(0) }
        var foot by remember { mutableStateOf("") }
        val all = sites.count { !tvboxSiteNote(it.name) }

        fun go(stop: Int, col: Int, keep: Boolean = false) {
            val line = stops[stop]
            val k = keys(line).let { it[col.coerceAtMost(it.lastIndex)] }
            at = stop
            if (!keep) column = col
            if (g.focus.request(k)) return
            scope.launch {
                list.scrollToItem((line - 2).coerceAtLeast(0))
                repeat(12) {
                    if (at != stop || g.focus.request(k)) return@launch
                    delay(16)
                }
            }
        }

        LaunchedEffect(Unit) {
            val want = keys(first).first()
            var steady = 0
            repeat(80) {
                if (g.focus.lastFocusedKey?.startsWith("$TV_SITES_ZONE/") == true) {
                    if (++steady >= 4) return@LaunchedEffect
                } else {
                    steady = 0
                    g.focus.request(want)
                }
                delay(16)
            }
        }
        FocusZoneScope(TV_SITES_ZONE) {
            Column(
                Modifier
                    .fillMaxSize()
                    .focusZone(TV_SITES_ZONE, ZoneRestore.Nearest, trap = true, trapActive = { open })
                    .onPreviewKeyEvent { e ->
                        val width = keys(stops[at]).size
                        val col = column.coerceAtMost(width - 1)
                        val go: (() -> Unit) = when (e.key) {
                            Key.DirectionLeft -> ({ if (col == 0) onClose() else go(at, col - 1) })
                            Key.DirectionRight -> ({ if (col < width - 1) go(at, col + 1) })
                            Key.DirectionDown -> ({ if (at < stops.lastIndex) go(at + 1, column, keep = true) })
                            Key.DirectionUp -> ({ if (at > 0) go(at - 1, column, keep = true) })
                            else -> return@onPreviewKeyEvent false
                        }
                        if (e.type == KeyEventType.KeyDown) go()
                        true
                    }
                    .padding(start = TvServerSpec.PAD, end = TvSpec.RIGHT, top = 76.dp, bottom = 40.dp)
                    .testTag("tvbox-site-panel"),
            ) {
                TvSecHead("换站", trailing = "$all 个")
                LazyColumn(Modifier.weight(1f).fillMaxWidth().fadeEnds(list, LocalWideNav.current.tv.sideTone ?: TvServerSpec.PANEL).testTag("tvbox-site-list"), state = list, contentPadding = PaddingValues(top = 18.dp, bottom = 40.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    itemsIndexed(lines, key = { _, l -> l.id }, contentType = { _, l -> l::class }) { _, l ->
                        when (l) {
                            is SiteLine.Head -> Row(Modifier.padding(top = l.top), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                BasicText(l.group.title, style = Guga.song(24.sp, FontWeight.Bold, colors.dim), maxLines = 1)
                                if (l.group.note != null) ViaTags(listOf(l.group.note), colors.dim, colors.seal, 18.sp, 28.dp)
                            }
                            is SiteLine.Cells -> Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                l.sites.forEachIndexed { i, s ->
                                    val bad = remember(s.key) { TvBoxSiteLog.failed(sub, s.key) }
                                    SiteCell(names.label(s.name), s.key == current, bad, l.key(i), { onPick(s) }) {
                                        foot = listOfNotNull(
                                            s.name.trim { !it.isLetterOrDigit() && it !in "()（）[]【】" }, tvboxSiteVia(s, names.group(s.name))?.takeUnless { it in s.name },
                                            if (s.key == current) "正在用" else if (bad) "这次没打开" else null,
                                        ).joinToString(" · ")
                                    }
                                }
                            }
                            is SiteLine.Words -> BasicText(l.text, style = Guga.song(22.sp, color = colors.faint), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            is SiteLine.All -> Box(Modifier.padding(top = 14.dp)) { SiteCell("全部站点", current = false, bad = false, key = SiteLine.All.KEY, onClick = onAll) { foot = "网盘登录、爬虫开关、所有站点" } }
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                BasicText(foot, Modifier.height(32.dp), style = Guga.note(23.sp, colors.dim), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}


@Composable
private fun SiteCell(text: String, current: Boolean, bad: Boolean, key: String, onClick: () -> Unit, onFocus: () -> Unit) {
    val colors = Guga.colors
    TvFocusable(onClick, Modifier.testTag(if (current) "tvbox-site-on" else "tvbox-site"), TvFocusKind.Chip, key, label = text, onFocus = onFocus) { focused ->
        val ink = if (focused) colors.onInk else if (current) colors.seal else colors.ink
        Row(
            Modifier.then(if (focused) Modifier else Modifier.border(1.5.dp, if (current) colors.seal else colors.faint)).size(156.dp, 60.dp).padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (current) Box(Modifier.size(10.dp).background(if (focused) GugaColors.SEAL_ON_INK else colors.seal))
            BasicText(text, Modifier.alpha(if (bad && !focused) 0.55f else 1f), style = Guga.song(26.sp, FontWeight.SemiBold, ink), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
