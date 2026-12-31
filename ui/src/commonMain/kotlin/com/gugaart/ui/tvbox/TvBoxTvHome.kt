package com.gugaart.ui.tvbox

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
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
import com.gugaart.tvbox.SpiderFresh
import com.gugaart.tvbox.TvBoxConfig
import com.gugaart.tvbox.TvBoxSite
import com.gugaart.tvbox.TvBoxSiteKind
import com.gugaart.tvbox.TvHome
import com.gugaart.ui.Today
import com.gugaart.ui.data.Rules
import com.gugaart.ui.data.Title
import com.gugaart.ui.mascot.MascotPoseNamed
import com.gugaart.ui.theme.Guga
import com.gugaart.ui.tv.TV_GRID_HANDED
import com.gugaart.ui.tv.TvBack
import com.gugaart.ui.tv.TvBrowseSpec
import com.gugaart.ui.tv.TvButton
import com.gugaart.ui.tv.TvChip
import com.gugaart.ui.tv.TvFocusKind
import com.gugaart.ui.tv.TvFocusable
import com.gugaart.ui.tv.TvGridTail
import com.gugaart.ui.tv.TvLongPressMenu
import com.gugaart.ui.tv.TvMenuAction
import com.gugaart.ui.tv.TvMenuKey
import com.gugaart.ui.tv.TvPageHeader
import com.gugaart.ui.tv.TvRow
import com.gugaart.ui.tv.TvRowState
import com.gugaart.ui.tv.TvScrollColumn
import com.gugaart.ui.tv.TvServerPanel
import com.gugaart.ui.tv.TvSpec
import com.gugaart.ui.tv.TvStateView
import com.gugaart.ui.tv.detail.TvSecHead
import com.gugaart.ui.tv.moveHomeFocus
import com.gugaart.ui.tv.rememberTvLitChip
import com.gugaart.ui.tv.tv
import com.gugaart.ui.wide.LocalWideNav
import com.gugaart.ui.wide.WideTab
import com.gugugaga.app.nav.Route
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.ds.icons.GuguIcon
import com.gugugaga.ds.physics.LocalMotionPrefs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.EmptyCoroutineContext








private const val LATE_MS = 150L


private const val STORED_LATE_MS = 1_000L


private const val STALE_ALPHA = 0.3f


private const val RECENT_FRAMES = 60

@Composable
fun TvBoxTvHome(today: Today) {
    val sub = TvBoxHub.active ?: return
    val state = TvBoxHub.states[sub.id]
    if (state is TvBoxState.Depot) return TvBoxDepots(sub, state, today)
    val config = (state as? TvBoxState.Ready)?.config
    val site = config?.let { TvBoxHub.site(sub.id, it) }
    if (config != null && site == null) return TvBoxNoSite(sub, config, today)
    val recent = TvBoxHistory.recent(sub.id, 12)

    if (config == null && recent.isEmpty()) return TvBoxReading(sub, state, today)
    key(sub.id) { TvBoxTvSite(sub, state, config, site, recent, today) }
}


@Composable
private fun TvBoxReading(sub: TvBoxSub, state: TvBoxState?, today: Today) {
    if (state is TvBoxState.Failed) {
        Column(Modifier.fillMaxSize()) {
            TvPageHeader(sub.shownName ?: "订阅", "TVBOX", today)
            TvStateView("tvbox-tv-failed", "摊手", "订阅加载失败", state.reason, action = "重试", onAction = { TvBoxHub.load(sub.id, force = true) })
        }
        return
    }
    val late = rememberLate(true, readingLateMs(sub))
    Column(Modifier.fillMaxSize().testTag("tvbox-tv-loading")) {
        TvPageHeader(if (late) sub.shownName ?: "订阅" else "", "TVBOX", today)
        if (late) TvStateView("tvbox-tv-loading", "摆稿纸", "正在加载订阅", null, action = "切换订阅", onAction = { TvServerPanel.show() })
    }
}


@Composable
private fun TvBoxDepots(sub: TvBoxSub, state: TvBoxState.Depot, today: Today) {
    Column(Modifier.fillMaxSize().testTag("tvbox-tv-depot")) {
        TvPageHeader(sub.shownName ?: "订阅", "DEPOT", today, trailing = "多仓订阅")
        if (state.entries.isEmpty()) {
            TvStateView("tvbox-tv-depot-empty", "摊手", "多仓订阅为空", null, action = "切换订阅", onAction = { TvServerPanel.show() })
        } else {
            val names = remember(state.entries) { TvBoxNames(state.entries.map { it.name }) }
            TvScrollColumn(Modifier.padding(start = TvSpec.LEFT, end = TvSpec.RIGHT, top = 24.dp, bottom = TvSpec.BOTTOM)) {
                for ((i, e) in state.entries.withIndex()) TvLineRow("depot-$i", Rules.episodeNo(i + 1), names.label(e.name), null, default = i == 0) { TvBoxHub.pickDepot(sub.id, e.url) }
            }
        }
    }
}


