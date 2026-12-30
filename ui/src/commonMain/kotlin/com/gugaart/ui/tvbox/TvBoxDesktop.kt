package com.gugaart.ui.tvbox

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.gugaart.tvbox.SpiderPan
import com.gugaart.tvbox.TvBoxConfig
import com.gugaart.tvbox.TvBoxSite
import com.gugaart.tvbox.TvBoxSiteKind
import com.gugaart.tvbox.TvHome
import com.gugaart.tvbox.TvVod
import com.gugaart.tvbox.TvVodDetail
import com.gugaart.tvbox.runsOnDesktop
import com.gugaart.ui.Today
import com.gugaart.ui.components.CoverImage
import com.gugaart.ui.components.HatchPlate
import com.gugaart.ui.components.LoadingView
import com.gugaart.ui.components.StateView
import com.gugaart.ui.components.TitleSwap
import com.gugaart.ui.components.rememberFrontRow
import com.gugaart.ui.components.rememberLogoSwap
import com.gugaart.ui.components.typingTarget
import com.gugaart.ui.data.Framing
import com.gugaart.ui.data.Rules
import com.gugaart.ui.desktop.DeskButton
import com.gugaart.ui.desktop.DeskChip
import com.gugaart.ui.desktop.DeskPageHead
import com.gugaart.ui.desktop.DeskSpec
import com.gugaart.ui.desktop.DesktopPage
import com.gugaart.ui.desktop.DesktopSpec
import com.gugaart.ui.desktop.deskFocusRing
import com.gugaart.ui.desktop.hover
import com.gugaart.ui.desktop.hoverLift
import com.gugaart.ui.desktop.rememberHover
import com.gugaart.ui.desktop.rsp
import com.gugaart.ui.theme.Guga
import com.gugaart.ui.wide.LocalWideNav
import com.gugaart.ui.wide.WideTab
import com.gugugaga.app.nav.Route
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.ds.icons.GuguIcon
import com.gugugaga.ds.physics.pressGraphics
import com.gugugaga.ds.physics.pressable
import com.gugugaga.ds.physics.rememberPressState
import com.gugugaga.ds.theme.LocalWindowDp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull








fun tvboxTabLabel(tab: WideTab): String = when (tab) {
    WideTab.Home -> "首页"
    WideTab.Discover -> "直播"
    WideTab.Libs -> "站点"
    WideTab.Me -> "我的"
}


fun kindLabel(k: TvBoxSiteKind): String = when (k) {
    TvBoxSiteKind.CmsXml, TvBoxSiteKind.CmsJson -> "采集站"
    TvBoxSiteKind.Remote -> "远程站"
    TvBoxSiteKind.PanSearch -> "盘搜"
    TvBoxSiteKind.MyDrive -> "我的网盘"
    TvBoxSiteKind.SpiderJar -> "爬虫"
    TvBoxSiteKind.SpiderJs -> "JS 爬虫"
    TvBoxSiteKind.SpiderPy -> "Python 爬虫"
    TvBoxSiteKind.Unknown -> "未知"
}


fun unsupportedNote(site: TvBoxSite): String? = when {
    site.usableHere() -> null
    site.kind == TvBoxSiteKind.SpiderJar && com.gugaart.tvbox.TvBoxSpiders.supported -> "需开启爬虫"
    site.kind == TvBoxSiteKind.SpiderJar -> "仅支持 Android"
    site.kind == TvBoxSiteKind.SpiderJs -> "暂不支持"
    site.kind == TvBoxSiteKind.SpiderPy -> "暂不支持"
    else -> "本设备不支持"
}

private val PANEL_REM = 0.5f



@Composable
fun TvBoxDesktopHome(today: Today) {
    val sub = TvBoxHub.active ?: return
    when (val st = TvBoxHub.states[sub.id]) {
        null, TvBoxState.Loading -> DesktopPage(Modifier.testTag("tvbox-home-loading")) {
            DeskPageHead(sub.name, "TVBOX")
            LoadingView(seed = today.day)
        }
        is TvBoxState.Failed -> DesktopPage(Modifier.testTag("tvbox-home-failed")) {
            DeskPageHead(sub.name, "TVBOX")
            StateView("tvbox-failed", "摊手", "订阅加载失败", st.reason, action = "重试", onAction = { TvBoxHub.load(sub.id, force = true) })
        }
        is TvBoxState.Depot -> TvBoxDepotPicker(sub, st)
        is TvBoxState.Ready -> TvBoxSiteWall(sub, st.config, today)
    }
}


@Composable
private fun TvBoxDepotPicker(sub: TvBoxSub, st: TvBoxState.Depot) {
    val colors = Guga.colors
    DesktopPage(Modifier.testTag("tvbox-depot")) {
        DeskPageHead(sub.name, "DEPOT", count = st.entries.size.toString(), unit = "个", note = "多仓订阅")
        Column(Modifier.padding(horizontal = Guga.dimens.margin)) {
            for ((i, e) in st.entries.withIndex()) {
                TvRow(Rules.episodeNo(i + 1), e.name, null, onClick = { TvBoxHub.pickDepot(sub.id, e.url) })
            }
        }
        if (st.entries.isEmpty()) StateView("tvbox-depot-empty", "摊手", "多仓订阅为空", null)
        Spacer(Modifier.height(Guga.rem(2f)))
    }
}


