package com.gugaart.ui.tvbox

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.gugaart.ui.Today
import com.gugaart.ui.components.Chip
import com.gugaart.ui.components.Masthead
import com.gugaart.ui.components.PaperField
import com.gugaart.ui.components.SearchIdleView
import com.gugaart.ui.components.StateView
import com.gugaart.ui.chrome.PhoneTabBarSpec
import com.gugaart.ui.screens.LocalChrome
import com.gugaart.ui.screens.ScrollsToTop
import com.gugaart.ui.screens.StatusBand
import com.gugaart.ui.theme.Guga
import com.gugugaga.app.ui.LocalGraph








@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TvBoxPhoneSearch(q: String?, today: Today) {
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
    val typing = androidx.compose.ui.platform.LocalFocusManager.current
    fun submit(text: String) {
        val wanted = text.trim()
        typing.clearFocus()
        query = wanted
        term = wanted
        if (wanted.isNotEmpty()) recent = memory.add(wanted)
        submission++
    }

    fun submitTyped() {
        val exact = tvBoxExactSuggestion(query, choices)
        if (exact == null && choices.size > 1 && com.gugaart.ui.data.Pinyin.isInitialsQuery(query)) return
        submit(exact ?: query)
    }
    val run = rememberTvBoxSearch(g, sub.id, config, sites, term, submission)
    val grid = rememberSaveable(term, saver = androidx.compose.foundation.lazy.grid.LazyGridState.Saver) {
        androidx.compose.foundation.lazy.grid.LazyGridState(run?.scrollIndex ?: 0, run?.scrollOffset ?: 0)
    }

    val browsing by remember(grid) { derivedStateOf { grid.firstVisibleItemIndex > 0 } }
    val groups = run?.let { r -> remember(r, r.groups, browsing) { r.ordered(browsing) } }.orEmpty()

    val (films, talk) = remember(groups) { tvboxSearchParts(groups) }
    var all by rememberSaveable(term) { mutableStateOf(false) }
    val wall = if (all) groups else films
    LaunchedEffect(grid, run) {
        val r = run ?: return@LaunchedEffect
        snapshotFlow { grid.firstVisibleItemIndex to grid.firstVisibleItemScrollOffset }.collect { (i, o) ->
            r.scrollIndex = i
            r.scrollOffset = o
        }
    }
    val chrome = LocalChrome.current
    val returnPx = with(LocalDensity.current) { PhoneTabBarSpec.RETURN_DP.toPx() }
    LaunchedEffect(grid, chrome, returnPx) {
        snapshotFlow { grid.firstVisibleItemIndex * 2000f + grid.firstVisibleItemScrollOffset }
            .collect { chrome.reportScroll(it, 0f, returnPx) }
    }
    ScrollsToTop { grid.animateScrollToItem(0) }
    val bandSolid by remember { derivedStateOf { grid.firstVisibleItemIndex > 0 || grid.firstVisibleItemScrollOffset > 24 } }
    val siteNames = remember(config) { config?.let { c -> TvBoxNames.of(c).let { names -> c.sites.associate { it.key to names.display(it.name) } } }.orEmpty() }
    val cardW = ((com.gugugaga.ds.theme.LocalWindowDp.current.width - dimens.margin * 2 - 24.dp) / 3) - 0.5.dp
    Box(Modifier.fillMaxSize()) {
        LazyVerticalGrid(
            GridCells.Fixed(3),
            Modifier.fillMaxSize().imePadding().testTag("tvbox-phone-search"),
            state = grid,
            contentPadding = PaddingValues(start = dimens.margin, end = dimens.margin, bottom = 160.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            item(key = "head", span = { GridItemSpan(3) }) {
                Column {
                    Spacer(Modifier.height(dimens.statusBar + 8.dp))
                    Masthead(volume = "", date = "可搜索 ${sites.size} 个站点", title = "搜索", leading = "TVBOX")
                    PaperField(
                        "片名", query, { query = it }, Modifier.padding(top = 16.dp),
                        placeholder = "输入片名搜索", ime = ImeAction.Search, onIme = ::submitTyped,
                        tag = "tvbox-phone-search-field",
                        trailing = { Chip("搜索", true, ::submitTyped) },
                    )
                    if (choices.isNotEmpty()) {
                        Row(Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            BasicText(if (query.isBlank()) "最近搜索" else "搜索建议", Modifier.weight(1f), style = Guga.song(Guga.type.caption, FontWeight.Bold, colors.dim), maxLines = 1)
                            if (query.isBlank()) com.gugaart.ui.components.TextLink("清空", {
                                memory.clear()
                                recent = emptyList()
                            })
                        }
                        FlowRow(Modifier.testTag("tvbox-phone-search-hints"), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            for (name in choices) Chip(name, false, { submit(name) })
                        }
                    }
                    when {
                        term.isBlank() -> if (query.isBlank()) SearchIdleView(seed = today.day)
                        sites.isEmpty() -> StateView("tvbox-search-no-sites", "摊手", "没有可搜索的站点", "在「站点」页开启爬虫后可搜索爬虫站点")
                        else -> {
                            val r = run
                            val line = when {
                                r == null -> "已搜索 0 / ${sites.size} 个站点"
                                !r.finished -> "已搜索 ${r.done} / ${r.total} 个站点"
                                else -> "${r.total} 个站点 · ${wall.size} 部"
                            }
                            val silent = r?.takeIf { it.finished }?.failedCount ?: 0
                            Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                                BasicText(line, Modifier.weight(1f).testTag("tvbox-phone-search-progress"), style = Guga.note(Guga.type.caption, colors.faint), maxLines = 1)
                                if (silent > 0 && groups.isNotEmpty()) com.gugaart.ui.components.TextLink("$silent 个站点无响应 · 重试", { submit(term) })
                            }

                            if (r != null && r.finished && groups.isEmpty()) {
                                if (silent > 0) StateView("tvbox-search-silent", "摊手", "$silent 个站点无响应", "其他站点未找到「${term.trim()}」", action = "重试", onAction = { submit(term) })
                                else StateView("tvbox-search-none", "摊手", "未找到「${term.trim()}」", null)
                            }
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                }
            }
            itemsIndexed(wall, key = { _, x -> x.id }) { _, x ->
                val pic = rememberTvBoxGroupPic(g, config, x)
                PhonePoster(x.name, pic, x.note { siteNames[it] }, cardW, item = x.best.takeIf { it.opensDetail }?.let { TvBoxRef(sub.id, it.siteKey, it.id).routeId }) { openTvBoxGroup(g, sub.id, config, run, x) }
            }
            if (!all && talk.isNotEmpty()) item(key = "talk", span = { GridItemSpan(3) }) { PhoneRow("", "解说、片段", "${talk.size} 条") { all = true } }
        }
        StatusBand(bandSolid, Modifier.align(Alignment.TopCenter))
    }
}
