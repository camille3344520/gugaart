package com.gugaart.ui.tvbox

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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

/*
 * TVBox 模式的电脑版面（plan-tvbox.md）。导航四格换成：首页（当前站点：推荐 / 分类 / 筛选 / 海报墙）、直播、站点（所有站点 + 网盘）、我的（不变）。
 * 版式全部用电脑端现成的那一套（页头、纸片、海报、宋体字），只是数据换成站点给的。
 * 站点给的东西都是别人的：图片可能挂、名字可能很长、筛选可能很多——每一处都要能兜住。
 */

/** 导航四格在 TVBox 模式下叫什么。 */
fun tvboxTabLabel(tab: WideTab): String = when (tab) {
    WideTab.Home -> "首页"
    WideTab.Discover -> "直播"
    WideTab.Libs -> "站点"
    WideTab.Me -> "我的"
}

/** 站点种类的中文名（站点列表上写的）。 */
fun kindLabel(k: TvBoxSiteKind): String = when (k) {
    TvBoxSiteKind.CmsXml, TvBoxSiteKind.CmsJson -> "采集站"
    TvBoxSiteKind.Remote -> "远程站"
    TvBoxSiteKind.PanSearch -> "盘搜"
    TvBoxSiteKind.MyDrive -> "我的云盘"
    TvBoxSiteKind.SpiderJar -> "爬虫"
    TvBoxSiteKind.SpiderJs -> "JS 爬虫"
    TvBoxSiteKind.SpiderPy -> "Python 爬虫"
    TvBoxSiteKind.Unknown -> "未知"
}

/** 这个站点在这台上为什么用不了（能用 = null）。 */
fun unsupportedNote(site: TvBoxSite): String? = when {
    site.usableHere() -> null
    site.kind == TvBoxSiteKind.SpiderJar && com.gugaart.tvbox.TvBoxSpiders.supported -> "打开上面的爬虫开关"
    site.kind == TvBoxSiteKind.SpiderJar -> "要在安卓上用"
    site.kind == TvBoxSiteKind.SpiderJs -> "以后支持"
    site.kind == TvBoxSiteKind.SpiderPy -> "这台用不了"
    else -> "这台用不了"
}

private val PANEL_REM = 0.5f

/* ------------------------------------------------------------------ 首页：当前站点 */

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
            StateView("tvbox-failed", "摊手", "订阅没读出来", st.reason, action = "再试一次", onAction = { TvBoxHub.load(sub.id, force = true) })
        }
        is TvBoxState.Depot -> TvBoxDepotPicker(sub, st)
        is TvBoxState.Ready -> TvBoxSiteWall(sub, st.config, today)
    }
}

/** 多仓订阅：先选用哪一仓。 */
@Composable
private fun TvBoxDepotPicker(sub: TvBoxSub, st: TvBoxState.Depot) {
    val colors = Guga.colors
    DesktopPage(Modifier.testTag("tvbox-depot")) {
        DeskPageHead(sub.name, "DEPOT", count = st.entries.size.toString(), unit = "仓", note = "多仓订阅")
        Column(Modifier.padding(horizontal = Guga.dimens.margin)) {
            for ((i, e) in st.entries.withIndex()) {
                TvRow(Rules.episodeNo(i + 1), e.name, null, onClick = { TvBoxHub.pickDepot(sub.id, e.url) })
            }
        }
        if (st.entries.isEmpty()) StateView("tvbox-depot-empty", "摊手", "这个多仓里一仓也没有", null)
        Spacer(Modifier.height(Guga.rem(2f)))
    }
}