@Composable
private fun TvBoxNoSite(sub: TvBoxSub, config: TvBoxConfig, today: Today) {
    val g = LocalGraph.current
    val nav = LocalWideNav.current
    val needsSpider = !TvBoxSpiderSwitch.version && TvBoxSpiderSwitch.show(config.sites)
    Column(Modifier.fillMaxSize().testTag("tvbox-tv-no-site")) {
        TvPageHeader(sub.shownName ?: "订阅", "TVBOX", today)
        when {
            config.sites.isEmpty() && config.lives.isNotEmpty() -> TvStateView("tvbox-tv-live-only", "举笔", LIVE_ONLY, null, action = OPEN_LIVE, onAction = { nav.tab = WideTab.Discover })
            TvBoxHub.searchable(config).isNotEmpty() ->
 TvStateView("tvbox-tv-search-only", "举笔", "此订阅当前仅支持搜索", "在「站点」页开启爬虫后可浏览站点；网盘搜索可直接使用", action = "搜索", onAction = { g.nav.navigate(Route.Search()) })
            needsSpider -> TvStateView("tvbox-tv-need-spider", "摆稿纸", "此订阅需开启爬虫", null, action = "开启爬虫", onAction = { com.gugaart.tvbox.TvBoxSpiders.setEnabled(true) })
            else -> TvStateView("tvbox-tv-no-site", "摊手", "此订阅没有可用站点", null, action = "查看站点", onAction = { nav.tab = WideTab.Libs })
        }
    }
}


private sealed interface WallView {

    data class Waiting(val verb: String, val what: String) : WallView {
        val line get() = verb + what
    }


    data class Notice(val tag: String, val title: String, val line: String?, val retry: (() -> Unit)? = null, val other: String? = null, val onOther: () -> Unit = {}, val action: String = "重试") : WallView

    data object Wall : WallView
}


private class WallShown(val site: String, val tid: String, val titles: List<Title>, val remarks: Map<String, String?>, val menu: Boolean)


private class Trail(private val text: String) {
    private val parts = if (text.isEmpty()) emptyList() else text.split(SEP).chunked(2)
    val names: List<String> get() = parts.map { it[1] }
    val isEmpty: Boolean get() = parts.isEmpty()


    val root: String? get() = parts.firstOrNull()?.get(0)
    val parent: String get() = parts.last()[0]
    fun into(from: String, name: String) = (if (text.isEmpty()) "" else text + SEP) + from + SEP + name.replace(SEP, " ")
    fun out() = parts.dropLast(1).joinToString(SEP) { it.joinToString(SEP) }

    private companion object { const val SEP = "\u0001" }
}

