package com.gugaart.ui.tvbox

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.gugaart.ui.Today
import com.gugaart.ui.components.SearchIdleView
import com.gugaart.ui.components.StateView
import com.gugaart.ui.components.typingTarget
import com.gugaart.ui.data.Pinyin
import com.gugaart.ui.desktop.DeskChip
import com.gugaart.ui.desktop.DeskLink
import com.gugaart.ui.desktop.DeskSpec
import com.gugaart.ui.desktop.DesktopKeys
import com.gugaart.ui.desktop.DesktopSpec
import com.gugaart.ui.desktop.ReportLazyScroll
import com.gugaart.ui.desktop.columnWidth
import com.gugaart.ui.desktop.hover
import com.gugaart.ui.desktop.rememberHover
import com.gugaart.ui.desktop.rsp
import com.gugaart.ui.theme.Guga
import com.gugaart.ui.wide.WhileOnTop
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.ds.icons.GuguIcon
import com.gugugaga.ds.icons.Icon
import com.gugugaga.ds.theme.LocalWindowDp









@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TvBoxDesktopSearch(q: String?, today: Today) {
    val sub = TvBoxHub.active ?: return
    val config = TvBoxHub.config(sub.id)
    val g = LocalGraph.current
    val colors = Guga.colors
    val dimens = Guga.dimens
    var query by rememberSaveable(q) { mutableStateOf(q.orEmpty()) }
    var term by rememberSaveable(q) { mutableStateOf(q.orEmpty()) }
    val spidersOn = TvBoxSpiderSwitch.version
    val sites = remember(config, spidersOn) { config?.let { TvBoxHub.searchSites(it) }.orEmpty() }
    var submission by remember { mutableIntStateOf(0) }
    val memory = remember(g, sub.id) { tvBoxRecentSearches(g.deps.local, sub.id) }
    var recent by remember(sub.id) { mutableStateOf(memory.load()) }
    val pool = remember(sub.id, recent, term) {
        recent + TvBoxHistory.entries.filter { it.sub == sub.id }.map { it.name } + TvBoxSearchStore.knownTitles(sub.id) + TvBoxCatalog.titles(sub.id)
    }
    val choices = remember(query, term, recent, pool) {
        if (query.isBlank()) recent.take(12) else if (query.trim() == term) emptyList() else tvBoxSuggestions(query, pool)
    }
    fun submit(text: String) {
        val wanted = text.trim()
        query = wanted
        term = wanted
        if (wanted.isNotEmpty()) recent = memory.add(wanted)
        submission++
    }

    fun submitTyped() {
        val exact = tvBoxExactSuggestion(query, choices)
        if (exact == null && choices.size > 1 && Pinyin.isInitialsQuery(query)) return
        submit(exact ?: query)
    }
    val field = remember { FocusRequester() }

    LaunchedEffect(g.searchFocusTick) { runCatching { field.requestFocus() } }
    val run = rememberTvBoxSearch(g, sub.id, config, sites, term, submission)
    val list = rememberSaveable(term, saver = LazyListState.Saver) { LazyListState(run?.scrollIndex ?: 0, run?.scrollOffset ?: 0) }
    ReportLazyScroll(list)

    var held by remember { mutableIntStateOf(0) }
    val scrolled by remember(list) { derivedStateOf { list.firstVisibleItemIndex > 0 } }
    val browsing = scrolled || held > 0
    val groups = run?.let { r -> remember(r, r.groups, browsing) { r.ordered(browsing) } }.orEmpty()

    val (films, talk) = remember(groups) { tvboxSearchParts(groups) }
    var all by rememberSaveable(term) { mutableStateOf(false) }
    val wall = if (all) groups else films
    LaunchedEffect(list, run) {
        val r = run ?: return@LaunchedEffect
        snapshotFlow { list.firstVisibleItemIndex to list.firstVisibleItemScrollOffset }.collect { (i, o) ->
            r.scrollIndex = i
            r.scrollOffset = o
        }
    }
    val siteNames = remember(config) { config?.let { c -> TvBoxNames.of(c).let { names -> c.sites.associate { it.key to names.display(it.name) } } }.orEmpty() }
    WhileOnTop {
        DesktopKeys.onEscape = {
            if (query.isNotEmpty() || term.isNotEmpty()) {
                query = ""
                term = ""
                runCatching { field.requestFocus() }
                true
            } else false
        }
        onDispose {
            DesktopKeys.onEscape = null
            DesktopKeys.typing = false
        }
    }
    val contentW = LocalWindowDp.current.width.value - dimens.margin.value * 2
    val cols = DeskSpec.wallColumns(contentW, dimens.gutter.value, dimens.rem.value)
    val cardW = columnWidth(contentW.dp, cols, dimens.gutter)
    val rows = remember(wall, cols) { wall.chunked(cols) }
    val side = Modifier.padding(horizontal = dimens.margin)

    LazyColumn(Modifier.fillMaxSize().testTag("tvbox-search"), state = list, contentPadding = PaddingValues(bottom = 64.dp)) {
        item(key = "top") { Spacer(Modifier.height(Guga.rem(DesktopSpec.CONTENT_TOP))) }
        item(key = "field") {
            TvSearchField(query, field, onChange = { query = it }, onSubmit = ::submitTyped)
        }
        item(key = "progress") {
            val r = run
            val line = when {
                config == null -> "订阅尚未加载"
                term.isBlank() || sites.isEmpty() -> "可搜索 ${sites.size} 个站点"
                r == null -> "已搜索 0 / ${sites.size} 个站点"
                !r.finished -> "已搜索 ${r.done} / ${r.total} 个站点"
                else -> "${r.total} 个站点 · ${wall.size} 部"
            }
            val silent = r?.takeIf { it.finished }?.failedCount ?: 0
            Row(side.fillMaxWidth().padding(top = Guga.rem(1.4f)), verticalAlignment = Alignment.CenterVertically) {
                BasicText(line, Modifier.weight(1f).testTag("tvbox-search-progress"), style = Guga.note(rsp(1.25f), colors.faint), maxLines = 1)
                if (silent > 0 && groups.isNotEmpty()) DeskLink("$silent 个站点无响应 · 重试", { submit(term) }, Modifier.testTag("tvbox-search-retry"))
            }
        }
        if (choices.isNotEmpty()) item(key = "hints") {
            Row(side.fillMaxWidth().padding(top = Guga.rem(2f)).testTag("tvbox-search-hints"), horizontalArrangement = Arrangement.spacedBy(Guga.rem(1.6f))) {
                BasicText(
                    if (query.isBlank()) "最近搜索" else "搜索建议",
                    Modifier.padding(top = Guga.rem(0.6f)),
                    style = Guga.song(rsp(1.3f), FontWeight.Bold, colors.dim),
                    maxLines = 1,
                )
                FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(Guga.rem(1f)), verticalArrangement = Arrangement.spacedBy(Guga.rem(1f))) {
                    for (name in choices) DeskChip(name, { submit(name) }, tag = "tvbox-search-hint")
                }
                if (query.isBlank()) DeskLink("清空", {
                    memory.clear()
                    recent = emptyList()
                }, Modifier.padding(top = Guga.rem(0.6f)).testTag("tvbox-search-forget"))
            }
        }
        when {
            term.isBlank() -> if (query.isBlank()) item(key = "idle") { SearchIdleView(seed = today.day) }
            sites.isEmpty() -> item(key = "no-sites") {
                StateView(
                    "tvbox-search-no-sites", "摊手", "没有可搜索的站点",
                    if (com.gugaart.tvbox.TvBoxSpiders.supported) "在「站点」页开启爬虫后可搜索爬虫站点" else "此订阅没有电脑版可搜索的站点",
                )
            }

            run?.finished == true && groups.isEmpty() -> item(key = "none") {
                val silent = run.failedCount
                if (silent > 0) StateView("tvbox-search-silent", "摊手", "$silent 个站点无响应", "其他站点未找到「$term」", action = "重试", onAction = { submit(term) })
                else StateView("tvbox-search-none", "摊手", "未找到「$term」", "请更换关键词或切换订阅")
            }
        }
        items(count = rows.size) { i ->
            val over = rememberHover()
            var focused by remember { mutableStateOf(false) }
            val holding = over.over || focused
            DisposableEffect(holding) {
                if (holding) held++
                onDispose { if (holding) held-- }
            }
            Row(
                side.fillMaxWidth().hover(over).onFocusChanged { focused = it.hasFocus }.padding(top = Guga.rem(if (i == 0) 3f else DeskSpec.GRID_ROW_GAP)),
                horizontalArrangement = Arrangement.spacedBy(dimens.gutter),
            ) {
                for (x in rows[i]) key(x.id) {
                    val pic = rememberTvBoxGroupPic(g, config, x)
                    TvPoster(x.name, pic, x.note { siteNames[it] }, cardW) { openTvBoxGroup(g, sub.id, config, run, x) }
                }
            }
        }
        if (!all && talk.isNotEmpty()) item(key = "talk") {
            Row(side.padding(top = Guga.rem(3f))) {
                DeskChip("解说、片段", { all = true }, note = "${talk.size} 条", tag = "tvbox-search-talk")
            }
        }
    }
}

