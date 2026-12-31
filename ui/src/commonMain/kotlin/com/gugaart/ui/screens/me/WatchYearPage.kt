package com.gugaart.ui.screens.me

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.gugaart.ui.components.Chip
import com.gugaart.ui.components.ErrorView
import com.gugaart.ui.components.LoadingView
import com.gugaart.ui.components.PosterCard
import com.gugaart.ui.components.Rule
import com.gugaart.ui.components.SectionHeader
import com.gugaart.ui.components.TextLink
import com.gugaart.ui.data.Title
import com.gugaart.ui.data.publicOnly
import com.gugaart.ui.data.rememberLoad
import com.gugaart.ui.data.titleOf
import com.gugaart.ui.desktop.DeskPageHead
import com.gugaart.ui.desktop.DesktopPage
import com.gugaart.ui.desktop.deskFocusFrame
import com.gugaart.ui.desktop.detail.contextClick
import com.gugaart.ui.screens.TitlePage
import com.gugaart.ui.screens.open
import com.gugaart.ui.theme.Guga
import com.gugugaga.app.platform.localUtcOffsetMs
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.core.EmbyClient
import com.gugugaga.core.ItemsRequestOptions
import com.gugugaga.core.currentTimeMillis
import com.gugugaga.ds.theme.UiMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext







val LocalWatchFacts = staticCompositionLocalOf<WatchFacts?> { null }


class YearBook(
    val years: List<Int>,
    val year: Int,

    val sheet: WatchYear?,
    val failed: String?,
    val slow: Boolean,
    val retry: () -> Unit,
    val pick: (Int) -> Unit,
)

@Composable
fun rememberYearBook(): YearBook {
    val g = LocalGraph.current
    val session by g.session.session.collectAsState()
    val account = session?.let { RankStore.accountOf(it.serverId, it.userId) }
    val given = LocalWatchFacts.current
    val shared = RankBoard.facts?.takeIf { RankBoard.factsFor == account }
    val load = rememberLoad("watch-year") { c -> given ?: shared ?: withContext(Dispatchers.Default) { loadWatchFacts(c, ::localUtcOffsetMs) } }
    val facts = given ?: shared ?: load.value
    var picked by remember { mutableStateOf<Int?>(null) }
    val years = remember(facts) { facts?.let(::watchYears).orEmpty() }
    val now = remember(facts) { currentTimeMillis() }
    val thisYear = facts?.localYear(now) ?: com.gugaart.ui.components.civilFromEpochDay(now / 86_400_000L).first
    val year = picked?.takeIf { it in years } ?: defaultYear(years, thisYear, facts?.monthDay(now)?.first ?: 0)
    val sheet = remember(facts, year) { facts?.let { watchYear(it, year) } }
    return YearBook(years, year, sheet, load.failed.takeIf { facts == null }, load.showSkeleton, load::retry) { picked = it }
}


@Composable
fun rememberEntryYear(): Int? {
    val session by LocalGraph.current.session.session.collectAsState()
    val account = session?.let { RankStore.accountOf(it.serverId, it.userId) }
    val facts = LocalWatchFacts.current ?: RankBoard.facts?.takeIf { RankBoard.factsFor == account } ?: return null
    return remember(facts) {
        val now = currentTimeMillis()
        defaultYear(watchYears(facts), facts.localYear(now), facts.monthDay(now).first)
    }
}


suspend fun loadYearTitles(client: EmbyClient, ids: List<String>): Map<String, Title> =
    if (ids.isEmpty()) emptyMap()
    else client.publicOnly(client.getItemsByIds(ids, ItemsRequestOptions(fields = listOf("ProductionYear", "Genres", "ParentId"), enableUserData = false)))
        .map { client.titleOf(it) }.associateBy { it.id }


class YearTitles(val byId: Map<String, Title>, val failed: Boolean, val retry: () -> Unit)

