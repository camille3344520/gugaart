package com.gugaart.ui.tvbox

import com.gugaart.ui.presswork.unfoldOut
import com.gugaart.ui.presswork.unfoldIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gugaart.tvbox.SpiderFresh
import com.gugaart.tvbox.TvBoxConfig
import com.gugaart.tvbox.TvBoxSite
import com.gugaart.tvbox.TvBoxSiteKind
import com.gugaart.tvbox.TvHome
import com.gugaart.tvbox.TvVod
import com.gugaart.ui.Today
import com.gugaart.ui.chrome.PhoneTabBarSpec
import com.gugaart.ui.data.ImageSizing
import com.gugaart.ui.data.Rules
import com.gugaart.ui.data.Title
import com.gugaart.ui.idle.LocalPageShown
import com.gugaart.ui.screens.LocalChrome
import com.gugaart.ui.screens.ScrollsToTop
import com.gugaart.ui.screens.StatusBand
import com.gugaart.ui.servers.ServerSheet
import com.gugaart.ui.theme.Guga
import com.gugugaga.app.data.ImagePriority
import com.gugugaga.app.nav.Route
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.ds.physics.pressGraphics
import com.gugugaga.ds.physics.pressable
import com.gugugaga.ds.physics.rememberPressState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.EmptyCoroutineContext









private const val LATE_MS = 150L


private const val STORED_LATE_MS = 1_000L


private const val STALE_ALPHA = 0.3f

@Composable
fun TvBoxPhoneHome(today: Today) {
    val sub = TvBoxHub.active ?: return
    val state = TvBoxHub.states[sub.id]

    val chrome = LocalChrome.current
    val shown = LocalPageShown.current
    LaunchedEffect(shown) { if (shown) chrome.spot = null }
    if (state is TvBoxState.Depot) return PhoneDepots(sub, state)
    val config = (state as? TvBoxState.Ready)?.config
    val site = config?.let { TvBoxHub.site(sub.id, it) }
    if (config != null && site == null) return PhoneNoSite(sub, config)
    key(sub.id) { PhoneSiteHome(sub, state, config, site) }
}


@Composable
private fun PhoneDepots(sub: TvBoxSub, state: TvBoxState.Depot) {
    PhonePage(sub.phoneName ?: "订阅", "多仓订阅") {
        if (state.entries.isEmpty()) {
            PhoneNotice("tvbox-depot-empty", "摊手", "多仓订阅为空", null, action = "切换订阅", onAction = ServerSheet::show)
        } else {
            val names = remember(state.entries) { TvBoxNames(state.entries.map { it.name }) }
            for ((i, e) in state.entries.withIndex()) PhoneRow(Rules.episodeNo(i + 1), names.label(e.name), null) { TvBoxHub.pickDepot(sub.id, e.url) }
        }
    }
}


@Composable
private fun PhoneNoSite(sub: TvBoxSub, config: TvBoxConfig) {
    val g = LocalGraph.current
    val needsSpider = !TvBoxSpiderSwitch.version && TvBoxSpiderSwitch.show(config.sites)
    val searchOnly = TvBoxHub.searchable(config).isNotEmpty()

    PhonePage(sub.phoneName ?: "订阅", if (searchOnly || needsSpider) "" else "0 个站点") {
        when {
            config.sites.isEmpty() && config.lives.isNotEmpty() -> PhoneNotice("tvbox-live-only", "举笔", LIVE_ONLY, null, action = OPEN_LIVE, onAction = { TvBoxPhoneNav.goLive() }, other = "切换订阅", onOther = ServerSheet::show)
            searchOnly -> PhoneNotice(
"tvbox-search-only", "举笔", "此订阅当前仅支持搜索", "在「站点」页开启爬虫后可浏览站点；网盘搜索可直接使用", action = "搜索", onAction = { g.nav.navigate(Route.Search()) }, other = "切换订阅", onOther = ServerSheet::show)
            needsSpider -> PhoneNotice("tvbox-need-spider", "摆稿纸", "此订阅需开启爬虫", null, action = "开启爬虫", onAction = { com.gugaart.tvbox.TvBoxSpiders.setEnabled(true) }, other = "切换订阅", onOther = ServerSheet::show)
            else -> PhoneNotice("tvbox-no-site", "摊手", "此订阅没有可用站点", null, action = "切换订阅", onAction = ServerSheet::show)
        }
    }
}


private sealed interface PhoneWall {