@Composable
private fun TvSearchField(value: String, field: FocusRequester, onChange: (String) -> Unit, onSubmit: () -> Unit) {
    val colors = Guga.colors
    val dimens = Guga.dimens
    Row(
        Modifier
            .padding(horizontal = dimens.margin)
            .fillMaxWidth()
            .height(Guga.rem(6.6f))
            .drawBehind { drawLine(colors.ink, Offset(0f, size.height - 1.dp.toPx()), Offset(size.width, size.height - 1.dp.toPx()), 2.dp.toPx()) },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Guga.rem(1.6f)),
    ) {
        Icon(GuguIcon.Search, colors.ink, Guga.rem(2.8f))
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (value.isEmpty()) BasicText("输入片名搜索", style = Guga.song(rsp(3.6f), FontWeight.Black, colors.faint, letterSpacing = 0.02.em), maxLines = 1)
            BasicTextField(
                value,
                onChange,
                Modifier
                    .fillMaxWidth()
                    .focusRequester(field)
                    .onFocusChanged { DesktopKeys.typing = it.isFocused }
                    .typingTarget()
                    .onPreviewKeyEvent { e ->
                        if (e.type == KeyEventType.KeyDown && (e.key == Key.Enter || e.key == Key.NumPadEnter)) {
                            onSubmit()
                            true
                        } else false
                    }
                    .testTag("tvbox-search-field"),
                textStyle = Guga.song(rsp(3.6f), FontWeight.Black),
                singleLine = true,
                cursorBrush = SolidColor(colors.spot),
            )
        }
    }
}