@Composable
fun rememberYearTitles(sheet: WatchYear?): YearTitles {
    val ids = sheet?.takeIf { it.count >= YEAR_FEW }?.shownIds.orEmpty()
    val load = rememberLoad("watch-year-titles", ids.joinToString(",")) { c -> loadYearTitles(c, ids) }
    val got = load.value.orEmpty()
    return YearTitles(got, failed = load.failed != null && ids.none { it in got }, retry = load::retry)
}


@Composable
fun YearNumbers(y: WatchYear, number: TextUnit, label: TextUnit, gap: Dp, modifier: Modifier = Modifier) {
    val colors = Guga.colors
    Column(modifier.testTag("year-numbers")) {
        Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
            for ((n, word) in listOf(y.hours to "小时", y.films to "部电影", y.episodes to "集剧集")) {
                Column {
                    BasicText(n.toString(), style = Guga.numeral(number, colors.spot), maxLines = 1)
                    BasicText(word, style = Guga.song(label, color = colors.dim), maxLines = 1)
                }
            }
        }
    }
}


@Composable
fun YearMonths(y: WatchYear, height: Dp, label: TextUnit, gap: Dp, modifier: Modifier = Modifier) {
    val colors = Guga.colors
    val most = y.months.max().coerceAtLeast(1)
    Row(modifier.fillMaxWidth().testTag("year-months"), horizontalArrangement = Arrangement.spacedBy(gap), verticalAlignment = Alignment.Bottom) {
        y.months.forEachIndexed { i, n ->
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                BasicText(if (n > 0) "$n" else "", style = Guga.numeral(label, colors.dim), maxLines = 1)
                val bar = if (n > 0) (height * (n.toFloat() / most)).coerceAtLeast(4.dp) else 2.dp
                Box(Modifier.padding(top = 4.dp).fillMaxWidth().height(bar).background(if (i + 1 == y.topMonth) colors.spot else if (n > 0) colors.ink.copy(alpha = 0.35f) else colors.line))
                BasicText("${i + 1}", Modifier.padding(top = 6.dp), style = Guga.numeral(label), maxLines = 1)
            }
        }
    }
}


fun yearDayLines(y: WatchYear): List<String> = listOfNotNull(
    y.topMonth?.let { "看得最多的是 $it 月，${y.months[it - 1]} 部 / 集" },
    y.busiestDay?.let { (day, n) -> "单日最多：${yearDayWords(day)}，$n 部 / 集" },
    y.streak.takeIf { it >= 2 }?.let { "最长连续 $it 天有观看" },
)


fun yearScore(r: PlayedRecord): String = r.rating?.let { "★ ${kotlin.math.round(it * 10) / 10.0}" }.orEmpty()


fun yearEnds(y: WatchYear): List<Pair<PlayedRecord, String>> = listOfNotNull(
    y.first?.let { r -> y.firstDay?.let { r to "第一部 · ${yearDayWords(it)}" } },
    y.last?.takeIf { it.id != y.first?.id }?.let { r -> y.lastDay?.let { r to "最近一部 · ${yearDayWords(it)}" } },
)

