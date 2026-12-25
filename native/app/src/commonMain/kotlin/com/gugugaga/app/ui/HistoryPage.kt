package com.gugugaga.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.gugugaga.app.history.HistoryTab
import com.gugugaga.app.history.FavoriteView
import com.gugugaga.app.history.groupHistory
import com.gugugaga.app.history.groupUpcoming
import com.gugugaga.app.history.playedAtLabel
import com.gugugaga.app.media.MediaCardVariant
import com.gugugaga.app.media.cardTexts
import com.gugugaga.app.media.remainingText
import com.gugugaga.app.media.rememberRemoteImage
import com.gugugaga.app.media.watchProgress
import com.gugugaga.app.nav.Paths
import com.gugugaga.app.nav.Route
import com.gugugaga.core.BaseItemDto
import com.gugugaga.core.FAVORITE_SORTS
import com.gugugaga.core.ImageUrlOptions
import com.gugugaga.core.ItemFields
import com.gugugaga.core.ItemsRequestOptions
import com.gugugaga.core.currentTimeMillis
import com.gugugaga.core.describeEmbyError
import com.gugugaga.core.lastPlayedMs
import com.gugugaga.core.mergeHistory
import com.gugugaga.ds.glass.glassFlatSource
import com.gugugaga.ds.components.ArtImage
import com.gugugaga.ds.components.ButtonSize
import com.gugugaga.ds.components.ButtonVariant
import com.gugugaga.ds.components.GlassButton
import com.gugugaga.ds.components.GlassCircleButton
import com.gugugaga.ds.components.IconButton
import com.gugugaga.ds.components.LargeTitleHeader
import com.gugugaga.ds.components.Menu
import com.gugugaga.ds.components.MenuItem
import com.gugugaga.ds.components.MenuSeparator
import com.gugugaga.ds.components.Option
import com.gugugaga.ds.components.SegmentedControl
import com.gugugaga.ds.components.Skeleton
import com.gugugaga.ds.components.SkeletonVariant
import com.gugugaga.ds.components.Text
import com.gugugaga.ds.components.ToastTone
import com.gugugaga.ds.glass.SceneAnchor
import com.gugugaga.ds.glass.sceneAnchor
import com.gugugaga.ds.icons.GuguIcon
import com.gugugaga.ds.physics.PressConfig
import com.gugugaga.ds.physics.PressKind
import com.gugugaga.ds.physics.focusRing
import com.gugugaga.ds.physics.pressGraphics
import com.gugugaga.ds.physics.pressable
import com.gugugaga.ds.physics.rememberPressState
import com.gugugaga.ds.theme.GuguTheme
import com.gugugaga.ds.focus.focusKey
import com.gugugaga.ds.focus.routeDefault
import com.gugugaga.ds.glass.glass
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlin.math.max

private const val VIEW_KEY = "gugu.history.fav-view"
private const val SORT_KEY = "gugu.history.fav-sort"
private const val PAGE_SIZE = 40
private val CARD_FIELDS = ItemFields.card + "MediaStreams"





internal val ROW_ACTION_GAP: Dp = 12.dp






