package com.gugaart.ui.tv.system

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.gugaart.ui.Today
import com.gugaart.ui.data.Title
import com.gugaart.ui.screens.me.YEAR_FEW
import com.gugaart.ui.screens.me.YearBook
import com.gugaart.ui.screens.me.YearMonths
import com.gugaart.ui.screens.me.YearNumbers
import com.gugaart.ui.screens.me.rememberYearBook
import com.gugaart.ui.screens.me.rememberYearTitles
import com.gugaart.ui.screens.me.shownId
import com.gugaart.ui.screens.me.yearDayLines
import com.gugaart.ui.screens.me.yearEnds
import com.gugaart.ui.screens.me.yearFootnote
import com.gugaart.ui.screens.me.yearScore
import com.gugaart.ui.screens.open
import com.gugaart.ui.theme.Guga
import com.gugaart.ui.tv.TvBrowseSpec
import com.gugaart.ui.tv.TvFocusKind
import com.gugaart.ui.tv.TvPageHeader
import com.gugaart.ui.tv.TvSpec
import com.gugaart.ui.tv.detail.TvBlockFocus
import com.gugaart.ui.tv.detail.TvDir
import com.gugaart.ui.tv.detail.TvGroup
import com.gugaart.ui.tv.detail.TvGroups
import com.gugaart.ui.tv.detail.TvGroupsRoot
import com.gugaart.ui.tv.detail.TvPosterCard
import com.gugugaga.app.ui.LocalGraph

private val PAGES = listOf("数字", "月份", "类型", "片单")





fun tvYearEdge(from: String, dir: TvDir, years: Boolean, below: Boolean): String? = when {
    from == "years" && dir == TvDir.Down -> "pages"
    from == "pages" && dir == TvDir.Up && years -> "years"
    from == "pages" && dir == TvDir.Down && below -> "cards"
    from == "cards" && dir == TvDir.Up -> "pages"
    dir == TvDir.Left -> null
    else -> TvGroups.STAY
}


