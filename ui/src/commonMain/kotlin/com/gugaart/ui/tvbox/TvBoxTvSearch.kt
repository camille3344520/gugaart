package com.gugaart.ui.tvbox

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gugaart.tvbox.TvBoxConfig
import com.gugaart.tvbox.TvVod
import com.gugaart.ui.Today
import com.gugaart.ui.data.Art
import com.gugaart.ui.data.Kind
import com.gugaart.ui.data.Title
import com.gugaart.ui.theme.Guga
import com.gugaart.ui.tv.TvBack
import com.gugaart.ui.tv.TvBrowseSpec
import com.gugaart.ui.tv.TvChip
import com.gugaart.ui.tv.TvFocusKind
import com.gugaart.ui.tv.TvFocusable
import com.gugaart.ui.tv.TvGrid
import com.gugaart.ui.tv.TvGridTail
import com.gugaart.ui.tv.TvPageHeader
import com.gugaart.ui.tv.TvSpec
import com.gugaart.ui.tv.TvStateView
import com.gugaart.ui.tv.phone.PHONE_SEARCH
import com.gugaart.ui.tv.phone.PHONE_WORD
import com.gugaart.ui.tv.phone.TvPhonePanel
import com.gugaart.ui.tv.rememberTvPosterPx
import com.gugaart.ui.tv.system.TvEditText
import com.gugugaga.app.ui.LocalGraph
import kotlinx.coroutines.delay