@Composable
fun HistoryPage(route: Route.History) {
    val g = LocalGraph.current
    val d = GuguTheme.dimens
    val tab = HistoryTab.parse(route.tab)
    var view by remember { mutableStateOf(FavoriteView.parse(g.deps.local.get(VIEW_KEY)) ?: FavoriteView.Grid) }
    var sort by remember { mutableStateOf(FAVORITE_SORTS.firstOrNull { it.key == g.deps.local.get(SORT_KEY) }?.key ?: "added") }
    var sortOpen by remember { mutableStateOf(false) }
    val sortAnchor = remember { SceneAnchor() }

    val toggleView: () -> Unit = {
        view = if (view == FavoriteView.Grid) FavoriteView.Rows else FavoriteView.Grid
        g.deps.local.set(VIEW_KEY, view.id)
    }

    val trailing: (@Composable androidx.compose.foundation.layout.RowScope.() -> Unit)? = if (tab == HistoryTab.Favorites) ({
        GlassCircleButton(
            if (view == FavoriteView.Grid) GuguIcon.List else GuguIcon.LayoutGrid,
            if (view == FavoriteView.Grid) "切换为列表" else "切换为网格", toggleView,
            Modifier.testTag("fav-view"), size = d.r(2.5f),
        )
        GlassCircleButton(GuguIcon.ArrowUpDown, "排序", { sortOpen = !sortOpen }, Modifier.sceneAnchor(sortAnchor).testTag("fav-sort"), size = d.r(2.5f), pressed = sortOpen)
    }) else null



    val tabs: @Composable (Boolean) -> Unit = { block ->
        SegmentedControl(
            options = HistoryTab.entries.map { Option(it, it.label) },
            selected = tab,
            onSelect = { t -> g.nav.replace(Route.History(if (t == HistoryTab.History) null else t.id)) },
            block = block,
            entryFocus = d.isTv,
            focusKeyPrefix = "tab",
            modifier = Modifier.testTag("history-tabs"),
        )
    }
    val counts = remember { androidx.compose.runtime.mutableStateMapOf<HistoryTab, Int>() }


    var groupNote by remember { mutableStateOf<String?>(null) }
    if (d.isTv) {



        CornerCenter { Box(Modifier.width(d.r(21.3f))) { tabs(true) } }
        if (tab == HistoryTab.Favorites) CornerTrailing {

            CornerButton(
                if (view == FavoriteView.Grid) GuguIcon.List else GuguIcon.LayoutGrid,
                if (view == FavoriteView.Grid) "切换为列表" else "切换为网格", Modifier.focusKey("fav-view"), testTag = "fav-view", onClick = toggleView,
            )
            CornerButton(GuguIcon.ArrowUpDown, "排序", Modifier.focusKey("fav-sort").sceneAnchor(sortAnchor), pressed = sortOpen, testTag = "fav-sort") { sortOpen = !sortOpen }
        }
    }


    if (d.isPhone) CornerCenter { Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { tabs(false) } }



    if (d.mode == com.gugugaga.ds.theme.UiMode.Desktop) DesktopBarCenter { Box(Modifier.width(if (windowDp().width < 900.dp) 220.dp else 320.dp)) { tabs(false) } }



    val lazyTab = tab == HistoryTab.History
    val heading: @Composable () -> Unit = {
        if (d.isPhone) {
            val n = counts[tab]
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(d.space2)) {
                Box(Modifier.weight(1f)) {
                    TvPageHeading(
                        "记录",
                        when (tab) {
                            HistoryTab.History -> n?.let { "共 $it 条" + (groupNote?.let { g -> " · $g" } ?: "") }
                            HistoryTab.Favorites -> n?.takeIf { it > 0 }?.let { "共 $it 项收藏" }
                            HistoryTab.Calendar -> null
                        },
                        bottom = d.space4,
                    )
                }

                if (trailing != null) Row(Modifier.padding(bottom = d.space4), horizontalArrangement = Arrangement.spacedBy(d.space2), verticalAlignment = Alignment.CenterVertically, content = trailing)
            }
        } else if (d.isTv) {

            val n = counts[tab]
            TvPageHeading(
                "记录",
                when (tab) {
                    HistoryTab.History -> n?.let { "共 $it 条" + (groupNote?.let { g -> " · $g" } ?: "") }
                    HistoryTab.Favorites -> n?.takeIf { it > 0 }?.let { "共 $it 项收藏" }
                    HistoryTab.Calendar -> null
                },
            )
        } else if (d.mode == com.gugugaga.ds.theme.UiMode.Desktop) {

            DesktopHistoryHeader(counts[tab], null, trailing)
        }
    }
    if (lazyTab) {




        val shell = LocalShell.current
        androidx.compose.runtime.DisposableEffect(Unit) { onDispose { shell.reset() } }
        Box(Modifier.fillMaxSize().testTag("history"), contentAlignment = Alignment.TopCenter) {
            Box(Modifier.fillMaxSize().padding(start = d.pagePad + d.safeX, end = d.pagePad + d.safeX)) {
                WatchHistory(heading, onCount = { counts[HistoryTab.History] = it }, onNote = { groupNote = it })
            }
        }
    } else {
        Page(Modifier.testTag("history")) {
            heading()
            Menu(
                open = sortOpen, anchor = sortAnchor, onDismiss = { sortOpen = false },
                items = FAVORITE_SORTS.map { s -> MenuItem(s.label, { sort = s.key; g.deps.local.set(SORT_KEY, s.key) }, checked = s.key == sort) },
            )
            key(tab) {
                PaneIn {
                    when (tab) {
                        HistoryTab.Favorites -> FavoritesTab(view, sort) { counts[HistoryTab.Favorites] = it }
                        HistoryTab.Calendar -> CalendarTab { counts[HistoryTab.Calendar] = it }
                        else -> {}
                    }
                }
            }
        }
    }
}


