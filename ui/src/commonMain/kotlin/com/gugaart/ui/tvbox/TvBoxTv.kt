package com.gugaart.ui.tvbox

import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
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
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.gugaart.tvbox.TvBoxConfig
import com.gugaart.tvbox.TvHome
import com.gugaart.tvbox.TvVod
import com.gugaart.tvbox.TvVodDetail
import com.gugaart.tvbox.pan.PanKind
import com.gugaart.ui.Today
import com.gugaart.ui.components.CoverImage
import com.gugaart.ui.components.HatchPlate
import com.gugaart.ui.data.Art
import com.gugaart.ui.data.Framing
import com.gugaart.ui.data.Kind
import com.gugaart.ui.data.Rules
import com.gugaart.ui.data.Title
import com.gugaart.ui.theme.Guga
import com.gugaart.ui.tv.TvBack
import com.gugaart.ui.tv.TvBrowseSpec
import com.gugaart.ui.tv.TvButton
import com.gugaart.ui.tv.TvChip
import com.gugaart.ui.tv.TvFocusable
import com.gugaart.ui.tv.TvModal
import com.gugaart.ui.tv.TvPageHeader
import com.gugaart.ui.tv.TvPosterCard
import com.gugaart.ui.tv.TvSnap
import com.gugaart.ui.tv.TvSpec
import com.gugaart.ui.tv.TvStateView
import com.gugaart.ui.tv.tv
import com.gugaart.ui.tv.detail.TvSecHead
import com.gugaart.ui.tv.detail.tvMember
import com.gugaart.ui.tv.system.TvEditText
import com.gugaart.ui.wide.LocalWideNav
import com.gugaart.ui.wide.WideTab
import com.gugugaga.app.nav.Route
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.ds.focus.FocusZoneScope
import com.gugugaga.ds.focus.ZoneRestore
import com.gugugaga.ds.focus.focusZone
import com.gugugaga.ds.icons.GuguIcon
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull

/*
 * TVBox 模式的电视版面（plan-tvbox.md）。版式、焦点、遥控器的规矩全部用电视现成的那一套（TvPageHeader、TvChip、TvPosterCard、TvButton、
 * 侧栏、返回键一层层收）；数据换成站点给的。侧栏在 TVBox 模式下：首页 = 当前站点、发现 → 直播、片库 → 站点（含网盘）、记录 → 看过的。
 * 电视上打字少：订阅地址、搜索词用系统输入法（[TvEditText]，主理人 11-28 定的）；分享链接不在电视上贴。
 */

/** 站点给的一部片 → 电视的海报卡要的 [Title]（id = TVBox 的路由 id，点开走 TVBox 详情）。 */
internal fun TvVod.asTitle(sub: String, fallbackSite: String): Title =
    Title(id = TvBoxRef(sub, siteKey.ifEmpty { fallbackSite }, id).routeId, kind = Kind.Movie, name = name, art = Art(poster = tvboxPicUrl(pic)))

internal fun TvBoxWatch.asTitle(): Title = Title(id = item, kind = Kind.Movie, name = name, art = Art(poster = tvboxPicUrl(pic)))

/**
 * LPD：一面墙的海报——vod_pic 规整（拆头后缀 / 补相对路径 / data:），头登记进侧表给抓取器；
 * 站点没给图的条目用清洗片名（+年）查 TMDB 补一张（缓存）。返回的 [Title] 带可用海报，null 时卡片出纸色占位。
 */
@Composable
internal fun rememberTvBoxWallTitles(g: com.gugugaga.app.AppGraph, shown: List<TvVod>, sub: String, siteKey: String): List<Title> {
    val base = TvBoxHub.config(sub)?.sites?.firstOrNull { it.key == siteKey }?.api
    val pics = remember(shown, base) { shown.associate { it.id to tvboxNormalizePic(it.pic, base) }.also(::registerPics) }
    var extra by remember(sub, siteKey) { mutableStateOf<Map<String, String>>(emptyMap()) }
    LaunchedEffect(shown, base) {
        for (v in shown) {
            if (pics[v.id]?.url == null) {
                val f = tvboxTitleFacts(v.name)
                val url = TvBoxPosters.resolve(g, f.title, f.year, "tv")
                if (url != null) extra = extra + (v.id to url)
            }
        }
    }
    return shown.map { v ->
        val poster = pics[v.id]?.url ?: extra[v.id]
        Title(id = TvBoxRef(sub, v.siteKey.ifEmpty { siteKey }, v.id).routeId, kind = Kind.Movie, name = v.name, art = Art(poster = poster))
    }
}

/** 一批规整好的图：请求头在组合里同步登记，出图请求一定在登记之后。 */
private fun registerPics(m: Map<*, TvBoxPic>) = TvBoxPicHeaders.registerAll(m.values.mapNotNull { p -> p.url?.let { it to p.headers } })

/** LPD：「接着看」一排的海报，同样规整 + 没图查 TMDB 补。 */
@Composable
internal fun rememberTvBoxWatchTitles(g: com.gugugaga.app.AppGraph, recent: List<TvBoxWatch>): List<Title> {
    val pics = remember(recent) { recent.associate { it.item to tvboxNormalizePic(it.pic, null) }.also(::registerPics) }
    var extra by remember(recent) { mutableStateOf<Map<String, String>>(emptyMap()) }
    LaunchedEffect(recent) {
        for (w in recent) {
            if (pics[w.item]?.url == null) {
                val f = tvboxTitleFacts(w.name)
                val url = TvBoxPosters.resolve(g, f.title, f.year, "tv")
                if (url != null) extra = extra + (w.item to url)
            }
        }
    }
    return recent.map { w -> Title(id = w.item, kind = Kind.Movie, name = w.name, art = Art(poster = pics[w.item]?.url ?: extra[w.item])) }
}

/** 侧栏在 TVBox 模式下的字。 */
fun tvboxRailLabel(key: String, label: String): String = when (key) {
    "discover" -> "直播"
    "libs" -> "站点"
    "history" -> "看过"
    else -> label
}

/* ------------------------------------------------------------------ 首页：当前站点 */

@Composable
fun TvBoxTvHome(today: Today) {
    val sub = TvBoxHub.active ?: return
    when (val st = TvBoxHub.states[sub.id]) {
        null, TvBoxState.Loading -> Column(Modifier.fillMaxSize().testTag("tvbox-tv-loading")) {
            TvPageHeader(sub.name, "TVBOX", today)
            TvStateView("tvbox-tv-loading", "摆稿纸", "正在读订阅", null, action = "换订阅", onAction = { com.gugaart.ui.tv.TvServerPanel.show() })
        }
        is TvBoxState.Failed -> Column(Modifier.fillMaxSize()) {
            TvPageHeader(sub.name, "TVBOX", today)
            TvStateView("tvbox-tv-failed", "摊手", "订阅没读出来", st.reason, action = "再试一次", onAction = { TvBoxHub.load(sub.id, force = true) })
        }
        is TvBoxState.Depot -> Column(Modifier.fillMaxSize().testTag("tvbox-tv-depot")) {
            TvPageHeader(sub.name, "DEPOT", today, trailing = "多仓订阅")
            if (st.entries.isEmpty()) {
                TvStateView("tvbox-tv-depot-empty", "摊手", "多仓里没有订阅", null, action = "换订阅", onAction = { com.gugaart.ui.tv.TvServerPanel.show() })
            } else {
                Column(Modifier.padding(start = TvSpec.LEFT, end = TvSpec.RIGHT, top = 24.dp).verticalScroll(rememberScrollState())) {
                    for ((i, e) in st.entries.withIndex()) TvLineRow("depot-$i", Rules.episodeNo(i + 1), e.name, null, default = i == 0) { TvBoxHub.pickDepot(sub.id, e.url) }
                }
            }
        }
        is TvBoxState.Ready -> TvBoxTvSiteWall(sub, st.config, today)
    }
}

