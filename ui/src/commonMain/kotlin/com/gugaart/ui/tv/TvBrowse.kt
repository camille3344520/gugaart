package com.gugaart.ui.tv

import com.gugaart.ui.data.publicOnly
import com.gugaart.ui.data.publicLibraries
import com.gugaart.ui.data.roomFor
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.gugaart.ui.Today
import com.gugaart.ui.components.CoverImage
import com.gugaart.ui.data.Framing
import com.gugaart.ui.data.ItemManage
import com.gugaart.ui.data.LibraryEntry
import com.gugaart.ui.data.rememberLibraryPref
import com.gugaart.ui.data.arranged
import com.gugaart.ui.data.Load
import com.gugaart.ui.data.Title
import com.gugaart.ui.data.loadLibraries
import com.gugaart.ui.data.rememberLoad
import com.gugaart.ui.data.titleOf
import com.gugaart.ui.mascot.LocalHour
import com.gugaart.ui.mascot.MascotLines
import com.gugaart.ui.mascot.MascotPoseNamed
import com.gugaart.ui.screens.LocalChrome
import com.gugaart.ui.screens.LocalPreset
import com.gugaart.ui.screens.open
import com.gugaart.ui.screens.sets.loadSets
import com.gugaart.ui.screens.wall.Decade
import com.gugaart.ui.screens.wall.WallEnd
import com.gugaart.ui.screens.wall.WallFilter
import com.gugaart.ui.screens.wall.WallSort
import com.gugaart.ui.screens.wall.wallSorts
import com.gugaart.ui.screens.wall.toMore
import com.gugaart.ui.screens.wall.rememberUhd
import com.gugaart.ui.screens.wall.regionOptions
import com.gugaart.ui.screens.wall.UHD_LABEL
import com.gugaart.ui.data.WallPref
import com.gugaart.ui.screens.wall.WatchState
import com.gugaart.ui.screens.wall.genreOptions
import com.gugaart.ui.screens.wall.loadWall
import com.gugaart.ui.screens.wall.toFilter
import com.gugaart.ui.screens.wall.toPref
import com.gugaart.ui.screens.wall.toSort
import com.gugaart.ui.screens.wall.wallBehind
import com.gugaart.ui.screens.wall.wallEndOf
import com.gugaart.ui.screens.wall.wallFreshen
import com.gugaart.ui.screens.settings.LocalGugaSettings
import com.gugaart.ui.theme.Guga
import com.gugaart.ui.wide.LocalWideNav
import com.gugugaga.app.nav.Route
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.core.ImageType
import com.gugugaga.core.ImageUrlOptions
import com.gugugaga.core.ItemsRequestOptions
import com.gugugaga.ds.focus.FocusZoneScope
import com.gugugaga.ds.icons.GuguIcon
import com.gugugaga.ds.physics.PressState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll


object TvBrowseSpec {

    const val COLUMNS = 7
    const val COLUMNS_FILTER = 5
    val WALL_TOP = 34.dp


    val WALL_FADE = 16.dp


    val FILTER_BUTTON_TOP = 26.dp
    val WALL_TAIL = 700.dp


    val STATE_TEXT = 176.dp


    val FILTER_W = 416.dp

    val LIBS_W = 880.dp
    val LIB_ROW = 158.dp
    val LIBS_RIGHT_X = 1100.dp
    val FRAME_W = 724.dp
    val FRAME_H = 407.dp

    val NUMBER_ON_INK = com.gugaart.ui.theme.GugaColors.SEAL_ON_INK


    fun wallWidth(columns: Int) = TvSpec.POSTER * columns + TvSpec.POSTER_GAP * (columns - 1)
}



@Immutable
private data class TvLibs(val libraries: List<LibraryEntry>, val latest: Map<String, List<Title>>) : com.gugaart.ui.data.HoldsTitles {
    override fun without(hidden: (Title) -> Boolean): TvLibs = copy(latest = latest.mapValues { (_, l) -> l.filterNot(hidden) })
}

private val LATEST_FIELDS = ItemsRequestOptions(fields = listOf("PrimaryImageAspectRatio", "CommunityRating"))