@Composable
fun WatchYearPage() {
    val g = LocalGraph.current
    val book = rememberYearBook()
    if (Guga.uiMode == UiMode.Desktop) DesktopPage(Modifier.testTag("year-page")) {
        DeskPageHead("年度总结", "YEAR", count = "${book.year}")
        YearBody(book)
    } else TitlePage("我的 · YEAR", "年度总结", onBack = { g.nav.backOrHome() }, tag = "year-page") {
        YearBody(book)
        Spacer(Modifier.height(60.dp))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun YearBody(book: YearBook) {
    val g = LocalGraph.current
    val colors = Guga.colors
    val type = Guga.type
    val margin = Guga.dimens.margin
    val desk = Guga.uiMode == UiMode.Desktop
    val y = book.sheet
    val titles = rememberYearTitles(y)
    Column(Modifier.fillMaxWidth().padding(horizontal = margin).padding(top = 14.dp)) {
        if (book.years.size > 1) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (year in book.years) Box { Chip("$year", selected = year == book.year, onClick = { book.pick(year) }, Modifier.testTag("year-pick-$year")) }
        } else if (!desk) BasicText("${book.year} 年", style = Guga.song(type.row, FontWeight.Black, letterSpacing = 0.1.em), maxLines = 1)
    }
    when {
        y == null && book.failed != null -> ErrorView(book.failed, book.retry, Modifier.padding(horizontal = margin))
        y == null -> if (book.slow) LoadingView()
        y.count == 0 -> BasicText("这一年还没有观看记录", Modifier.padding(horizontal = margin, vertical = 40.dp).testTag("year-empty"), style = Guga.song(type.row, FontWeight.Bold), maxLines = 1)
        else -> {
            YearNumbers(y, if (desk) 64.sp else 44.sp, type.caption, if (desk) 56.dp else 32.dp, Modifier.padding(horizontal = margin, vertical = 22.dp))
            if (y.count >= YEAR_FEW) {
                Rule(Modifier.padding(horizontal = margin))
                SectionHeader("各月", "MONTHS", Modifier.padding(horizontal = margin).padding(top = 22.dp))
                YearMonths(y, if (desk) 140.dp else 96.dp, type.caption, if (desk) 14.dp else 4.dp, Modifier.padding(horizontal = margin).padding(top = 14.dp))
                Column(Modifier.padding(horizontal = margin).padding(top = 14.dp, bottom = 20.dp)) {
                    for (line in yearDayLines(y)) BasicText(line, Modifier.padding(top = 4.dp), style = Guga.song(type.row), maxLines = 2)
                }
                if (y.genres.isNotEmpty()) {
                    Rule(Modifier.padding(horizontal = margin))
                    SectionHeader("常看类型", "GENRES", Modifier.padding(horizontal = margin).padding(top = 22.dp))
                    Column(Modifier.padding(horizontal = margin).padding(top = 8.dp, bottom = 16.dp).testTag("year-genres")) {
                        y.genres.forEachIndexed { i, genre ->
                            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                BasicText("${i + 1}", Modifier.padding(end = 16.dp), style = Guga.numeral(type.row, colors.spot), maxLines = 1)
                                BasicText(genre.name, Modifier.weight(1f), style = Guga.song(type.row, FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                BasicText("${genre.count} 部", style = Guga.song(type.caption, color = colors.dim), maxLines = 1)
                            }
                        }
                    }
                }
                if (titles.failed) Row(Modifier.padding(horizontal = margin, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    BasicText("片名和海报暂时读取不到", style = Guga.song(type.caption, color = colors.dim), maxLines = 1)
                    TextLink("重试", titles.retry, Modifier.padding(start = 14.dp))
                }
                val card = if (desk) 150.dp else 112.dp
                YearRow("评分最高", "TOP RATED", y.best.mapNotNull { r -> titles.byId[r.id]?.let { it to yearScore(r) } }, card)
                YearRow("第一部和最近一部", "FIRST & LAST", yearEnds(y).mapNotNull { (r, line) -> titles.byId[r.shownId]?.let { it to line } }, card)
            }
        }
    }
    BasicText(
        yearFootnote(com.gugaart.ui.tvbox.TvBoxHub.active != null),
        Modifier.padding(horizontal = margin, vertical = 22.dp).testTag("year-note"),
        style = Guga.song(type.caption, color = colors.faint),
        maxLines = 3,
    )
}

@Composable
private fun YearRow(title: String, english: String, items: List<Pair<Title, String>>, card: Dp) {
    if (items.isEmpty()) return
    val g = LocalGraph.current
    val margin = Guga.dimens.margin
    val desk = Guga.uiMode == UiMode.Desktop
    Rule(Modifier.padding(horizontal = margin))
    SectionHeader(title, english, Modifier.padding(horizontal = margin).padding(top = 22.dp))
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = margin).padding(top = 16.dp, bottom = 22.dp), horizontalArrangement = Arrangement.spacedBy(Guga.dimens.gutter)) {
        for ((t, line) in items) PosterCard(t, card, { g.open(t.id) }, if (desk) Modifier.contextClick(t).deskFocusFrame(card * 1.5f) else Modifier, subtitle = line)
    }
}