@Composable
private fun TvBoxTvSiteWall(sub: TvBoxSub, config: TvBoxConfig, today: Today) {
    val g = LocalGraph.current
    val nav = LocalWideNav.current
    val spidersOn = TvBoxSpiderSwitch.version
    val runnable = remember(config, spidersOn) { TvBoxHub.browsable(config) }
    val site = TvBoxHub.site(sub.id, config)
    if (site == null) {
        val needsSpider = !spidersOn && TvBoxSpiderSwitch.show(config.sites)
        Column(Modifier.fillMaxSize().testTag("tvbox-tv-no-site")) {
            TvPageHeader(sub.name, "TVBOX", today)
            when {
                TvBoxHub.searchable(config).isNotEmpty() -> TvStateView("tvbox-tv-search-only", "举笔", "这个订阅在这台上只能搜", "能逛的站点要打开「站点」页的爬虫开关；网盘搜索能用。", action = "去搜索", onAction = { g.nav.navigate(Route.Search()) })
                needsSpider -> TvStateView("tvbox-tv-need-spider", "摆稿纸", "这个订阅要运行爬虫", null, action = "打开爬虫", onAction = { com.gugaart.tvbox.TvBoxSpiders.setEnabled(true) })
                else -> TvStateView("tvbox-tv-no-site", "摊手", "这个订阅里没有这台能用的站点", null, action = "去站点", onAction = { nav.tab = WideTab.Libs })
            }
        }
        return
    }
    val source = remember(sub.id, site.key, config) { TvBoxHub.source(sub.id, config, site.key) }
    var home by remember(site.key) { mutableStateOf<TvHome?>(null) }
    var homeError by remember(site.key) { mutableStateOf<String?>(null) }
    var attempt by remember(site.key) { mutableIntStateOf(0) }
    LaunchedEffect(site.key, attempt) {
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
    var tid by rememberSaveable(site.key) { mutableStateOf("") }
    var folder by rememberSaveable(site.key) { mutableStateOf<String?>(null) }
    val h = home
    val drive = site.kind == com.gugaart.tvbox.TvBoxSiteKind.MyDrive
    LaunchedEffect(site.key, h) {
        if (drive && tid.isEmpty() && h?.list?.isEmpty() == true) {
            tid = h.categories.firstOrNull()?.id.orEmpty()
        }
    }
    val items = remember(site.key, tid) { androidx.compose.runtime.mutableStateListOf<TvVod>() }
    var page by remember(site.key, tid) { mutableIntStateOf(0) }
    var pageCount by remember(site.key, tid) { mutableIntStateOf(1) }
    var loading by remember(site.key, tid) { mutableStateOf(false) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    fun more() {
        if (loading || tid.isEmpty() || page >= pageCount || source == null) return
        loading = true
        scope.launch {
            try {
                val r = source.category(tid, page + 1, emptyMap())
                items.addAll(r.list.filter { v -> items.none { it.id == v.id } })
                page = r.page.coerceAtLeast(page + 1)
                pageCount = if (r.list.isEmpty()) page else r.pageCount.coerceAtLeast(page)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                pageCount = page
            } finally {
                loading = false
            }
        }
    }
    fun refresh() {
        if (tid.isEmpty()) {
            attempt++
        } else {
            items.clear()
            page = 0
            pageCount = 1
            more()
        }
    }
    LaunchedEffect(site.key, tid) { if (tid.isNotEmpty()) more() }
    // 爬虫那边的网盘登好了（TvBoxSpiderPanLogin）：当前这一页重取，配置中心的「未扫码」、网盘站的目录马上变
    val seenTick = remember(site.key) { mutableIntStateOf(TvBoxHub.contentTick) }
    LaunchedEffect(TvBoxHub.contentTick) {
        if (TvBoxHub.contentTick != seenTick.intValue) {
            seenTick.intValue = TvBoxHub.contentTick
            refresh()
        }
    }
    // 分类片单是边翻页边往里加的可变列表（同一个对象）：拿它当 remember 的键，封面只在列表还空的时候算一次，之后加进来的全没图
    // （2026-12-02 电视「热播剧集」整面墙只有片名）。拷一份按内容比，片单变了海报才跟着重算。
    val shown = if (tid.isEmpty()) h?.list.orEmpty() else items.toList()
    LaunchedEffect(sub.id, shown) { TvBoxCatalog.record(sub.id, shown) }
    val titles = rememberTvBoxWallTitles(g, shown, sub.id, site.key)
    val remarks = remember(shown.size, shown) { shown.associate { TvBoxRef(sub.id, it.siteKey.ifEmpty { site.key }, it.id).routeId to it.remarks } }
    val recent = if (drive) emptyList() else TvBoxHistory.recent(sub.id, 12)

    Column(Modifier.fillMaxSize().testTag("tvbox-tv-home")) {
        TvPageHeader(site.name, "TVBOX", today, trailing = sub.name)
        // 站点（能用的才排）：确定 = 换过去
        if (runnable.size > 1) {
            LazyRow(Modifier.fillMaxWidth().padding(top = 18.dp), contentPadding = PaddingValues(start = TvSpec.LEFT, end = TvSpec.RIGHT), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                itemsIndexed(runnable, key = { _, s -> s.key }) { _, s ->
                    TvChip(s.name, s.key == site.key, { TvBoxHub.pickSite(sub.id, s.key) }, key = "site-${s.key}")
                }
            }
        }
        // 分类
        LazyRow(Modifier.fillMaxWidth().padding(top = 14.dp), contentPadding = PaddingValues(start = TvSpec.LEFT, end = TvSpec.RIGHT), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            if (!drive || !h?.list.isNullOrEmpty()) item { TvChip(if (recent.isNotEmpty()) "推荐 · 接着看" else "推荐", tid.isEmpty(), { tid = ""; folder = null }, key = "cat-home", default = h != null && shown.isEmpty()) }
            itemsIndexed(h?.categories.orEmpty(), key = { _, c -> c.id }) { _, c -> TvChip(c.name, tid == c.id, { tid = c.id; folder = null }, key = "cat-${c.id}") }
            folder?.takeIf { tid.isNotEmpty() && h?.categories.orEmpty().none { it.id == tid } }?.let { name -> item { TvChip(name, true, {}, key = "cat-folder") } }
        }
        Box(Modifier.fillMaxSize()) {
            val openVod: (Title) -> Unit = { t ->
                val v = shown.firstOrNull { TvBoxRef(sub.id, it.siteKey.ifEmpty { site.key }, it.id).routeId == t.id }
                when {
                    v != null && v.isAction -> TvBoxActionState.trigger(
                        vod = v,
                        source = source,
                        subId = sub.id,
                        currentSiteKey = site.key,
                        scope = g.scope,
                        nav = g.nav,
                        onRefreshList = ::refresh,
                        copyText = { text -> g.deps.copyText?.invoke(text) },
                    )
                    v != null && v.id.startsWith("msearch:") -> g.nav.navigate(Route.Search(v.name))
                    v != null && v.isFolder -> {
                        folder = v.name
                        tid = v.id
                    }
                    else -> {
                        TvBoxRef.parse(t.id)?.let { TvBoxDetails.rememberName(it, t.name) }
                        g.nav.navigate(Route.Item(t.id))
                    }
                }
            }
            when {
                h == null && homeError != null -> TvStateView("tvbox-tv-home-error", "摊手", "这个站点没打开", homeError, action = "再试一次", onAction = { attempt++ })
                h == null -> TvStateView("tvbox-tv-home-loading", "摆稿纸", "正在打开站点", null, action = "去站点", onAction = { nav.tab = WideTab.Libs })
                tid.isEmpty() && recent.isNotEmpty() -> TvRecentThenWall(recent, titles, remarks, openVod)
                titles.isEmpty() && !loading -> TvStateView("tvbox-tv-empty", "摊手", if (tid.isEmpty()) "这个站点首页没有推荐" else "这一类没有片子", null)
                else -> TvBoxWall(titles, remarks, onNearEnd = { more() }, onOpen = openVod)
            }
        }
    }
}

/** 「推荐」那一格有看过的：上面一排接着看，下面照常一面墙。 */
@Composable
private fun TvRecentThenWall(recent: List<TvBoxWatch>, titles: List<Title>, remarks: Map<String, String?>, onOpen: (Title) -> Unit) {
    val g = LocalGraph.current
    val watchTitles = rememberTvBoxWatchTitles(g, recent)
    Column(Modifier.fillMaxSize()) {
        LazyRow(Modifier.fillMaxWidth().padding(top = 26.dp), contentPadding = PaddingValues(start = TvSpec.LEFT, end = TvSpec.RIGHT), horizontalArrangement = Arrangement.spacedBy(TvSpec.POSTER_GAP)) {
            itemsIndexed(recent, key = { _, w -> "r-" + w.item }) { i, w ->
                TvPosterCard(watchTitles[i], { w.playRef?.let { g.nav.navigate(Route.Play(it.routeId, startMs = w.positionMs.takeIf { ms -> ms > 5_000 })) } }, key = "recent-${w.item}", default = i == 0, sub = w.episodeName?.let { "看到 $it" } ?: "接着看")
            }
        }
        if (titles.isNotEmpty()) TvBoxWall(titles, remarks, onNearEnd = {}, defaultFirst = false, onOpen = onOpen)
    }
}

/** 海报墙（电视的 7 列墙，同 TvBrowse 的规格）；滚到最后两排前叫 [onNearEnd] 取下一页。 */
@Composable
private fun TvBoxWall(titles: List<Title>, remarks: Map<String, String?>, onNearEnd: () -> Unit, defaultFirst: Boolean = true, onOpen: ((Title) -> Unit)? = null) {
    val g = LocalGraph.current
    val columns = TvBrowseSpec.COLUMNS
    val grid = rememberLazyGridState()
    LaunchedEffect(grid, titles.size) {
        snapshotFlow { grid.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }
            .distinctUntilChanged()
            .collect { last -> if (last >= titles.size - columns * 2) onNearEnd() }
    }
    TvSnap(TvBrowseSpec.WALL_TOP) {
        LazyVerticalGrid(
            GridCells.Fixed(columns),
            Modifier.fillMaxSize().testTag("tvbox-tv-wall"),
            state = grid,
            contentPadding = PaddingValues(start = TvSpec.LEFT, end = 1920.dp - TvSpec.LEFT - TvBrowseSpec.wallWidth(columns), top = TvBrowseSpec.WALL_TOP, bottom = TvBrowseSpec.WALL_TAIL),
            horizontalArrangement = Arrangement.spacedBy(TvSpec.POSTER_GAP),
            verticalArrangement = Arrangement.spacedBy(TvSpec.ROW_GAP),
        ) {
            itemsIndexed(titles, key = { _, t -> t.id }, contentType = { _, _ -> "poster" }) { i, t ->
                TvPosterCard(t, {
                    TvBoxRef.parse(t.id)?.let { TvBoxDetails.rememberName(it, t.name) }
                    onOpen?.invoke(t) ?: g.nav.navigate(Route.Item(t.id))
                }, key = "tvb-${t.id}", default = defaultFirst && i == 0, sub = remarks[t.id])
            }
        }
    }
}

/** 一行（站点列表、网盘、多仓）：编号 + 名字 + 右边一句；焦点 = 整行米白。 */
@Composable
internal fun TvLineRow(key: String, number: String, name: String, note: String?, default: Boolean = false, dim: Boolean = false, spotNote: Boolean = false, onClick: () -> Unit) {
    val colors = Guga.colors
    // 在登录页里（TvGroups 管方向键的那种页面）要报焦点；别的页面上报给一个没人用的组，不碍事
    val groups = com.gugaart.ui.tv.detail.LocalTvGroups.current
    TvFocusable(onClick = onClick, modifier = Modifier.fillMaxWidth().then(Modifier.tvMember(groups, key)), key = key, default = default, label = name) { focused ->
        val ink = if (focused) colors.onInk else if (dim) colors.faint else colors.ink
        Row(
            Modifier.fillMaxWidth().heightIn(min = 84.dp).drawBehind { if (!focused) drawLine(colors.line, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx()) }.padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicText(number, Modifier.width(86.dp), style = Guga.numeral(30.sp, if (focused) colors.onInk.copy(alpha = 0.6f) else colors.faint), maxLines = 1)
            BasicText(name, Modifier.weight(1f), style = Guga.song(30.sp, FontWeight.Black, ink, letterSpacing = 0.04.em), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (note != null) BasicText(note, Modifier.padding(start = 24.dp), style = Guga.song(22.sp, FontWeight.SemiBold, if (focused) colors.onInk.copy(alpha = 0.75f) else if (spotNote) colors.spot else colors.faint), maxLines = 1)
        }
    }
}

/* ------------------------------------------------------------------ 站点（片库那一格）+ 网盘 */

@Composable
fun TvBoxTvSites(today: Today) {
    val sub = TvBoxHub.active ?: return
    val nav = LocalWideNav.current
    val g = LocalGraph.current
    remember(g) { PanAccounts.bind(g) }
    val config = TvBoxHub.config(sub.id)
    val sites = config?.sites.orEmpty()
    var qrFor by remember { mutableStateOf<PanKind?>(null) }
    Column(Modifier.fillMaxSize().testTag("tvbox-tv-sites")) {
        TvPageHeader("站点", "SITES", today, trailing = if (config != null) "${sites.size} 个 · 这台能用 ${sites.count { it.usableHere() }} 个" else null)
        Column(Modifier.padding(start = TvSpec.LEFT, end = TvSpec.RIGHT, top = 18.dp).verticalScroll(rememberScrollState())) {
            // 网盘放在最上面（主理人：TVBox 一般是网盘扫码）
            TvSecHead("网盘", "CLOUD")
            for ((i, k) in PanKind.entries.withIndex()) {
                val signed = PanAccounts.signedIn(k)
                TvLineRow("pan-$i", Rules.episodeNo(i + 1), panName(k), if (signed) "已登录 · ${PanAccounts.names[k]}" else if (qrFor == k) "扫码中" else "扫码登录", default = i == 0, spotNote = signed) {
                    if (signed) g.nav.navigate(Route.Item(TvBoxRef(PAN_SUB, PanPlace(k, null).site, "").routeId))
                    else qrFor = if (qrFor == k) null else k
                }
                if (qrFor == k) Box(Modifier.padding(start = 106.dp, top = 18.dp, bottom = 24.dp)) { QrLoginBlock(k) { qrFor = null } }
            }
            Spacer(Modifier.height(36.dp))
            TvSecHead("站点", "SITES", trailing = TvBoxSpiderSwitch.note(sites))
            // 安卓：订阅里有爬虫 = 一行开关（默认关；主理人 11-30 定的：单独进程、默认关）
            if (TvBoxSpiderSwitch.show(sites)) {
                val on = com.gugaart.tvbox.TvBoxSpiders.enabled
                TvLineRow("spider-switch", "", "运行订阅里的爬虫", if (on) "开着" else "关着", spotNote = on) {
                    com.gugaart.tvbox.TvBoxSpiders.setEnabled(!on)
                }
            }
            when (val st = TvBoxHub.states[sub.id]) {
                null, TvBoxState.Loading -> TvLineRow("sub-loading", "", "正在读订阅", "换订阅") { com.gugaart.ui.tv.TvServerPanel.show() }
                is TvBoxState.Failed -> TvLineRow("reload", "", "订阅没读出来", st.reason) { TvBoxHub.load(sub.id, force = true) }
                is TvBoxState.Depot -> TvLineRow("depot-go", "", "多仓订阅", "回首页") { nav.tab = WideTab.Home }
                is TvBoxState.Ready -> {
                    val ordered = sites.sortedBy { if (it.usableHere()) 0 else 1 }
                    if (ordered.isEmpty()) TvLineRow("sites-empty", "", "这个订阅里没有站点", "确定换订阅") { com.gugaart.ui.tv.TvServerPanel.show() }
                    val current = TvBoxHub.site(sub.id, st.config)?.key
                    for ((i, s) in ordered.withIndex()) {
                        val why = unsupportedNote(s)
                        val note = listOfNotNull(kindLabel(s.kind), why ?: when {
                            s.kind == com.gugaart.tvbox.TvBoxSiteKind.PanSearch -> "在搜索里用"
                            s.kind == com.gugaart.tvbox.TvBoxSiteKind.MyDrive -> if (TvBoxHub.driveAvailable(s, st.config)) "订阅网盘配置" else "使用上方网盘"
                            s.key == current -> "正在用"
                            else -> null
                        }).joinToString(" · ")
                        TvLineRow("site-$i", Rules.episodeNo(i + 1), s.name, note, dim = why != null, spotNote = why == null) {
                            when {
                                why != null -> {}
                                s.kind == com.gugaart.tvbox.TvBoxSiteKind.MyDrive && !TvBoxHub.driveAvailable(s, st.config) -> g.focus.request("pan-0")
                                s.kind == com.gugaart.tvbox.TvBoxSiteKind.PanSearch -> g.nav.navigate(Route.Search())
                                else -> {
                                    TvBoxHub.pickSite(sub.id, s.key)
                                    nav.tab = WideTab.Home
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(120.dp))
        }
    }
}

/** 二维码 + 一句状态（电视的大字版）。站点页和「播放前弹出来」的框共用。 */
@Composable
internal fun QrLoginBlock(k: PanKind, onSignedIn: () -> Unit) {
    val colors = Guga.colors
    val state = rememberQrLogin(k, onSignedIn)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(360.dp).background(Color.White), contentAlignment = Alignment.Center) {
            val q = state.qr
            if (q != null && state.problem == null) com.gugaart.ui.qr.QrImage(q.content, Modifier.size(340.dp))
            else if (state.problem == null) BasicText("正在取二维码", style = Guga.song(22.sp, color = Color(0xFF555555)))
        }
        Column(Modifier.padding(start = 40.dp)) {
            BasicText(state.line(k), style = Guga.song(34.sp, FontWeight.Black), maxLines = 2)
            BasicText("用手机扫电视上的码；登录信息只存在这台电视上。", Modifier.padding(top = 14.dp), style = Guga.note(22.sp, colors.faint), maxLines = 2)
            if (state.canRetry) {
                Spacer(Modifier.height(20.dp))
                TvButton("换一张", { state.retry() }, key = "qr-retry", icon = GuguIcon.RotateCw)
            }
        }
    }
}

/** 网盘没登录时「播放前弹出来」的扫码框（电视）：盖在页面上，返回键 = 取消。 */
@Composable
fun TvPanLoginHost() {
    val k = PanLoginPrompt.kind ?: return
    val colors = Guga.colors
    TvModal()
    TvBack { PanLoginPrompt.cancel() }
    Box(Modifier.fillMaxSize().background(colors.paper.copy(alpha = TvSpec.SCRIM_ALPHA)).testTag("tvbox-tv-pan-login"), contentAlignment = Alignment.Center) {
        FocusZoneScope("tv-pan-login") {
            Column(Modifier.background(colors.paper).border(1.dp, colors.ink.copy(alpha = 0.6f)).focusZone("tv-pan-login", ZoneRestore.Nearest, trap = true, trapActive = { PanLoginPrompt.kind != null }).padding(48.dp)) {
                BasicText("登录${panName(k)}再放", style = Guga.song(44.sp, FontWeight.Black, letterSpacing = 0.06.em), maxLines = 1)
                Spacer(Modifier.height(32.dp))
                QrLoginBlock(k) { PanLoginPrompt.done() }
                Spacer(Modifier.height(32.dp))
                TvButton("取消", { PanLoginPrompt.cancel() }, key = "pan-login-cancel", default = true)
            }
        }
    }
}

/** 第一次进 TVBox：提示填 TMDB key（TvBoxTmdbPrompt.kt）。返回键 = 这次先不管。 */
@Composable
fun TvBoxTmdbPromptHost() {
    if (!com.gugaart.tvbox.TvBoxFeature.enabled) return
    val g = LocalGraph.current
    val active = TvBoxHub.active
    LaunchedEffect(active != null) { if (active != null) TvBoxTmdbPrompt.maybeShow(g) }
    if (!TvBoxTmdbPrompt.open) return
    val colors = Guga.colors
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var adding by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    var key by remember { mutableStateOf("") }
    var note by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    fun save() {
        if (busy) return
        busy = true
        note = "在问 TMDB"
        scope.launch {
            val ok = TvBoxTmdbPrompt.save(g, key)
            busy = false
            note = if (ok) null else "key 无效"
        }
    }
    TvModal()
    TvBack { if (editing) editing = false else TvBoxTmdbPrompt.later() }
    // 框一出来就把焦点拉进来（页面上原来的焦点留在后面会接走确定键；电视上实测 12-02）
    // 框里的键挂在「tv-tmdb」区里（全名 tv-tmdb/…）；首页读完内容会把焦点放回墙上，框开着时焦点跑出去就拉回来
    LaunchedEffect(adding, editing) {
        val k = com.gugugaga.ds.focus.fullFocusKey("tv-tmdb", if (adding) "tmdb-key" else "tmdb-add")
        while (TvBoxTmdbPrompt.open) {
            val at = g.focus.lastFocusedKey
            if ((at == null || !at.startsWith("tv-tmdb/")) && g.focus.isAttached(k)) g.focus.request(k)
            kotlinx.coroutines.delay(300)
        }
    }
    Box(Modifier.fillMaxSize().background(colors.paper.copy(alpha = TvSpec.SCRIM_ALPHA)).testTag("tvbox-tv-tmdb"), contentAlignment = Alignment.Center) {
        FocusZoneScope("tv-tmdb") {
            Column(Modifier.width(1040.dp).background(colors.paper).border(1.dp, colors.ink.copy(alpha = 0.6f)).focusZone("tv-tmdb", ZoneRestore.Nearest, trap = true, trapActive = { TvBoxTmdbPrompt.open }).padding(48.dp)) {
                BasicText("添加 TMDB key", style = Guga.song(44.sp, FontWeight.Black, letterSpacing = 0.06.em), maxLines = 1)
                BasicText(
                    "搜索、集数、弹幕和字幕更准。",
                    Modifier.padding(top = 18.dp),
                    style = Guga.song(26.sp, color = colors.dim, lineHeight = 40.sp),
                    maxLines = 2,
                )
                Spacer(Modifier.height(32.dp))
                if (adding) {
                    TvFocusable(onClick = { editing = !editing }, modifier = Modifier.fillMaxWidth().then(if (editing) Modifier.background(colors.paper).border(3.dp, colors.spot) else Modifier.border(1.dp, colors.line)), key = "tmdb-key", label = "TMDB key", default = true) { focused ->
                        Box(Modifier.fillMaxWidth().heightIn(min = 84.dp).padding(horizontal = 20.dp), contentAlignment = Alignment.CenterStart) {
                            if (editing) {
                                TvEditText(key, { key = it; note = null }, false, KeyboardType.Ascii, ImeAction.Done, { editing = false; save() }) { editing = false }
                            } else {
                                BasicText(key.ifEmpty { "TMDB key" }, style = Guga.song(26.sp, FontWeight.Black, if (focused) colors.onInk else if (key.isEmpty()) colors.faint else colors.ink), maxLines = 1)
                            }
                        }
                    }
                    note?.let { BasicText(it, Modifier.padding(top = 12.dp), style = Guga.song(22.sp, color = if (busy) colors.dim else colors.seal), maxLines = 1) }
                    Spacer(Modifier.height(28.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                        TvButton("保存", { save() }, key = "tmdb-save")
                        TvButton("取消", { adding = false; note = null }, key = "tmdb-cancel")
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                        TvButton("添加", { adding = true }, key = "tmdb-add", default = true)
                        TvButton("忽略", { TvBoxTmdbPrompt.ignore(g) }, key = "tmdb-ignore")
                    }
                }
            }
        }
    }
}

/* ------------------------------------------------------------------ 详情 */

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TvBoxTvDetail(ref: TvBoxRef, today: Today) {
    if (PanPlace.parse(ref.site) != null) {
        TvBoxTvPanFolder(ref, today)
        return
    }
    val g = LocalGraph.current
    val nav = LocalWideNav.current
    val tv = nav.tv
    val colors = Guga.colors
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
            // 主来源打不开就换搜索卡里的下一个来源（TvBoxDetails.loadFirstWorking）；换到别的来源 = 用它替掉这一页（返回还是回搜索）
            val (used, dd, why) = TvBoxDetails.loadFirstWorking(ref)
            when {
                dd == null -> {
                    error = why
                    null
                }
                used.routeId != ref.item.routeId -> {
                    g.nav.replace(Route.Item(used.routeId))
                    null
                }
                else -> dd
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = e.message ?: "站点出错了"
            null
        }
    }
    val d = detail
    if (d == null) {
        Column(Modifier.fillMaxSize()) {
            TvPageHeader("详情", "DETAIL", today)
            if (error != null) TvStateView("tvbox-tv-detail-error", "摊手", "这部片没打开", error, action = "再试一次", onAction = { attempt++ })
            else TvStateView("tvbox-tv-detail-loading", "摆稿纸", "正在打开", null)
        }
        return
    }
    // 一部片一份选集（TvBoxEpisodes.kt）：这个来源的所有线路 + 同一部片别的来源（后台读，读到一个并进来一个），按集号排好；线路放的时候自动挑
    val work = rememberTvBoxWork(ref, d)
    val list = work.list
    val eps = list.episodes
    val watch = TvBoxHistory.of(ref.item)
    val resume = tvboxResumeEpisode(list, watch, d)
    val lock = TvBoxHistory.lockOf(ref)
    val button = tvboxPlayButton(ref, d, list, resume)
    var picking by remember(ref.item) { mutableStateOf(false) }
    var refocus by remember(ref.item) { mutableIntStateOf(0) }
    // 后台保留的首页也在 tv-pages 里。只认当前详情里的实际焦点，不让加载期间的方向键把焦点留在首页。
    var detailFocused by remember(ref.item) { mutableStateOf(false) }
    LaunchedEffect(d.id, button.canPlay) {
        if (!button.canPlay) return@LaunchedEffect
        repeat(40) {
            if (detailFocused || tv.modals > 0 || nav.railOpen || com.gugaart.ui.tv.TvServerPanel.open) return@LaunchedEffect
            if (g.focus.request("play")) return@LaunchedEffect
            delay(25)
        }
    }
    // 「线路」挑完收起来：焦点回到「线路：…」那一格（挑的那一格没了）
    LaunchedEffect(refocus) {
        if (refocus == 0) return@LaunchedEffect
        repeat(20) {
            if (g.focus.request("line-pick")) return@LaunchedEffect
            delay(25)
        }
    }
    TvBack(enabled = picking) {
        picking = false
        refocus++
    }
    fun pick(c: TvBoxLineChoice?) {
        picking = false
        refocus++
        pickTvBoxLine(g, ref, c)
    }
    val siteName = TvBoxHub.config(ref.sub)?.sites?.firstOrNull { it.key == ref.site }?.name.orEmpty()
    // 片名：TMDB 确认的剧名 → 搜索卡上的片名 → 站点给的（主理人 12-02：不要网盘分享的长名字）
    val shownTitle = TvBoxDetails.displayTitle(ref, d)
    // 这一集只有没登的网盘有：角标写是哪一家，点了放 → 播放器弹那家的扫码（主理人 12-02）
    val needs = remember(list, work.status) { eps.associate { e -> e.number to tvboxEpisodeNeeds(e, work.status) } }
    Column(Modifier.fillMaxSize().onFocusChanged { detailFocused = it.hasFocus }.focusGroup()
        .verticalScroll(rememberScrollState()).padding(start = TvSpec.LEFT, end = TvSpec.RIGHT, top = 72.dp, bottom = 160.dp).testTag("tvbox-tv-detail")) {
        Row(horizontalArrangement = Arrangement.spacedBy(56.dp)) {
            Box(Modifier.width(320.dp).aspectRatio(2f / 3f).border(1.dp, colors.ink.copy(alpha = 0.25f))) {
                CoverImage(rememberTvBoxPic(d.pic), Modifier.fillMaxSize(), Framing(0.5f, 0.5f)) {
                    HatchPlate(Rules.monogram(shownTitle, person = false), Modifier.fillMaxSize(), caption = shownTitle)
                }
            }
            Column(Modifier.weight(1f)) {
                if (siteName.isNotEmpty()) BasicText(siteName, style = Guga.numeral(22.sp, colors.spot, letterSpacing = 0.2.em), maxLines = 1)
                BasicText(shownTitle, Modifier.padding(top = 10.dp), style = Guga.song(64.sp, FontWeight.Black, letterSpacing = 0.04.em, lineHeight = 76.sp), maxLines = 2, overflow = TextOverflow.Ellipsis)
                val meta = listOfNotNull(d.year?.takeIf { it.isNotBlank() }, d.area?.takeIf { it.isNotBlank() }, d.typeName?.takeIf { it.isNotBlank() }, d.remarks?.takeIf { it.isNotBlank() }).joinToString(" · ")
                if (meta.isNotEmpty()) BasicText(meta, Modifier.padding(top = 14.dp), style = Guga.song(26.sp, FontWeight.SemiBold, colors.dim), maxLines = 1, overflow = TextOverflow.Ellipsis)
                d.actor?.takeIf { it.isNotBlank() }?.let { BasicText("主演　" + names(it), Modifier.padding(top = 10.dp), style = Guga.song(24.sp, color = colors.dim), maxLines = 1, overflow = TextOverflow.Ellipsis) }
                d.content?.let(::plainText)?.takeIf { it.isNotBlank() }?.let { BasicText(it, Modifier.padding(top = 18.dp), style = Guga.song(25.sp, color = colors.ink, lineHeight = 40.sp), maxLines = 4, overflow = TextOverflow.Ellipsis) }
                Spacer(Modifier.height(30.dp))
                when {
                    button.canPlay -> TvButton(button.label, { button.onClick(g) }, icon = GuguIcon.Play, key = "play", default = true)
                    work.loading -> BasicText("正在找别的来源", style = Guga.note(24.sp, colors.faint))
                    else -> BasicText("站点没给能放的线路", style = Guga.note(24.sp, colors.faint))
                }
            }
        }
        if (eps.isNotEmpty() || list.lines.isNotEmpty()) {
            val many = eps.size > 1
            Spacer(Modifier.height(48.dp))
            TvSecHead(if (many) "选集" else "线路", if (many) "EPISODES" else "LINES", trailing = if (many) "${eps.size} 集" else "${list.lines.size} 条")
            // 「线路：自动」：按一下展开，锁一条线路 / 回到自动；返回键收起
            Box(Modifier.padding(top = 12.dp)) {
                TvChip("线路：" + tvboxLockLabel(list, lock), list.line(lock) != null, { picking = !picking }, key = "line-pick", trailing = if (many) "${list.lines.size} 条" else null)
            }
            if (picking) {
                // 展开期间只追加新线路，不能让正在选的那一格移到别的来源。
                val order = remember(ref.item) { androidx.compose.runtime.mutableStateListOf<TvBoxLineKey>() }
                LaunchedEffect(list.lines) {
                    order.addAll(list.lines.map { it.key }.filterNot { it in order })
                }
                val visibleLines = remember(list.lines, order.size) {
                    val byKey = list.lines.associateBy { it.key }
                    order.mapNotNull { byKey[it] }
                }
                FlowRow(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    TvChip("自动", list.line(lock) == null, { pick(null) }, key = "line-auto")
                    for ((i, c) in visibleLines.withIndex()) {
                        TvChip(c.label, c.key == lock, { pick(c) }, key = "line-opt-$i", trailing = if (c.share != null) "分享" else "${c.count} 集")
                    }
                }
            }
            tvboxNeedsNote(needs)?.let { BasicText(it, Modifier.padding(top = 18.dp), style = Guga.note(22.sp, colors.dim), maxLines = 2) }
            if (many) {
                FlowRow(Modifier.padding(top = 26.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    for (e in eps) TvBoxEpisodeChip(e.label, resume?.number == e.number, e.missing, { playTvBoxEpisode(g, ref, e.number) }, key = "ep-${e.number}", needs = needs[e.number]?.let(::tvboxPanShort))
                }
            }
            // 预告 / 花絮 / 彩蛋：不混进正片，排在最后
            if (list.extras.isNotEmpty()) {
                Spacer(Modifier.height(36.dp))
                TvSecHead("预告花絮", "EXTRAS", trailing = "${list.extras.size} 个", small = true)
                FlowRow(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    for ((i, c) in list.extras.withIndex()) TvChip(c.name.ifBlank { "花絮 ${i + 1}" }, false, { playTvBoxCandidate(g, c) }, key = "ex-$i")
                }
            }
        }
    }
}

/** 选集的一格：有资源 = 普通的筛选格（看到这一集 = 选中）；哪条线路都没有 = 灰字细框 +「没有资源」，焦点照样走得到（方向键不跳格），按了不放。 */
@Composable
private fun TvBoxEpisodeChip(text: String, seen: Boolean, missing: Boolean, onClick: () -> Unit, key: String, needs: String? = null) {
    if (!missing) {
        TvChip(text, seen, onClick, key = key, trailing = needs)
        return
    }
    val colors = Guga.colors
    TvFocusable({}, Modifier.testTag("tvbox-ep-missing"), com.gugaart.ui.tv.TvFocusKind.Chip, key, false, "$text 没有资源") { focused ->
        val ink = if (focused) colors.onInk else colors.faint
        Row(
            Modifier.then(if (focused) Modifier else Modifier.border(1.dp, colors.line)).height(52.dp).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            BasicText(text, style = Guga.song(23.sp, FontWeight.SemiBold, ink), maxLines = 1)
            BasicText("没有资源", style = Guga.note(19.sp, ink.copy(alpha = 0.8f)), maxLines = 1)
        }
    }
}

/* ------------------------------------------------------------------ 网盘目录 */

@Composable
private fun TvBoxTvPanFolder(ref: TvBoxRef, today: Today) {
    val g = LocalGraph.current
    remember(g) { PanAccounts.bind(g) }
    val place = PanPlace.parse(ref.site) ?: return
    var files by remember(ref.site, ref.vod) { mutableStateOf(PanFolders.cached(ref.site, ref.vod)) }
    var error by remember(ref.site, ref.vod) { mutableStateOf<String?>(null) }
    var attempt by remember(ref.site, ref.vod) { mutableIntStateOf(0) }
    var confirm by remember(ref.site, ref.vod) { mutableStateOf<Int?>(null) }
    LaunchedEffect(ref.site, ref.vod, attempt) {
        if (files != null) return@LaunchedEffect
        error = null
        files = try {
            PanFolders.load(place, ref.vod)
        } catch (e: CancellationException) {
            throw e
        } catch (e: com.gugaart.tvbox.pan.PanException) {
            error = panProblem(e)
            null
        } catch (_: Exception) {
            error = "目录没打开"
            null
        }
    }
    val title = PanFolders.titles[ref.site + "|" + ref.vod] ?: if (place.share != null) "分享" else panName(place.kind)
    fun play(i: Int) = g.nav.navigate(Route.Play(ref.play(0, i).routeId, startMs = TvBoxHistory.positionMs(ref.play(0, i))))
    Column(Modifier.fillMaxSize().testTag("tvbox-tv-pan-folder")) {
        TvPageHeader(title, if (place.share != null) "SHARE" else "CLOUD", today, trailing = files?.let { "${it.size} 项" })
        val list = files
        when {
            list == null && error != null -> TvStateView("tvbox-tv-pan-error", "摊手", "目录没打开", error, action = "再试一次", onAction = { attempt++ })
            list == null -> TvStateView("tvbox-tv-pan-loading", "摆稿纸", "正在打开", null)
            list.isEmpty() -> TvStateView("tvbox-tv-pan-empty", "摊手", "这个目录是空的", null)
            else -> Column(Modifier.padding(start = TvSpec.LEFT, end = TvSpec.RIGHT, top = 18.dp).verticalScroll(rememberScrollState())) {
                val vids = list.filter { it.isVideo }
                for ((i, f) in list.withIndex()) {
                    val vi = vids.indexOf(f)
                    TvLineRow("f-$i", Rules.episodeNo(i + 1), f.name, if (f.isFolder) "目录" else f.size?.let(::sizeText), default = i == 0, dim = !f.isFolder && !f.isVideo) {
                        when {
                            f.isFolder -> {
                                PanFolders.titles[ref.site + "|" + f.id] = f.name
                                g.nav.navigate(Route.Item(TvBoxRef(PAN_SUB, ref.site, f.id).routeId))
                            }
                            f.isVideo -> {
                                PanFolders.titles[ref.site + "|" + ref.vod] = title
                                PanLoginPrompt.ask(place.kind) {
                                    val needsSave = place.share != null && !PanAccounts.drive(place.kind).shareStreamsWithoutSave && !PanAccounts.saveOk(place.kind)
                                    if (needsSave) confirm = vi else play(vi)
                                }
                            }
                        }
                    }
                    if (confirm != null && confirm == vi && f.isVideo) {
                        Column(Modifier.padding(start = 106.dp, top = 12.dp, bottom = 24.dp)) {
                            BasicText("要先转存到网盘根目录的「gugaart-temp」，放下一部时清掉上一部。", style = Guga.song(24.sp, lineHeight = 38.sp), maxLines = 3)
                            Row(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                TvButton("转存并播放", { PanAccounts.allowSave(place.kind); confirm = null; play(vi) }, key = "save-yes", default = true)
                                TvButton("取消", { confirm = null }, key = "save-no")
                            }
                        }
                    }
                }
                Spacer(Modifier.height(120.dp))
            }
        }
    }
}

/* ------------------------------------------------------------------ 直播 */

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TvBoxTvLive(today: Today) {
    val sub = TvBoxHub.active ?: return
    val config = TvBoxHub.config(sub.id)
    val g = LocalGraph.current
    val nav = LocalWideNav.current
    val subState = TvBoxHub.states[sub.id]
    var index by rememberSaveable(sub.id) { mutableIntStateOf(0) }
    var groups by remember(sub.id, index) { mutableStateOf(TvBoxLives.cached(sub.id, index)) }
    var error by remember(sub.id, index) { mutableStateOf<String?>(null) }
    var attempt by remember(sub.id, index) { mutableIntStateOf(0) }
    var group by rememberSaveable(sub.id, index) { mutableIntStateOf(0) }
    LaunchedEffect(sub.id, index, attempt, config) {
        if (config == null || groups != null || config.lives.isEmpty()) return@LaunchedEffect
        error = null
        groups = try {
            withTimeoutOrNull(20_000) { TvBoxLives.load(sub.id, index) } ?: run { error = "直播源没有回应"; null }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = e.message ?: "直播源打不开"
            null
        }
    }
    Column(Modifier.fillMaxSize().testTag("tvbox-tv-live")) {
        TvPageHeader("直播", "LIVE", today, trailing = groups?.sumOf { it.channels.size }?.let { "$it 个频道" })
        when {
            subState is TvBoxState.Failed -> TvStateView("tvbox-tv-live-sub-failed", "摊手", "订阅没读出来", subState.reason, action = "再试一次", onAction = { TvBoxHub.load(sub.id, force = true) })
            subState is TvBoxState.Depot -> TvStateView("tvbox-tv-live-depot", "摊手", "多仓订阅", null, action = "回首页", onAction = { nav.tab = WideTab.Home })
            config == null -> TvStateView("tvbox-tv-live-loading", "摆稿纸", "正在读订阅", null, action = "换订阅", onAction = { com.gugaart.ui.tv.TvServerPanel.show() })
            config.lives.isEmpty() -> TvStateView("tvbox-tv-live-none", "摊手", "这个订阅没有直播源", null, action = "回首页", onAction = { nav.tab = WideTab.Home })
            else -> {
                if (config.lives.size > 1) LazyRow(Modifier.fillMaxWidth().padding(top = 18.dp), contentPadding = PaddingValues(start = TvSpec.LEFT, end = TvSpec.RIGHT), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    itemsIndexed(config.lives) { i, l -> TvChip(l.name, i == index, { index = i }, key = "live-src-$i") }
                }
                val gs = groups
                when {
                    gs == null && error != null -> TvStateView("tvbox-tv-live-error", "摊手", "直播源没打开", error, action = "再试一次", onAction = { attempt++ })
                    gs == null -> TvStateView("tvbox-tv-live-loading", "摆稿纸", "正在取频道", null, action = "回首页", onAction = { nav.tab = WideTab.Home })
                    gs.isEmpty() -> TvStateView("tvbox-tv-live-empty", "摊手", "这个直播源是空的", null, action = "再试一次", onAction = { attempt++ })
                    else -> {
                        val cur = gs.getOrNull(group) ?: gs.first()
                        LazyRow(Modifier.fillMaxWidth().padding(top = 14.dp), contentPadding = PaddingValues(start = TvSpec.LEFT, end = TvSpec.RIGHT), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            itemsIndexed(gs) { i, x -> TvChip(x.name, x === cur, { group = i }, key = "grp-$i", trailing = x.channels.size.toString()) }
                        }
                        FlowRow(Modifier.padding(start = TvSpec.LEFT, end = TvSpec.RIGHT, top = 26.dp).verticalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            for ((i, ch) in cur.channels.withIndex()) {
                                TvChip(ch.name, false, { g.nav.navigate(Route.Play(TvBoxRef(sub.id, LIVE_SITE + index, ch.name, line = 0, episode = 0).routeId)) }, key = "ch-$i", default = i == 0, trailing = ch.urls.size.takeIf { it > 1 }?.let { "$it 线" })
                            }
                        }
                    }
                }
            }
        }
    }
}

/* ------------------------------------------------------------------ 搜索 */

/*
 * 全站搜索（数据在 TvBoxSearchStore.kt）：搜索框在上，下面一面 7 列的墙（同 [TvBoxWall] 的规格）；
 * 只问影视站（[TvBoxHub.searchSites]）；一张卡 = 各站同名同年的结果合成的一部片，第二行「N 个来源 · 4K · 2026」。
 * 进度在页眉右边（「已搜 12 / 29 个站」）。点开 = 清晰度最高的那个来源，其余的交给播放器换源；
 * 从详情 / 播放器回来，结果、卡片的顺序、焦点都还在（不重搜）。
 */
@Composable
fun TvBoxTvSearch(q: String?, today: Today) {
    val sub = TvBoxHub.active ?: return
    val config = TvBoxHub.config(sub.id)
    val g = LocalGraph.current
    val colors = Guga.colors
    var query by rememberSaveable { mutableStateOf(q.orEmpty()) }
    var term by rememberSaveable { mutableStateOf(q.orEmpty()) }
    // 从详情 / 播放器回来（已经搜过）不再打开输入法，焦点落回那张卡（12-02 电视上从侧栏进的搜索回来弹了键盘）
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
    fun submitInput() {
        val exact = tvBoxExactSuggestion(query, hints)
        if (exact == null && hints.isNotEmpty() && com.gugaart.ui.data.Pinyin.isInitialsQuery(query) &&
            hints.count { com.gugaart.ui.data.Pinyin.initials(it).equals(query, true) } > 1) {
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
    val progress = when {
        choosing || run == null -> if (sites.isNotEmpty()) "一起搜 ${sites.size} 个站" else null
        !run.finished -> "已搜 ${run.done} / ${run.total} 个站"
        run.failedCount > 0 -> "${groups.size} 部 · ${run.failedCount} 个站未响应"
        else -> "${run.total} 个站搜完 · ${groups.size} 部"
    }
    Column(Modifier.fillMaxSize().testTag("tvbox-tv-search")) {
        TvPageHeader("搜索", "SEARCH", today, trailing = progress)
        // 输入框通栏：下键照位置找会落到正对它中间的那张卡，这里直接落到第一张（墙滚走了第一张不在 = 照常找）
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
                modifier = Modifier.weight(1f).then(toFirstCard).then(if (editing) Modifier.background(colors.paper).border(3.dp, colors.spot) else Modifier),
                key = "search-field",
                default = true,
                label = "搜索",
                // 回到输入框 = 不在结果里挑了：卡片按最新的顺序排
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
                TvChip("补搜", false, { submit(term) }, key = "search-retry", trailing = "${run.failedCount} 站")
            }
        }
        if (choices.isNotEmpty()) {
            Row(Modifier.padding(start = TvSpec.LEFT, end = TvSpec.RIGHT, top = 24.dp), verticalAlignment = Alignment.CenterVertically) {
                BasicText(if (query.isBlank()) "最近搜索" else "联想片名", style = Guga.song(26.sp, FontWeight.SemiBold, colors.dim))
                LazyRow(Modifier.weight(1f).padding(start = 24.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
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
            sites.isEmpty() -> TvStateView("tvbox-tv-search-no-sites", "摊手", "没有能搜的站点", "爬虫站点要在「站点」页打开开关。")
            run == null || (groups.isEmpty() && !run.finished) -> TvStateView("tvbox-tv-search-wait", "摆稿纸", "正在搜「${term.trim()}」", null)
            groups.isEmpty() && run.failedCount > 0 -> TvStateView("tvbox-tv-search-retry", "摊手", "部分站点没有回应", null, action = "重试", onAction = { submit(term) })
            groups.isEmpty() -> TvStateView("tvbox-tv-search-none", "摊手", "没搜到「${term.trim()}」", null)
            else -> TvBoxSearchWall(run, groups, config, sub.id)
        }
    }
}

/** 搜索结果的墙：卡片的焦点键 `tvbs-<组 id>`（返回时落回它）；焦点到卡上 = 在结果里挑，卡片不重排。 */
@Composable
private fun TvBoxSearchWall(run: TvBoxSearchRun, groups: List<TvBoxGroup>, config: TvBoxConfig?, subId: String) {
    val g = LocalGraph.current
    val columns = TvBrowseSpec.COLUMNS
    val grid = rememberSaveable(run.query, saver = androidx.compose.foundation.lazy.grid.LazyGridState.Saver) {
        androidx.compose.foundation.lazy.grid.LazyGridState(run.scrollIndex, run.scrollOffset)
    }
    LaunchedEffect(grid, run) {
        snapshotFlow { grid.firstVisibleItemIndex to grid.firstVisibleItemScrollOffset }.collect { (i, o) ->
            run.scrollIndex = i
            run.scrollOffset = o
        }
    }
    val siteNames = remember(config) { config?.sites?.associate { it.key to it.name }.orEmpty() }
    TvSnap(TvBrowseSpec.WALL_TOP) {
        LazyVerticalGrid(
            GridCells.Fixed(columns),
            Modifier.fillMaxSize().testTag("tvbox-tv-search-wall"),
            state = grid,
            contentPadding = PaddingValues(start = TvSpec.LEFT, end = 1920.dp - TvSpec.LEFT - TvBrowseSpec.wallWidth(columns), top = TvBrowseSpec.WALL_TOP, bottom = TvBrowseSpec.WALL_TAIL),
            horizontalArrangement = Arrangement.spacedBy(TvSpec.POSTER_GAP),
            verticalArrangement = Arrangement.spacedBy(TvSpec.ROW_GAP),
        ) {
            itemsIndexed(groups, key = { _, x -> x.id }, contentType = { _, _ -> "poster" }) { _, x ->
                val pic = rememberTvBoxGroupPic(g, config, x)
                val best = x.best
                TvPosterCard(
                    Title(id = TvBoxRef(subId, best.siteKey, best.id).routeId, kind = Kind.Movie, name = x.name, art = Art(poster = pic)),
                    { openTvBoxGroup(g, subId, config, run, x) },
                    key = "tvbs-${x.id}",
                    sub = x.note { siteNames[it] },
                    onFocus = {
                        run.focusId = x.id
                        run.browsing = true
                    },
                )
            }
        }
    }
}

/* ------------------------------------------------------------------ 没登录 Emby 时的「我的」/ 记录 */

@Composable
fun TvBoxTvMe(today: Today) {
    val g = LocalGraph.current
    val seen = TvBoxHistory.entries
    Column(Modifier.fillMaxSize().testTag("tvbox-tv-me")) {
        TvPageHeader("看过", "WATCHED", today, trailing = "${seen.size} 部")
        Row(Modifier.padding(start = TvSpec.LEFT, top = 18.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            TvButton("设置", { g.nav.navigate(Route.Settings()) }, key = "me-settings", icon = GuguIcon.SlidersHorizontal, default = seen.isEmpty())
            TvButton("登录 Emby 服务器", { TvBoxHub.setActive(null); g.nav.reset(Route.Home) }, key = "me-emby")
        }
        if (seen.isNotEmpty()) TvBoxWall(seen.map { it.asTitle() }, seen.associate { it.item to (it.episodeName?.let { e -> "看到 $e" } ?: "接着看") }, onNearEnd = {})
    }
}

/* ------------------------------------------------------------------ 服务器页边 / 登录页里的「TVBox 订阅」 */

/** 一行订阅 + 「加订阅」（电视：系统输入法打地址）。[onEnter] = 进 TVBox 模式之后（收页边）。 */
@Composable
fun TvBoxTvSubs(onEnter: () -> Unit) {
    if (!com.gugaart.tvbox.TvBoxFeature.enabled) return
    val g = LocalGraph.current
    val wide = LocalWideNav.current
    val colors = Guga.colors
    remember(g) { TvBoxHub.bind(g) }
    var editing by remember { mutableStateOf(false) }
    var url by remember { mutableStateOf("") }
    var problem by remember { mutableStateOf<String?>(null) }
    fun submit() {
        val u = url.trim()
        if (!(u.startsWith("http://", true) || u.startsWith("https://", true))) {
            problem = "要 http:// 或 https:// 开头的地址"
            return
        }
        val sub = TvBoxHub.add(u, null)
        url = ""
        editing = false
        enterTvBox(sub.id, g.nav, wide)
        onEnter()
    }
    Column(Modifier.fillMaxWidth().testTag("tvbox-tv-subs")) {
        val none = TvBoxHub.subs.isEmpty()
        if (!none) TvSecHead("TVBox 订阅", "TVBOX", small = true)
        for ((i, s) in TvBoxHub.subs.withIndex()) {
            TvLineRow("tvbox-sub-$i", Rules.episodeNo(i + 1), s.name, if (s.id == TvBoxHub.activeId) "正在用" else stateNote(s.id), spotNote = s.id == TvBoxHub.activeId) {
                enterTvBox(s.id, g.nav, wide)
                onEnter()
            }
        }
        val groups = com.gugaart.ui.tv.detail.LocalTvGroups.current
        // LPD：一个订阅都没有时，这一行与首屏「Emby 服务器」行等大（136dp 大字），两行并列二选一
        val addLabel = if (none) "TVBox 订阅" else "＋ 加 TVBox 订阅"
        TvFocusable(onClick = { editing = !editing }, modifier = Modifier.fillMaxWidth().then(Modifier.tvMember(groups, "tvbox-add")).then(if (editing) Modifier.background(colors.paper).border(3.dp, colors.spot) else Modifier), key = "tvbox-add", label = addLabel) { focused ->
            Box(Modifier.fillMaxWidth().heightIn(min = if (none) 136.dp else 84.dp).padding(horizontal = if (none) 30.dp else 20.dp), contentAlignment = Alignment.CenterStart) {
                when {
                    editing -> TvEditText(url, { url = it; problem = null }, false, KeyboardType.Uri, ImeAction.Done, { submit() }) { editing = false }
                    else -> BasicText(addLabel, style = Guga.song(if (none) 54.sp else 26.sp, FontWeight.Black, if (focused) colors.onInk else colors.ink, letterSpacing = 0.06.em), maxLines = 1)
                }
            }
        }
        problem?.let { BasicText(it, Modifier.padding(start = 20.dp, top = 8.dp), style = Guga.song(22.sp, color = colors.seal)) }
    }
}
