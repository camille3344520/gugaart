package com.gugaart.ui.tvbox

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.gugaart.tvbox.TvBoxConfig
import com.gugaart.tvbox.TvBoxSiteKind
import com.gugaart.tvbox.TvHome
import com.gugaart.tvbox.TvVod
import com.gugaart.tvbox.pan.PanKind
import com.gugaart.ui.Today
import com.gugaart.ui.components.Chip
import com.gugaart.ui.components.CoverImage
import com.gugaart.ui.components.HatchPlate
import com.gugaart.ui.components.LoadingView
import com.gugaart.ui.components.Masthead
import com.gugaart.ui.components.PaperField
import com.gugaart.ui.components.PrimaryButton
import com.gugaart.ui.components.Rule
import com.gugaart.ui.components.SearchIdleView
import com.gugaart.ui.components.StateView
import com.gugaart.ui.chrome.PhoneTabBarSpec
import com.gugaart.ui.data.Framing
import com.gugaart.ui.data.Rules
import com.gugaart.ui.screens.BackRow
import com.gugaart.ui.screens.LocalChrome
import com.gugaart.ui.screens.ReportScroll
import com.gugaart.ui.screens.ScrollsToTop
import com.gugaart.ui.screens.StatusBand
import com.gugaart.ui.screens.scrolledPast
import com.gugaart.ui.theme.Guga
import com.gugugaga.app.nav.Route
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.ds.icons.GuguIcon
import com.gugugaga.ds.icons.Icon
import com.gugugaga.ds.physics.pressGraphics
import com.gugugaga.ds.physics.pressable
import com.gugugaga.ds.physics.rememberPressState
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
 * TVBox 模式的手机版面（安卓手机：订阅里的 jar 爬虫在本机跑，主理人 11-30「电视、手机集成王二小、饭太硬」）。
 * 版式照手机现成的那一套（报头 Masthead、纸色、宋体、底部标签栏）：首页 = 当前站点（站点一排、分类一排、三列海报），
 * 片库那一格 = 站点（网盘扫码在最上、爬虫开关、站点表），发现那一格 = 直播，我的（没 Emby 时 = 看过的）。
 */

/** 手机标签栏在 TVBox 模式下的字。 */
fun tvboxPhoneTabLabel(key: String, label: String): String = when (key) {
    "Discover" -> "直播"
    "Library" -> "站点"
    else -> label
}