@Composable
private fun PaneIn(content: @Composable () -> Unit) {
    val reduce = GuguTheme.current.motion.reducedMotion
    val a = remember { Animatable(if (reduce) 1f else 0f) }
    LaunchedEffect(Unit) { a.animateTo(1f, tween(280, easing = PressConfig.EaseSpring)) }
    val shift = with(androidx.compose.ui.platform.LocalDensity.current) { 6.dp.toPx() }


    Box(
        Modifier.fillMaxWidth()
            .offset { androidx.compose.ui.unit.IntOffset(0, kotlin.math.round(shift * (1f - a.value)).toInt()) }
            .graphicsLayer { alpha = a.value },
    ) { content() }
}



@Composable
private fun HistoryRows(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val d = GuguTheme.dimens
    CardGrid(modifier, minCell = d.r(24f), fixedColumns = if (d.isPhone) 1 else null, gap = d.space3, gapY = d.space3, verticalPadding = 0.dp, content = content)
}





private class HistorySeed(
    val resume: List<BaseItemDto>,
    val played: List<BaseItemDto>,
    val total: Int,
    val lastPage: Int,
)


@Composable
private fun WatchHistory(header: @Composable () -> Unit, onCount: (Int) -> Unit = {}, onNote: (String?) -> Unit = {}) {
    val g = LocalGraph.current
    val c = GuguTheme.colors
    val d = GuguTheme.dimens
    val scope = rememberCoroutineScope()
    val session by g.session.session.collectAsState()





    val cacheKey = session?.let { "history:${it.serverId}:${it.userId}" }
    val seed = remember(cacheKey) { cacheKey?.let { key -> g.queries.peek<HistorySeed>(key)?.first } }
    val resume = remember(seed) { mutableStateOf(seed?.resume) }
    val played = remember(seed) { mutableStateListOf<BaseItemDto>().also { list -> seed?.played?.let { list.addAll(it) } } }
    var total by remember(seed) { mutableStateOf(seed?.total ?: 0) }
    var lastPage by remember(seed) { mutableStateOf(seed?.lastPage ?: 0) }
    var playedLoaded by remember(seed) { mutableStateOf(seed != null) }
    var error by remember { mutableStateOf<Throwable?>(null) }
    var retry by remember { mutableStateOf(0) }
    var loadingMore by remember { mutableStateOf(false) }
    val hidden = remember { mutableStateListOf<String>() }
    val opts = remember { ItemsRequestOptions(fields = CARD_FIELDS) }



    LaunchedEffect(session?.serverId, session?.userId, retry) {
        val client = session?.client ?: return@LaunchedEffect
        try {
            val (r, p) = bothAtOnce(
                { client.getResume(limit = 40, o = opts).items },
                { client.getPlayedHistory(0, PAGE_SIZE, opts) },
            )
            resume.value = r
            played.clear(); played.addAll(p.items)
            total = p.totalRecordCount; lastPage = p.items.size; playedLoaded = true; error = null
            cacheKey?.let { key -> g.queries.put(key, HistorySeed(r, p.items, total, lastPage)) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = e
        }
    }

    val items = remember(resume.value, played.toList(), hidden.toList()) { mergeHistory(resume.value.orEmpty(), played.toList()).filter { it.id !in hidden } }


    val nowMs = remember(items) { currentTimeMillis() }
    val groups = remember(items, nowMs) { groupHistory(items, nowMs) }
    val pending = !(resume.value != null && playedLoaded) && error == null
    val hasNext = lastPage >= PAGE_SIZE && played.size < total

    LaunchedEffect(items.size, total, hasNext, pending) { if (!pending) onCount(if (hasNext) maxOf(items.size, total) else items.size) }

    val tvSingleGroup = (d.isTv || d.isPhone) && groups.size == 1
    if (d.isTv || d.isPhone) LaunchedEffect(groups.size) { onNote(if (groups.size == 1) groups[0].label else null) }

    fun markUnplayed(item: BaseItemDto) {
        val client = session?.client ?: return
        hidden.add(item.id)
        scope.launch {
            try {
                client.setPlayed(item.id, false)
                g.toasts.show("已标记为未看", cardTexts(item).first, ToastTone.Success, durationMs = 2500)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                hidden.remove(item.id)
                g.toasts.show("操作失败", describeEmbyError(e), ToastTone.Danger)
            }
        }
    }






    val listState = rememberLazyListState()
    val shell = LocalShell.current
    val density = LocalDensity.current
    LaunchedEffect(listState) {
        val th = with(density) { 8.dp.roundToPx() }
        val col = with(density) { 64.dp.roundToPx() }
        snapshotFlow { if (listState.firstVisibleItemIndex > 0) Int.MAX_VALUE / 2 else listState.firstVisibleItemScrollOffset }
            .collect { shell.onScroll(it, th, col); ScrollProbe.report(it) }
    }


    val pageInsets = LocalPageInsets.current
    Box(Modifier.fillMaxSize().testTag("watch-history")) {


        val gapPx = with(density) { d.space3.roundToPx() }
        val minPx = with(density) { d.r(24f).roundToPx() }
        val contentW = windowDp().width - (d.pagePad + d.safeX) * 2
        val widthPx = with(density) { contentW.roundToPx() }
        val cols = if (d.isPhone) 1 else max(1, (widthPx + gapPx) / (minPx + gapPx))
        LazyColumn(Modifier.fillMaxSize().testTag("history-list"), state = listState, contentPadding = PaddingValues(top = pageInsets.top, bottom = pageInsets.bottom)) {
            item(key = "history-head") { header() }
            when {
                error != null && items.isEmpty() -> item(key = "history-error") { ErrorState(error, title = "无法加载观看记录", onRetry = { error = null; retry++ }) }
                pending -> item(key = "history-skeleton") { HistoryRows(Modifier.padding(top = d.space5).testTag("history-pending")) { repeat(6) { Skeleton(SkeletonVariant.Rect, Modifier.height(d.r(5.5f))) } } }
                groups.isEmpty() -> item(key = "history-empty") { EmptyState(GuguIcon.History, "还没有观看记录", description = "看过的电影和剧集会按时间出现在这里，方便接着看。") }
                else -> {
                    for (group in groups) {
                        if (!tvSingleGroup) item(key = "history-group-${group.id.name}") {

                            Row(Modifier.padding(top = d.space5, bottom = d.space3).testTag("history-group-${group.id.name}"), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(d.r(0.6f))) {
                                Text(group.label, style = GuguTheme.type.title, weight = FontWeight.Bold)
                                Text("${group.items.size}", style = GuguTheme.type.caption, color = c.textDim, weight = FontWeight.SemiBold)
                            }
                        }
                        val rows = group.items.chunked(cols)
                        rows.forEachIndexed { ri, rowItems ->
                            item(key = "history-row-${rowItems.first().id}") {

                                val bottom = if (ri < rows.size - 1) d.space3 else if (tvSingleGroup) 0.dp else d.space5
                                Box(Modifier.padding(bottom = bottom).then(if (tvSingleGroup && ri == 0) Modifier.testTag("history-group-${group.id.name}") else Modifier)) {
                                    HistoryRows {
                                        for (item in rowItems) key(item.id) { HistoryRow(item, HistoryRowKind.History, onMarkUnplayed = { markUnplayed(item) }, nowMs = nowMs) }
                                    }
                                }
                            }
                        }
                    }
                    if (hasNext) item(key = "history-more-item") {
                        Box(Modifier.fillMaxWidth().padding(vertical = d.space5), contentAlignment = Alignment.Center) {
                            GlassButton("加载更多", {
                                val client = session?.client ?: return@GlassButton
                                scope.launch {
                                    loadingMore = true
                                    try {
                                        val p = client.getPlayedHistory(played.size, PAGE_SIZE, opts)
                                        played.addAll(p.items); total = p.totalRecordCount; lastPage = p.items.size
                                        cacheKey?.let { key -> g.queries.put(key, HistorySeed(resume.value.orEmpty(), played.toList(), total, lastPage)) }
                                    } catch (e: CancellationException) {
                                        throw e
                                    } catch (e: Exception) {
                                        g.toasts.show("加载失败", describeEmbyError(e), ToastTone.Danger)
                                    } finally {
                                        loadingMore = false
                                    }
                                }
                            }, variant = ButtonVariant.Secondary, loading = loadingMore, modifier = Modifier.testTag("history-more"))
                        }
                    }
                }
            }
        }
    }
}




@Composable
private fun FavoritesTab(view: FavoriteView, sort: String, onCount: (Int) -> Unit = {}) {
    val g = LocalGraph.current
    val d = GuguTheme.dimens
    val session by g.session.session.collectAsState()
    var items by remember { mutableStateOf<List<BaseItemDto>?>(null) }
    var error by remember { mutableStateOf<Throwable?>(null) }
    var retry by remember { mutableStateOf(0) }

    LaunchedEffect(session?.serverId, session?.userId, sort, retry) {
        val client = session?.client ?: return@LaunchedEffect
        try {
            items = client.getFavorites(sort, 300, ItemsRequestOptions(fields = CARD_FIELDS)).items
            error = null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = e
        }
    }
    LaunchedEffect(items) { items?.let { onCount(it.size) } }
    Column(Modifier.fillMaxWidth().testTag("favorites")) {
        val list = items
        when {
            list == null && error != null -> ErrorState(error, title = "无法加载收藏", onRetry = { error = null; retry++ })
            list == null -> CardGrid(fixedColumns = if (d.isPhone) 3 else null, minCell = d.posterW) { repeat(8) { MediaCardSkeleton() } }
            list.isEmpty() -> EmptyState(GuguIcon.Heart, "还没有收藏", description = "在详情页点「收藏」，喜欢的影视会出现在这里。")
            view == FavoriteView.Grid -> CardGrid(fixedColumns = if (d.isPhone) 3 else null, minCell = d.posterW, modifier = Modifier.padding(bottom = d.space4)) {
                for (item in list) key(item.id) { MediaCard(item, variant = MediaCardVariant.Poster) }
            }
            else -> HistoryRows { for (item in list) key(item.id) { HistoryRow(item, HistoryRowKind.Plain, onMarkUnplayed = {}) } }
        }
    }
}







@Composable
private fun CalendarTab(onCount: (Int) -> Unit = {}) {
    val g = LocalGraph.current
    val c = GuguTheme.colors
    val d = GuguTheme.dimens
    val session by g.session.session.collectAsState()
    var items by remember { mutableStateOf<List<BaseItemDto>?>(null) }
    var error by remember { mutableStateOf<Throwable?>(null) }
    var retry by remember { mutableStateOf(0) }
    LaunchedEffect(session?.serverId, session?.userId, retry) {
        val client = session?.client ?: return@LaunchedEffect
        try {
            items = client.getUpcoming(60).items
            error = null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = e
        }
    }
    val groups = remember(items) { groupUpcoming(items.orEmpty(), currentTimeMillis()) }
    LaunchedEffect(items) { items?.let { onCount(it.size) } }
    Column(Modifier.fillMaxWidth().testTag("calendar")) {
        when {
            items == null && error == null -> HistoryRows(Modifier.padding(top = d.space5)) { repeat(4) { Skeleton(SkeletonVariant.Rect, Modifier.height(d.r(5.5f))) } }
            groups.isEmpty() ->
                if (error != null) ErrorState(error, title = "无法加载日历", onRetry = { error = null; retry++ })
                else EmptyState(GuguIcon.CalendarDays, "暂无即将播出的剧集", description = "追更中的剧集有新集更新时，会按播出日期出现在这里。")
            else -> for (group in groups) {
                Column(Modifier.padding(vertical = d.space5).testTag("calendar-group-${group.day}")) {
                    Row(Modifier.padding(bottom = d.space3), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(d.r(0.6f))) {
                        Text(group.label, style = GuguTheme.type.title, weight = FontWeight.Bold)
                        Text("${group.items.size}", style = GuguTheme.type.caption, color = c.textDim, weight = FontWeight.SemiBold)
                    }
                    HistoryRows {
                        for (item in group.items) key(item.id) { HistoryRow(item, HistoryRowKind.Upcoming, onMarkUnplayed = {}) }
                    }
                }
            }
        }
    }
}




enum class HistoryRowKind { History, Plain, Upcoming }







@Composable
fun HistoryRow(item: BaseItemDto, kind: HistoryRowKind, onMarkUnplayed: () -> Unit, modifier: Modifier = Modifier, meta: String? = null, nowMs: Long = 0L) {

    if (GuguTheme.dimens.isTv) { TvHistoryRow(item, kind, onMarkUnplayed, modifier, meta, nowMs); return }
    val g = LocalGraph.current
    val c = GuguTheme.colors
    val d = GuguTheme.dimens
    val session by g.session.session.collectAsState()



    val texts = remember(item) { cardTexts(item) }
    val historical = kind == HistoryRowKind.History
    val progress = remember(item, historical) { if (historical) watchProgress(item) else null }
    val remaining = remember(item, historical) { if (historical) remainingText(item) else null }
    val whenText = remember(item, historical, nowMs) {
        if (historical) playedAtLabel(lastPlayedMs(item), if (nowMs > 0L) nowMs else currentTimeMillis()) else ""
    }
    val ctx = session?.client?.urlContext

    val onScreen = com.gugugaga.app.media.rememberOnScreen(margin = d.r(2f))
    val image = rememberRemoteImage(
        remember(item, ctx) { ctx?.let { com.gugugaga.app.media.landscapeUrls(it, item, com.gugugaga.app.media.ImageSizes.options(com.gugugaga.app.media.ImagePurpose.CardWide)) }.orEmpty() },
        enabled = onScreen.visible,
    )
    val playable = item.type == "Movie" || item.type == "Episode"
    val pos = item.userData?.playbackPositionTicks
    val shape = remember(d) { RoundedCornerShape(d.radiusLg) }
    val artShape = remember(d) { RoundedCornerShape(d.radiusMd) }
    val (artW, artH) = when {
        d.isPhone -> d.r(10.5f) to d.r(5.9f)
        d.isTv -> d.r(11f) to d.r(6.2f)
        else -> d.r(8.5f) to d.r(4.8f)
    }
    var menuOpen by remember { mutableStateOf(false) }
    val anchor = remember { SceneAnchor() }
    val press = rememberPressState(PressKind.Button)




    val overArt = d.mode == com.gugugaga.ds.theme.UiMode.Desktop
    val longPressMenu = d.isPhone

    val play = { g.nav.navigate(Paths.play(item.id, startMs = if (pos != null && pos > 0 && progress != null) (pos + 5_000) / 10_000 else null)) }
    val details = { g.nav.navigate(Paths.itemTarget(item.id, item.type)) }
    val label = remember(texts) { "${texts.first}${texts.second?.let { "，$it" } ?: ""}" }


    val markUnplayedNow by rememberUpdatedState(onMarkUnplayed)
    val menu = remember(item, playable, historical, pos, progress) {
        buildList<com.gugugaga.ds.components.MenuEntry> {
            if (playable) add(MenuItem(if (progress != null) "继续播放" else "播放", { play() }, icon = GuguIcon.Play))
            add(MenuItem("查看详情", { details() }, icon = GuguIcon.History))
            if (historical) {
                add(MenuSeparator)
                add(MenuItem("标记未看", { markUnplayedNow() }, icon = GuguIcon.Eye))
            }
        }
    }


    val cardPlate = remember(d, c, shape, item.id) {
        Modifier.then(if (d.isTv) Modifier else Modifier.clip(shape))
            .background(c.fill1, shape)

            .then(if (d.mode == com.gugugaga.ds.theme.UiMode.Desktop) Modifier else Modifier.border(1.dp, c.border, shape))


            .padding(start = if (d.isTv) d.r(0.9f) else d.r(0.5f), top = if (d.isTv) d.r(0.9f) else d.r(0.5f), bottom = if (d.isTv) d.r(0.9f) else d.r(0.5f), end = d.r(0.4f))
            .testTag("hrow-${item.id}")
    }
    val artBox = remember(d, c, artShape, artW, artH, item.id) {
        Modifier.size(artW, artH).clip(artShape).background(c.fill2).border(1.dp, c.border, artShape).testTag("hrow-art-${item.id}")
    }

    Box(modifier.fillMaxWidth().then(onScreen.modifier)) {
    Row(



        Modifier.fillMaxWidth().then(if (d.isPhone) Modifier else Modifier.glassFlatSource(shape, c.fill1)).then(cardPlate),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (d.isTv) d.r(1.7f) else d.r(0.25f)),
    ) {
        Row(
            Modifier.weight(1f).then(if (longPressMenu) Modifier.sceneAnchor(anchor) else Modifier)
                .focusRing(press, artShape).pressGraphics(press)
                .pressable(press, label = label, onClick = details, onLongClick = if (longPressMenu) ({ menuOpen = true }) else null)
                .testTag("hrow-open-${item.id}"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(d.r(0.8f)),
        ) {
            Box(artBox) {
                ArtImage(image, texts.first, Modifier.fillMaxHeight().fillMaxWidth())
                if (overArt) DesktopRowActions(
                    playable = playable, resume = progress != null, onPlay = { play() }, menuOpen = menuOpen, onMore = { menuOpen = !menuOpen },
                    anchor = anchor, id = item.id, modifier = Modifier.align(Alignment.BottomEnd), circle = if (d.isPhone) 34.dp else null,
                )
                if (progress != null) {
                    Box(Modifier.align(Alignment.BottomCenter).padding(horizontal = d.r(0.4f), vertical = d.r(0.4f)).fillMaxWidth().height(d.r(0.25f)).clip(CircleShape).background(Color.White.copy(alpha = 0.3f)).testTag("hrow-bar")) {
                        Box(Modifier.fillMaxWidth(progress.toFloat()).fillMaxHeight().clip(CircleShape).background(Color.White))
                    }
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(d.r(0.12f))) {
                Text(texts.first, weight = FontWeight.Bold, maxLines = 1)
                if (texts.second != null) Text(texts.second!!, style = GuguTheme.type.caption, color = c.textDim, maxLines = 1)
                if (meta != null) Text(meta, style = GuguTheme.type.caption, color = c.textDim, maxLines = 1)
                else if (historical) {
                    val first = remaining ?: if (item.userData?.played == true) "已看完" else ""
                    if (d.isPhone || d.isTv) {
                        if (first.isNotEmpty()) Text(first, style = GuguTheme.type.caption, color = c.textDim, maxLines = 1)
                        if (whenText.isNotEmpty()) Text(whenText, style = GuguTheme.type.caption, color = c.textDim, maxLines = 1)
                    } else {
                        val line = listOf(first, whenText).filter { it.isNotEmpty() }.joinToString(" · ")
                        if (line.isNotEmpty()) Text(line, style = GuguTheme.type.caption, color = c.textDim, maxLines = 1)
                    }
                }
            }
        }


        if (!overArt && !longPressMenu) Column(
            Modifier.padding(horizontal = d.r(0.25f)).testTag("hrow-actions-${item.id}"),
            verticalArrangement = Arrangement.spacedBy(maxOf(ROW_ACTION_GAP, d.r(0.75f))),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (playable) IconButton(GuguIcon.Play, if (progress != null) "继续播放" else "播放", { play() }, size = ButtonSize.Sm, modifier = Modifier.testTag("hrow-play-${item.id}"))
            IconButton(GuguIcon.Ellipsis, "更多操作", { menuOpen = !menuOpen }, Modifier.sceneAnchor(anchor).testTag("hrow-more-${item.id}"), size = ButtonSize.Sm, pressed = menuOpen)
        }
    }
    Menu(open = menuOpen, anchor = anchor, onDismiss = { menuOpen = false }, items = menu)
    }
}