@Composable
private fun TvBoxTvSite(sub: TvBoxSub, state: TvBoxState?, config: TvBoxConfig?, site: TvBoxSite?, recent: List<TvBoxWatch>, today: Today) {
    val g = LocalGraph.current
    val nav = LocalWideNav.current
    val pageShown = com.gugaart.ui.idle.LocalPageShown.current
    val spidersOn = TvBoxSpiderSwitch.version
    val runnable = remember(config, spidersOn) { config?.let(TvBoxHub::browsable).orEmpty() }
    val names = remember(config) { config?.let(TvBoxNames::of) }
    val siteKey = site?.key.orEmpty()
    val siteName = if (site != null && names != null) names.display(site.name) else ""
    val drive = site?.kind == TvBoxSiteKind.MyDrive


    val source = remember(sub.id, siteKey, config) { if (config == null || site == null) null else TvBoxHub.source(sub.id, config, site.key) }
    var home by remember(siteKey) { mutableStateOf<TvHome?>(null) }
    var homeFailed by remember(siteKey) { mutableStateOf(false) }

    var homeBlank by remember(siteKey) { mutableStateOf(false) }
    var homeBusy by remember(siteKey) { mutableStateOf(true) }
    var attempt by remember(siteKey) { mutableIntStateOf(0) }
    LaunchedEffect(siteKey, source, attempt) {
        if (site == null) return@LaunchedEffect
        homeBusy = true
        val got = try {

            withContext(if (attempt > 0 && home == null) SpiderFresh() else EmptyCoroutineContext) {
                withTimeoutOrNull(TvBoxHub.HOME_WAIT_MS) { source?.home() }
            }
        } catch (e: CancellationException) {
            currentCoroutineContext().ensureActive()
            null
        } catch (_: Exception) {
            null
        }
        homeBlank = got != null && got.list.isEmpty() && got.categories.isEmpty()
        if (got != null && !homeBlank) home = got.copy(list = got.list.distinctBy { it.siteKey to it.id })
        homeFailed = home == null
        homeBusy = false
        TvBoxSiteLog.result(sub.id, site.key, ok = home != null)
    }


    var tid by rememberSaveable(siteKey) { mutableStateOf("") }
    var trailText by rememberSaveable(siteKey) { mutableStateOf("") }
    val trail = remember(trailText) { Trail(trailText) }

    val root = trail.root ?: tid

    val leftFolder = remember { arrayOfNulls<String>(1) }
    fun pick(t: String) {
        trailText = ""
        tid = t
    }
    val scope = rememberCoroutineScope()
    val sourceNow by rememberUpdatedState(source)
    val h = home
    val homeNow by rememberUpdatedState(h)
    val shelf = remember(siteKey) { TvBoxRegionShelf(g, { sourceNow }, { homeNow }) }
    val cat = remember(siteKey) { TvBoxCategory(scope, sift = shelf::sift, fetch = shelf::fetch) }

    val split = remember(h, drive) { tvboxSplits(h, drive) }
    var turned by remember(siteKey) { mutableStateOf(false) }
    val region = TvBoxRegionPick.now.let { if (turned && !TvBoxRegionPick.chosen) it.other else it }
    val cats = remember(h, split, region) { h?.categories.orEmpty().let { if (split) tvboxShelves(it, region) else it } }

    val picks = rememberTvBoxFilterPicks()
    val filters = remember(h, tid, trail.isEmpty) { if (trail.isEmpty) tvboxFilterGroups(h?.filters?.get(tid)) else emptyList() }
    val choice = tvboxFilterChoice(filters, picks[siteKey, tid])
    val chosen = tvboxFilterCount(filters, choice)

    val want = if (trail.isEmpty) TvBoxRegionShelf.key(tid, region.takeIf { split && !tvboxOwnArea(filters, choice) }, choice) else tid
    LaunchedEffect(cat, want, h != null) { if (siteKey.isNotEmpty() && (h != null || !trail.isEmpty)) cat.open(want) }

    val homeSeen = remember(siteKey) { arrayOfNulls<TvHome>(1) }
    LaunchedEffect(h) {
        if (homeSeen[0] != null && h != null && split && tid.isEmpty()) cat.refresh()
        homeSeen[0] = h
    }
    LaunchedEffect(cat.shelf, cat.tid) {

        if (split && chosen == 0 && !TvBoxRegionPick.chosen && !turned && cat.shelf == TvBoxShelf.Empty && cat.siftedOut && cat.tid == want && atRoot(want, h, cats)) turned = true
    }

    val firstHome = if (h != null && h.list.isEmpty()) cats.firstOrNull()?.id else null
    val firstRoot = firstHome != null && tid.isEmpty()
    LaunchedEffect(firstRoot) { if (firstRoot) tid = firstHome.orEmpty() }

    LaunchedEffect(cats) { if (trail.isEmpty && tid.isNotEmpty() && cats.none { it.id == tid } && h?.categories.orEmpty().any { it.id == tid }) pick(firstHome.orEmpty()) }

    fun atHome(t: String) = trail.isEmpty && (t.isEmpty() || t == firstHome)
    fun fetchHome() {
        homeBusy = true
        attempt++
    }
    fun refresh() {
        if (tid.isEmpty()) fetchHome() else cat.refresh()
    }

    val seenTick = remember(siteKey) { mutableIntStateOf(TvBoxHub.contentTick) }
    LaunchedEffect(TvBoxHub.contentTick) {
        if (TvBoxHub.contentTick != seenTick.intValue) {
            seenTick.intValue = TvBoxHub.contentTick
            refresh()
        }
    }


    val toSites = { nav.tab = WideTab.Libs }
    val switchable = runnable.count { !tvboxSiteNote(it.name) } > 1
    val category = trail.names.lastOrNull() ?: h?.categories?.firstOrNull { it.id == tid }?.name ?: if (tid.isEmpty()) "推荐" else "此分类"
    var sitesOpen by remember { mutableStateOf(false) }
    var filtersOpen by remember { mutableStateOf(false) }

    val filterSeat = remember(h) { h?.categories.orEmpty().any { tvboxFilterGroups(h?.filters?.get(it.id)).isNotEmpty() } }
    val chips = rememberLazyListState()
    val lit = rememberTvLitChip(chips)

    fun toFilter() {
        if (g.focus.isAttached(TV_FILTER_KEY)) back(g, scope, TV_FILTER_KEY) else lit.go((if (switchable) 1 else 0) + (if (split) 1 else 0), TV_FILTER_KEY)
    }

    fun clearFromWall() {
        if (!g.focus.request(TV_FILTER_KEY)) toFilter()
        picks.set(siteKey, tid, emptyMap())
    }
    val fact: WallView = when {
        config == null -> if (state is TvBoxState.Failed) WallView.Notice("tvbox-tv-failed", "订阅加载失败", state.reason, { TvBoxHub.load(sub.id, force = true) }, "切换订阅", { TvServerPanel.show() }) else WallView.Waiting("正在加载", "订阅")
        want.isEmpty() || firstRoot || h == null && trail.isEmpty -> when {
            h != null && firstRoot -> WallView.Waiting("正在加载", siteName)
            h != null && h.list.isNotEmpty() -> WallView.Wall
            h != null -> WallView.Notice("tvbox-tv-empty", "${siteName}首页暂无推荐", "请从上方选择分类")
            homeFailed && !homeBusy && homeBlank -> WallView.Notice("tvbox-tv-home-error", "${siteName}首页暂无内容", "站点可能无法连接，或仅支持搜索", ::fetchHome, "切换站点", toSites)
            homeFailed && !homeBusy -> WallView.Notice("tvbox-tv-home-error", "${siteName}无响应", "推荐和分类加载失败", ::fetchHome, "切换站点", toSites)
            else -> WallView.Waiting("正在加载", siteName)
        }
        cat.tid != want || cat.shelf == TvBoxShelf.Loading -> if (tid.isEmpty() && !cat.shownHere) WallView.Waiting("正在加载", siteName) else WallView.Waiting("正在加载", category)

        chosen > 0 && cat.shelf == TvBoxShelf.Empty -> WallView.Notice(
            "tvbox-tv-empty", "没有符合条件的影片", tvboxNoMatchLine(filters, choice, region.other.takeIf { cat.siftedOut }), ::clearFromWall, action = "清除筛选",
        )

        split && cat.siftedOut && cat.shelf == TvBoxShelf.Empty -> WallView.Notice("tvbox-tv-empty", "「$category」暂无${region.label}影片", "可在上方切换到${region.other.label}")
        cat.shelf == TvBoxShelf.Failed -> WallView.Notice("tvbox-tv-category-error", "${siteName}无响应", "「$category」加载失败", cat::retry, "切换站点", toSites)

        cat.shelf == TvBoxShelf.Empty && (drive || site?.kind == TvBoxSiteKind.SpiderJar) -> WallView.Notice("tvbox-tv-empty", "此分类暂无内容", "站点可能无法连接，或没有影片", cat::retry, "切换站点", toSites)
        cat.shelf == TvBoxShelf.Empty -> WallView.Notice("tvbox-tv-empty", "此分类暂无影片", null)
        else -> WallView.Wall
    }

    val said = remember(siteKey, tid, region, choice) { arrayOfNulls<WallView.Notice>(1) }
    var retried by remember(siteKey, tid, choice) { mutableStateOf(false) }
    val again = said[0].takeIf { retried && fact is WallView.Waiting }
    SideEffect {
        if (fact is WallView.Notice) said[0] = fact
        if (fact is WallView.Wall) said[0] = null
        if (fact !is WallView.Waiting) retried = false
    }

    val shownTid = if (want.isEmpty()) "" else cat.shownTid
    val shown = if (shownTid.isNotEmpty()) cat.items else if (split) emptyList() else h?.list.orEmpty()
    LaunchedEffect(sub.id, shown) { TvBoxCatalog.record(sub.id, shown) }
    val titles = rememberTvBoxWallTitles(g, shown, sub.id, siteKey)
    val remarks = remember(shown) { shown.associate { TvBoxRef(sub.id, it.siteKey.ifEmpty { siteKey }, it.id).routeId to it.remarks } }
    val readMs = readingLateMs(sub)

    val late = rememberLate(fact is WallView.Waiting, if (config == null) readMs else LATE_MS)
    val held = remember { arrayOfNulls<WallShown>(1) }

    val inside = trail.names.lastOrNull()
    val menu = remember(shown, inside) { tvboxMenuList(shown) || tvboxShareList(inside, shown) }
    val now = WallShown(siteKey, shownTid, titles, remarks, menu)
    SideEffect {
        if (fact is WallView.Wall) held[0] = now
        if (fact is WallView.Notice) held[0] = null
    }
    val wall: WallShown? = when {
        fact is WallView.Wall -> now
        fact is WallView.Notice || again != null -> null
        titles.isNotEmpty() && held[0] != null -> now
        else -> held[0].takeIf { !late }
    }
    val waiting = fact is WallView.Waiting


    val withRecent = recent.isNotEmpty() && atHome(if (wall != null && waiting) TvBoxRegionShelf.plain(shownTid) else tid) && wall?.menu != true

    val tailShown = !waiting && want.isNotEmpty() && (cat.shelf == TvBoxShelf.Partial || cat.moreBusy)
    var pending by remember { mutableStateOf<Pair<TvBoxWatch, Long>?>(null) }
    fun play(w: TvBoxWatch) {
        w.route?.let { g.nav.navigate(it) }
    }
    fun resume(w: TvBoxWatch) {
        if (config != null) return play(w)

        pending = w to g.focus.keyPresses
        if (state is TvBoxState.Failed) TvBoxHub.load(sub.id, force = true)
    }
    LaunchedEffect(config, state) {
        val (w, presses) = pending ?: return@LaunchedEffect
        if (config != null || state is TvBoxState.Failed) pending = null
        if (config != null && pageShown && g.focus.keyPresses == presses) play(w)
    }


    var wallFocused by remember { mutableStateOf(false) }
    val chipKey = if (root.isEmpty() || cats.none { it.id == root }) "cat-home" else "cat-$root"
    val view: WallView = again ?: fact
    val target = when {
        view is WallView.Wall -> titles.firstOrNull()?.let { "tvb-" + it.id }
        view is WallView.Notice && view.retry != null -> view.tag + "-action"
        else -> chipKey
    }
    val openedAt = remember(siteKey) { g.focus.keyPresses }
    val sizes = remember { IntArray(1) }
    LaunchedEffect(view::class, target, titles.size, waiting, withRecent, tailShown, filters.isEmpty()) {
        val last = g.focus.lastFocusedKey

        val before = sizes[0]
        val grew = last == TAIL_KEY && before in 1 until titles.size
        if (!grew) sizes[0] = titles.size
        if (last == null || !pageShown || nav.tv.modals > 0 || nav.railOpen || TvServerPanel.open || sitesOpen || filtersOpen) return@LaunchedEffect
        val folderCard = leftFolder[0]
        if (!waiting) leftFolder[0] = null
        withFrameNanos { }

        val lost = !nav.tv.pageHasFocus
        val to = when {

            lost && last.startsWith("cat-") -> chipKey

            lost && last == TV_FILTER_KEY && filters.isEmpty() -> chipKey
            waiting -> null
            folderCard != null && titles.any { "tvb-" + it.id == folderCard } -> folderCard
            grew -> "tvb-" + titles[before].id

            last == TAIL_KEY && !tailShown -> titles.lastOrNull()?.let { "tvb-" + it.id } ?: target
            lost && last.startsWith("recent-") && withRecent -> "recent-" + recent.first().item
            lost && (last.startsWith("tvb-") || last.startsWith("tvbox-tv-") || last.startsWith("recent-")) -> target
            withRecent || g.focus.keyPresses != openedAt -> null

            else -> target.takeIf { atHome(tid) && last == chipKey && it != chipKey }
        } ?: return@LaunchedEffect
        repeat(12) {
            if (g.focus.request(to)) {
                sizes[0] = titles.size
                return@LaunchedEffect
            }
            withFrameNanos { }
        }
    }

    val recentRow = remember { TvRowState() }

    fun recentKey() = "recent-" + recent[recentRow.standsAt(recent.map { it.item })].item
    fun toRecent() = g.focus.request(recentKey())

    fun toLit(): Boolean {
        val before = (if (switchable) 1 else 0) + (if (split) 1 else 0) + (if (filterSeat) 1 else 0)
        val at = cats.indexOfFirst { it.id == root }
        return lit.go(if (at >= 0) before + (if (firstHome == null) 1 else 0) + at else if (firstHome == null) before else -1, chipKey)
    }

    var wallTop by remember { mutableIntStateOf(0) }

    fun waitForRecent(): Boolean {
        val presses = g.focus.keyPresses
        wallTop++
        scope.launch {
            repeat(RECENT_FRAMES) {
                if (g.focus.keyPresses != presses || toRecent()) return@launch
                withFrameNanos { }
            }
        }
        return true
    }

    fun forget(w: TvBoxWatch) {
        val i = recent.indexOfFirst { it.item == w.item }
        val next = recent.getOrNull(i + 1) ?: recent.getOrNull(i - 1)
        TvBoxHistory.remove(w.item)
        scope.launch {
            repeat(20) {

                if (!g.focus.isAttached("recent-" + w.item) && (if (next != null) g.focus.request("recent-" + next.item) else toLit())) return@launch
                withFrameNanos { }
            }
        }
    }


    val inWall = wallFocused && g.focus.lastFocusedKey?.startsWith("tvb-") == true
    TvBack(!trail.isEmpty || inWall || !atHome(tid)) {
        when {
            !trail.isEmpty -> {
                leftFolder[0] = "tvb-" + TvBoxRef(sub.id, siteKey, tid).routeId
                tid = trail.parent
                trailText = trail.out()
            }
            inWall -> {
                toLit()
                wallTop++
            }
            else -> {
                pick(firstHome.orEmpty())
                g.focus.request(if (firstHome == null) "cat-home" else "cat-$firstHome")
            }
        }
    }

    fun closeFilters() {
        filtersOpen = false
        toFilter()
    }
    LaunchedEffect(filters.isEmpty()) {
        if (filtersOpen && filters.isEmpty()) {
            filtersOpen = false
            toLit()
        }
    }


    TvMenuKey {
        when {
            nav.tv.modals > (if (filtersOpen) 1 else 0) -> return@TvMenuKey false
            filtersOpen -> closeFilters()
            filters.isEmpty() || nav.tv.focusedLongClick != null || nav.railOpen || sitesOpen || TvServerPanel.open || TvLongPressMenu.target != null -> return@TvMenuKey false
            else -> filtersOpen = true
        }
        true
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().testTag("tvbox-tv-home")) {
            val slow = rememberLate(config == null, readMs)
            TvPageHeader(if (config != null) headline(siteName) else if (slow) headline(sub.shownName ?: "订阅") else "", "TVBOX", today, trailing = if (config != null) sub.shownName else null)

            LazyRow(
                Modifier.fillMaxWidth().padding(top = CHIPS_TOP).onPreviewKeyEvent { e ->

                    e.key == Key.DirectionDown && e.type == KeyEventType.KeyDown && when {
                        withRecent -> toRecent() || waitForRecent()

                        view is WallView.Notice && view.retry != null -> g.focus.request(view.tag + "-action")
                        else -> false
                    }
                },
                state = chips,
                contentPadding = PaddingValues(start = TvSpec.LEFT, end = TvSpec.RIGHT),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {

                val here = !withRecent && target == chipKey

                val line = waiting && wall != null && late
                if (switchable) item("switch") {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TvChip("切换站点", false, { sitesOpen = true }, key = SWITCH_KEY, trailing = runnable.count { !tvboxSiteNote(it.name) }.toString())
                        Box(Modifier.padding(start = 14.dp).size(1.5.dp, 30.dp).background(Guga.colors.line))
                    }
                }
                if (split) item("region") {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TvRegionChip(region) { TvBoxRegionPick.pick(region.other) }
                        Box(Modifier.padding(start = 14.dp).size(1.5.dp, 30.dp).background(Guga.colors.line))
                    }
                }
                if (filterSeat) item("filter") {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TvFilterChip(chosen, filters.isNotEmpty()) { filtersOpen = true }
                        Box(Modifier.padding(start = 14.dp).size(1.5.dp, 30.dp).background(Guga.colors.line))
                    }
                }

                if (firstHome == null) item("home") {
                    TvChip("推荐", root.isEmpty(), {

                        if (tid.isEmpty() && homeFailed && !homeBusy) { retried = true; fetchHome() }
                        pick("")
                    }, Modifier.waitLine(line && root.isEmpty()), key = "cat-home", default = here && chipKey == "cat-home")
                }
                itemsIndexed(cats, key = { _, c -> "c-" + c.id }) { _, c ->
                    TvChip(c.name, root == c.id, { if (tid == c.id) { retried = true; cat.open(want) } else pick(c.id) }, Modifier.waitLine(line && root == c.id), key = "cat-${c.id}", default = here && root == c.id)
                }
            }
            val fade = animateFloatAsState(if (waiting && wall != null) STALE_ALPHA else 1f, tween(200), label = "tvbox-stale")
            Box(Modifier.fillMaxWidth().weight(1f).onFocusChanged { wallFocused = it.hasFocus }) {
                val openVod: (Title) -> Unit = { t ->
                    val v = shown.firstOrNull { TvBoxRef(sub.id, it.siteKey.ifEmpty { siteKey }, it.id).routeId == t.id }
                    when {

                        waiting -> {}
                        v != null && v.isAction -> TvBoxActionState.trigger(
                            vod = v,
                            source = source,
                            subId = sub.id,
                            currentSiteKey = siteKey,
                            scope = g.scope,
                            nav = g.nav,
                            onRefreshList = ::refresh,
                            copyText = { text -> g.deps.copyText?.invoke(text) },
                        )
                        v != null && v.id.startsWith("msearch:") -> g.nav.navigate(Route.Search(v.name))

                        v != null && trail.isEmpty && tvboxFilmFolder(v, shown) -> {
                            TvBoxRef.parse(t.id)?.let {
                                TvBoxFolders.note(it)
                                TvBoxDetails.rememberName(it, t.name)
                                TvBoxCardArt.note(it, t.art.poster)
                            }
                            g.nav.navigate(Route.Item(t.id))
                        }
                        v != null && v.isFolder -> {
                            trailText = trail.into(tid, v.name)
                            tid = v.id
                        }
                        else -> {
                            TvBoxRef.parse(t.id)?.let { TvBoxDetails.rememberName(it, t.name); TvBoxCardArt.note(it, t.art.poster) }
                            g.nav.navigate(Route.Item(t.id))
                        }
                    }
                }

                val wallTid = wall?.tid ?: tid
                val home1 = atHome(TvBoxRegionShelf.plain(wallTid))
                if (wall?.menu == true) {
                    val path = trail.names.takeIf { it.isNotEmpty() }?.let { names -> listOfNotNull(h?.categories?.firstOrNull { it.id == root }?.name) + names }
                    TvBoxMenuWall(
                        wall.titles, wall.remarks, default = !waiting, up = ::toLit, Modifier.graphicsLayer { alpha = fade.value },
                        header = path?.let { p -> { TvBoxTrail(p) } }, onNearEnd = { if (!waiting) cat.more() }, onOpen = openVod,
                    )
                }
                else key(if (home1) "home" else siteKey + "|" + wallTid) {
                    val board: TvGridTail? = when {
                        view is WallView.Notice -> TvGridTail(view.tag + "-action", wide = true) { TvWallNotice(view, (fact as? WallView.Waiting)?.line, default = !withRecent) { retried = true; view.retry?.invoke() } }.apply { free = true }
                        fact is WallView.Waiting && late && wall == null -> TvGridTail("tvb-wait", wide = true) { TvWallWaiting(fact) }
                        else -> null
                    }
                    val head: (@Composable () -> Unit)? = when {
                        withRecent -> ({
                            TvBoxHomeHead(recent, category.takeIf { tid.isNotEmpty() } ?: "推荐", recentRow, ::toLit, { from, to -> moveHomeFocus(g, "recent-$from", "recent-${to.item}") }, ::resume) { w, t ->
                                TvLongPressMenu.openOnly(
                                    t,
                                    listOf(
                                        TvMenuAction("detail", "查看详情", GuguIcon.Info) { g.nav.navigate(Route.Item(w.item)) },
                                        TvMenuAction("restart", "从头播放", GuguIcon.Play) { w.playRef?.let { g.nav.navigate(Route.Play(it.routeId, startMs = 0L)) } },
                                        TvMenuAction("forget", FORGET_SEEN, GuguIcon.X) { forget(w) },
                                    ),
                                )
                            }
                        })
                        !trail.isEmpty -> ({ TvBoxTrail(listOfNotNull(h?.categories?.firstOrNull { it.id == root }?.name) + trail.names) })
                        else -> null
                    }
                    TvBoxWall(
                        wall?.titles.orEmpty(), wall?.remarks.orEmpty(), onNearEnd = { if (wall != null && !waiting) cat.more() }, defaultFirst = !withRecent && !waiting,
                        tail = if (tailShown) ({ TvWallTail(cat.moreBusy, cat::retry) }) else null, onOpen = openVod,
                        header = head, up = { if (withRecent) recentKey() else if (g.focus.isAttached(chipKey) || !toLit()) chipKey else TV_GRID_HANDED },
                        wall = siteKey + "|" + wallTid, board = board, toTop = wallTop, dim = { if (wall != null) fade.value else 1f },
                    )
                }
            }
        }
        if (config != null && names != null) TvBoxSitePanel(
            sitesOpen, sub.id, runnable, names, siteKey,
            recent = remember(sitesOpen) { listOf(siteKey) + TvBoxSiteLog.opened(sub.id) + TvBoxHistory.recent(sub.id, 40).mapNotNull { TvBoxRef.parse(it.src ?: it.item)?.site } },
            onPick = { s ->
                sitesOpen = false

                TvBoxSiteLog.open(sub.id, siteKey)
                TvBoxSiteLog.open(sub.id, s.key)
                TvBoxHub.pickSite(sub.id, s.key)
                back(g, scope, SWITCH_KEY)
            },
            onAll = { sitesOpen = false; toSites() },
            onClose = { sitesOpen = false; back(g, scope, SWITCH_KEY) },
        )
        TvBoxFilterPanel(
            filtersOpen, category, filters, choice,
            onPick = { f, v -> picks.set(siteKey, tid, choice.picking(f, v)) },
            onClear = { picks.set(siteKey, tid, emptyMap()) },
            onClose = ::closeFilters,
        )
    }
}