/** 手机的一张海报（三列墙 / 横排）：图 + 片名两行 + 一行备注。长按不出 Emby 的菜单。 */
@Composable
private fun PhonePoster(name: String, pic: String?, remarks: String?, width: Dp, onOpen: () -> Unit) {
    val colors = Guga.colors
    val press = rememberPressState()
    Column(Modifier.width(width).pressable(press, label = name, onClick = onOpen).testTag("tvbox-phone-card")) {
        Box(Modifier.pressGraphics(press).fillMaxWidth().aspectRatio(2f / 3f)) {
            CoverImage(rememberTvBoxPic(pic), Modifier.fillMaxSize(), Framing(0.5f, 0.5f)) {
                HatchPlate(Rules.monogram(name, person = false), Modifier.fillMaxSize(), caption = name)
            }
        }
        BasicText(name, Modifier.padding(top = 8.dp), style = Guga.song(Guga.type.caption * 1.12f, FontWeight.Bold, lineHeight = Guga.type.caption * 1.5f), maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (!remarks.isNullOrBlank()) BasicText(remarks, Modifier.padding(top = 2.dp), style = Guga.note(Guga.type.caption * 0.9f, colors.dim), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** 一排横着滑的文字页签（分类 / 线路）：选中 = 大一号 + 专色下划线（和片库的库名一排同一个样子）。 */
@Composable
private fun PhoneTabs(items: List<Pair<String, Boolean>>, onPick: (Int) -> Unit) {
    val colors = Guga.colors
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(top = 16.dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
        for ((i, it) in items.withIndex()) {
            val (text, on) = it
            val press = rememberPressState()
            BasicText(
                text,
                Modifier.pressGraphics(press).pressable(press, label = text) { onPick(i) }
                    .drawBehind { if (on) drawLine(colors.spot, Offset(0f, size.height - 1.dp.toPx()), Offset(size.width, size.height - 1.dp.toPx()), 2.dp.toPx()) }
                    .padding(bottom = 10.dp),
                style = Guga.song(if (on) 20.sp else 16.sp, if (on) FontWeight.Black else FontWeight.Normal, if (on) colors.ink else colors.dim),
                maxLines = 1,
            )
        }
    }
}

/* ------------------------------------------------------------------ 首页：当前站点 */

@Composable
fun TvBoxPhoneHome(today: Today) {
    val sub = TvBoxHub.active ?: return
    val dimens = Guga.dimens
    when (val st = TvBoxHub.states[sub.id]) {
        null, TvBoxState.Loading -> PhonePage(sub.name, "TVBOX") { LoadingView(seed = today.day) }
        is TvBoxState.Failed -> PhonePage(sub.name, "TVBOX") { StateView("tvbox-failed", "摊手", "订阅没读出来", st.reason, action = "再试一次", onAction = { TvBoxHub.load(sub.id, force = true) }) }
        is TvBoxState.Depot -> PhonePage(sub.name, "DEPOT") {
            BasicText("多仓订阅", Modifier.padding(top = 12.dp), style = Guga.note(Guga.type.caption, Guga.colors.dim))
            for ((i, e) in st.entries.withIndex()) PhoneRow(Rules.episodeNo(i + 1), e.name, null) { TvBoxHub.pickDepot(sub.id, e.url) }
        }
        is TvBoxState.Ready -> PhoneSiteWall(sub, st.config, today)
    }
}

/** 报头 + 一列内容的普通页（站点、直播、看过、多仓）。 */
@Composable
private fun PhonePage(title: String, english: String, content: @Composable () -> Unit) {
    val dimens = Guga.dimens
    val scroll = rememberScrollState()
    ReportScroll(scroll)
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(horizontal = dimens.margin)) {
            Spacer(Modifier.height(dimens.statusBar + 8.dp))
            Masthead(volume = "", date = english, title = title, leading = "TVBOX")
            content()
            Spacer(Modifier.height(140.dp))
        }
        StatusBand(scrolledPast(scroll, 24f), Modifier.align(Alignment.TopCenter))
    }
}

@Composable
private fun PhoneSiteWall(sub: TvBoxSub, config: TvBoxConfig, today: Today) {
    val g = LocalGraph.current
    val colors = Guga.colors
    val dimens = Guga.dimens
    val spidersOn = TvBoxSpiderSwitch.version
    val runnable = remember(config, spidersOn) { TvBoxHub.browsable(config) }
    val site = TvBoxHub.site(sub.id, config)
    if (site == null) {
        PhonePage(sub.name, "TVBOX") {
            val canSearch = TvBoxHub.searchable(config).isNotEmpty()
            StateView(
                "tvbox-no-site", "摊手",
                if (config.sites.any { it.kind == TvBoxSiteKind.SpiderJar }) "订阅里的站点要打开爬虫开关" else "这个订阅里没有这台能用的站点",
                if (config.sites.any { it.kind == TvBoxSiteKind.SpiderJar }) "到「站点」打开「运行订阅里的爬虫」。" else null,
                action = if (canSearch) "去搜索" else null, onAction = if (canSearch) ({ g.nav.navigate(Route.Search()) }) else null,
            )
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
    val items = remember(site.key, tid) { mutableStateListOf<TvVod>() }
    var page by remember(site.key, tid) { mutableIntStateOf(0) }
    var pageCount by remember(site.key, tid) { mutableIntStateOf(1) }
    var loading by remember(site.key, tid) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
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
    val shown = if (tid.isEmpty()) h?.list.orEmpty() else items
    val recent = if (drive) emptyList() else TvBoxHistory.recent(sub.id, 12)
    fun open(v: TvVod) {
        when {
            v.isAction -> TvBoxActionState.trigger(
                vod = v,
                source = source,
                subId = sub.id,
                currentSiteKey = site.key,
                scope = g.scope,
                nav = g.nav,
                onRefreshList = ::refresh,
                copyText = { text -> g.deps.copyText?.invoke(text) },
            )
            v.id.startsWith("msearch:") -> g.nav.navigate(Route.Search(v.name))
            v.isFolder -> {
                folder = v.name
                tid = v.id
            }
            else -> {
                val ref = TvBoxRef(sub.id, v.siteKey.ifEmpty { site.key }, v.id)
                TvBoxDetails.rememberName(ref, v.name)
                g.nav.navigate(Route.Item(ref.routeId))
            }
        }
    }
    val grid = rememberLazyGridState()
    val chrome = LocalChrome.current
    val returnPx = with(LocalDensity.current) { PhoneTabBarSpec.RETURN_DP.toPx() }
    LaunchedEffect(grid, chrome, returnPx) {
        snapshotFlow { grid.firstVisibleItemIndex * 2000f + grid.firstVisibleItemScrollOffset }
            .collect { chrome.reportScroll(it, 0f, returnPx) }
    }
    ScrollsToTop { grid.animateScrollToItem(0) }
    val bandSolid by remember { derivedStateOf { grid.firstVisibleItemIndex > 0 || grid.firstVisibleItemScrollOffset > 24 } }
    LaunchedEffect(grid, shown.size) {
        snapshotFlow { grid.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }
            .distinctUntilChanged()
            .collect { last -> if (last >= grid.layoutInfo.totalItemsCount - 6) more() }
    }
    val cardW = ((com.gugugaga.ds.theme.LocalWindowDp.current.width - dimens.margin * 2 - 24.dp) / 3) - 0.5.dp
    Box(Modifier.fillMaxSize()) {
    LazyVerticalGrid(
        GridCells.Fixed(3),
        Modifier.fillMaxSize().testTag("tvbox-phone-home"),
        state = grid,
        contentPadding = PaddingValues(start = dimens.margin, end = dimens.margin, bottom = 140.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        item(span = { GridItemSpan(3) }) {
            Column {
                Spacer(Modifier.height(dimens.statusBar + 8.dp))
                Masthead(volume = "", date = "${runnable.size} 站", title = site.name, leading = "TVBOX")
                // 订阅名 ▾：点它 = 换服务器 / 换订阅的纸片
                val sp = rememberPressState()
                Row(
                    Modifier.padding(top = 4.dp).heightIn(min = 36.dp).pressable(sp, label = "换订阅：现在是 ${sub.name}") { com.gugaart.ui.servers.ServerSheet.show() },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BasicText(sub.name, Modifier.widthIn(max = 260.dp), style = Guga.note(12.5.sp, colors.dim), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Icon(GuguIcon.ChevronDown, colors.dim, 9.dp, Modifier.padding(start = 4.dp))
                }
                if (runnable.size > 1) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (s in runnable) Chip(s.name, s.key == site.key, { TvBoxHub.pickSite(sub.id, s.key) })
                }
                val cats = h?.categories.orEmpty()
                val showHome = !drive || !h?.list.isNullOrEmpty()
                val tabs = buildList {
                    if (showHome) add("推荐" to tid.isEmpty())
                    for (c in cats) add(c.name to (tid == c.id))
                    folder?.takeIf { tid.isNotEmpty() && cats.none { it.id == tid } }?.let { add(it to true) }
                }
                if (tabs.isNotEmpty()) PhoneTabs(tabs) { index ->
                    val i = if (showHome) index else index + 1
                    when {
                        i == 0 -> { tid = ""; folder = null }
                        i - 1 < cats.size -> { tid = cats[i - 1].id; folder = null }
                    }
                }
                Rule(strong = true)
                if (tid.isEmpty() && recent.isNotEmpty()) {
                    BasicText("接着看", Modifier.padding(top = 16.dp, bottom = 10.dp), style = Guga.song(18.sp, FontWeight.Black))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        itemsIndexed(recent, key = { _, w -> w.item }) { _, w ->
                            PhonePoster(w.name, w.pic, w.episodeName?.let { "看到 $it" } ?: "接着看", 104.dp) {
                                w.playRef?.let { g.nav.navigate(Route.Play(it.routeId, startMs = w.positionMs.takeIf { ms -> ms > 5_000 })) }
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                }
                when {
                    h == null && homeError != null -> StateView("tvbox-home-error", "摊手", "这个站点没打开", homeError, action = "再试一次", onAction = { attempt++ })
                    h == null -> LoadingView(seed = today.day)
                    shown.isEmpty() && !loading -> StateView("tvbox-empty", "摊手", if (tid.isEmpty()) "这个站点首页没有推荐" else "这一类没有片子", null)
                    else -> Spacer(Modifier.height(14.dp))
                }
            }
        }
        itemsIndexed(shown, key = { _, v -> v.siteKey + "|" + v.id }) { _, v ->
            PhonePoster(v.name, v.pic, v.remarks, cardW) { open(v) }
        }
        if (loading) item(span = { GridItemSpan(3) }) {
            BasicText("正在取下一页", Modifier.padding(vertical = 16.dp), style = Guga.note(Guga.type.caption, colors.faint))
        }
    }
    StatusBand(bandSolid, Modifier.align(Alignment.TopCenter))
    }
}

/** 一行（站点表、网盘、多仓）：编号 + 名字 + 右边一句。 */
@Composable
private fun PhoneRow(number: String, name: String, note: String?, dim: Boolean = false, spotNote: Boolean = false, onClick: (() -> Unit)?) {
    val colors = Guga.colors
    val press = rememberPressState()
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp)
            .then(if (onClick != null) Modifier.pressGraphics(press).pressable(press, label = name, onClick = onClick) else Modifier)
            .drawBehind { drawLine(colors.line, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx()) }
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (number.isNotEmpty()) BasicText(number, Modifier.width(36.dp), style = Guga.numeral(15.sp, colors.faint), maxLines = 1)
        BasicText(name, Modifier.weight(1f), style = Guga.song(17.sp, FontWeight.Bold, if (dim) colors.faint else colors.ink), maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (note != null) BasicText(note, Modifier.padding(start = 12.dp).widthIn(max = 170.dp), style = Guga.song(12.5.sp, color = if (spotNote) colors.spot else colors.faint), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/* ------------------------------------------------------------------ 站点（片库那一格）：网盘 + 爬虫开关 + 站点表 */

@Composable
fun TvBoxPhoneSites(today: Today) {
    val sub = TvBoxHub.active ?: return
    val g = LocalGraph.current
    val colors = Guga.colors
    remember(g) { PanAccounts.bind(g) }
    val config = TvBoxHub.config(sub.id)
    val sites = config?.sites.orEmpty()
    var qrFor by remember { mutableStateOf<PanKind?>(null) }
    PhonePage("站点", "SITES") {
        BasicText("网盘", Modifier.padding(top = 22.dp, bottom = 6.dp), style = Guga.song(20.sp, FontWeight.Black, letterSpacing = 0.08.em))
        Rule(strong = true)
        for ((i, k) in PanKind.entries.withIndex()) {
            val signed = PanAccounts.signedIn(k)
            PhoneRow(Rules.episodeNo(i + 1), panName(k), if (signed) "已登录 · ${PanAccounts.names[k]}" else if (qrFor == k) "扫码中" else "点这里扫码登录", spotNote = signed) {
                if (signed) g.nav.navigate(Route.Item(TvBoxRef(PAN_SUB, PanPlace(k, null).site, "").routeId))
                else qrFor = if (qrFor == k) null else k
            }
            if (qrFor == k) Box(Modifier.padding(vertical = 16.dp)) { PhoneQrBlock(k) { qrFor = null } }
        }
        BasicText("站点", Modifier.padding(top = 28.dp, bottom = 6.dp), style = Guga.song(20.sp, FontWeight.Black, letterSpacing = 0.08.em))
        Rule(strong = true)
        if (TvBoxSpiderSwitch.show(sites)) {
            val on = com.gugaart.tvbox.TvBoxSpiders.enabled
            PhoneRow("", "运行订阅里的爬虫", if (on) "开着" else "关着", spotNote = on) { com.gugaart.tvbox.TvBoxSpiders.setEnabled(!on) }
        }
        when (val st = TvBoxHub.states[sub.id]) {
            null, TvBoxState.Loading -> LoadingView(seed = today.day)
            is TvBoxState.Failed -> StateView("tvbox-failed", "摊手", "订阅没读出来", st.reason, action = "再试一次", onAction = { TvBoxHub.load(sub.id, force = true) })
            is TvBoxState.Depot -> BasicText("多仓订阅", Modifier.padding(vertical = 16.dp), style = Guga.note(Guga.type.caption, colors.dim))
            is TvBoxState.Ready -> {
                val current = TvBoxHub.site(sub.id, st.config)?.key
                for ((i, s) in sites.sortedBy { if (it.usableHere()) 0 else 1 }.withIndex()) {
                    val why = unsupportedNote(s)
                    val note = listOfNotNull(kindLabel(s.kind), why ?: when {
                        s.kind == TvBoxSiteKind.PanSearch -> "在搜索里用"
                        s.kind == TvBoxSiteKind.MyDrive -> if (TvBoxHub.driveAvailable(s, st.config)) "订阅网盘配置" else "使用上方网盘"
                        s.key == current -> "正在用"
                        else -> null
                    }).joinToString(" · ")
                    PhoneRow(Rules.episodeNo(i + 1), s.name, note, dim = why != null, spotNote = why == null, onClick = when {
                        why != null || (s.kind == TvBoxSiteKind.MyDrive && !TvBoxHub.driveAvailable(s, st.config)) -> null
                        s.kind == TvBoxSiteKind.PanSearch -> ({ g.nav.navigate(Route.Search()) })
                        else -> ({
                            TvBoxHub.pickSite(sub.id, s.key)
                            com.gugaart.ui.tvbox.TvBoxPhoneNav.goHome()
                        })
                    })
                }
            }
        }
    }
}

/** 手机里换回「首页」那一格（标签栏的状态在 GugaartApp 里，由它装上这个回调）。 */
object TvBoxPhoneNav {
    var goHome: () -> Unit = {}
}

/** 手机的扫码块：二维码 + 一句状态（站点页和「播放前弹出来」的框共用）。 */
@Composable
internal fun PhoneQrBlock(k: PanKind, onSignedIn: () -> Unit) {
    val colors = Guga.colors
    val state = rememberQrLogin(k, onSignedIn)
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(232.dp).background(Color.White), contentAlignment = Alignment.Center) {
            val q = state.qr
            if (q != null && state.problem == null) com.gugaart.ui.qr.QrImage(q.content, Modifier.size(220.dp))
            else if (state.problem == null) BasicText("正在取二维码", style = Guga.note(13.sp, Color(0xFF555555)))
        }
        BasicText(state.line(k), Modifier.padding(top = 12.dp), style = Guga.song(16.sp, FontWeight.Black).copy(textAlign = TextAlign.Center), maxLines = 2)
        BasicText("用另一台手机扫，或截图后在「${panApp(k)}」里识别", Modifier.padding(top = 6.dp), style = Guga.note(12.sp, colors.faint).copy(textAlign = TextAlign.Center), maxLines = 2)
        if (state.canRetry) Chip("换一张", false, { state.retry() }, Modifier.padding(top = 10.dp))
    }
}

/** 网盘没登录时「播放前弹出来」的扫码框（手机）：贴底的一张纸，点外面 = 取消。 */
@Composable
fun PhonePanLoginHost() {
    if (!com.gugaart.tvbox.TvBoxFeature.enabled) return
    val k = PanLoginPrompt.kind ?: return
    val colors = Guga.colors
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)).pressable(rememberPressState(), label = "取消") { PanLoginPrompt.cancel() }.testTag("tvbox-phone-pan-login"), contentAlignment = Alignment.BottomCenter) {
        Column(Modifier.fillMaxWidth().background(colors.paper).pressable(rememberPressState(), label = null) {}.padding(horizontal = Guga.dimens.margin, vertical = 22.dp).padding(bottom = 24.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BasicText("登录${panName(k)}再放", Modifier.weight(1f), style = Guga.song(20.sp, FontWeight.Black), maxLines = 1)
                Chip("取消", false, { PanLoginPrompt.cancel() })
            }
            Spacer(Modifier.height(18.dp))
            PhoneQrBlock(k) { PanLoginPrompt.done() }
        }
    }
}

/** 第一次进 TVBox：提示填 TMDB key（手机，贴底的一张纸；TvBoxTmdbPrompt.kt）。点纸外 = 这次先不管。 */
@Composable
fun PhoneTmdbPromptHost() {
    if (!com.gugaart.tvbox.TvBoxFeature.enabled) return
    val g = LocalGraph.current
    val active = TvBoxHub.active
    LaunchedEffect(active != null) { if (active != null) TvBoxTmdbPrompt.maybeShow(g) }
    if (!TvBoxTmdbPrompt.open) return
    val colors = Guga.colors
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var adding by remember { mutableStateOf(false) }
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
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)).pressable(rememberPressState(), label = "以后再说") { TvBoxTmdbPrompt.later() }.testTag("tvbox-phone-tmdb"), contentAlignment = Alignment.BottomCenter) {
        Column(Modifier.fillMaxWidth().background(colors.paper).pressable(rememberPressState(), label = null) {}.imePadding().padding(horizontal = Guga.dimens.margin, vertical = 22.dp).padding(bottom = 24.dp)) {
            BasicText("添加 TMDB key", style = Guga.song(20.sp, FontWeight.Black), maxLines = 1)
            BasicText("搜索、集数、弹幕和字幕更准。", Modifier.padding(top = 10.dp), style = Guga.song(14.sp, color = colors.dim, lineHeight = 22.sp), maxLines = 3)
            if (adding) {
                PaperField("TMDB key", key, { key = it; note = null }, Modifier.padding(top = 14.dp), keyboard = KeyboardType.Ascii, ime = ImeAction.Done, onIme = { save() }, error = note != null && !busy, tag = "tvbox-phone-tmdb-key")
                note?.let { BasicText(it, Modifier.padding(top = 8.dp), style = Guga.song(13.sp, color = if (busy) colors.dim else colors.seal), maxLines = 1) }
                Row(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Chip("保存", true, { save() })
                    Chip("取消", false, { adding = false; note = null })
                }
            } else {
                Row(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Chip("添加", true, { adding = true })
                    Chip("忽略", false, { TvBoxTmdbPrompt.ignore(g) })
                }
            }
        }
    }
}

/* ------------------------------------------------------------------ 详情 */

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TvBoxPhoneDetail(ref: TvBoxRef, today: Today) {
    val g = LocalGraph.current
    val colors = Guga.colors
    val dimens = Guga.dimens
    if (PanPlace.parse(ref.site) != null) {
        TvBoxPhonePanFolder(ref, today)
        return
    }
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
    val scroll = rememberScrollState()
    Box(Modifier.fillMaxSize()) {
        val d = detail
        Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(horizontal = dimens.margin)) {
            Spacer(Modifier.height(dimens.statusBar + 58.dp))
            when {
                d == null && error != null -> StateView("tvbox-detail-error", "摊手", "这部片没打开", error, action = "再试一次", onAction = { attempt++ })
                d == null -> LoadingView(seed = today.day)
                else -> {
                    // 一部片一份选集（TvBoxEpisodes.kt）：这个来源的所有线路 + 同一部片别的来源（后台读），按集号排好；线路放的时候自动挑
                    val work = rememberTvBoxWork(ref, d)
                    val list = work.list
                    val eps = list.episodes
                    val watch = TvBoxHistory.of(ref.item)
                    val resume = tvboxResumeEpisode(list, watch, d)
                    val lock = TvBoxHistory.lockOf(ref)
                    val button = tvboxPlayButton(ref, d, list, resume)
                    var picking by remember(ref.item) { mutableStateOf(false) }
                    Row {
                        Box(Modifier.width(118.dp).aspectRatio(2f / 3f)) {
                            CoverImage(rememberTvBoxPic(d.pic), Modifier.fillMaxSize(), Framing(0.5f, 0.5f)) {
                                HatchPlate(Rules.monogram(TvBoxDetails.displayTitle(ref, d), person = false), Modifier.fillMaxSize(), caption = TvBoxDetails.displayTitle(ref, d))
                            }
                        }
                        Column(Modifier.padding(start = 16.dp).weight(1f)) {
                            BasicText(TvBoxDetails.displayTitle(ref, d), style = Guga.song(24.sp, FontWeight.Black, lineHeight = 30.sp), maxLines = 3, overflow = TextOverflow.Ellipsis)
                            val meta = listOfNotNull(d.year?.takeIf { it.isNotBlank() }, d.area?.takeIf { it.isNotBlank() }, d.typeName?.takeIf { it.isNotBlank() }).joinToString(" · ")
                            if (meta.isNotEmpty()) BasicText(meta, Modifier.padding(top = 8.dp), style = Guga.note(13.sp, colors.dim), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            d.remarks?.takeIf { it.isNotBlank() }?.let { BasicText(it, Modifier.padding(top = 4.dp), style = Guga.note(13.sp, colors.spot), maxLines = 1, overflow = TextOverflow.Ellipsis) }
                            d.actor?.takeIf { it.isNotBlank() }?.let { BasicText("主演 " + names(it), Modifier.padding(top = 6.dp), style = Guga.song(12.5.sp, color = colors.dim), maxLines = 2, overflow = TextOverflow.Ellipsis) }
                        }
                    }
                    when {
                        button.canPlay -> PrimaryButton(button.label, { button.onClick(g) }, Modifier.padding(top = 20.dp).fillMaxWidth())
                        work.loading -> BasicText("正在找别的来源", Modifier.padding(top = 20.dp), style = Guga.note(13.sp, colors.faint))
                        else -> BasicText("站点没给能放的线路", Modifier.padding(top = 20.dp), style = Guga.note(13.sp, colors.faint))
                    }
                    d.content?.let(::plainText)?.takeIf { it.isNotBlank() }?.let { BasicText(it, Modifier.padding(top = 18.dp), style = Guga.song(14.sp, lineHeight = 22.sp), maxLines = 6, overflow = TextOverflow.Ellipsis) }
                    if (eps.isNotEmpty() || list.lines.isNotEmpty()) {
                        val many = eps.size > 1
                        // 标题一行：选集 N 集 ……「线路：自动 ▾」（点开：锁一条线路 / 回到自动）
                        Row(Modifier.fillMaxWidth().padding(top = 26.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            BasicText(if (many) "选集" else "线路", style = Guga.song(20.sp, FontWeight.Black, letterSpacing = 0.08.em), maxLines = 1)
                            if (many) BasicText("${eps.size} 集", Modifier.padding(start = 10.dp), style = Guga.note(13.sp, colors.faint), maxLines = 1)
                            Spacer(Modifier.weight(1f))
                            val press = rememberPressState()
                            Row(
                                Modifier.padding(start = 12.dp).pressGraphics(press).pressable(press, label = "线路") { picking = !picking }.padding(vertical = 4.dp).testTag("tvbox-line-pick"),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                BasicText("线路：" + tvboxLockLabel(list, lock), Modifier.widthIn(max = 210.dp), style = Guga.song(14.sp, FontWeight.Bold, colors.spot), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Icon(if (picking) GuguIcon.ChevronUp else GuguIcon.ChevronDown, colors.spot, 14.dp, Modifier.padding(start = 4.dp))
                            }
                        }
                        Rule(strong = true)
                        if (picking) {
                            val auto = list.line(lock) == null
                            PhoneRow("", "自动", if (auto) "正在用" else null, spotNote = auto) {
                                picking = false
                                pickTvBoxLine(g, ref, null)
                            }
                            for (c in list.lines) {
                                val on = c.key == lock
                                PhoneRow("", c.label, if (on) "正在用" else if (c.share != null) "分享" else "${c.count} 集", spotNote = on) {
                                    picking = false
                                    pickTvBoxLine(g, ref, c)
                                }
                            }
                        }
                        // 这一集只有没登的网盘有：格子上写是哪一家，点了放 → 播放器弹那家的扫码（主理人 12-02）
                        val needs = remember(list, work.status) { eps.associate { e -> e.number to tvboxEpisodeNeeds(e, work.status) } }
                        tvboxNeedsNote(needs)?.let { BasicText(it, Modifier.padding(top = 12.dp), style = Guga.note(12.sp, colors.dim), maxLines = 2) }
                        if (many) {
                            FlowRow(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                for (e in eps) {
                                    val need = needs[e.number]?.let(::tvboxPanShort)
                                    if (e.missing) PhoneMissingChip(e.label) else Chip(if (need != null) "${e.label} · $need" else e.label, resume?.number == e.number, { playTvBoxEpisode(g, ref, e.number) })
                                }
                            }
                        }
                        // 预告 / 花絮 / 彩蛋：不混进正片，排在最后
                        if (list.extras.isNotEmpty()) {
                            BasicText("预告花絮", Modifier.padding(top = 24.dp, bottom = 8.dp), style = Guga.song(16.sp, FontWeight.Black, letterSpacing = 0.08.em), maxLines = 1)
                            Rule()
                            FlowRow(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                for ((i, c) in list.extras.withIndex()) Chip(c.name.ifBlank { "花絮 ${i + 1}" }, false, { playTvBoxCandidate(g, c) })
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(140.dp))
        }
        BackRow(detail?.name ?: "", solid = scrolledPast(scroll, 120f), onBack = { if (!g.nav.pop()) g.nav.reset(Route.Home) })
    }
}

/** 选集里哪条线路都没有的那一集：灰字细框 +「没有资源」，点了不放（和 [Chip] 同高）。 */
@Composable
private fun PhoneMissingChip(text: String) {
    val colors = Guga.colors
    Row(
        Modifier.heightIn(min = 34.dp).border(1.dp, colors.line).padding(horizontal = 12.dp).testTag("tvbox-ep-missing"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        BasicText(text, style = Guga.song(12.5.sp, color = colors.faint), maxLines = 1)
        BasicText("没有资源", style = Guga.note(11.sp, colors.faint), maxLines = 1)
    }
}

/* ------------------------------------------------------------------ 网盘目录 */

@Composable
private fun TvBoxPhonePanFolder(ref: TvBoxRef, today: Today) {
    val g = LocalGraph.current
    val colors = Guga.colors
    val dimens = Guga.dimens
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
    val scroll = rememberScrollState()
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(horizontal = dimens.margin)) {
            Spacer(Modifier.height(dimens.statusBar + 58.dp))
            BasicText(title, style = Guga.song(26.sp, FontWeight.Black), maxLines = 2)
            Rule(Modifier.padding(top = 12.dp), strong = true)
            val list = files
            when {
                list == null && error != null -> StateView("tvbox-pan-error", "摊手", "目录没打开", error, action = "再试一次", onAction = { attempt++ })
                list == null -> LoadingView(seed = today.day)
                list.isEmpty() -> StateView("tvbox-pan-empty", "摊手", "这个目录是空的", null)
                else -> {
                    val vids = list.filter { it.isVideo }
                    for ((i, f) in list.withIndex()) {
                        val vi = vids.indexOf(f)
                        PhoneRow(Rules.episodeNo(i + 1), f.name, if (f.isFolder) "目录" else f.size?.let(::sizeText), dim = !f.isFolder && !f.isVideo, onClick = when {
                            f.isFolder -> ({
                                PanFolders.titles[ref.site + "|" + f.id] = f.name
                                g.nav.navigate(Route.Item(TvBoxRef(PAN_SUB, ref.site, f.id).routeId))
                            })
                            f.isVideo -> ({
                                PanFolders.titles[ref.site + "|" + ref.vod] = title
                                PanLoginPrompt.ask(place.kind) {
                                    val needsSave = place.share != null && !PanAccounts.drive(place.kind).shareStreamsWithoutSave && !PanAccounts.saveOk(place.kind)
                                    if (needsSave) confirm = vi else play(vi)
                                }
                            })
                            else -> null
                        })
                        if (confirm != null && confirm == vi && f.isVideo) {
                            Column(Modifier.padding(vertical = 12.dp)) {
                                BasicText("要先转存到网盘根目录的「gugaart-temp」，放下一部时清掉上一部。", style = Guga.song(13.5.sp, lineHeight = 21.sp), maxLines = 4)
                                Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Chip("转存并播放", true, { PanAccounts.allowSave(place.kind); confirm = null; play(vi) })
                                    Chip("取消", false, { confirm = null })
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(140.dp))
        }
        BackRow(title, solid = scroll.value > 120, onBack = { if (!g.nav.pop()) g.nav.reset(Route.Home) })
    }
}

/* ------------------------------------------------------------------ 直播 */

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TvBoxPhoneLive(today: Today) {
    val sub = TvBoxHub.active ?: return
    val config = TvBoxHub.config(sub.id)
    val g = LocalGraph.current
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
    PhonePage("直播", "LIVE") {
        when {
            config == null -> LoadingView(seed = today.day)
            config.lives.isEmpty() -> StateView("tvbox-live-none", "摊手", "这个订阅没有直播源", null)
            else -> {
                if (config.lives.size > 1) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for ((i, l) in config.lives.withIndex()) Chip(l.name, i == index, { index = i })
                }
                val gs = groups
                when {
                    gs == null && error != null -> StateView("tvbox-live-error", "摊手", "直播源没打开", error, action = "再试一次", onAction = { attempt++ })
                    gs == null -> LoadingView(seed = today.day)
                    gs.isEmpty() -> StateView("tvbox-live-empty", "摊手", "这个直播源是空的", null)
                    else -> {
                        val cur = gs.getOrNull(group) ?: gs.first()
                        PhoneTabs(gs.mapIndexed { i, x -> "${x.name}（${x.channels.size}）" to (x === cur) }) { group = it }
                        Rule(strong = true)
                        FlowRow(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            for (ch in cur.channels) Chip(ch.name, false, { g.nav.navigate(Route.Play(TvBoxRef(sub.id, LIVE_SITE + index, ch.name, line = 0, episode = 0).routeId)) })
                        }
                    }
                }
            }
        }
    }
}

/* ------------------------------------------------------------------ 搜索 */

/*
 * 全站搜索（数据在 TvBoxSearchStore.kt）：报头 + 输入框 + 进度一行，下面三列海报（同首页的墙）；
 * 只问影视站（[TvBoxHub.searchSites]）；一张 = 各站同名同年的结果合成的一部片，备注行「N 个来源 · 4K · 2026」。
 * 点开 = 清晰度最高的那个来源，其余的交给播放器换源；从详情回来结果、顺序、滚动位置都还在（不重搜）。
 */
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
    fun submit() {
        term = query.trim()
        submission++
    }
    val run = rememberTvBoxSearch(g, sub.id, config, sites, term, submission)
    val grid = rememberSaveable(term, saver = androidx.compose.foundation.lazy.grid.LazyGridState.Saver) {
        androidx.compose.foundation.lazy.grid.LazyGridState(run?.scrollIndex ?: 0, run?.scrollOffset ?: 0)
    }
    // 滚过了报头 = 在结果里挑：已经排出来的卡不挪，新卡接在后面
    val browsing by remember(grid) { derivedStateOf { grid.firstVisibleItemIndex > 0 } }
    val groups = run?.let { r -> remember(r, r.groups, browsing) { r.ordered(browsing) } }.orEmpty()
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
    val siteNames = remember(config) { config?.sites?.associate { it.key to it.name }.orEmpty() }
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
                    Masthead(volume = "", date = "一起搜 ${sites.size} 个站", title = "搜索", leading = "TVBOX")
                    PaperField(
                        "片名", query, { query = it }, Modifier.padding(top = 16.dp),
                        placeholder = "输入片名，回车搜", ime = ImeAction.Search, onIme = ::submit,
                        tag = "tvbox-phone-search-field",
                        trailing = { Chip("搜", true, ::submit) },
                    )
                    when {
                        term.isBlank() -> SearchIdleView(seed = today.day)
                        sites.isEmpty() -> StateView("tvbox-search-no-sites", "摊手", "没有能搜的站点", "爬虫站点要在「站点」里打开开关。")
                        else -> {
                            val r = run
                            val line = when {
                                r == null -> "已搜 0 / ${sites.size} 个站"
                                !r.finished -> "已搜 ${r.done} / ${r.total} 个站"
                                else -> "${r.total} 个站搜完 · ${groups.size} 部"
                            }
                            BasicText(line, Modifier.padding(top = 10.dp).testTag("tvbox-phone-search-progress"), style = Guga.note(Guga.type.caption, colors.faint), maxLines = 1)
                            if (r != null && r.finished && groups.isEmpty()) StateView("tvbox-search-none", "摊手", "没搜到「${term.trim()}」", null)
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                }
            }
            itemsIndexed(groups, key = { _, x -> x.id }) { _, x ->
                val pic = rememberTvBoxGroupPic(g, config, x)
                PhonePoster(x.name, pic, x.note { siteNames[it] }, cardW) { openTvBoxGroup(g, sub.id, config, run, x) }
            }
        }
        StatusBand(bandSolid, Modifier.align(Alignment.TopCenter))
    }
}

/* ------------------------------------------------------------------ 没登录 Emby 时的「我的」 */

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TvBoxPhoneMe(today: Today) {
    val g = LocalGraph.current
    val seen = TvBoxHistory.entries
    val cardW = ((com.gugugaga.ds.theme.LocalWindowDp.current.width - Guga.dimens.margin * 2 - 24.dp) / 3) - 0.5.dp
    PhonePage("我的", "MINE") {
        Row(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip("设置", false, { g.nav.navigate(Route.Settings()) })
            Chip("登录 Emby 服务器", false, { TvBoxHub.setActive(null); g.nav.reset(Route.Home) })
        }
        BasicText("看过的 · ${seen.size} 部", Modifier.padding(top = 24.dp, bottom = 12.dp), style = Guga.song(18.sp, FontWeight.Black))
        if (seen.isEmpty()) {
            StateView("tvbox-me-empty", "摊手", "还没有看过的片", null)
        } else {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
                for (w in seen.take(60)) PhonePoster(w.name, w.pic, w.episodeName?.let { "看到 $it" } ?: "接着看", cardW) {
                    w.playRef?.let { g.nav.navigate(Route.Play(it.routeId, startMs = w.positionMs.takeIf { ms -> ms > 5_000 })) }
                }
            }
        }
    }
}

/* ------------------------------------------------------------------ 登录页 / 换服务器纸片里的「TVBox 订阅」 */
@Composable
fun TvBoxPhoneSubs(onEnter: () -> Unit) {
    if (!com.gugaart.tvbox.TvBoxFeature.enabled) return
    val g = LocalGraph.current
    val wide = com.gugaart.ui.wide.LocalWideNav.current
    val colors = Guga.colors
    remember(g) { TvBoxHub.bind(g) }
    var adding by remember { mutableStateOf(false) }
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
        adding = false
        enterTvBox(sub.id, g.nav, wide)
        TvBoxPhoneNav.goHome()
        onEnter()
    }
    val none = TvBoxHub.subs.isEmpty()
    Column(Modifier.fillMaxWidth().padding(top = if (none) 12.dp else 26.dp).testTag("tvbox-phone-subs")) {
        if (!none) {
            BasicText("TVBOX · 不用 Emby，用订阅", style = Guga.song(12.sp, FontWeight.SemiBold, colors.spot, letterSpacing = 0.2.em), maxLines = 1)
            Spacer(Modifier.height(6.dp))
        }
        for ((i, s) in TvBoxHub.subs.withIndex()) {
            PhoneRow(Rules.episodeNo(i + 1), s.name, if (s.id == TvBoxHub.activeId) "正在用" else stateNote(s.id), spotNote = s.id == TvBoxHub.activeId) {
                enterTvBox(s.id, g.nav, wide)
                TvBoxPhoneNav.goHome()
                onEnter()
            }
        }
        if (adding) {
            PaperField("订阅地址", url, { url = it; problem = null }, Modifier.padding(top = 12.dp), placeholder = "http(s)://…", keyboard = KeyboardType.Uri, ime = ImeAction.Done, onIme = { submit() }, error = problem != null, tag = "tvbox-phone-url")
            problem?.let { BasicText(it, Modifier.padding(top = 6.dp), style = Guga.note(12.sp, colors.seal)) }
            Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip("进去", true, { submit() })
                Chip("取消", false, { adding = false; url = ""; problem = null })
            }
        } else if (none) {
            // LPD：与「Emby 服务器」按钮等大（通栏墨底），首屏二选一
            val press = com.gugugaga.ds.physics.rememberPressState()
            Row(
                Modifier.fillMaxWidth().pressGraphics(press).heightIn(min = 54.dp).background(colors.ink).pressable(press, label = "TVBox 订阅") { adding = true },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
            ) {
                BasicText("TVBox 订阅", style = Guga.song(Guga.type.lead, FontWeight.Bold, colors.onInk, letterSpacing = 0.06.em), maxLines = 1)
            }
        } else {
            Chip("＋ 用 TVBox 订阅", false, { adding = true }, Modifier.padding(top = 12.dp))
        }
    }
}