private class WallPages {
    val items = mutableStateListOf<TvVod>()
    var page by mutableIntStateOf(0)
    var pageCount by mutableIntStateOf(1)
    var loading by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    val more: Boolean get() = page < pageCount && error == null


    val seen = HashSet<String>()


    val fresh: Boolean get() = items.isEmpty() && more

    fun reset() {
        items.clear()
        seen.clear()
        page = 0
        pageCount = 1
        error = null
    }
}


private const val WALL_ENOUGH = 21
private const val WALL_MORE_PAGES = 3


private const val WALL_STALE = 0.35f

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TvBoxSiteWall(sub: TvBoxSub, config: TvBoxConfig, today: Today) {
    val colors = Guga.colors
    val dimens = Guga.dimens
    val win = LocalWindowDp.current
    val graph = LocalGraph.current
    val runnable = remember(config, TvBoxSpiderSwitch.version) { TvBoxHub.browsable(config) }
    val site = TvBoxHub.site(sub.id, config)
    if (site == null) {
        DesktopPage(Modifier.testTag("tvbox-no-site")) {
            DeskPageHead(sub.name, "TVBOX", count = config.sites.size.toString(), unit = "个站点")
            val canSearch = TvBoxHub.searchable(config).isNotEmpty()
            if (canSearch) StateView("tvbox-search-only", "举笔", "此订阅当前仅支持搜索", "浏览站点需使用 Android 设备", action = "搜索", onAction = { graph.nav.navigate(Route.Search()) })
            else StateView("tvbox-no-site", "摊手", "此订阅没有可用站点", "${config.sites.size} 个站点均不支持本设备")
        }
        return
    }
    val source = remember(sub.id, site.key, config) { TvBoxHub.source(sub.id, config, site.key) }
    var home by remember(site.key) { mutableStateOf<TvHome?>(null) }
    var homeError by remember(site.key) { mutableStateOf<String?>(null) }
    var homeTry by remember(site.key) { mutableIntStateOf(0) }
    LaunchedEffect(site.key, homeTry) {
        homeError = null
        home = null
        home = try {
            withTimeoutOrNull(TvBoxHub.HOME_WAIT_MS) { source?.home() } ?: run { homeError = "站点无响应"; null }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            homeError = tvboxPlainError(e.message, "站点访问失败")
            null
        }
    }
    val h = home

    var tid by rememberSaveable(site.key) { mutableStateOf("") }

    var folder by rememberSaveable(site.key) { mutableStateOf<String?>(null) }

    val sourceNow by rememberUpdatedState(source)
    val homeNow by rememberUpdatedState(h)
    val shelf = remember(site.key) { TvBoxRegionShelf(graph, { sourceNow }, { homeNow }) }
    val split = remember(h) { tvboxSplits(h, site.kind == TvBoxSiteKind.MyDrive) }
    var turned by remember(site.key) { mutableStateOf(false) }
    val region = TvBoxRegionPick.now.let { if (turned && !TvBoxRegionPick.chosen) it.other else it }
    val categories = remember(h, split, region) { h?.categories.orEmpty().let { if (split) tvboxShelves(it, region) else it } }

    val firstHome = if (h != null && h.list.isEmpty()) categories.firstOrNull()?.id else null
    val firstRoot = firstHome != null && tid.isEmpty()
    LaunchedEffect(firstRoot) { if (firstRoot) tid = firstHome.orEmpty() }

    LaunchedEffect(categories) {
        if (folder == null && tid.isNotEmpty() && categories.none { it.id == tid } && h?.categories.orEmpty().any { it.id == tid }) tid = firstHome.orEmpty()
    }
    val names = remember(config) { TvBoxNames.of(config) }

    val filters = remember(h, tid) { tvboxFilterGroups(h?.filters?.get(tid)) }
    val picks = rememberTvBoxFilterPicks()
    val here = sub.id + "/" + site.key
    val choice = tvboxFilterChoice(filters, picks[here, tid])
    val chosen = tvboxFilterCount(filters, choice)

    val sided = split && folder == null && !firstRoot && !tvboxOwnArea(filters, choice)
    val want = TvBoxRegionShelf.key(tid, region.takeIf { sided }, choice)
    val pages = remember(site.key, want) { WallPages() }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    fun loadMore() {
        if (pages.loading || !pages.more || want.isEmpty() || source == null || h == null && folder == null) return
        val into = pages
        into.loading = true
        scope.launch {
            try {
                var got = 0
                var left = WALL_MORE_PAGES
                do {
                    val from = into.page + 1
                    val r = shelf.fetch(want, from)

                    val fresh = r.list.filter { into.seen.add(it.id) }
                    val had = into.items.size
                    fun put(list: List<TvVod>) { into.items.addAll(list.drop(into.items.size - had)) }
                    if (sided) put(shelf.sift(want, fresh, ::put)) else put(fresh)
                    got += into.items.size - had
                    into.page = r.page.coerceAtLeast(from)
                    into.pageCount = if (fresh.isEmpty()) into.page else r.pageCount.coerceAtLeast(into.page)
                } while (sided && got < WALL_ENOUGH && into.more && left-- > 0)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                into.error = "此页加载失败"
            } finally {
                into.loading = false
            }
        }
    }
    fun refresh() {
        if (tid.isEmpty()) {
            homeTry++
        } else {
            pages.reset()
            loadMore()
        }
    }
    LaunchedEffect(pages, h != null) { if (want.isNotEmpty()) loadMore() }

    val root = tid.isEmpty() || tid == firstHome
    val nothing = want.isNotEmpty() && pages.items.isEmpty() && !pages.loading && !pages.more && pages.error == null
    LaunchedEffect(nothing, sided, root, chosen) { if (nothing && sided && root && chosen == 0 && !TvBoxRegionPick.chosen && !turned && pages.seen.isNotEmpty()) turned = true }

    val waiting = want.isNotEmpty() && pages.fresh
    val held = remember(site.key) { arrayOf(emptyList<TvVod>()) }
    val shown: List<TvVod> = if (waiting) held[0] else if (want.isEmpty()) h?.list.orEmpty() else pages.items
    androidx.compose.runtime.SideEffect { if (!waiting) held[0] = shown.toList() }
    val fade by androidx.compose.animation.core.animateFloatAsState(if (waiting && shown.isNotEmpty()) WALL_STALE else 1f, androidx.compose.animation.core.tween(200), label = "tvbox-wall-stale")

    val rem = dimens.rem.value
    val contentW = win.width.value - dimens.margin.value * 2
    val cols = DeskSpec.wallColumns(contentW, dimens.gutter.value, rem)
    val cardW = ((contentW - dimens.gutter.value * (cols - 1)) / cols).dp
    val rows = remember(shown.size, cols, shown) { shown.chunked(cols) }
    val list = rememberLazyListState()

    LaunchedEffect(list, rows.size) {
        snapshotFlow { list.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }
            .distinctUntilChanged()
            .collect { last -> if (last >= list.layoutInfo.totalItemsCount - 3) loadMore() }
    }
    val recent = TvBoxHistory.recent(sub.id, 16)

    LazyColumn(Modifier.fillMaxSize().testTag("tvbox-home"), state = list) {
        item("head") {
            Column {
                Spacer(Modifier.height(Guga.rem(DesktopSpec.CONTENT_TOP)))
                DeskPageHead(names.display(site.name), "TVBOX · ${sub.name}", note = kindLabel(site.kind)) {
                    DeskChip("搜索全部站点", { graph.nav.navigate(Route.Search()) }, icon = GuguIcon.Search, tag = "tvbox-search-key")
                }
            }
        }

        if (runnable.size > 1) item("sites") {
            FlowRow(
                Modifier.fillMaxWidth().padding(horizontal = dimens.margin).padding(top = Guga.rem(2f)),
                horizontalArrangement = Arrangement.spacedBy(Guga.rem(1f)),
                verticalArrangement = Arrangement.spacedBy(Guga.rem(1f)),
            ) {
                for (s in runnable) {
                    val label = names.label(s.name)
                    val group = names.group(s.name)
                    val via = tvboxSiteVia(s, group, named = group != null && group in label)
                    DeskChip(if (via == null) label else "$label · $via", { TvBoxHub.pickSite(sub.id, s.key) }, solid = s.key == site.key, tag = if (s.key == site.key) "tvbox-site-on" else "tvbox-site")
                }
            }
        }

        item("tabs") {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = dimens.margin).padding(top = Guga.rem(2.4f), bottom = Guga.rem(1.4f)),
                verticalAlignment = Alignment.Top,
            ) {

                FlowRow(horizontalArrangement = Arrangement.spacedBy(Guga.rem(2.2f)), verticalArrangement = Arrangement.spacedBy(Guga.rem(1f))) {
                    if (split) Row(Modifier.testTag("tvbox-region"), horizontalArrangement = Arrangement.spacedBy(Guga.rem(1.2f))) {
                        for (r in TvBoxRegion.entries) TvTab(r.label, region == r) { TvBoxRegionPick.pick(r) }
                        Box(Modifier.padding(start = Guga.rem(0.6f), top = Guga.rem(0.3f)).size(1.dp, Guga.rem(1.5f)).background(colors.line))
                    }
                    if (firstHome == null) TvTab("推荐", tid.isEmpty()) { tid = ""; folder = null }
                    for (c in categories) TvTab(c.name, tid == c.id) { tid = c.id; folder = null }
                    folder?.takeIf { tid.isNotEmpty() && categories.none { it.id == tid } }?.let { TvTab(it, true) {} }
                }
            }
        }

        if (filters.isNotEmpty()) item("filters") {
            Column(Modifier.fillMaxWidth().padding(horizontal = dimens.margin).padding(bottom = Guga.rem(1.6f)), verticalArrangement = Arrangement.spacedBy(Guga.rem(0.8f))) {
                for (f in filters) {
                    Row(verticalAlignment = Alignment.Top) {
                        BasicText(f.name, Modifier.width(Guga.rem(6f)).padding(end = Guga.rem(0.6f)), style = Guga.song(rsp(1.25f), FontWeight.SemiBold, colors.faint), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(Guga.rem(1.6f)), verticalArrangement = Arrangement.spacedBy(Guga.rem(0.6f))) {
                            for (o in f.options) TvTab(o.name, f.current(choice) == o, small = true) { if (f.current(choice) != o) picks.set(here, tid, choice.picking(f, o.value)) }
                        }
                    }
                }
            }
        }

        if ((tid.isEmpty() || tid == firstHome) && recent.isNotEmpty()) item("recent") {
            Column(Modifier.padding(bottom = Guga.rem(2.4f))) {
                BasicText("继续观看", Modifier.padding(horizontal = dimens.margin).padding(bottom = Guga.rem(1.2f)), style = Guga.song(rsp(1.8f), FontWeight.Black, letterSpacing = 0.08.em))
                LazyRow(Modifier.fillMaxWidth(), rememberFrontRow(recent.map { it.item }), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = dimens.margin), horizontalArrangement = Arrangement.spacedBy(dimens.gutter)) {
                    items(recent, key = { it.item }) { w ->
                        TvPoster(w.name, w.pic, tvboxSeenWords(w), Guga.rem(14f)) {
                            w.route?.let { graph.nav.navigate(it) }
                        }
                    }
                }
            }
        }
        when {
            h == null && homeError != null -> item("err") {
                StateView("tvbox-home-error", "摊手", "站点加载失败", homeError, action = "重试", onAction = { homeTry++ })
            }
            h == null || firstRoot || waiting && shown.isEmpty() -> item("loading") { LoadingView(seed = today.day) }

            shown.isEmpty() && !pages.loading && pages.error != null -> item("failed") {
                val category = categories.firstOrNull { it.id == tid }?.name ?: folder ?: "此分类"
                StateView("tvbox-category-error", "摊手", "${names.display(site.name)}无响应", "「$category」加载失败", action = "重试", onAction = { pages.error = null; loadMore() })
            }
            shown.isEmpty() && !pages.loading && (want.isEmpty() || !pages.more) -> item("empty") {
                val otherSide = region.other.takeIf { sided && pages.seen.isNotEmpty() }
                if (chosen > 0) StateView("tvbox-empty", "摊手", "没有符合条件的影片", tvboxNoMatchLine(filters, choice, otherSide), action = "清除筛选", onAction = { picks.set(here, tid, emptyMap()) })
                else if (otherSide != null) StateView("tvbox-empty", "摊手", "暂无${region.label}影片", "可在上方切换到${region.other.label}", action = "查看${region.other.label}影片", onAction = { TvBoxRegionPick.pick(region.other) })
                else StateView("tvbox-empty", "摊手", if (tid.isEmpty()) "站点首页暂无推荐" else "此分类暂无影片", null)
            }
            else -> {
                items(rows.size, key = { i -> "r$i" }) { i ->
                    Row(Modifier.fillMaxWidth().padding(horizontal = dimens.margin).padding(bottom = Guga.rem(3f)).graphicsLayer { alpha = fade }, horizontalArrangement = Arrangement.spacedBy(dimens.gutter)) {
                        for (v in rows[i]) TvPoster(v.name, v.pic, v.remarks, cardW, find = v.opensDetail) {
                            when {

                                waiting -> {}
                                v.isAction -> TvBoxActionState.trigger(
                                    vod = v,
                                    source = source,
                                    subId = sub.id,
                                    currentSiteKey = site.key,
                                    scope = graph.scope,
                                    nav = graph.nav,
                                    onRefreshList = ::refresh,
                                    copyText = { text -> graph.deps.copyText?.invoke(text) },
                                )

                                v.id.startsWith("msearch:") -> graph.nav.navigate(Route.Search(v.name))
                                v.isFolder -> {
                                    folder = v.name
                                    tid = v.id
                                }
                                else -> {
                                    val ref = TvBoxRef(sub.id, v.siteKey.ifEmpty { site.key }, v.id)
                                    TvBoxDetails.rememberName(ref, v.name)
                                    graph.nav.navigate(Route.Item(ref.routeId))
                                }
                            }
                        }
                    }
                }
                item("foot") {
                    val note = when {
                        waiting -> null
                        pages.loading -> "正在加载第 ${pages.page + 1} 页"
                        pages.error != null -> pages.error!!
                        want.isNotEmpty() && pages.more -> "滚动加载更多 · 第 ${pages.page} / ${pages.pageCount} 页"
                        tid.isNotEmpty() -> "共 ${pages.items.size} 部"
                        else -> null
                    }
                    if (note != null) {
                        Row(Modifier.fillMaxWidth().padding(vertical = Guga.rem(2f)), horizontalArrangement = Arrangement.Center) {
                            BasicText(note, style = Guga.note(rsp(1.2f), colors.faint))
                            if (pages.error != null) {
                                Spacer(Modifier.width(Guga.rem(1.2f)))
                                DeskChip("重试", { pages.error = null; loadMore() }, tag = "tvbox-page-retry")
                            }
                        }
                    }
                }
            }
        }
        item("bottom") { Spacer(Modifier.height(64.dp)) }
    }
}