private fun atRoot(want: String, h: TvHome?, cats: List<com.gugaart.tvbox.TvCategory>): Boolean =
    TvBoxRegionShelf.plain(want).let { t -> if (h?.list.isNullOrEmpty()) t == cats.firstOrNull()?.id else t.isEmpty() }




@Composable
internal fun TvRegionChip(region: TvBoxRegion, onSwitch: () -> Unit) {
    val colors = Guga.colors
    TvFocusable(onSwitch, Modifier.testTag("tv-region"), TvFocusKind.Chip, REGION_KEY, false, "当前${region.label}，按确定键切换到${region.other.label}") { focused ->
        Row(
            Modifier.then(if (focused) Modifier else Modifier.border(1.5.dp, colors.faint)).height(52.dp).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            for (r in TvBoxRegion.entries) {
                val on = r == region
                if (r != TvBoxRegion.entries.first()) Box(Modifier.size(1.5.dp, 20.dp).background((if (focused) colors.onInk else colors.ink).copy(alpha = 0.25f)))
                BasicText(
                    r.label,
                    style = Guga.song(23.sp, if (on) FontWeight.Black else FontWeight.Medium, if (focused) colors.onInk.copy(alpha = if (on) 1f else 0.5f) else if (on) colors.spot else colors.dim),
                    maxLines = 1,
                )
            }
        }
    }
}