@Composable
fun TvYear(today: Today) {
    val colors = Guga.colors
    val book: YearBook = rememberYearBook()
    val y = book.sheet
    val titles = rememberYearTitles(y)
    val g = LocalGraph.current
    val groups = remember { TvGroups() }
    var page by remember { mutableStateOf(0) }
    val pages = if (y != null && y.count >= YEAR_FEW) PAGES else PAGES.take(1)
    val shown = page.coerceAtMost(pages.lastIndex)
    val best: List<Pair<Title, String>> = if (shown == 3 && y != null) y.best.mapNotNull { r -> titles.byId[r.id]?.let { it to yearScore(r) } } else emptyList()
    val ends: List<Pair<Title, String>> = if (shown == 3 && y != null) yearEnds(y).mapNotNull { (r, line) -> titles.byId[r.shownId]?.let { it to line } } else emptyList()
    val retry: (() -> Unit)? = when {
        y == null && book.failed != null -> book.retry
        shown == 3 && titles.failed -> titles.retry
        else -> null
    }
    val below = retry != null || best.isNotEmpty() || ends.isNotEmpty()
    groups.edge = { from, dir -> tvYearEdge(from, dir, book.years.size > 1, below) }
    val current = groups.current
    LaunchedEffect(current) { current?.removePrefix("year-page-")?.toIntOrNull()?.let { page = it } }

    TvGroupsRoot(groups, Modifier.testTag("tv-year")) {
        Column(Modifier.fillMaxSize()) {
            TvPageHeader("年度总结", "YEAR", today = today, trailing = "${book.year} 年")
            Column(Modifier.fillMaxWidth().padding(start = TvSpec.LEFT, end = TvSpec.RIGHT, top = TvBrowseSpec.WALL_TOP)) {
                if (book.years.size > 1) {
                    val years = book.years.take(8)
                    TvGroup("years", years.map { "year-is-$it" }, default = "year-is-${book.year}")
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        for (year in years) TvYearTab("year-is-$year", "$year", year == book.year, { book.pick(year) })
                    }
                }
                TvGroup("pages", pages.indices.map { "year-page-$it" }, default = "year-page-$shown")
                Row(Modifier.padding(top = 18.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    pages.forEachIndexed { i, name -> TvYearTab("year-page-$i", name, i == shown, { page = i }, default = i == 0) }
                }
                Box(Modifier.padding(top = 22.dp).fillMaxWidth().height(2.dp).background(colors.ink))
                if (below) TvGroup("cards", if (retry != null) listOf("year-retry") else List(best.size + ends.size) { "year-card-$it" })
                Box(Modifier.fillMaxWidth().padding(top = 34.dp).testTag("tv-year-page-$shown")) {
                    when {
                        y == null -> if (book.failed != null) BasicText(book.failed, style = Guga.song(30.sp, color = colors.seal), maxLines = 2)
                        y.count == 0 -> BasicText("这一年还没有观看记录", style = Guga.song(38.sp, FontWeight.Black), maxLines = 1)
                        shown == 0 -> YearNumbers(y, 140.sp, 30.sp, 96.dp)
                        shown == 1 -> Column {
                            YearMonths(y, 320.dp, 24.sp, 24.dp)
                            Row(Modifier.padding(top = 30.dp), horizontalArrangement = Arrangement.spacedBy(48.dp)) {
                                for (line in yearDayLines(y)) BasicText(line, style = Guga.song(28.sp), maxLines = 1)
                            }
                        }
                        shown == 2 -> Column(Modifier.fillMaxWidth(0.6f).testTag("year-genres")) {
                            y.genres.forEachIndexed { i, genre ->
                                Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                                    BasicText("${i + 1}", Modifier.padding(end = 32.dp), style = Guga.numeral(40.sp, colors.spot), maxLines = 1)
                                    BasicText(genre.name, Modifier.weight(1f), style = Guga.song(36.sp, FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    BasicText("${genre.count} 部", style = Guga.song(28.sp, color = colors.dim), maxLines = 1)
                                }
                            }
                        }
                        else -> Row(horizontalArrangement = Arrangement.spacedBy(72.dp)) {
                            TvYearCards("评分最高", best, 0, { g.open(it.id) })
                            TvYearCards("第一部和最近一部", ends, best.size, { g.open(it.id) })
                        }
                    }
                }
                if (retry != null) Row(Modifier.padding(top = 20.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                    if (shown == 3) BasicText("片名和海报暂时读取不到", style = Guga.song(26.sp, color = colors.dim), maxLines = 1)
                    TvYearTab("year-retry", "重试", false, retry)
                }
                if (shown == 0) BasicText(
                    yearFootnote(com.gugaart.ui.tvbox.TvBoxHub.active != null),
                    Modifier.padding(top = 48.dp).testTag("year-note"),
                    style = Guga.song(22.sp, color = colors.faint),
                    maxLines = 2,
                )
            }
        }
    }
}

@Composable
private fun TvYearTab(key: String, label: String, on: Boolean, onClick: () -> Unit, default: Boolean = false) {
    val colors = Guga.colors
    TvBlockFocus(key, onClick, Modifier.testTag("tv-$key"), label = label, default = default, kind = TvFocusKind.Row) { focused ->
        val ink = if (focused) colors.onInk else if (on) colors.spot else colors.ink
        Box(Modifier.height(64.dp).padding(horizontal = 28.dp), contentAlignment = Alignment.Center) {
            BasicText(label, style = Guga.song(28.sp, FontWeight.Bold, ink, letterSpacing = 0.1.em), maxLines = 1)
        }
    }
}

@Composable
private fun TvYearCards(title: String, items: List<Pair<Title, String>>, from: Int, onOpen: (Title) -> Unit) {
    if (items.isEmpty()) return
    Column {
        BasicText(title, Modifier.padding(bottom = 28.dp), style = Guga.song(28.sp, FontWeight.Bold, Guga.colors.spot, letterSpacing = 0.16.em), maxLines = 1)
        Row(horizontalArrangement = Arrangement.spacedBy(TvSpec.POSTER_GAP)) {
            items.forEachIndexed { i, (t, line) -> TvPosterCard(t, "year-card-${from + i}", { onOpen(t) }, subtitle = line, width = 240.dp) }
        }
    }
}