@Composable
fun TvLibsScreen(today: Today) {
    val g = LocalGraph.current
    val colors = Guga.colors
    val session by g.session.session.collectAsState()
    val chrome = LocalChrome.current
    LaunchedEffect(Unit) { chrome.spot = null }



    val load = com.gugaart.ui.data.rememberLoadSteps("tv-libs", behind = { _, was -> was.libraries.any { it.titles != null } }) { c, emit ->
        kotlinx.coroutines.coroutineScope {
            val views = c.publicLibraries(com.gugaart.ui.data.loadLibraryViews(c))
            emit(TvLibs(views, emptyMap()))
            val counts = async { views.map { lib -> async { com.gugaart.ui.data.libraryCount(c, lib) } }.awaitAll() }
            val latest = views.map { lib ->
                async {
                    lib.id to try {
                        if (lib.kind == "boxsets") loadSets(c, lib.id).take(4) else c.publicOnly(c.getLatest(parentId = lib.id, limit = c.roomFor(4, 12), o = LATEST_FIELDS), lib.id).take(4).map { c.titleOf(it) }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        emptyList()
                    }
                }
            }.awaitAll().toMap()
            emit(TvLibs(views, latest))
            val n = counts.await()
            TvLibs(views.mapIndexed { i, lib -> lib.copy(titles = n[i]) }, latest)
        }
    }
    val libraryPref = rememberLibraryPref()
    val data = load.value?.let { it.copy(libraries = it.libraries.arranged(libraryPref)) }
    var at by remember { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxSize().testTag("tv-libs")) {
        TvPageHeader("片库", today = today, trailing = data?.let { d -> "${d.libraries.size} 个媒体库" + d.libraries.mapNotNull { it.titles }.takeIf { it.isNotEmpty() }?.let { " · ${it.sum()} 部" }.orEmpty() })
        when {
            data == null && load.error != null -> TvErrorState("tv-libs-error", "摊手", load.error!!, load::retry)
            data == null -> if (load.showSkeleton) TvStateView("tv-libs-loading", "摆稿纸", "正在加载", MascotLines.pick("wall.loading", hour = LocalHour.current, seed = today.day))
            data.libraries.isEmpty() -> TvStateView("tv-libs-empty", "捧白纸", "服务器暂无媒体库", null)
            else -> Box(Modifier.fillMaxSize()) {
                TvScrollColumn(Modifier.padding(start = TvSpec.LEFT, top = 26.dp, bottom = TvSpec.BOTTOM).width(TvBrowseSpec.LIBS_W)) {
                    for ((i, lib) in data.libraries.withIndex()) {
                        TvFocusable(
                            onClick = { g.nav.navigate(Route.Library(lib.id)) },
                            modifier = Modifier.fillMaxWidth().height(TvBrowseSpec.LIB_ROW),
                            kind = TvFocusKind.Row,
                            key = "lib-${lib.id}",
                            default = i == 0,
                            label = lib.name,
                            onFocus = { at = lib.id },
                        ) { focused ->
                            val ink = if (focused) colors.onInk else colors.ink
                            Row(
                                Modifier.fillMaxSize().drawBehind { if (!focused) drawLine(colors.line, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx()) }.padding(horizontal = 30.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(30.dp),
                            ) {
                                BasicText(if (i < 9) "0${i + 1}" else "${i + 1}", Modifier.width(70.dp), style = Guga.numeral(44.sp, if (focused) TvBrowseSpec.NUMBER_ON_INK else colors.spot), maxLines = 1)
                                BasicText(lib.name, Modifier.weight(1f), style = Guga.song(68.sp, FontWeight.Black, ink, letterSpacing = 0.06.em), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (lib.titles != null) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        BasicText(lib.titles.toString(), style = Guga.numeral(44.sp, ink), maxLines = 1)
                                        BasicText(if (lib.kind == "boxsets") "套" else "部", style = Guga.song(27.sp, color = ink.copy(alpha = 0.7f)), maxLines = 1)
                                    }
                                }
                            }
                        }
                    }
                }

                val lib = data.libraries.firstOrNull { it.id == at } ?: data.libraries.first()
                Column(Modifier.padding(start = TvBrowseSpec.LIBS_RIGHT_X, top = 36.dp).width(TvBrowseSpec.FRAME_W).testTag("tv-libs-preview")) {
                    Box(Modifier.size(TvBrowseSpec.FRAME_W, TvBrowseSpec.FRAME_H).background(Color(0xFF1C1914)).border(1.dp, colors.line)) {
                        CoverImage(session?.client?.imageUrl(lib.id, ImageType.Primary, ImageUrlOptions(maxWidth = 1200)), Modifier.fillMaxSize(), Framing(0.5f, 0.3f))
                    }
                    val four = data.latest[lib.id].orEmpty()
                    if (four.isNotEmpty()) {
                        Row(
                            Modifier.padding(top = 34.dp, bottom = 18.dp).fillMaxWidth().drawBehind { drawLine(colors.line, Offset(0f, 0f), Offset(size.width, 0f), 1.dp.toPx()) }.padding(top = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            BasicText(if (lib.kind == "boxsets") "此媒体库的合集" else "最近添加", Modifier.alignByBaseline(), style = Guga.song(30.sp, FontWeight.Black), maxLines = 1)
                            if (lib.kind != "boxsets") BasicText("${four.size} 部", Modifier.alignByBaseline(), style = Guga.note(22.sp, colors.dim), maxLines = 1)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                            for (t in four) Column(Modifier.width(160.dp)) {
                                Box(Modifier.size(160.dp, 240.dp).background(Color(0xFF1C1914)).border(1.dp, colors.line)) { CoverImage(t.art.poster, Modifier.fillMaxSize(), Framing(0.5f, 0.5f)) }
                                BasicText(t.name, Modifier.padding(top = 10.dp), style = Guga.song(22.sp, FontWeight.SemiBold, colors.dim), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
    }
}




private const val WALL_MORE = "tv-wall-more"
private const val FILTER_KEY = "tv-wall-filter"





@Composable
private fun TvWallEnd(load: Load<*>, modifier: Modifier = Modifier, whenDone: Boolean = true) {
    val colors = Guga.colors
    val end = wallEndOf(load)
    var asked by remember { mutableStateOf(false) }
    Box(modifier.height(TvFocusSpec.BUTTON_HEIGHT).testTag("tv-wall-end"), contentAlignment = Alignment.CenterStart) {
        if (end == WallEnd.Cut || (end == WallEnd.More && asked)) {
            TvButton(
                if (end == WallEnd.Cut) "加载未完成 · 重试" else "正在加载更多…",
                {
                    if (load.cutShort) {
                        asked = true
                        load.retry()
                    }
                },
                key = WALL_MORE,
            )
        } else if (end == WallEnd.More || whenDone) {
            BasicText(if (end == WallEnd.Done) "— 没有更多 —" else "正在加载更多…", style = Guga.note(27.sp, if (end == WallEnd.Done) colors.dim else colors.dim), maxLines = 1)
        }
    }
}





@Composable
private fun TvPosterWall(titles: List<Title>, columns: Int, keyPrefix: String, load: Load<*>? = null, wall: Any? = null, up: (() -> String?)? = null, sub: ((Title) -> String?)? = null) {
    val g = LocalGraph.current
    val sess by g.session.session.collectAsState()
    val acct = sess?.let { "${it.serverId}/${it.userId}" }
    remember(acct, titles) { TvTitlePeekCache.putAll(acct, titles) }

    val visible = remember(titles, ItemManage.deleted.size) { titles.filterNot { ItemManage.isDeleted(it.id) } }
    val box = rememberTvPosterPx()
    val end = remember(load) { load?.let { TvGridTail(WALL_MORE, wide = true) { TvWallEnd(it) } } }
    TvGrid(
        visible,
        columns,
        keyPrefix,
        tag = "tv-wall",
        wall = wall,
        all = titles,
        done = load?.complete != false,
        more = { load != null && wallEndOf(load) == WallEnd.More },
        up = up,
        tail = end,
    ) { i, t ->
        val openClick = remember(t.id, g) { { g.open(t.id) } }
        val longMenu = remember(t, t.id) { { TvLongPressMenu.open(t) } }
        if (sub != null) TvPosterCard(t, openClick, key = "$keyPrefix${t.id}", default = i == 0, onLongClick = longMenu, sub = sub(t), knownSize = box)
        else TvPosterCard(t, openClick, key = "$keyPrefix${t.id}", default = i == 0, onLongClick = longMenu, knownSize = box)
    }
}


@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TvWallLoading() {
    val colors = Guga.colors
    Box(Modifier.fillMaxSize().testTag("tv-wall-loading")) {
        FlowRow(Modifier.padding(start = TvSpec.LEFT, top = 40.dp).width(TvBrowseSpec.wallWidth(TvBrowseSpec.COLUMNS) + 2.dp), horizontalArrangement = Arrangement.spacedBy(TvSpec.POSTER_GAP), verticalArrangement = Arrangement.spacedBy(TvSpec.ROW_GAP)) {
            repeat(14) { i ->
                Box(
                    Modifier.size(TvSpec.POSTER, TvSpec.POSTER * 1.5f).drawBehind { drawRect(colors.line, style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx(), 6.dp.toPx())))) },
                    contentAlignment = Alignment.Center,
                ) { BasicText(if (i < 9) "0${i + 1}" else "${i + 1}", style = Guga.numeral(44.sp, colors.line), maxLines = 1) }
            }
        }
        Row(
            Modifier.align(Alignment.BottomStart).padding(start = TvSpec.LEFT, end = TvSpec.RIGHT).fillMaxWidth().drawBehind {

                val over = 4.dp.toPx()
                drawRect(colors.paper, Offset(-over, 0f), Size(size.width + over * 2, size.height))
                drawLine(colors.line, Offset(0f, 0f), Offset(size.width, 0f), 1.dp.toPx())
            }.padding(top = 20.dp).height(174.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(26.dp),
        ) {
            MascotPoseNamed("摆稿纸", 150.dp)
            BasicText("正在加载…", Modifier.padding(top = 50.dp), style = Guga.song(28.sp, color = colors.dim), maxLines = 1)
        }
    }
}


@Composable
fun TvLibraryScreen(id: String, today: Today) {

    val libs = rememberLoad("tv-library-kind", survivesDelete = true) { com.gugaart.ui.data.loadLibraryViews(it) }
    val list = libs.value
    val lib = list?.firstOrNull { it.id == id }
    when {
        list == null && libs.error == null -> Column(Modifier.fillMaxSize()) { TvPageHeader("片库", today = today) }
        lib?.kind == "boxsets" -> TvCollsScreen(today, id)
        else -> TvWallScreen(lib ?: LibraryEntry(id, "媒体库", null, null), today)
    }
}






@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TvWallScreen(lib: LibraryEntry, today: Today) {
    val g = LocalGraph.current
    val tv = LocalWideNav.current.tv
    val colors = Guga.colors
    val preset = LocalPreset.current
    val chrome = LocalChrome.current
    LaunchedEffect(Unit) { chrome.spot = null }

    val settings = LocalGugaSettings.current
    val saved = settings?.prefs?.value?.wall?.get(lib.id)
    val savedMore = settings?.prefs?.value?.wallMore?.get(lib.id)
    var sort by remember(lib.id) { mutableStateOf(saved?.toSort(WallSort.Added) ?: WallSort.Added) }
    var filter by remember(lib.id) {
        mutableStateOf(
            if (preset.wallGenres.isNotEmpty() || preset.wallDecades.isNotEmpty()) WallFilter(genres = preset.wallGenres, decades = Decade.entries.filter { it.label in preset.wallDecades }.toSet())
            else (saved ?: WallPref()).toFilter(savedMore),
        )
    }
    LaunchedEffect(filter, sort, lib.id) {
        settings?.update { p -> p.withWall(lib.id, filter.toPref(sort), filter.toMore()) }
    }
    var panel by remember { mutableStateOf(preset.state == "filter" || preset.wallPanel != null) }
    var from by remember { mutableStateOf<PressState?>(null) }
    val load = com.gugaart.ui.data.rememberLoadSteps("tv-wall", lib.id, sort, behind = ::wallBehind, freshen = ::wallFreshen, survivesDelete = true) { c, emit -> loadWall(c, lib, sort, onPage = emit) }
    val all = load.value?.first
    val total = load.value?.second
    val uhd = rememberUhd(lib, panel || filter.uhd)

    LaunchedEffect(uhd) { if (uhd != null && uhd.ids == null && filter.uhd) filter = filter.copy(uhd = false) }
    val shown = remember(all, filter, uhd) { all?.filter { filter.accepts(it, uhd?.ids) } }
    val wallKey = remember(load.valueKeys, filter) { listOf(load.valueKeys, filter) }
    val genres = remember(all) { genreOptions(all.orEmpty(), 6) }
    val regions = remember(all) { regionOptions(all.orEmpty(), 6) }
    val loading = preset.state == "loading" || (all == null && load.error == null)

    TvMenuKey {
        if (!panel) from = g.focus.lastFocusedPress
        panel = !panel
        true
    }
    TvBack(panel) { panel = false }

    LaunchedEffect(panel) {
        if (panel) {
            repeat(30) {
                if (g.focus.request("tv-filter/sort-${sort.name}")) return@LaunchedEffect
                delay(16)
            }
        } else if (g.focus.lastFocusedKey?.startsWith("tv-filter/") == true) {
            val back = from
            from = null
            delay(40)
            if (back == null || !runCatching { back.focusRequester.requestFocus() }.getOrDefault(false)) tvRescueFocus(g, tv)
        }
    }

    Column(Modifier.fillMaxSize().testTag("tv-library")) {
        TvPageHeader(
            lib.name,
            today = today,
            trailing = when {
                total == null -> null
                filter.count > 0 -> "筛选结果 ${shown?.size ?: 0} 部 · 共 $total 部"
                else -> "$total 部 · 按${sort.label} · 全部题材"
            },
        )

        if (all != null) {
            TvButton(
                if (filter.count > 0) "筛选 · 排序 · ${filter.count}" else "筛选 · 排序",
                {
                    from = g.focus.lastFocusedPress
                    panel = true
                },
                Modifier.padding(start = TvSpec.LEFT, top = TvBrowseSpec.FILTER_BUTTON_TOP).testTag("tv-wall-filter-button"),
                icon = GuguIcon.SlidersHorizontal,
                key = "tv-wall-filter",
            )
        }
        Box(Modifier.fillMaxSize()) {
            when {
                loading -> if (preset.state == "loading" || load.showSkeleton) TvWallLoading()
                all == null -> TvErrorState("tv-wall-error", "摊手", load.error!!, load::retry)
                all.isEmpty() -> TvStateView("tv-wall-empty", "捧白纸", "媒体库暂无内容", null)
                shown.isNullOrEmpty() -> Column(Modifier.padding(top = 200.dp).padding(end = if (panel) TvBrowseSpec.FILTER_W + 80.dp else 0.dp)) {
                    TvStateView(
                        "tv-wall-none", "摊手",
                        "「${(listOf(sort.label) + filter.genres + filter.regions + listOfNotNull(UHD_LABEL.takeIf { filter.uhd }) + filter.decades.map { it.label } + filter.states.map { it.label }).joinToString(" · ")}」无结果",
                        MascotLines.pick("wall.none", hour = LocalHour.current, seed = today.day),
                        action = if (panel) null else "清除筛选", onAction = { filter = WallFilter() },
                    )

                    TvWallEnd(load, Modifier.padding(start = TvSpec.LEFT + TvBrowseSpec.STATE_TEXT, top = 28.dp), whenDone = false)
                }
                else -> TvPosterWall(shown, if (panel) TvBrowseSpec.COLUMNS_FILTER else TvBrowseSpec.COLUMNS, "w-", load, wall = wallKey, up = { FILTER_KEY })
            }
            if (panel) {
                TvModal()
                FocusZoneScope("tv-filter") {

                    TvScrollColumn(
                        Modifier.align(Alignment.TopEnd).padding(end = TvSpec.RIGHT, top = 26.dp, bottom = TvSpec.BOTTOM).width(TvBrowseSpec.FILTER_W)
                            .tvTrap("tv-filter") { panel }.testTag("tv-filter"),
                    ) {
                        Row(Modifier.height(TvKitSpec.SECTION_H), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                            BasicText("¶", style = Guga.numeral(36.sp, colors.spot), maxLines = 1)
                            BasicText("筛选", style = Guga.song(Guga.type.section, FontWeight.Black, letterSpacing = 0.08.em), maxLines = 1)
                            BasicText("FILTER & SORT", style = Guga.numeral(20.sp, colors.spot, letterSpacing = 0.24.em), maxLines = 1)
                        }
                        @Composable
                        fun group(name: String, chips: @Composable () -> Unit) {
                            BasicText(name, Modifier.padding(top = 16.dp, bottom = 10.dp), style = Guga.song(22.sp, FontWeight.SemiBold, colors.dim, letterSpacing = 0.2.em), maxLines = 1)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { chips() }
                        }
                        if (com.gugaart.ui.data.canShuffleWall(lib.kind, filter.count > 0)) Box(Modifier.padding(top = 16.dp)) {
                            TvChip("随机播放", false, { com.gugaart.ui.data.shuffleWall(g, lib, shown, filter.count > 0) }, key = "shuffle")
                        }
                        group("排序") {
                            for (s in wallSorts(lib.kind)) TvChip(s.label, s == sort, { sort = s }, key = "sort-${s.name}", trailing = if (s == sort) (if (s.descending) "↓" else "↑") else null)
                        }
                        if (genres.isNotEmpty()) group("题材") {
                            TvChip("全部", filter.genres.isEmpty(), { filter = filter.copy(genres = emptySet()) }, key = "genre-all")
                            for (x in genres) TvChip(x, x in filter.genres, { filter = filter.copy(genres = if (x in filter.genres) filter.genres - x else filter.genres + x) }, key = "genre-$x")
                        }
                        if (regions.isNotEmpty()) group("地区") {
                            TvChip("全部", filter.regions.isEmpty(), { filter = filter.copy(regions = emptySet()) }, key = "region-all")
                            for (x in regions) TvChip(x, x in filter.regions, { filter = filter.copy(regions = if (x in filter.regions) filter.regions - x else filter.regions + x) }, key = "region-$x")
                        }
                        if (uhd?.ids != null) group("画质") {
                            TvChip("全部", !filter.uhd, { filter = filter.copy(uhd = false) }, key = "quality-all")
                            TvChip(UHD_LABEL, filter.uhd, { filter = filter.copy(uhd = !filter.uhd) }, key = "quality-4k")
                        }
                        group("年代") {
                            TvChip("全部", filter.decades.isEmpty(), { filter = filter.copy(decades = emptySet()) }, key = "decade-all")
                            for (d in Decade.entries) TvChip(d.label, d in filter.decades, { filter = filter.copy(decades = if (d in filter.decades) filter.decades - d else filter.decades + d) }, key = "decade-${d.name}")
                        }
                        group("状态") {
                            TvChip("全部", filter.states.isEmpty(), { filter = filter.copy(states = emptySet()) }, key = "state-all")
                            for (w in WatchState.entries) TvChip(w.label, w in filter.states, { filter = filter.copy(states = if (w in filter.states) filter.states - w else filter.states + w) }, key = "state-${w.name}")
                        }
                        Box(Modifier.padding(top = 24.dp).fillMaxWidth().drawBehind { drawLine(colors.line, Offset(0f, 0f), Offset(size.width, 0f), 1.dp.toPx()) }.padding(top = 22.dp)) {
                            TvButton("清除筛选", { filter = WallFilter(); sort = WallSort.Added }, icon = GuguIcon.X, key = "clear")
                        }
                    }
                }
            }
        }
    }
}




@Composable
fun TvCollsScreen(today: Today, libraryId: String? = null) {
    val chrome = LocalChrome.current
    LaunchedEffect(Unit) { chrome.spot = null }
    val load = rememberLoad("tv-colls", libraryId) { loadSets(it, libraryId) }
    val sets = load.value
    Column(Modifier.fillMaxSize().testTag("tv-colls")) {
        TvPageHeader("合集", today = today, trailing = sets?.let { s -> "${s.size} 套" + s.mapNotNull { it.count }.takeIf { it.isNotEmpty() }?.let { " · 共 ${it.sum()} 部" }.orEmpty() })
        when {
            sets == null && load.error != null -> TvErrorState("tv-colls-error", "摊手", load.error!!, load::retry)
            sets == null -> if (load.showSkeleton) TvWallLoading()
            sets.isEmpty() -> TvStateView("tv-colls-empty", "捧白纸", "暂无合集", null)
            else -> TvPosterWall(sets, TvBrowseSpec.COLUMNS, "set-", sub = { it.count?.let { n -> "$n 部" } })
        }
    }
}





fun wallPrefetchOrder(firstRow: Int, lastRow: Int, columns: Int, count: Int): List<Int> {
    if (columns <= 0 || count <= 0) return emptyList()
    val rows = listOf(lastRow + 1, firstRow - 1).filter { it >= 0 && it * columns < count }.distinct()
    return rows.flatMap { r -> (r * columns until minOf((r + 1) * columns, count)).toList() }
}