    data class Waiting(val verb: String, val what: String) : PhoneWall {
        val line get() = verb + what
    }


    data class Notice(val tag: String, val title: String, val line: String?, val retry: (() -> Unit)? = null, val other: String? = null, val onOther: () -> Unit = {}, val action: String = "重试", val sifted: Boolean = false) : PhoneWall

    data object Wall : PhoneWall
}


private class PhoneWallShown(val site: String, val tid: String, val titles: List<Title>, val vods: List<TvVod>)


private const val ROW = "row"

@Composable
private fun PhoneSiteHome(sub: TvBoxSub, state: TvBoxState?, config: TvBoxConfig?, site: TvBoxSite?) {
    val g = LocalGraph.current
    val dimens = Guga.dimens
    val pageShown = LocalPageShown.current
    val spidersOn = TvBoxSpiderSwitch.version
    val runnable = remember(config, spidersOn) { config?.let(TvBoxHub::browsable).orEmpty() }
    val names = remember(config) { config?.let(TvBoxNames::of) }
    val siteKey = site?.key.orEmpty()
    val siteName = if (site != null && names != null) names.display(site.name) else ""
    val drive = site?.kind == TvBoxSiteKind.MyDrive
    val recent = TvBoxHistory.recent(sub.id, 12)
    val scope = rememberCoroutineScope()
    val list = rememberLazyListState()
    var switching by rememberSaveable { mutableStateOf(false) }

    var filtering by rememberSaveable { mutableStateOf(false) }

    var picked by rememberSaveable { mutableStateOf(emptyList<String>()) }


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
        if (got != null && !homeBlank) home = got.copy(list = got.list.distinctBy { it.siteKey to it.id }, categories = got.categories.distinctBy { it.id })
        homeFailed = home == null
        homeBusy = false
    }


    var tid by rememberSaveable(siteKey) { mutableStateOf("") }
    var folder by rememberSaveable(siteKey) { mutableStateOf<String?>(null) }

    var above by rememberSaveable(siteKey) { mutableStateOf(emptyList<Pair<String, String?>>()) }
    fun goTo(t: String) {
        tid = t
        folder = null
        above = emptyList()
    }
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
    val filters = remember(h, tid, above.isEmpty()) { if (above.isEmpty()) tvboxFilterGroups(h?.filters?.get(tid)) else emptyList() }
    val choice = tvboxFilterChoice(filters, picks[siteKey, tid])
    val chosen = tvboxFilterCount(filters, choice)

    val filterSeat = remember(h) { h?.categories.orEmpty().any { tvboxFilterGroups(h?.filters?.get(it.id)).isNotEmpty() } }
    LaunchedEffect(h, filters.isEmpty()) { if (h != null && filters.isEmpty()) filtering = false }
    fun clearFilters() = picks.set(siteKey, tid, emptyMap())
    val want = if (above.isEmpty()) TvBoxRegionShelf.key(tid, region.takeIf { split && !tvboxOwnArea(filters, choice) }, choice) else tid
    LaunchedEffect(cat, want, h != null) { if (siteKey.isNotEmpty() && (h != null || above.isNotEmpty())) cat.open(want) }
    val homeSeen = remember(siteKey) { arrayOfNulls<TvHome>(1) }
    LaunchedEffect(h) {
        if (homeSeen[0] != null && h != null && split && tid.isEmpty()) cat.refresh()
        homeSeen[0] = h
    }
    LaunchedEffect(cat.shelf, cat.tid) {
        val root = if (h?.list.isNullOrEmpty()) tid == cats.firstOrNull()?.id else tid.isEmpty()

        if (split && chosen == 0 && !TvBoxRegionPick.chosen && !turned && cat.shelf == TvBoxShelf.Empty && cat.siftedOut && cat.tid == want && root) turned = true
    }

    val firstHome = if (h != null && h.list.isEmpty()) cats.firstOrNull()?.id else null
    val firstRoot = firstHome != null && tid.isEmpty()
    LaunchedEffect(firstRoot) { if (firstRoot) tid = firstHome.orEmpty() }
    LaunchedEffect(cats) { if (above.isEmpty() && tid.isNotEmpty() && cats.none { it.id == tid } && h?.categories.orEmpty().any { it.id == tid }) goTo(firstHome.orEmpty()) }

    fun atHome(t: String) = t.isEmpty() || t == firstHome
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


    fun openSwitch() {
        filtering = false
        switching = true
        scope.launch { list.animateScrollToItem(0) }
    }
    val category = h?.categories?.firstOrNull { it.id == tid }?.name ?: folder ?: if (tid.isEmpty()) "推荐" else "此分类"
    val fact: PhoneWall = when {
        config == null -> if (state is TvBoxState.Failed) PhoneWall.Notice("tvbox-failed", "订阅加载失败", state.reason, { TvBoxHub.load(sub.id, force = true) }, "切换订阅", ServerSheet::show) else PhoneWall.Waiting("正在加载", "订阅")
        want.isEmpty() || firstRoot || h == null && above.isEmpty() -> when {
            h != null && firstRoot -> PhoneWall.Waiting("正在加载", siteName)
            h != null && h.list.isNotEmpty() -> PhoneWall.Wall
            h != null -> PhoneWall.Notice("tvbox-empty", "${siteName}首页暂无推荐", "请从上方选择分类")
            homeFailed && !homeBusy && homeBlank -> PhoneWall.Notice("tvbox-home-error", "${siteName}首页暂无内容", "站点可能无法连接，或仅支持搜索", ::fetchHome, "切换站点", ::openSwitch)
            homeFailed && !homeBusy -> PhoneWall.Notice("tvbox-home-error", "${siteName}无响应", "推荐和分类加载失败", ::fetchHome, "切换站点", ::openSwitch)
            else -> PhoneWall.Waiting("正在加载", siteName)
        }
        cat.tid != want || cat.shelf == TvBoxShelf.Loading -> if (tid.isEmpty() && !cat.shownHere) PhoneWall.Waiting("正在加载", siteName) else PhoneWall.Waiting("正在加载", category)

        chosen > 0 && cat.shelf == TvBoxShelf.Empty -> PhoneWall.Notice(
            "tvbox-empty", "没有符合条件的影片", tvboxNoMatchLine(filters, choice, region.other.takeIf { cat.siftedOut }), ::clearFilters, action = "清除筛选", sifted = true,
        )
        split && cat.siftedOut && cat.shelf == TvBoxShelf.Empty -> PhoneWall.Notice("tvbox-empty", "「$category」暂无${region.label}影片", "可在上方切换到${region.other.label}")
        cat.shelf == TvBoxShelf.Failed -> PhoneWall.Notice("tvbox-category-error", "${siteName}无响应", "「$category」加载失败", cat::retry, "切换站点", ::openSwitch)

        cat.shelf == TvBoxShelf.Empty && (drive || site?.kind == TvBoxSiteKind.SpiderJar) -> PhoneWall.Notice("tvbox-empty", "此分类暂无内容", "站点可能无法连接，或没有影片", cat::retry, "切换站点", ::openSwitch)
        cat.shelf == TvBoxShelf.Empty -> PhoneWall.Notice("tvbox-empty", "此分类暂无影片", null)
        else -> PhoneWall.Wall
    }

    val said = remember(siteKey, tid, region, choice) { arrayOfNulls<PhoneWall.Notice>(1) }
    var retried by remember(siteKey, tid, choice) { mutableStateOf(false) }
    val again = said[0].takeIf { retried && fact is PhoneWall.Waiting }
    SideEffect {
        if (fact is PhoneWall.Notice) said[0] = fact
        if (fact is PhoneWall.Wall) said[0] = null
        if (fact !is PhoneWall.Waiting) retried = false
    }

    val shownTid = if (want.isEmpty()) "" else cat.shownTid
    val shown = if (shownTid.isNotEmpty()) cat.items else if (split) emptyList() else h?.list.orEmpty()
    LaunchedEffect(sub.id, shown) { TvBoxCatalog.record(sub.id, shown) }
    val titles = rememberTvBoxWallTitles(g, shown, sub.id, siteKey)

    val stored = remember(sub.id) { TvBoxHub.stored(sub.id) }
    val late = rememberLate(fact is PhoneWall.Waiting, if (config == null && stored) STORED_LATE_MS else LATE_MS)
    val held = remember { arrayOfNulls<PhoneWallShown>(1) }
    val now = PhoneWallShown(siteKey, shownTid, titles, shown)
    SideEffect {
        if (fact is PhoneWall.Wall) held[0] = now
        if (fact is PhoneWall.Notice) held[0] = null
    }
    val wall: PhoneWallShown? = when {
        fact is PhoneWall.Wall -> now
        fact is PhoneWall.Notice || again != null -> null
        titles.isNotEmpty() && held[0] != null -> now
        else -> held[0].takeIf { !late }
    }
    val waiting = fact is PhoneWall.Waiting
    val view: PhoneWall = again ?: fact


    val withRecent = recent.isNotEmpty() && atHome(if (wall != null && waiting) TvBoxRegionShelf.plain(shownTid) else tid)

    val tailShown = !waiting && wall != null && want.isNotEmpty() && (cat.shelf == TvBoxShelf.Partial || cat.moreBusy)
    var pending by remember { mutableStateOf<TvBoxWatch?>(null) }
    fun play(w: TvBoxWatch) {
        w.route?.let { g.nav.navigate(it) }
    }
    fun resume(w: TvBoxWatch) {
        if (config != null) return play(w)

        pending = w
        if (state is TvBoxState.Failed) TvBoxHub.load(sub.id, force = true)
    }
    LaunchedEffect(config, state) {
        val w = pending ?: return@LaunchedEffect
        if (config != null || state is TvBoxState.Failed) pending = null
        if (config != null && pageShown) play(w)
    }

    fun open(v: TvVod, title: Title) {
        when {

            waiting -> {}
            v.isAction -> TvBoxActionState.trigger(
                vod = v,
                source = source,
                subId = sub.id,
                currentSiteKey = siteKey,
                scope = g.scope,
                nav = g.nav,
                onRefreshList = ::refresh,
                copyText = { text -> g.deps.copyText?.invoke(text) },
            )
            v.id.startsWith("msearch:") -> g.nav.navigate(Route.Search(v.name))

            above.isEmpty() && tvboxFilmFolder(v, shown) -> {
                val ref = TvBoxRef(sub.id, v.siteKey.ifEmpty { siteKey }, v.id)
                TvBoxFolders.note(ref)
                TvBoxDetails.rememberName(ref, v.name)
                TvBoxPhonePosters.remember(ref, title.art.poster)
                TvBoxCardArt.note(ref, title.art.poster)
                g.nav.navigate(Route.Item(ref.routeId))
            }
            v.isFolder -> {
                above = above + (tid to folder)
                folder = v.name
                tid = v.id
                scope.launch { list.animateScrollToItem(0) }
            }
            else -> {
                val ref = TvBoxRef(sub.id, v.siteKey.ifEmpty { siteKey }, v.id)
                TvBoxDetails.rememberName(ref, v.name)

                if (!v.pic.isNullOrBlank()) TvBoxPhonePosters.remember(ref, title.art.poster)
                g.nav.navigate(Route.Item(ref.routeId))
            }
        }
    }
    PhoneBackCloses(switching || filtering || above.isNotEmpty()) {
        if (switching) switching = false
        else if (filtering) filtering = false
        else above.lastOrNull()?.let { (t, name) ->
            above = above.dropLast(1)
            folder = name
            tid = t
            scope.launch { list.animateScrollToItem(0) }
        }
    }


    val chrome = LocalChrome.current
    val returnPx = with(LocalDensity.current) { PhoneTabBarSpec.RETURN_DP.toPx() }
    LaunchedEffect(list, chrome, returnPx) {
        snapshotFlow { list.firstVisibleItemIndex * 2000f + list.firstVisibleItemScrollOffset }.collect { chrome.reportScroll(it, 0f, returnPx) }
    }
    ScrollsToTop { list.animateScrollToItem(0) }
    val bandSolid by remember { derivedStateOf { list.firstVisibleItemIndex > 0 || list.firstVisibleItemScrollOffset > 24 } }
    LaunchedEffect(list, cat, shown) {

        snapshotFlow { list.layoutInfo.let { i -> i.visibleItemsInfo.lastOrNull { it.contentType == ROW }?.let { i.totalItemsCount - it.index } } }
            .distinctUntilChanged()
            .collect { left -> if (left != null && left <= 3) cat.more() }
    }

    val fade = animateFloatAsState(if (waiting && wall != null) STALE_ALPHA else 1f, tween(200), label = "tvbox-stale")
    val readingLate = rememberLate(config == null, if (stored) STORED_LATE_MS else LATE_MS)
    val cell = phoneWallCell()
    PhoneWallAhead(list, wall, cell)
    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize().testTag("tvbox-phone-home"), state = list, contentPadding = PaddingValues(bottom = TvBoxPhoneSpec.TAB_ROOM + dimens.tabLift)) {
            item(key = "head", contentType = "head") {
                Column(Modifier.fillMaxWidth()) {
                    Spacer(Modifier.height(dimens.statusBar + 8.dp))
                    PhoneMasthead(if (config != null) siteName else if (readingLate) sub.phoneName ?: "订阅" else "", if (config != null) "${runnable.size} 个站点" else "", Modifier.padding(horizontal = dimens.margin))
                    PhoneSwitchBar(
                        switching, { filtering = false; switching = !switching },
                        buildList {

                            if (firstHome == null) add(PhoneBarTab("home", "推荐", tid.isEmpty()) {

                                if (tid.isEmpty() && homeFailed && !homeBusy) {
                                    retried = true
                                    fetchHome()
                                }
                                goTo("")
                            })
                            for (c in cats) add(PhoneBarTab("c-" + c.id, c.name, tid == c.id) {
                                if (tid == c.id) {
                                    retried = true
                                    cat.open(want)
                                } else goTo(c.id)
                            })
                            folder?.takeIf { tid.isNotEmpty() && h?.categories.orEmpty().none { it.id == tid } }?.let { add(PhoneBarTab("folder", it, true) {}) }
                        },
                        Modifier.padding(top = 4.dp),
                        region = region.takeIf { split }, onRegion = { TvBoxRegionPick.pick(region.other) },
                        filter = if (!filterSeat) null else PhoneBarFilter(chosen, filters.isNotEmpty(), filtering) {
                            switching = false
                            filtering = !filtering
                        },
                    )
                    AnimatedVisibility(filtering && filters.isNotEmpty(), enter = unfoldIn(), exit = unfoldOut()) {

                        val kept = remember { arrayOf(Triple(siteKey to tid, filters, choice)) }
                        if (filters.isNotEmpty()) kept[0] = Triple(siteKey to tid, filters, choice)
                        val (of, groups, on) = kept[0]
                        key(of) { PhoneFilterRows(groups, on, onPick = { f, v -> picks.set(siteKey, tid, choice.picking(f, v)) }, onClear = ::clearFilters) }
                    }
                    AnimatedVisibility(switching, enter = unfoldIn(), exit = unfoldOut()) {

                        val groups = remember(runnable, names) {
                            phoneSiteGroups(runnable, siteKey, picked, recent.mapNotNull { TvBoxRef.parse(it.item)?.site }) { names?.group(it) }
                        }
                        PhoneSitePicker(sub, groups, siteKey, names, onSubs = ServerSheet::show) { key ->
                            switching = false
                            if (key != siteKey) {
                                picked = ArrayList((listOf(key, siteKey) + picked).distinct().take(TvBoxPhoneSpec.SITES_RECENT))
                                TvBoxHub.pickSite(sub.id, key)
                            }
                            scope.launch { list.scrollToItem(0) }
                        }
                    }
                }
            }
            if (withRecent) item(key = "recent", contentType = "recent") {
                PhoneRecentRow(recent, pending?.item, (if (!atHome(tid)) Modifier.stale(fade) else Modifier).padding(top = 18.dp, bottom = 28.dp), ::resume)
            } else item(key = "top", contentType = "gap") { PhoneGap(20.dp) }
            when {

                fact is PhoneWall.Waiting && config == null && !withRecent && again == null -> if (late) item(key = "reading", contentType = "notice") {
                    PhoneNotice("tvbox-loading", "摆稿纸", fact.line, null, busy = fact.line, other = "切换订阅", onOther = ServerSheet::show)
                }
                view is PhoneWall.Notice -> item(key = "notice", contentType = "notice") {
                    PhoneNotice(
                        view.tag, "摊手", view.title, view.line, busy = (fact as? PhoneWall.Waiting)?.line,
                        action = view.retry?.let { view.action },
                        onAction = {
                            retried = true
                            view.retry?.invoke()
                        },
                        other = view.other, onOther = view.onOther,
                        brief = view.sifted && filtering,
                    )
                }
                fact is PhoneWall.Waiting && late && wall == null -> item(key = "waiting", contentType = "waiting") {
                    Column(Modifier.padding(horizontal = dimens.margin).testTag("tvbox-waiting"), verticalArrangement = Arrangement.spacedBy(TvBoxPhoneSpec.WALL_ROW_GAP)) {
                        repeat(2) { r ->
                            Row(horizontalArrangement = Arrangement.spacedBy(TvBoxPhoneSpec.WALL_GAP)) {
                                repeat(TvBoxPhoneSpec.WALL_COLUMNS) { c -> PhoneDashedCell(cell) { if (r == 0 && c == 0) PhoneWaitWords(fact.verb, fact.what) } }
                            }
                        }
                    }
                }
            }
            if (wall != null) {
                val columns = TvBoxPhoneSpec.WALL_COLUMNS
                items((wall.vods.size + columns - 1) / columns, key = { "row:${wall.site}|${wall.tid}|$it" }, contentType = { ROW }) { r ->
                    Row(Modifier.fillMaxWidth().padding(horizontal = dimens.margin).padding(bottom = TvBoxPhoneSpec.WALL_ROW_GAP), horizontalArrangement = Arrangement.spacedBy(TvBoxPhoneSpec.WALL_GAP)) {
                        for (i in r * columns until minOf((r + 1) * columns, wall.vods.size)) {
                            val v = wall.vods[i]
                            Box {

                                val says = i == 0 && late && fact is PhoneWall.Waiting
                                Box(if (says) Modifier.alpha(0f) else Modifier.stale(fade)) {
                                    val item = if (v.opensDetail) TvBoxRef(sub.id, v.siteKey.ifEmpty { siteKey }, v.id).routeId else null
                                    PhonePoster(v.name, wall.titles[i].art.poster, v.remarks, cell, item = item, find = item != null && !v.isFolder) { open(v, wall.titles[i]) }
                                }
                                if (says && fact is PhoneWall.Waiting) PhoneDashedCell(cell, Modifier.testTag("tvbox-waiting")) { PhoneWaitWords(fact.verb, fact.what) }
                            }
                        }
                    }
                }
            }
            if (tailShown) item(key = "tail", contentType = "tail") { PhoneWallTail(cat.moreBusy, cat::retry) }
        }
        StatusBand(bandSolid, Modifier.align(Alignment.TopCenter))
    }
}