@Composable
fun TvBoxTvSearch(q: String?, today: Today) {
    val sub = TvBoxHub.active ?: return
    val config = TvBoxHub.config(sub.id)
    val g = LocalGraph.current
    val colors = Guga.colors
    var query by rememberSaveable { mutableStateOf(q.orEmpty()) }
    var term by rememberSaveable { mutableStateOf(q.orEmpty()) }

    val memory = remember(g, sub.id) { tvBoxRecentSearches(g.deps.local, sub.id) }
    var recent by remember(sub.id) { mutableStateOf(memory.load()) }
    var editing by remember { mutableStateOf(q.isNullOrBlank() && term.isBlank() && recent.isEmpty()) }
    val sites = remember(config, TvBoxSpiderSwitch.version) { config?.let { c -> TvBoxHub.searchSites(c) }.orEmpty() }
    var submission by remember { mutableIntStateOf(0) }
    val pool = remember(sub.id, recent, editing) {
        recent + TvBoxHistory.entries.filter { it.sub == sub.id }.map { it.name } +
            TvBoxSearchStore.knownTitles(sub.id) + TvBoxCatalog.titles(sub.id)
    }
    val hints = remember(query, pool) { tvBoxSuggestions(query, pool) }
    val choosing = editing || query.trim() != term || term.isBlank()
    val choices = if (!choosing) emptyList() else if (query.isBlank()) recent else hints
    var focusAfter by remember { mutableStateOf<String?>(null) }

    var phone by remember { mutableStateOf(false) }
    var clearing by remember(query, editing) { mutableStateOf(false) }
    TvBack(enabled = clearing) { clearing = false }
    fun submit(text: String) {
        val wanted = text.trim()
        editing = false
        query = wanted
        term = wanted
        if (wanted.isNotBlank()) {
            recent = memory.add(wanted)
            submission++
        }
        focusAfter = "search-field"
    }

    var offered by remember { mutableStateOf<String?>(null) }
    fun submitInput() {
        val exact = tvBoxExactSuggestion(query, hints)
        if (exact == null && offered != query && tvBoxPicksFromHints(query, hints)) {
            offered = query
            editing = false
            focusAfter = "hint-0"
        } else submit(exact ?: query)
    }
    LaunchedEffect(focusAfter) {
        val target = focusAfter ?: return@LaunchedEffect
        repeat(12) {
            if (g.focus.request(target)) {
                focusAfter = null
                return@LaunchedEffect
            }
            delay(25)
        }
        focusAfter = null
    }
    val run = rememberTvBoxSearch(g, sub.id, config, sites, term, submission)
    val groups = run?.let { r -> remember(r, r.groups, r.browsing) { r.ordered(r.browsing) } }.orEmpty()

    val (films, talk) = remember(groups) { tvboxSearchParts(groups) }
    var all by rememberSaveable(term) { mutableStateOf(false) }
    val wall = if (all) groups else films
    val progress = when {
        choosing || run == null -> if (sites.isNotEmpty()) "可搜索 ${sites.size} 个站点" else null
        !run.finished -> "已搜索 ${run.done} / ${run.total} 个站点"
        run.failedCount > 0 -> "${wall.size} 部 · ${run.failedCount} 个站点无响应"
        else -> "${run.total} 个站点 · ${wall.size} 部"
    }
    Column(Modifier.fillMaxSize().testTag("tvbox-tv-search")) {
        TvPageHeader("搜索", "SEARCH", today, trailing = progress)

        val toFirstCard = Modifier.onPreviewKeyEvent { e ->
            if (editing || e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
            if (com.gugugaga.ds.focus.remoteKeyOf(e.key) != com.gugugaga.ds.focus.RemoteKey.Down) return@onPreviewKeyEvent false
            when {
                choices.isNotEmpty() -> g.focus.request("hint-0")
                choosing || groups.isEmpty() -> false
                else -> g.focus.request("tvbs-" + groups.first().id)
            }
        }
        Row(Modifier.padding(start = TvSpec.LEFT, end = TvSpec.RIGHT, top = 18.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            TvFocusable(
                onClick = { editing = !editing },
                modifier = Modifier.weight(1f).then(toFirstCard).then(if (editing) Modifier.background(colors.paper).border(3.dp, colors.spot) else Modifier.bottomRule()),

                kind = TvFocusKind.Row,
                key = "search-field",
                default = true,
                label = "搜索",

                onFocus = { run?.browsing = false },
            ) { focused ->
                Box(Modifier.fillMaxWidth().height(96.dp).padding(horizontal = 24.dp), contentAlignment = Alignment.CenterStart) {
                    when {
                        editing -> TvEditText(query, { query = it }, false, KeyboardType.Text, ImeAction.Search, ::submitInput) { dir ->
                            editing = false
                            focusAfter = if (dir == com.gugaart.ui.tv.detail.TvDir.Down && choices.isNotEmpty()) "hint-0" else "search-field"
                        }
                        query.isEmpty() -> BasicText("片名或拼音首字母", style = Guga.song(34.sp, FontWeight.Black, if (focused) colors.onInk.copy(alpha = 0.6f) else colors.faint), maxLines = 1)
                        else -> BasicText(query, style = Guga.song(40.sp, FontWeight.Black, if (focused) colors.onInk else colors.ink), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            if (!choosing && run?.finished == true && run.failedCount > 0 && groups.isNotEmpty()) {
                TvChip("重试", false, { submit(term) }, key = "search-retry", trailing = "${run.failedCount} 个站点")
            }
            TvChip("手机输入", false, { editing = false; phone = true }, key = "search-phone")
        }
        if (choices.isNotEmpty()) {
            Row(Modifier.padding(start = TvSpec.LEFT, end = TvSpec.RIGHT, top = 24.dp), verticalAlignment = Alignment.CenterVertically) {
                BasicText(if (query.isBlank()) "最近搜索" else "搜索建议", style = Guga.song(26.sp, FontWeight.SemiBold, colors.dim))

                LazyRow(
                    Modifier.weight(1f).padding(start = 8.dp),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    itemsIndexed(choices) { i, name ->
                        TvChip(name, false, { submit(name) }, key = "hint-$i")
                    }
                    if (query.isBlank()) item {
                        TvChip(if (clearing) "确认清空" else "清空记录", false, {
                            if (clearing) {
                                memory.clear()
                                recent = emptyList()
                                focusAfter = "search-field"
                            }
                            clearing = !clearing
                        }, key = "hint-clear")
                    }
                }
            }
        }
        when {
            choosing -> Unit
            sites.isEmpty() -> TvStateView("tvbox-tv-search-no-sites", "摊手", "没有可搜索的站点", "在「站点」页开启爬虫后可搜索爬虫站点")
            run == null || (groups.isEmpty() && !run.finished) -> TvStateView("tvbox-tv-search-wait", "摆稿纸", "正在搜索「${term.trim()}」", null)
            groups.isEmpty() && run.failedCount > 0 -> TvStateView("tvbox-tv-search-retry", "摊手", "部分站点无响应", null, action = "重试", onAction = { submit(term) })
            groups.isEmpty() -> TvStateView("tvbox-tv-search-none", "摊手", "未找到「${term.trim()}」", null)
            else -> TvBoxSearchWall(run, wall, config, sub.id, hidden = if (all) 0 else talk.size) {
                focusAfter = "tvbs-" + talk.first().id
                all = true
            }
        }
    }
    Box(Modifier.fillMaxSize()) {
        TvPhonePanel(phone, PHONE_SEARCH, onClose = { phone = false; focusAfter = "search-phone" }) { sent ->
            phone = false
            submit(sent.getValue(PHONE_WORD))
            null
        }
    }
}




@Composable
private fun TvBoxSearchWall(run: TvBoxSearchRun, groups: List<TvBoxGroup>, config: TvBoxConfig?, subId: String, hidden: Int, onMore: () -> Unit) {
    val g = LocalGraph.current
    val grid = rememberSaveable(run.query, saver = androidx.compose.foundation.lazy.grid.LazyGridState.Saver) {
        androidx.compose.foundation.lazy.grid.LazyGridState(run.scrollIndex, run.scrollOffset)
    }
    LaunchedEffect(grid, run) {
        snapshotFlow { grid.firstVisibleItemIndex to grid.firstVisibleItemScrollOffset }.collect { (i, o) ->
            run.scrollIndex = i
            run.scrollOffset = o
        }
    }
    val siteNames = remember(config) { config?.let { c -> TvBoxNames.of(c).let { names -> c.sites.associate { it.key to names.display(it.name) } } }.orEmpty() }
    val apis = remember(config) { config?.sites?.associate { it.key to it.api }.orEmpty() }

    val pics = remember(config) { HashMap<TvVod, String?>() }
    val titles = remember(groups, config) {
        val fresh = ArrayList<TvBoxPic>()
        val out = groups.map { x ->
            val pic = x.picVod?.let { v -> pics.getOrPut(v) { tvboxNormalizePic(v.pic, apis[v.siteKey]).also { fresh += it }.url } }
            Title(id = x.id, kind = Kind.Movie, name = x.name, year = x.year, art = Art(poster = pic))
        }
        TvBoxPicHeaders.registerPics(fresh)
        out
    }
    val byId = remember(groups) { groups.associateBy { it.id } }
    val box = rememberTvPosterPx()
    val found = rememberFoundPosters(g, grid, titles)


    val placed = remember(grid) { arrayOfNulls<List<Title>>(1) }
    SideEffect {
        if (!run.browsing && placed[0] !== titles) grid.requestScrollToItem(0)
        placed[0] = titles
    }
    val fromTop = remember(titles) { Any() }
    TvGrid(
        titles,
        TvBrowseSpec.COLUMNS,
        keyPrefix = "tvbs-",
        tag = "tvbox-tv-search-wall",
        state = grid,
        wall = if (run.browsing) run.query else fromTop,
        up = { "search-field" },
        tail = if (hidden == 0) null else TvGridTail("tvbs-more", wide = false) {
            TvFocusable(onMore, Modifier.testTag("tvbox-tv-search-more"), TvFocusKind.Card, "tvbs-more", label = "解说和片段 $hidden 条") { _ ->
                TvDashedCell { TvCellWords("解说、片段", action = "$hidden 条") }
            }
        },
        poster = { it.art.poster ?: found[it.id] },
    ) { _, t ->
        val x = byId[t.id] ?: return@TvGrid
        TvBoxPosterCard(
            t,
            t.art.poster ?: found[t.id],
            x.note { siteNames[it] },
            box,
            key = "tvbs-${t.id}",
            onClick = { openTvBoxGroup(g, subId, config, run, x) },
            raw = true,
            onFocus = {
                run.focusId = x.id
                run.browsing = true
            },
        )
    }
}