/** 一页的状态：列表 + 第几页 / 共几页。 */
private class WallPages {
    val items = mutableStateListOf<TvVod>()
    var page by mutableIntStateOf(0)
    var pageCount by mutableIntStateOf(1)
    var loading by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    val more: Boolean get() = page < pageCount && error == null
}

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
            if (canSearch) StateView("tvbox-search-only", "举笔", "这个订阅在这台上只能搜", "站点要在安卓上用", action = "去搜索", onAction = { graph.nav.navigate(Route.Search()) })
            else StateView("tvbox-no-site", "摊手", "这个订阅里没有这台能用的站点", "${config.sites.size} 个站点都要在安卓上用")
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
            withTimeoutOrNull(TvBoxHub.HOME_WAIT_MS) { source?.home() } ?: run { homeError = "站点没有回应"; null }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            homeError = "站点出错了：" + (e.message ?: "").take(40)
            null
        }
    }
    val h = home
    // 分类：「推荐」= 首页给的那批（没有就是空串）
    var tid by rememberSaveable(site.key) { mutableStateOf("") }
    // 文件夹条目（vod_tag = folder）：当一个分类打开，页签上多一格它的名字
    var folder by rememberSaveable(site.key) { mutableStateOf<String?>(null) }
    val categories = h?.categories.orEmpty()
    val filters = h?.filters?.get(tid).orEmpty()
    var picked by remember(site.key, tid) { mutableStateOf(filters.associate { f -> f.key to (f.options.firstOrNull()?.value ?: "") }) }
    val pages = remember(site.key, tid, picked) { WallPages() }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    fun loadMore() {
        if (pages.loading || !pages.more || tid.isEmpty() || source == null) return
        pages.loading = true
        scope.launch {
            try {
                val r = source.category(tid, pages.page + 1, picked.filterValues { it.isNotEmpty() })
                pages.items.addAll(r.list.filter { v -> pages.items.none { it.id == v.id } })
                pages.page = r.page.coerceAtLeast(pages.page + 1)
                pages.pageCount = if (r.list.isEmpty()) pages.page else r.pageCount.coerceAtLeast(pages.page)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                pages.error = "这一页没取到"
            } finally {
                pages.loading = false
            }
        }
    }
    fun refresh() {
        if (tid.isEmpty()) {
            homeTry++
        } else {
            pages.items.clear()
            pages.page = 0
            pages.pageCount = 1
            pages.error = null
            loadMore()
        }
    }
    LaunchedEffect(pages) { if (tid.isNotEmpty()) loadMore() }
    val shown: List<TvVod> = if (tid.isEmpty()) h?.list.orEmpty() else pages.items

    val rem = dimens.rem.value
    val contentW = win.width.value - dimens.margin.value * 2
    val cols = DeskSpec.wallColumns(contentW, dimens.gutter.value, rem)
    val cardW = ((contentW - dimens.gutter.value * (cols - 1)) / cols).dp
    val rows = remember(shown.size, cols, shown) { shown.chunked(cols) }
    val list = rememberLazyListState()
    // 滚到底前 2 行 = 取下一页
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
                DeskPageHead(site.name, "TVBOX · ${sub.name}", note = kindLabel(site.kind)) {
                    DeskChip("搜索全部站点", { graph.nav.navigate(Route.Search()) }, icon = GuguIcon.Search, tag = "tvbox-search-key")
                }
            }
        }
        // 站点：这台能用的都排出来，点一个换过去
        if (runnable.size > 1) item("sites") {
            FlowRow(
                Modifier.fillMaxWidth().padding(horizontal = dimens.margin).padding(top = Guga.rem(2f)),
                horizontalArrangement = Arrangement.spacedBy(Guga.rem(1f)),
                verticalArrangement = Arrangement.spacedBy(Guga.rem(1f)),
            ) {
                for (s in runnable) DeskChip(s.name, { TvBoxHub.pickSite(sub.id, s.key) }, solid = s.key == site.key, tag = if (s.key == site.key) "tvbox-site-on" else "tvbox-site")
            }
        }
        // 分类
        item("tabs") {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = dimens.margin).padding(top = Guga.rem(2.4f), bottom = Guga.rem(1.4f)),
                verticalAlignment = Alignment.Top,
            ) {
                // 分类可能有三四十个：折行排（电脑上横着滚要按 Shift，不好找）
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Guga.rem(2.2f)), verticalArrangement = Arrangement.spacedBy(Guga.rem(1f))) {
                    TvTab("推荐", tid.isEmpty()) { tid = ""; folder = null }
                    for (c in categories) TvTab(c.name, tid == c.id) { tid = c.id; folder = null }
                    folder?.takeIf { tid.isNotEmpty() && categories.none { it.id == tid } }?.let { TvTab(it, true) {} }
                }
            }
        }
        // 筛选：每一组一行
        if (filters.isNotEmpty()) item("filters") {
            Column(Modifier.fillMaxWidth().padding(horizontal = dimens.margin).padding(bottom = Guga.rem(1.6f)), verticalArrangement = Arrangement.spacedBy(Guga.rem(0.8f))) {
                for (f in filters) {
                    Row(verticalAlignment = Alignment.Top) {
                        BasicText(f.name, Modifier.width(Guga.rem(6f)), style = Guga.song(rsp(1.25f), FontWeight.SemiBold, colors.faint), maxLines = 1)
                        FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(Guga.rem(1.6f)), verticalArrangement = Arrangement.spacedBy(Guga.rem(0.6f))) {
                            for (o in f.options) TvTab(o.name, (picked[f.key] ?: "") == o.value, small = true) { picked = picked + (f.key to o.value) }
                        }
                    }
                }
            }
        }
        // 接着看（只在「推荐」那一格）
        if (tid.isEmpty() && recent.isNotEmpty()) item("recent") {
            Column(Modifier.padding(bottom = Guga.rem(2.4f))) {
                BasicText("接着看", Modifier.padding(horizontal = dimens.margin).padding(bottom = Guga.rem(1.2f)), style = Guga.song(rsp(1.8f), FontWeight.Black, letterSpacing = 0.08.em))
                LazyRow(Modifier.fillMaxWidth(), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = dimens.margin), horizontalArrangement = Arrangement.spacedBy(dimens.gutter)) {
                    items(recent, key = { it.item }) { w ->
                        TvPoster(w.name, w.pic, w.episodeName?.let { "看到 $it" } ?: "接着看", Guga.rem(14f)) {
                            w.playRef?.let { graph.nav.navigate(Route.Play(it.routeId, startMs = w.positionMs.takeIf { ms -> ms > 5_000 })) }
                        }
                    }
                }
            }
        }
        when {
            h == null && homeError != null -> item("err") {
                StateView("tvbox-home-error", "摊手", "这个站点没打开", homeError, action = "再试一次", onAction = { homeTry++ })
            }
            h == null -> item("loading") { LoadingView(seed = today.day) }
            shown.isEmpty() && !pages.loading && (tid.isEmpty() || !pages.more) -> item("empty") {
                StateView("tvbox-empty", "摊手", if (tid.isEmpty()) "这个站点首页没有推荐" else "这一类没有片子", null)
            }
            else -> {
                items(rows.size, key = { i -> "r$i" }) { i ->
                    Row(Modifier.fillMaxWidth().padding(horizontal = dimens.margin).padding(bottom = Guga.rem(3f)), horizontalArrangement = Arrangement.spacedBy(dimens.gutter)) {
                        for (v in rows[i]) TvPoster(v.name, v.pic, v.remarks, cardW) {
                            when {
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
                                // 片单条目（vod_id = msearch:…）：拿片名去所有站搜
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
                        pages.loading -> "正在取第 ${pages.page + 1} 页"
                        pages.error != null -> pages.error!!
                        tid.isNotEmpty() && pages.more -> "往下滚接着取 · 第 ${pages.page} / ${pages.pageCount} 页"
                        tid.isNotEmpty() -> "一共 ${pages.items.size} 部"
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

/** 一格页签（分类 / 筛选）：选中 = 米白 + 专色下划线。 */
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

/** 一张海报：站点给的图（挂了 = 斜纹空版写片名）+ 片名两行 + 一行备注（「更新至 12 集」「HD」）。 */
@Composable
internal fun TvPoster(name: String, pic: String?, remarks: String?, width: Dp, onOpen: () -> Unit) {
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
            CoverImage(pic?.takeIf { it.startsWith("http") }, Modifier.fillMaxSize(), Framing(0.5f, 0.5f)) {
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

/** 一行（站点列表 / 多仓）：编号 + 名字 + 右边一句。 */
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

/* ------------------------------------------------------------------ 站点（片库那一格） */

@Composable
fun TvBoxDesktopSites(today: Today) {
    val sub = TvBoxHub.active ?: return
    val nav = LocalWideNav.current
    val config = TvBoxHub.config(sub.id)
    DesktopPage(Modifier.testTag("tvbox-sites")) {
        val sites = config?.sites.orEmpty()
        val run = sites.count { it.usableHere() }
        DeskPageHead("站点", "SITES", count = sites.size.takeIf { it > 0 }?.toString(), unit = if (sites.isNotEmpty()) "个" else null, note = if (sites.isNotEmpty()) "这台能用 $run 个" else null) {
            DeskChip("重新读订阅", { TvBoxHub.load(sub.id, force = true) }, icon = GuguIcon.RotateCw, tag = "tvbox-reload")
        }
        when (val st = TvBoxHub.states[sub.id]) {
            null, TvBoxState.Loading -> LoadingView(seed = today.day)
            is TvBoxState.Failed -> StateView("tvbox-failed", "摊手", "订阅没读出来", st.reason, action = "再试一次", onAction = { TvBoxHub.load(sub.id, force = true) })
            is TvBoxState.Depot -> StateView("tvbox-depot-hint", "举笔", "多仓订阅", null)
            is TvBoxState.Ready -> Column(Modifier.padding(horizontal = Guga.dimens.margin)) {
                // 能用的在前，其余按订阅里的顺序
                val ordered = sites.sortedBy { if (it.usableHere()) 0 else 1 }
                val current = TvBoxHub.site(sub.id, st.config)?.key
                for ((i, s) in ordered.withIndex()) {
                    val why = unsupportedNote(s)
                    val graph = LocalGraph.current
                    val note = listOfNotNull(kindLabel(s.kind), why ?: when {
                        s.kind == TvBoxSiteKind.PanSearch -> "在搜索里用"
                        s.kind == TvBoxSiteKind.MyDrive -> "就是下面的网盘"
                        s.key == current -> "正在用"
                        else -> "这台能用"
                    }).joinToString(" · ")
                    TvRow(Rules.episodeNo(i + 1), s.name, note, dim = why != null, noteSpot = why == null, onClick = when {
                        why != null || s.kind == TvBoxSiteKind.MyDrive -> null
                        s.kind == TvBoxSiteKind.PanSearch -> ({ graph.nav.navigate(Route.Search()) })
                        else -> ({
                            TvBoxHub.pickSite(sub.id, s.key)
                            nav.tab = WideTab.Home
                        })
                    })
                }
            }
        }
        Spacer(Modifier.height(Guga.rem(4f)))
        TvBoxPanSection()
    }
}

/* ------------------------------------------------------------------ 详情 */

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TvBoxDesktopDetail(ref: TvBoxRef, today: Today) {
    // 网盘的目录（我的网盘 / 分享）：一层层的文件列表，不是片子详情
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
            TvBoxHub.load(ref.sub)
            return@LaunchedEffect
        }
        error = null
        detail = try {
            withTimeoutOrNull(20_000) { TvBoxDetails.load(ref) } ?: run { error = "站点没有回应"; null }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = e.message ?: "站点出错了"
            null
        }
    }
    val d = detail
    if (d == null) {
        DesktopPage(Modifier.testTag("tvbox-detail-loading")) {
            if (error != null) StateView("tvbox-detail-error", "摊手", "这部片没打开", error, action = "再试一次", onAction = { attempt++ })
            else LoadingView(seed = today.day)
        }
        return
    }
    val watch = TvBoxHistory.of(ref.item)
    var line by remember(ref.item) { mutableIntStateOf((ref.line ?: watch?.line ?: 0).coerceIn(0, (d.lines.size - 1).coerceAtLeast(0))) }
    val eps = d.lines.getOrNull(line)?.episodes.orEmpty()
    fun play(l: Int, e: Int) {
        // 这一集其实是网盘分享（夸克 / UC / 阿里的链接）：没登录先弹扫码，再打开分享（tvbox/TvBoxPan.kt）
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
                CoverImage(d.pic?.takeIf { it.startsWith("http") }, Modifier.fillMaxSize(), Framing(0.5f, 0.5f)) {
                    HatchPlate(Rules.monogram(d.name, person = false), Modifier.fillMaxSize(), caption = d.name)
                }
            }
            Column(Modifier.weight(1f)) {
                BasicText(TvBoxHub.config(ref.sub)?.sites?.firstOrNull { it.key == ref.site }?.name ?: "", style = Guga.numeral(rsp(1.15f), colors.spot, letterSpacing = 0.2.em), maxLines = 1)
                BasicText(d.name, Modifier.padding(top = Guga.rem(1f)), style = Guga.song(rsp(4.4f), FontWeight.Black, letterSpacing = 0.06.em, lineHeight = rsp(5.4f)), maxLines = 2, overflow = TextOverflow.Ellipsis)
                val meta = listOfNotNull(d.year?.takeIf { it.isNotBlank() }, d.area?.takeIf { it.isNotBlank() }, d.typeName?.takeIf { it.isNotBlank() }, d.remarks?.takeIf { it.isNotBlank() }).joinToString(" · ")
                if (meta.isNotEmpty()) BasicText(meta, Modifier.padding(top = Guga.rem(1.2f)), style = Guga.song(rsp(1.4f), FontWeight.SemiBold, colors.dim), maxLines = 1, overflow = TextOverflow.Ellipsis)
                d.director?.takeIf { it.isNotBlank() }?.let { BasicText("导演　" + names(it), Modifier.padding(top = Guga.rem(1f)), style = Guga.song(rsp(1.3f), color = colors.dim), maxLines = 1, overflow = TextOverflow.Ellipsis) }
                d.actor?.takeIf { it.isNotBlank() }?.let { BasicText("主演　" + names(it), Modifier.padding(top = Guga.rem(0.5f)), style = Guga.song(rsp(1.3f), color = colors.dim), maxLines = 2, overflow = TextOverflow.Ellipsis) }
                val content = d.content?.let(::plainText)
                if (!content.isNullOrBlank()) BasicText(content, Modifier.padding(top = Guga.rem(1.8f)), style = Guga.song(rsp(1.45f), color = colors.ink, lineHeight = rsp(2.4f)), maxLines = 6, overflow = TextOverflow.Ellipsis)
                Row(Modifier.padding(top = Guga.rem(2.4f)), horizontalArrangement = Arrangement.spacedBy(Guga.rem(1.2f)), verticalAlignment = Alignment.CenterVertically) {
                    if (eps.isNotEmpty()) {
                        val resume = watch?.takeIf { it.line == line && it.episode in eps.indices }
                        val label = when {
                            resume != null && eps.size > 1 -> "接着看 " + eps[resume.episode].name
                            resume != null -> "接着看"
                            else -> "播放"
                        }
                        DeskButton(label, { play(line, resume?.episode ?: 0) }, icon = GuguIcon.Play)
                    }
                    if (d.lines.isEmpty()) BasicText("站点没给能放的线路", style = Guga.note(rsp(1.3f), colors.faint))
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
                    for ((i, l) in d.lines.withIndex()) TvTab("${l.flag}（${l.episodes.size}）", i == line) { line = i }
                }
                Spacer(Modifier.height(Guga.rem(2f)))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Guga.rem(1f)), verticalArrangement = Arrangement.spacedBy(Guga.rem(1f))) {
                    for ((i, e) in eps.withIndex()) {
                        val seen = watch != null && watch.line == line && watch.episode == i
                        DeskChip(e.name.ifBlank { "第 ${i + 1} 集" }, { play(line, i) }, solid = seen, tag = if (seen) "tvbox-ep-on" else "tvbox-ep")
                    }
                }
            }
        }
    }
}

private val NAME_SEP = Regex("[,，、/|]+|\\s{2,}")
private val HTML_TAG = Regex("<[^>]+>")
private val WHITE = Regex("[\\s\\u3000]+")

/** 人名列表：站点用逗号 / 顿号 / 斜杠 / 空格分，统一成「 / 」。 */
internal fun names(s: String): String =
    s.split(NAME_SEP).map { it.trim() }.filter { it.isNotEmpty() }.joinToString(" / ")

/** 站点给的简介常带 HTML（`<p>`、`&nbsp;`）：去掉标签、实体，压空白。 */
internal fun plainText(s: String): String =
    s.replace(HTML_TAG, " ")
        .replace("&nbsp;", " ").replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&#39;", "'")
        .replace(WHITE, " ")
        .trim()

/* ------------------------------------------------------------------ 搜索：所有能搜的站点一起搜 */

/** 一个站点的搜索结果。 */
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
                config == null -> "订阅还没读好"
                sites.isEmpty() -> "这个订阅里没有这台能搜的站点"
                term.isBlank() -> "一起搜 ${sites.size} 个站点"
                done < sites.size -> "正在搜 · 回了 $done / ${sites.size} 个站点"
                else -> "${sites.size} 个站点搜完 · ${found.size} 个有结果" + (hits.values.count { it == SiteHits.Failed }.takeIf { it > 0 }?.let { " · $it 个没回应" } ?: "")
            }
            BasicText(line, style = Guga.note(rsp(1.25f), colors.faint))
        }
        if (term.isNotBlank() && done == sites.size && found.isEmpty() && sites.isNotEmpty()) {
            StateView("tvbox-search-none", "摊手", "没搜到「$term」", "换个词，或者到「站点」换一个订阅。")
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
            if (value.isEmpty()) BasicText("片名，回车搜所有站点", style = Guga.song(rsp(3.6f), FontWeight.Black, colors.faint), maxLines = 1)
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