@Composable
private fun PhoneWallAhead(list: LazyListState, wall: PhoneWallShown?, cell: Dp) {
    val g = LocalGraph.current
    val (w, h) = with(LocalDensity.current) { cell.roundToPx() to (cell * 1.5f).roundToPx() }
    LaunchedEffect(list, wall, w) {
        if (wall == null) return@LaunchedEffect
        val columns = TvBoxPhoneSpec.WALL_COLUMNS
        snapshotFlow { list.layoutInfo.visibleItemsInfo.lastOrNull { it.contentType == ROW }?.key?.toString()?.substringAfterLast('|')?.toIntOrNull() }
            .distinctUntilChanged()
            .collectLatest { row ->
                if (row == null) return@collectLatest
                delay(AHEAD_AFTER_MS)
                val next = Semaphore(AHEAD_AT_ONCE)
                coroutineScope {
                    for (i in (row + 1) * columns until minOf((row + 1 + AHEAD_ROWS) * columns, wall.vods.size)) launch {
                        next.withPermit {
                            if (!wall.vods[i].isFolder) findCardPoster(g, wall.titles[i].art.poster, wall.vods[i].name)?.let { g.images.load(ImageSizing.sized(it, w, h), ImagePriority.Prefetch) }
                        }
                    }
                }
            }
    }
}