private const val REGION_KEY = "site-region"


private fun back(g: com.gugugaga.app.AppGraph, scope: kotlinx.coroutines.CoroutineScope, key: String) {
    scope.launch {
        repeat(20) {
            if (g.focus.request(key)) return@launch
            withFrameNanos { }
        }
    }
}

private const val SWITCH_KEY = "site-switch"


private val CHIPS_TOP = 18.dp

private const val TAIL_KEY = "tvb-more"


private val TvBoxSub.shownName: String? get() = name.takeIf { it.isNotBlank() && it != TvBoxHub.defaultName(url) }


private fun headline(name: String): String = if (name.length > 16) name.take(15) + "…" else name


@Composable
private fun readingLateMs(sub: TvBoxSub): Long = remember(sub.id) { if (TvBoxHub.stored(sub.id)) STORED_LATE_MS else LATE_MS }


@Composable
internal fun rememberLate(on: Boolean, ms: Long): Boolean {
    var late by remember(on) { mutableStateOf(false) }
    if (on) LaunchedEffect(ms) {
        if (late) return@LaunchedEffect
        delay(ms)
        late = true
    }
    return on && late
}




@Composable
private fun TvBoxHomeHead(recent: List<TvBoxWatch>, wall: String, row: TvRowState, up: () -> Boolean, onHeir: (Any, TvBoxWatch) -> Unit, onPlay: (TvBoxWatch) -> Unit, onMenu: (TvBoxWatch, Title) -> Unit) {
    val g = LocalGraph.current
    val titles = rememberTvBoxWatchTitles(g, recent)

    val back = Modifier.onPreviewKeyEvent { e -> e.type == KeyEventType.KeyDown && e.key == Key.DirectionUp && up() }

    Box(Modifier.fillMaxWidth().height(TvBoxHomeSpec.HEAD_H).wrapContentHeight(Alignment.Top, unbounded = true)) {
        Column(Modifier.fillMaxWidth()) {
            TvSecHead("继续观看", "CONTINUE", Modifier.padding(start = TvSpec.LEFT, end = TvSpec.RIGHT, top = TvBoxHomeSpec.HEAD_TOP), trailing = "${recent.size} 部", small = true)
            TvRow(recent, back.padding(top = TvBoxHomeSpec.HEAD_GAP), row, gap = TvBoxHomeSpec.CARD_GAP, tag = "tvbox-tv-recent", key = { it.item }, onHeir = onHeir) { i, w, _ ->
                TvBoxWatchCard(w, titles[i], default = i == 0, onClick = { onPlay(w) }, onLongClick = { onMenu(w, titles[i]) })
            }
            TvSecHead(wall, "", Modifier.padding(start = TvSpec.LEFT, end = TvSpec.RIGHT, top = TvBoxHomeSpec.WALL_GAP), small = true)
        }
    }
}