@Composable
internal fun TvTab(text: String, on: Boolean, small: Boolean = false, onClick: () -> Unit) {
    val colors = Guga.colors
    val press = rememberPressState()
    val hover = rememberHover()
    BasicText(
        text,
        Modifier
            .hover(hover)
            .deskFocusRing(press)
            .pressable(press, label = text, onClick = onClick)
            .drawBehind { if (on) drawLine(colors.spot, Offset(0f, size.height - 0.5.dp.toPx()), Offset(size.width, size.height - 0.5.dp.toPx()), 1.dp.toPx()) }
            .padding(bottom = Guga.rem(0.5f))
            .testTag(if (on) "tvbox-tab-on" else "tvbox-tab-off"),
        style = Guga.song(rsp(if (small) 1.25f else 1.45f), if (on) FontWeight.Black else FontWeight.SemiBold, if (on || hover.over) colors.ink else colors.faint),
        maxLines = 1,
    )
}


@Composable
internal fun TvPoster(name: String, pic: String?, remarks: String?, width: Dp, find: Boolean = true, onOpen: () -> Unit) {
    val colors = Guga.colors
    val press = rememberPressState()
    val hover = rememberHover()
    Column(Modifier.width(width).hover(hover).testTag("tvbox-card")) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .hoverLift(hover)
                .deskFocusRing(press)
                .pressable(press, label = name, onClick = onOpen)
                .pressGraphics(press)
                .border(1.dp, colors.ink.copy(alpha = if (hover.over) 0.5f else 0.2f)),
        ) {
            CoverImage(rememberCardPoster(rememberTvBoxPic(pic), name, find), Modifier.fillMaxSize(), Framing(0.5f, 0.5f)) {
                HatchPlate(Rules.monogram(name, person = false), Modifier.fillMaxSize(), caption = name)
            }
        }
        BasicText(
            name,
            Modifier.padding(top = Guga.rem(1f)),
            style = Guga.song(rsp(1.45f), FontWeight.Bold, if (hover.over) colors.spot else colors.ink, lineHeight = rsp(2f)),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (!remarks.isNullOrBlank()) BasicText(remarks, Modifier.padding(top = Guga.rem(0.4f)), style = Guga.note(rsp(1.15f), colors.faint), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}


@Composable
internal fun TvRow(number: String, name: String, note: String?, dim: Boolean = false, noteSpot: Boolean = false, onClick: (() -> Unit)?) {
    val colors = Guga.colors
    val press = rememberPressState()
    val hover = rememberHover()
    Row(
        Modifier
            .fillMaxWidth()
            .hover(hover)
            .drawBehind { drawLine(colors.line, Offset(0f, size.height - 0.5.dp.toPx()), Offset(size.width, size.height - 0.5.dp.toPx()), 1.dp.toPx()) }
            .then(if (onClick != null) Modifier.deskFocusRing(press).pressable(press, label = name, onClick = onClick) else Modifier)
            .padding(vertical = Guga.rem(1.5f))
            .testTag("tvbox-row"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(number, Modifier.width(Guga.rem(6f)), style = Guga.numeral(rsp(2f), colors.faint), maxLines = 1)
        BasicText(
            name,
            Modifier.weight(1f),
            style = Guga.song(rsp(2f), FontWeight.Black, when {
                dim -> colors.faint
                hover.over && onClick != null -> colors.spot
                else -> colors.ink
            }, letterSpacing = 0.06.em),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (note != null) BasicText(note, Modifier.padding(start = Guga.rem(2f)), style = Guga.song(rsp(1.25f), FontWeight.SemiBold, if (noteSpot) colors.spot else colors.faint), maxLines = 1)
    }
}



@Composable
fun TvBoxDesktopSites(today: Today) {
    val sub = TvBoxHub.active ?: return
    val nav = LocalWideNav.current
    val config = TvBoxHub.config(sub.id)
    DesktopPage(Modifier.testTag("tvbox-sites")) {
        val sites = config?.sites.orEmpty()
        val run = sites.count { it.usableHere() }
        DeskPageHead("站点", "SITES", count = sites.size.takeIf { it > 0 }?.toString(), unit = if (sites.isNotEmpty()) "个" else null, note = if (sites.isNotEmpty()) "可用 $run 个" else null) {
            DeskChip("刷新订阅", { TvBoxHub.load(sub.id, force = true) }, icon = GuguIcon.RotateCw, tag = "tvbox-reload")
        }
        when (val st = TvBoxHub.states[sub.id]) {
            null, TvBoxState.Loading -> LoadingView(seed = today.day)
            is TvBoxState.Failed -> StateView("tvbox-failed", "摊手", "订阅加载失败", st.reason, action = "重试", onAction = { TvBoxHub.load(sub.id, force = true) })
            is TvBoxState.Depot -> StateView("tvbox-depot-hint", "举笔", "多仓订阅", null)
            is TvBoxState.Ready -> Column(Modifier.padding(horizontal = Guga.dimens.margin)) {

                val ordered = sites.sortedBy { if (it.usableHere()) 0 else 1 }
                val current = TvBoxHub.site(sub.id, st.config)?.key
                for ((i, s) in ordered.withIndex()) {
                    val why = unsupportedNote(s)
                    val graph = LocalGraph.current
                    val note = listOfNotNull(kindLabel(s.kind), why ?: when {
                        s.kind == TvBoxSiteKind.PanSearch -> "用于搜索"
                        s.kind == TvBoxSiteKind.MyDrive -> "使用下方网盘"
                        s.key == current -> "使用中"
                        else -> "可用"
                    }).joinToString(" · ")
                    TvRow(Rules.episodeNo(i + 1), s.name, note, dim = why != null, noteSpot = why == null, onClick = when {
                        why != null || s.kind == TvBoxSiteKind.MyDrive -> null
                        s.kind == TvBoxSiteKind.PanSearch -> ({ graph.nav.navigate(Route.Search()) })
                        else -> ({
                            TvBoxHub.pickSite(sub.id, s.key)
                            toSiteHome(nav, graph.nav)
                        })
                    })
                }
            }
        }
        Spacer(Modifier.height(Guga.rem(4f)))
        TvBoxPanSection()
    }
}



@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TvBoxDesktopDetail(ref: TvBoxRef, today: Today) {

    if (PanPlace.parse(ref.site) != null) {
        TvBoxPanFolder(ref, today)
        return
    }
    val colors = Guga.colors
    val dimens = Guga.dimens
    val graph = LocalGraph.current
    var detail by remember(ref.item) { mutableStateOf(TvBoxDetails.get(ref)) }
    var error by remember(ref.item) { mutableStateOf<String?>(null) }
    var attempt by remember(ref.item) { mutableIntStateOf(0) }
    LaunchedEffect(ref.item, attempt, TvBoxHub.states[ref.sub]) {
        if (detail != null) return@LaunchedEffect
        if (TvBoxHub.config(ref.sub) == null) {

            if (TvBoxHub.removed(ref.sub)) error = TvBoxHub.REMOVED else TvBoxHub.load(ref.sub)
            return@LaunchedEffect
        }
        error = null
        detail = try {

            val (used, dd, why) = TvBoxDetails.loadFirstWorking(ref)
            if (dd == null) error = tvboxPlainError(why)
            if (dd != null && used.routeId != ref.item.routeId) {
                graph.nav.replace(Route.Item(used.routeId))
                null
            } else dd
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = tvboxPlainError(e.message, "站点访问失败")
            null
        }
    }
    val d = detail
    if (d == null) {
        DesktopPage(Modifier.testTag("tvbox-detail-loading")) {
            if (error != null) {

                val name = if (error == TvBoxHub.REMOVED) TvBoxDetails.titleOf(ref) ?: TvBoxDetails.knownName(ref) ?: TvBoxHistory.of(ref.item)?.name else null
                StateView("tvbox-detail-error", "摊手", "影片加载失败", error, action = if (name != null) "搜索此影片" else "重试", onAction = {
                    if (name != null) graph.nav.navigate(Route.Search(name)) else attempt++
                })
            } else {
                LoadingView(seed = today.day)
                TvBoxElsewhere.progress(ref)?.let { p ->
                    BasicText("站点不可用，正在查找其他站点 · ${p.done} / ${p.total}", Modifier.padding(top = Guga.rem(1.2f)), style = Guga.note(rsp(1.3f), colors.dim), maxLines = 1)
                }
            }
        }
        return
    }
    LaunchedEffect(ref.item, d) { tvboxRecognise(ref, d) }
    val look = rememberTvBoxArtwork(TvBoxIdentities.lookOf(ref))
    val own = rememberTvBoxPic(d.pic, TvBoxHub.config(ref.sub)?.sites?.firstOrNull { it.key == ref.site }?.api)
    val ownGone = rememberLivePic(remember(own) { listOfNotNull(own) }) >= (if (own == null) 0 else 1)
    val cover = if (!ownGone) own else look?.poster ?: rememberTvBoxFound(graph, d.name, tvboxYear(d.year), if (tvboxSeriesLike(d)) "tv" else "movie")?.url
    val swap = rememberLogoSwap(look?.logo)
    val title = tvboxHeroTitle(TvBoxDetails.displayTitle(ref, d))
    val watch = TvBoxHistory.of(ref.item)
    var line by remember(ref.item) { mutableIntStateOf((ref.line ?: watch?.line ?: 0).coerceIn(0, (d.lines.size - 1).coerceAtLeast(0))) }
    val eps = d.lines.getOrNull(line)?.episodes.orEmpty()
    fun play(l: Int, e: Int) {

        com.gugaart.tvbox.pan.PanLinks.parse(d.lines.getOrNull(l)?.episodes?.getOrNull(e)?.url.orEmpty())?.let { share ->
            openPanShare(graph, share, graph.scope)
            return
        }
        val pos = TvBoxHistory.positionMs(ref.play(l, e))
        graph.nav.navigate(Route.Play(ref.play(l, e).routeId, startMs = pos))
    }
    DesktopPage(Modifier.testTag("tvbox-detail")) {
        Row(Modifier.fillMaxWidth().padding(horizontal = dimens.margin), horizontalArrangement = Arrangement.spacedBy(Guga.rem(4f))) {
            Box(Modifier.width(Guga.rem(26f)).aspectRatio(2f / 3f).border(1.dp, colors.ink.copy(alpha = 0.25f))) {
                CoverImage(cover, Modifier.fillMaxSize(), Framing(0.5f, 0.5f)) {
                    HatchPlate(Rules.monogram(title, person = false), Modifier.fillMaxSize(), caption = title)
                }
            }
            Column(Modifier.weight(1f)) {
                BasicText(TvBoxHub.config(ref.sub)?.sites?.firstOrNull { it.key == ref.site }?.name ?: "", style = Guga.numeral(rsp(1.15f), colors.spot, letterSpacing = 0.2.em), maxLines = 1)
                TitleSwap(swap, Guga.rem(34f), Guga.rem(10f), Modifier.padding(top = Guga.rem(1f))) {
                    BasicText(title, style = Guga.song(rsp(4.4f), FontWeight.Black, letterSpacing = 0.06.em, lineHeight = rsp(5.4f)), maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                val meta = listOfNotNull(title.takeIf { swap.image != null && look?.chinese == false }, d.year?.takeIf { it.isNotBlank() }, d.area?.takeIf { it.isNotBlank() }, d.typeName?.takeIf { it.isNotBlank() }, d.remarks?.takeIf { it.isNotBlank() }).joinToString(" · ")
                if (meta.isNotEmpty()) BasicText(meta, Modifier.padding(top = Guga.rem(1.2f)), style = Guga.song(rsp(1.4f), FontWeight.SemiBold, colors.dim), maxLines = 1, overflow = TextOverflow.Ellipsis)
                d.director?.takeIf { it.isNotBlank() }?.let { BasicText("导演　" + names(it), Modifier.padding(top = Guga.rem(1f)), style = Guga.song(rsp(1.3f), color = colors.dim), maxLines = 1, overflow = TextOverflow.Ellipsis) }
                d.actor?.takeIf { it.isNotBlank() }?.let { BasicText("主演　" + names(it), Modifier.padding(top = Guga.rem(0.5f)), style = Guga.song(rsp(1.3f), color = colors.dim), maxLines = 2, overflow = TextOverflow.Ellipsis) }
                val content = tvboxSynopsis(d.content).ifEmpty { null }
                if (!content.isNullOrBlank()) BasicText(content, Modifier.padding(top = Guga.rem(1.8f)), style = Guga.song(rsp(1.45f), color = colors.ink, lineHeight = rsp(2.4f)), maxLines = 6, overflow = TextOverflow.Ellipsis)
                Row(Modifier.padding(top = Guga.rem(2.4f)), horizontalArrangement = Arrangement.spacedBy(Guga.rem(1.2f)), verticalAlignment = Alignment.CenterVertically) {
                    if (eps.isNotEmpty()) {
                        val resume = watch?.takeIf { it.line == line && it.episode in eps.indices }
                        val label = when {
                            resume != null && eps.size > 1 -> "续看 " + eps[resume.episode].name
                            resume != null -> "续看"
                            else -> "播放"
                        }
                        DeskButton(label, { play(line, resume?.episode ?: 0) }, icon = GuguIcon.Play)
                    }
                    if (TvBoxFavorites.canKeep(ref)) {
                        val on = TvBoxFavorites.has(ref)
                        DeskChip(if (on) "已收藏" else "收藏", { if (!TvBoxFavorites.set(ref, !on)) TvBoxActionState.showToast("收藏失败") }, icon = GuguIcon.Heart, strong = on, tag = "tvbox-detail-fav")
                    }
                    if (d.lines.isEmpty()) BasicText("站点未提供可播放线路", style = Guga.note(rsp(1.3f), colors.faint))
                }
            }
        }
        if (d.lines.isNotEmpty()) {
            Spacer(Modifier.height(Guga.rem(4f)))
            Column(Modifier.padding(horizontal = dimens.margin)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    BasicText("线路", style = Guga.song(rsp(1.8f), FontWeight.Black, letterSpacing = 0.08.em))
                    BasicText("${d.lines.size} 条", Modifier.padding(start = Guga.rem(1.2f)), style = Guga.note(rsp(1.2f), colors.faint))
                }
                Box(Modifier.padding(top = Guga.rem(1f)).fillMaxWidth().height(1.dp).background(colors.ink))
                FlowRow(Modifier.padding(top = Guga.rem(1.6f)), horizontalArrangement = Arrangement.spacedBy(Guga.rem(2.2f)), verticalArrangement = Arrangement.spacedBy(Guga.rem(1f))) {
                    val site = TvBoxWorks.siteOf(ref)
                    val vias = remember(d, site) {
                        val pans = d.lines.map { SpiderPan.detect(it.flag, it.episodes.firstOrNull()?.url) }
                        val drive = site != null && tvboxSearchRole(site) == TvBoxSearchRole.Netdisk || pans.any { it != null }
                        d.lines.mapIndexed { i, l -> tvboxVia(pans[i], l.flag, l.episodes.firstOrNull()?.url, site?.kind, drive) }
                    }
                    for ((i, l) in d.lines.withIndex()) Row(verticalAlignment = Alignment.CenterVertically) {
                        TvTab("${tvboxNameBesideVia(l.flag, listOf(vias[i]))}（${l.episodes.size}）", i == line) { line = i }
                        ViaTags(listOf(vias[i]), colors.dim, colors.spot, rsp(1.05f), Guga.rem(1.8f), Modifier.padding(start = Guga.rem(0.6f)))
                    }
                }
                Spacer(Modifier.height(Guga.rem(2f)))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Guga.rem(1f)), verticalArrangement = Arrangement.spacedBy(Guga.rem(1f))) {
                    for ((i, e) in eps.withIndex()) {
                        val seen = watch != null && watch.line == line && watch.episode == i
                        DeskChip(tvboxFileTitle(e.name).ifEmpty { "第 ${i + 1} 集" }, { play(line, i) }, solid = seen, tag = if (seen) "tvbox-ep-on" else "tvbox-ep")
                    }
                }
            }
        }
    }
}

private val NAME_SEP = Regex("[,，、/|]+|\\s{2,}")
private val HTML_TAG = Regex("<[^>]+>")
private val WHITE = Regex("[\\s\\u3000]+")


internal fun names(s: String): String =
    s.split(NAME_SEP).map { it.trim() }.filter { it.isNotEmpty() }.joinToString(" / ")


internal fun plainText(s: String): String =
    s.replace(HTML_TAG, " ")
        .replace("&nbsp;", " ").replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&#39;", "'")
        .replace(WHITE, " ")
        .trim()




private sealed interface SiteHits {
    data object Waiting : SiteHits
    data class Done(val list: List<TvVod>) : SiteHits
    data object Failed : SiteHits
}

@Composable
fun TvBoxDesktopSearch(q: String?, today: Today) {
    val sub = TvBoxHub.active ?: return
    val config = TvBoxHub.config(sub.id)
    val colors = Guga.colors
    val dimens = Guga.dimens
    val graph = LocalGraph.current
    var query by rememberSaveable { mutableStateOf(q.orEmpty()) }
    var term by rememberSaveable { mutableStateOf(q.orEmpty()) }
    val sites = remember(config, TvBoxSpiderSwitch.version) { config?.let { c -> TvBoxHub.searchable(c) }.orEmpty() }
    val hits = remember(term, sites) { androidx.compose.runtime.mutableStateMapOf<String, SiteHits>() }
    LaunchedEffect(term, sites) {
        if (term.isBlank() || config == null) return@LaunchedEffect
        for (s in sites) hits[s.key] = SiteHits.Waiting
        TvBoxHub.searchAll(sub.id, config, sites, term) { key, list ->
            hits[key] = if (list == null) SiteHits.Failed else SiteHits.Done(list)
        }
    }
    DesktopPage(Modifier.testTag("tvbox-search")) {
        TvSearchField(query, onChange = { query = it }, onSubmit = { term = query.trim() })
        val done = hits.values.count { it !is SiteHits.Waiting }
        val found = sites.mapNotNull { s -> (hits[s.key] as? SiteHits.Done)?.list?.takeIf { it.isNotEmpty() }?.let { s to it } }
        Row(Modifier.padding(horizontal = dimens.margin).padding(top = Guga.rem(1.4f)), verticalAlignment = Alignment.CenterVertically) {
            val line = when {
                config == null -> "订阅尚未加载"
                sites.isEmpty() -> "此订阅没有可搜索的站点"
                term.isBlank() -> "可搜索 ${sites.size} 个站点"
                done < sites.size -> "正在搜索 · $done / ${sites.size} 个站点"
                else -> "已搜索 ${sites.size} 个站点 · ${found.size} 个有结果" + (hits.values.count { it == SiteHits.Failed }.takeIf { it > 0 }?.let { " · $it 个无响应" } ?: "")
            }
            BasicText(line, style = Guga.note(rsp(1.25f), colors.faint))
        }
        if (term.isNotBlank() && done == sites.size && found.isEmpty() && sites.isNotEmpty()) {
            StateView("tvbox-search-none", "摊手", "未找到「$term」", "请更换关键词或切换订阅")
        }
        for ((s, list) in found) {
            Spacer(Modifier.height(Guga.rem(3f)))
            Row(Modifier.padding(horizontal = dimens.margin), verticalAlignment = Alignment.CenterVertically) {
                BasicText(s.name, style = Guga.song(rsp(1.8f), FontWeight.Black, letterSpacing = 0.06.em), maxLines = 1)
                BasicText("${list.size} 部", Modifier.padding(start = Guga.rem(1.2f)), style = Guga.note(rsp(1.2f), colors.faint))
            }
            Box(Modifier.padding(horizontal = dimens.margin).padding(top = Guga.rem(1f), bottom = Guga.rem(1.6f)).fillMaxWidth().height(1.dp).background(colors.line))
            LazyRow(contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = dimens.margin), horizontalArrangement = Arrangement.spacedBy(dimens.gutter)) {
                items(list, key = { it.id }) { v ->
                    TvPoster(v.name, v.pic, v.remarks, Guga.rem(14f)) {
                        when {
                            v.isAction -> TvBoxActionState.trigger(
                                vod = v,
                                source = config?.let { TvBoxHub.source(sub.id, it, s.key) },
                                subId = sub.id,
                                currentSiteKey = s.key,
                                scope = graph.scope,
                                nav = graph.nav,
                                onRefreshList = {},
                                copyText = { text -> graph.deps.copyText?.invoke(text) },
                            )
                            v.id.startsWith("msearch:") -> graph.nav.navigate(Route.Search(v.name))
                            else -> {
                                val ref = TvBoxRef(sub.id, v.siteKey.ifEmpty { s.key }, v.id)
                                TvBoxDetails.rememberName(ref, v.name)
                                graph.nav.navigate(Route.Item(ref.routeId))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TvSearchField(value: String, onChange: (String) -> Unit, onSubmit: () -> Unit) {
    val colors = Guga.colors
    val dimens = Guga.dimens
    val graph = LocalGraph.current
    val field = remember { androidx.compose.ui.focus.FocusRequester() }
    LaunchedEffect(graph.searchFocusTick) { runCatching { field.requestFocus() } }
    Row(
        Modifier
            .padding(horizontal = dimens.margin)
            .fillMaxWidth()
            .height(Guga.rem(6.6f))
            .drawBehind { drawLine(colors.ink, Offset(0f, size.height - 1.dp.toPx()), Offset(size.width, size.height - 1.dp.toPx()), 2.dp.toPx()) },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Guga.rem(1.6f)),
    ) {
        com.gugugaga.ds.icons.Icon(GuguIcon.Search, colors.ink, Guga.rem(2.8f))
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (value.isEmpty()) BasicText("输入片名，搜索全部站点", style = Guga.song(rsp(3.6f), FontWeight.Black, colors.faint), maxLines = 1)
            androidx.compose.foundation.text.BasicTextField(
                value,
                onChange,
                Modifier
                    .fillMaxWidth()
                    .focusRequester(field)
                    .onFocusChanged { com.gugaart.ui.desktop.DesktopKeys.typing = it.isFocused }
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
                cursorBrush = androidx.compose.ui.graphics.SolidColor(colors.spot),
            )
        }
    }
}