private const val AHEAD_ROWS = 2
private const val AHEAD_AT_ONCE = 3
private const val AHEAD_AFTER_MS = 300L


private fun Modifier.stale(alpha: State<Float>): Modifier = graphicsLayer { this.alpha = alpha.value }


@Composable
private fun PhoneWallTail(busy: Boolean, onRetry: () -> Unit) {
    val colors = Guga.colors
    Column(Modifier.fillMaxWidth().padding(horizontal = Guga.dimens.margin).heightIn(min = 72.dp).testTag("tvbox-tail"), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        if (busy) {
            BasicText("正在加载下一页", style = Guga.song(14.sp, color = colors.dim), maxLines = 1)
            Box(Modifier.padding(top = 10.dp).size(160.dp, 2.dp).phoneWaitLine(true))
        } else {
            val press = rememberPressState()
            Row(
                Modifier.heightIn(min = 48.dp).pressGraphics(press).pressable(press, label = "加载未完成，重试", onClick = onRetry).testTag("tvbox-tail-retry").padding(horizontal = 24.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BasicText("加载未完成", style = Guga.song(14.sp, color = colors.dim), maxLines = 1)
                Spacer(Modifier.width(14.dp))
                BasicText("重试", style = Guga.song(16.sp, FontWeight.Black, colors.spot), maxLines = 1)
            }
        }
    }
}