@Composable
private fun TvBoxTrail(names: List<String>) {
    val colors = Guga.colors
    Row(
        Modifier.fillMaxWidth().padding(start = TvSpec.LEFT, end = TvSpec.RIGHT, top = 18.dp).height(56.dp).testTag("tvbox-tv-trail"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        for ((i, n) in names.withIndex()) {
            val last = i == names.lastIndex
            if (i > 0) BasicText("›", style = Guga.numeral(26.sp, colors.faint), maxLines = 1)

            BasicText(n, Modifier.weight(if (last) 3f else 1f, fill = false), style = Guga.song(if (last) 30.sp else 26.sp, if (last) FontWeight.Black else FontWeight.SemiBold, if (last) colors.ink else colors.dim), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}




@Composable
private fun TvWallWaiting(waiting: WallView.Waiting) {
    Row(Modifier.testTag("tvbox-tv-waiting"), horizontalArrangement = Arrangement.spacedBy(TvSpec.POSTER_GAP)) {
        repeat(TvBrowseSpec.COLUMNS) { i -> TvDashedCell { if (i == 0) TvCellWords(waiting.what, verb = waiting.verb, busy = true) } }
    }
}


@Composable
internal fun TvDashedCell(content: @Composable () -> Unit) {
    val colors = Guga.colors
    Box(
        Modifier.size(TvSpec.POSTER, TvSpec.POSTER * 1.5f).background(colors.paper)
            .drawBehind { drawRect(colors.line, style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx(), 6.dp.toPx())))) },
    ) { content() }
}


@Composable
internal fun TvCellWords(what: String, verb: String? = null, action: String? = null, busy: Boolean = false) {
    val colors = Guga.colors
    Column(Modifier.fillMaxSize().padding(18.dp)) {
        if (verb != null) BasicText(verb, Modifier.padding(bottom = 2.dp), style = Guga.song(22.sp, FontWeight.SemiBold, colors.dim), maxLines = 1)
        BasicText(what, style = Guga.song(26.sp, FontWeight.Black, colors.ink, lineHeight = 36.sp), maxLines = 3, overflow = TextOverflow.Ellipsis)
        if (action != null) BasicText(action, Modifier.padding(top = 10.dp), style = Guga.song(24.sp, FontWeight.Bold, colors.spot), maxLines = 1)
        if (busy) Box(Modifier.padding(top = 18.dp).fillMaxWidth().height(4.dp).waitLine(true))
    }
}


@Composable
private fun TvWallTail(busy: Boolean, onRetry: () -> Unit) {
    TvFocusable({ if (!busy) onRetry() }, Modifier.testTag("tvbox-tv-tail"), TvFocusKind.Card, TAIL_KEY, label = if (busy) "正在加载下一页" else "加载未完成，重试") { _ ->
        TvDashedCell { if (busy) TvCellWords("下一页", verb = "正在加载", busy = true) else TvCellWords("加载未完成", action = "重试") }
    }
}


@Composable
private fun TvWallNotice(n: WallView.Notice, busy: String?, default: Boolean, onRetry: () -> Unit) {
    val colors = Guga.colors
    Row(Modifier.fillMaxWidth().padding(top = 10.dp).testTag(n.tag), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(26.dp)) {
        MascotPoseNamed(if (busy != null) "摆稿纸" else "摊手", 150.dp)
        Column(Modifier.weight(1f)) {
            BasicText(busy ?: n.title, style = Guga.song(Guga.type.section, FontWeight.Black), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (n.line != null || busy != null) Box(Modifier.padding(top = 8.dp).height(42.dp), contentAlignment = Alignment.CenterStart) {
                if (busy != null) Box(Modifier.size(300.dp, 4.dp).waitLine(true))
                else BasicText(n.line.orEmpty(), style = Guga.song(28.sp, color = colors.dim, lineHeight = 42.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (n.retry != null) Row(Modifier.padding(top = 26.dp), horizontalArrangement = Arrangement.spacedBy(32.dp)) {
                TvButton(n.action, { if (busy == null) onRetry() }, key = n.tag + "-action", default = default)
                if (n.other != null) TvButton(n.other, n.onOther, key = n.tag + "-other")
            }
        }
    }
}





@Composable
private fun Modifier.waitLine(on: Boolean): Modifier {
    if (!on || !com.gugaart.ui.idle.LocalPageShown.current) return this
    val colors = Guga.colors
    val still = LocalMotionPrefs.current.reducedMotion
    val t = rememberInfiniteTransition(label = "tvbox-wait").animateFloat(0f, 1f, infiniteRepeatable(tween(if (still) 1_200 else 600, easing = LinearEasing), RepeatMode.Reverse), label = "at")
    return drawWithContent {
        drawContent()
        val h = 4.dp.toPx()
        drawRect(colors.line, Offset(0f, size.height - h), Size(size.width, h))
        if (still) drawRect(colors.seal.copy(alpha = 0.35f + 0.65f * t.value), Offset(0f, size.height - h), Size(size.width, h))
        else drawRect(colors.seal, Offset(size.width * 2f / 3f * t.value, size.height - h), Size(size.width / 3f, h))
    }
}
