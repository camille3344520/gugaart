package com.gugaart.ui.screens.wall

import com.gugaart.ui.data.publicOnly
import com.gugaart.ui.data.publicLibraries
import com.gugaart.ui.presswork.unfoldOut
import com.gugaart.ui.presswork.unfoldIn
import com.gugaart.ui.presswork.meltingRail
import androidx.compose.foundation.layout.widthIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.gugaart.ui.chrome.PhoneTabBarSpec
import com.gugaart.ui.components.AlphabetRail
import com.gugaart.ui.components.EmptyLibraryView
import com.gugaart.ui.components.ErrorView
import com.gugaart.ui.components.FilterNoneView
import com.gugaart.ui.components.LoadingView
import com.gugaart.ui.components.Masthead
import com.gugaart.ui.components.PosterCard
import com.gugaart.ui.components.PrimaryButton
import com.gugaart.ui.components.RadioMark
import com.gugaart.ui.components.Rule
import com.gugaart.ui.components.TextLink
import com.gugaart.ui.components.railFirsts
import com.gugaart.ui.data.LibraryEntry
import com.gugaart.ui.data.rememberLibraryPref
import com.gugaart.ui.data.arranged
import com.gugaart.ui.data.Load
import com.gugaart.ui.data.Title
import com.gugaart.ui.data.rememberLoad
import com.gugaart.ui.data.titleOf
import com.gugaart.ui.data.loadLibraries
import com.gugaart.ui.desktop.indexLetter
import com.gugaart.ui.desktop.sortedByLetter
import com.gugaart.ui.data.libraryItemTypes
import com.gugaart.ui.data.WallPref
import com.gugaart.ui.data.WallMore
import com.gugaart.ui.screens.settings.LocalGugaSettings
import com.gugaart.ui.screens.LocalChrome
import com.gugaart.ui.screens.LocalPreset
import com.gugaart.ui.screens.StatusBand
import com.gugaart.ui.screens.open
import com.gugaart.ui.theme.Guga
import com.gugaart.ui.theme.LetterRailSpec
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.core.EmbyClient
import com.gugugaga.core.ItemsRequestOptions
import com.gugugaga.core.LibraryQuery
import com.gugugaga.ds.icons.GuguIcon
import com.gugugaga.ds.icons.Icon
import com.gugugaga.ds.physics.pressGraphics
import com.gugugaga.ds.physics.pressable
import com.gugugaga.ds.physics.rememberPressState
import com.gugaart.ui.data.rememberLoadSteps


enum class WallSort(val label: String, val sortBy: String, val descending: Boolean, val brief: String = label) {
    Added("最近添加", "DateCreated", true, brief = "最近"),
    Name("片名", "SortName", false),
    Year("年份", "ProductionYear", true),
    Rating("评分", "CommunityRating", true),
    Played("最近播放", "DatePlayed", true, brief = "播放"),
    Runtime("片长", "Runtime", true),
    Critic("影评人评分", "CriticRating", true, brief = "影评"),
}


fun wallSorts(kind: String?): List<WallSort> =
    if (kind == "movies" || kind == "homevideos" || kind == "musicvideos") WallSort.entries else WallSort.entries - WallSort.Runtime


fun sortHint(s: WallSort): String = when (s) {
    WallSort.Name -> "A → Z"
    WallSort.Rating, WallSort.Critic -> "从高到低"
    WallSort.Runtime -> "从长到短"
    else -> "从新到旧"
}





enum class WatchState(val label: String) { Unseen("未看"), Seen("已看"), Favorite("收藏") }


fun watchStateOf(t: Title): WatchState = if (t.played) WatchState.Seen else WatchState.Unseen


enum class Decade(val label: String) {
    D2020("2020s"), D2010("2010s"), D2000("2000s"), Earlier("更早");

    companion object {
        fun of(year: Int?): Decade? = when {
            year == null -> null
            year >= 2020 -> D2020
            year >= 2010 -> D2010
            year >= 2000 -> D2000
            else -> Earlier
        }
    }
}


@Immutable
data class WallFilter(
    val genres: Set<String> = emptySet(),
    val decades: Set<Decade> = emptySet(),
    val states: Set<WatchState> = emptySet(),
    val regions: Set<String> = emptySet(),

    val uhd: Boolean = false,
) {

    val count: Int get() = genres.size + decades.size + states.size + regions.size + if (uhd) 1 else 0


    fun accepts(t: Title, uhdIds: Set<String>? = null): Boolean {
        if (regions.isNotEmpty() && t.regions.none { it in regions }) return false
        if (uhd && uhdIds != null && t.id !in uhdIds) return false
        if (genres.isNotEmpty() && t.genres.none { it in genres }) return false
        if (decades.isNotEmpty() && Decade.of(t.year) !in decades) return false
        if (states.isNotEmpty()) {
            val ok = states.any {
                when (it) {
                    WatchState.Unseen, WatchState.Seen -> watchStateOf(t) == it
                    WatchState.Favorite -> t.favorite
                }
            }
            if (!ok) return false
        }
        return true
    }
}


fun WallFilter.toPref(sort: WallSort, minRating: Int? = null): WallPref = WallPref(
    genres = genres,
    decades = decades.map { it.label }.toSet(),
    states = states.map { it.name }.toSet(),
    sort = sort.name,
    minRating = minRating,
)

fun WallFilter.toMore(): WallMore = WallMore(regions, uhd)

fun WallPref.toFilter(more: WallMore? = null): WallFilter = WallFilter(
    regions = more?.regions.orEmpty(),
    uhd = more?.uhd == true,
    genres = genres,
    decades = decades.mapNotNull { l -> Decade.entries.firstOrNull { it.label == l } }.toSet(),

    states = states.mapNotNull { n -> if (n == "Watching") WatchState.Unseen else WatchState.entries.firstOrNull { it.name == n } }.toSet(),
)

fun WallPref.toSort(default: WallSort): WallSort = WallSort.entries.firstOrNull { it.name == sort } ?: default


fun genreOptions(titles: List<Title>, limit: Int = 8): List<String> =
    titles.flatMap { it.genres }.groupingBy { it }.eachCount().entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key }).take(limit).map { it.key }


private val WALL_FIELDS = ItemsRequestOptions(fields = listOf("PrimaryImageAspectRatio", "Genres", "DateCreated", "SortName", "ProductionYear", "CommunityRating", "ProductionLocations"))







suspend fun loadWall(
    client: EmbyClient,
    library: LibraryEntry,
    sort: WallSort,
    limit: Int = 600,





    onPage: ((Pair<List<Title>, Int>) -> Unit)? = null,
): Pair<List<Title>, Int> {
    val types = libraryItemTypes(library.kind)
    val out = ArrayList<Title>()


    val seen = HashSet<String>()
    var got = 0
    var total = 0
    var step = 0
    while (true) {
        val size = if (onPage == null) limit else WALL_STEPS[minOf(step, WALL_STEPS.lastIndex)]
        step++
        val r = client.getItems(
            LibraryQuery(
                parentId = library.id, includeItemTypes = types, recursive = true,
                sortBy = listOf(sort.sortBy), sortOrder = if (sort.descending) "Descending" else "Ascending",
                limit = size, startIndex = got.takeIf { it > 0 },
            ),
            WALL_FIELDS,
        )
        total = maxOf(total, r.totalRecordCount)
        if (r.items.isEmpty()) break
        got += r.items.size
        for (item in client.publicOnly(r.items, library.id)) if (seen.add(item.id)) out += client.titleOf(item)
        val done = r.items.size < size || got >= total

        if (!done) onPage?.invoke(out.toList() to maxOf(total - (got - out.size), out.size))
        if (done) break
    }
    return out to maxOf(total - (got - out.size), out.size)
}


val WALL_STEPS = intArrayOf(120, 300, 600, 1200, 2000)






@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WallScreen(libraryId: String?) {
    val graph = LocalGraph.current
    val chrome = LocalChrome.current
    val colors = Guga.colors
    val dimens = Guga.dimens
    val type = Guga.type
    LaunchedEffect(Unit) { chrome.spot = null }
    val preset = LocalPreset.current
    val settings = LocalGugaSettings.current
    val initialFilter = remember { WallFilter(genres = preset.wallGenres, decades = Decade.entries.filter { it.label in preset.wallDecades }.toSet()) }
    val initialPanel = preset.wallPanel

    val libs = rememberLoadSteps("libraries", behind = { _, was -> was.any { it.titles != null } }, survivesDelete = true) { c, emit -> c.publicLibraries(loadLibraries(c) { emit(c.publicLibraries(it, libraryId)) }, libraryId) }
    var picked by rememberSaveable { mutableStateOf(libraryId ?: preset.wallLibrary) }

    val listed = libs.value?.arranged(rememberLibraryPref(), keep = libraryId)
    val library = listed?.let { list -> list.firstOrNull { it.id == picked } ?: list.firstOrNull() }

    val saved = settings?.prefs?.value?.wall?.get(library?.id)
    val savedMore = settings?.prefs?.value?.wallMore?.get(library?.id)
    var sort by remember(library?.id) { mutableStateOf(saved?.toSort(WallSort.Added) ?: WallSort.Added) }
    var filter by remember(library?.id) {
        mutableStateOf(if (preset.wallGenres.isNotEmpty() || preset.wallDecades.isNotEmpty()) initialFilter else (saved ?: WallPref()).toFilter(savedMore))
    }
    LaunchedEffect(filter, sort, library?.id) {
        val id = library?.id ?: return@LaunchedEffect
        settings?.update { p -> p.withWall(id, filter.toPref(sort), filter.toMore()) }
    }

    var panel by remember { mutableStateOf(initialPanel) }
    val wall = rememberLoadSteps(library?.id, sort, behind = ::wallBehind, freshen = ::wallFreshen, survivesDelete = true) { c, emit -> library?.let { loadWall(c, it, sort, onPage = { p -> emit(p) }) } }
    val all = wall.value?.first

    val total = wall.value?.second ?: library?.titles

    val deletedCount = com.gugaart.ui.data.ItemManage.deleted.size


    val lettered = remember(wall.valueKeys) { mutableStateOf(false) }
    val byLetter = sort == WallSort.Name && wall.valueKeys?.contains(WallSort.Name) == true && (wall.complete || lettered.value)
    androidx.compose.runtime.SideEffect { if (byLetter) lettered.value = true }
    val uhd = rememberUhd(library, panel == "filter" || filter.uhd)

    LaunchedEffect(uhd) { if (uhd != null && uhd.ids == null && filter.uhd) filter = filter.copy(uhd = false) }
    val shown = remember(all, filter, deletedCount, byLetter, uhd) { all?.filter { !com.gugaart.ui.data.ItemManage.isDeleted(it.id) && filter.accepts(it, uhd?.ids) }?.let { if (byLetter) sortedByLetter(it) else it } }
    val list = rememberLazyListState()
    com.gugaart.ui.screens.ScrollsToTop { list.animateScrollToItem(0) }

    KeepWallPlace(shown, listOf(wall.valueKeys, filter), WALL_COLUMNS, { list.firstVisibleItemIndex - 1 }) { list.requestScrollToItem(it + 1, list.firstVisibleItemScrollOffset) }
    val returnPx = with(LocalDensity.current) { PhoneTabBarSpec.RETURN_DP.toPx() }

    LaunchedEffect(list, chrome, returnPx) {
        androidx.compose.runtime.snapshotFlow { list.firstVisibleItemIndex * 2000f + list.firstVisibleItemScrollOffset }.collect { chrome.reportScroll(it, 0f, returnPx) }
    }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize().testTag("wall"), state = list) {
            item("head") {
                Column(Modifier.padding(horizontal = dimens.margin)) {
                    Spacer(Modifier.height(dimens.statusBar + 8.dp))
                    Masthead(volume = "", date = "媒体库", title = "片库", leading = "LIBRARY")


                    val tabs = rememberScrollState()
                    val tabX = remember { mutableStateMapOf<String, Pair<Int, Int>>() }
                    var tabsWidth by remember { mutableStateOf(0) }
                    LaunchedEffect(library?.id, tabX[library?.id], tabsWidth) {
                        val (x, w) = tabX[library?.id] ?: return@LaunchedEffect
                        if (tabsWidth <= 0) return@LaunchedEffect
                        val target = when {
                            x < tabs.value -> x
                            x + w > tabs.value + tabsWidth -> x + w - tabsWidth
                            else -> return@LaunchedEffect
                        }
                        tabs.animateScrollTo(target.coerceIn(0, tabs.maxValue))
                    }

                    if (libs.value?.isEmpty() != true) {

                        Row(Modifier.padding(top = 14.dp).fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                            Row(
                                Modifier
                                    .weight(1f)
                                    .onSizeChanged { tabsWidth = it.width }
                                    .meltingRail(tabs)
                                    .testTag("lib-tabs"),
                                verticalAlignment = Alignment.Bottom,
                                horizontalArrangement = Arrangement.spacedBy(20.dp),
                            ) {
                                for (lib in listed.orEmpty()) {
                                    val on = lib.id == library?.id
                                    val press = rememberPressState()
                                    Row(
                                        Modifier
                                            .onGloballyPositioned { tabX[lib.id] = it.positionInParent().x.toInt() to it.size.width }
                                            .pressGraphics(press)
                                            .pressable(press, label = lib.name) { picked = lib.id; panel = null }
                                            .drawBehind { if (on) drawLine(colors.spot, Offset(0f, size.height - 1.dp.toPx()), Offset(size.width, size.height - 1.dp.toPx()), 2.dp.toPx()) }
                                            .padding(bottom = 12.dp)
                                            .testTag(if (on) "lib-on" else "lib-off"),
                                        verticalAlignment = Alignment.Top,
                                    ) {
                                        BasicText(lib.name, style = Guga.song(if (on) 26.sp else 19.sp, if (on) FontWeight.Black else FontWeight.Normal, if (on) colors.ink else colors.dim), maxLines = 1)

                                        (if (on) total else lib.titles)?.let { BasicText(" $it", Modifier.padding(top = 2.dp), style = Guga.numeral(10.sp, colors.dim), maxLines = 1) }
                                    }
                                }
                            }
                            ToggleMark(GuguIcon.SlidersHorizontal, "筛选", filter.count.takeIf { it > 0 }?.toString(), filter.count > 0 || panel == "filter") { panel = if (panel == "filter") null else "filter" }
                            ToggleMark(GuguIcon.ArrowUpDown, "排序：${sort.label}", null, panel == "sort", word = sort.brief) { panel = if (panel == "sort") null else "sort" }
                            if (library != null && com.gugaart.ui.data.canShuffleWall(library.kind, filter.count > 0)) ToggleMark(GuguIcon.Shuffle, "随机播放", null, false) { com.gugaart.ui.data.shuffleWall(graph, library, shown, filter.count > 0) }
                        }
                        Rule(strong = true)
                    }

                    if (filter.count > 0 && shown != null) {
                        Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            BasicText("筛选结果 ${shown.size} / ${total ?: all?.size ?: 0} 部", style = Guga.note(type.caption, colors.dim), maxLines = 1, modifier = Modifier.weight(1f).testTag("wall-tally"))
                            if (panel != "filter") TextLink("清除", { filter = WallFilter() }, color = colors.dim)
                        }
                    }

                    AnimatedVisibility(panel == "filter", enter = unfoldIn(), exit = unfoldOut()) {
                        Column(Modifier.testTag("wall-filter")) {
                            FilterGroup("题材", genreOptions(all.orEmpty()), { it in filter.genres }) { g -> filter = filter.copy(genres = filter.genres.toggle(g)) }
                            val regions = regionOptions(all.orEmpty())
                            if (regions.isNotEmpty()) FilterGroup("地区", regions, { it in filter.regions }) { r -> filter = filter.copy(regions = filter.regions.toggle(r)) }
                            if (uhd?.ids != null) FilterGroup("画质", listOf(UHD_LABEL), { filter.uhd }) { filter = filter.copy(uhd = !filter.uhd) }
                            FilterGroup("年代", Decade.entries.map { it.label }, { l -> filter.decades.any { it.label == l } }) { l ->
                                filter = filter.copy(decades = filter.decades.toggle(Decade.entries.first { it.label == l }))
                            }
                            FilterGroup("状态", WatchState.entries.map { it.label }, { l -> filter.states.any { it.label == l } }) { l ->
                                filter = filter.copy(states = filter.states.toggle(WatchState.entries.first { it.label == l }))
                            }
                            Row(Modifier.fillMaxWidth().padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                                TextLink("清除筛选", { filter = WallFilter() })
                                Spacer(Modifier.weight(1f))
                                PrimaryButton("查看 ${shown?.size ?: 0} 部", { panel = null }, icon = null)
                            }
                            Rule(strong = true)
                        }
                    }

                    AnimatedVisibility(panel == "sort", enter = unfoldIn(), exit = unfoldOut()) {
                        Column(Modifier.testTag("wall-sort")) {
                            for (s in wallSorts(library?.kind)) {
                                val press = rememberPressState()
                                Row(
                                    Modifier.fillMaxWidth().heightIn(min = 48.dp).pressGraphics(press).pressable(press, label = s.label) { sort = s; panel = null },
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    RadioMark(s == sort)
                                    BasicText(s.label, style = Guga.song(type.row, if (s == sort) FontWeight.Bold else FontWeight.Normal, if (s == sort) colors.ink else colors.dim))
                                    Spacer(Modifier.weight(1f))
                                    BasicText(sortHint(s), style = Guga.note(type.fine * 1.1f, colors.faint))
                                }
                                Rule()
                            }
                        }
                    }
                }
            }

            if (shown != null && wall.error != null) item("offline") { com.gugaart.ui.components.OfflineWord(wall, Modifier.padding(horizontal = Guga.dimens.margin, vertical = 10.dp)) }
            when {
                wall.error != null && shown == null -> item("error") { ErrorView(wall.error!!, wall::retry) }
                libs.value?.isEmpty() == true -> item("nolib") { EmptyLibraryView() }

                libs.error != null && libs.value == null && shown == null -> item("error") { ErrorView(libs.error!!, libs::retry) }
                shown == null -> {
                    if (wall.showSkeleton || libs.showSkeleton) item("loading") { LoadingView(seed = 1) }

                    items(3, key = { "sk$it" }) { WallRow(listOf(null, null, null), first = it == 0) }
                }
                shown.isEmpty() && filter.count > 0 -> {
                    item("none") { FilterNoneView(filter.count, { filter = WallFilter() }) }

                    item("end") { WallEndLine(wall, whenDone = false) }
                }
                shown.isEmpty() -> item("empty") { EmptyLibraryView() }
                else -> {
                    val rows = shown.chunked(WALL_COLUMNS)
                    items(rows.size, key = { rows[it].first().id }) { i -> WallRow(rows[i], first = i == 0) { graph.open(it.id) } }
                    item("end") { WallEndLine(wall) }
                }
            }
            item("safe") { Spacer(Modifier.height(150.dp + Guga.dimens.tabLift)) }
        }
        LetterRail(shown.takeIf { byLetter }.orEmpty(), panel == null, list, Modifier.align(Alignment.TopEnd))

        val bandSolid = remember(list) { androidx.compose.runtime.derivedStateOf { list.firstVisibleItemIndex > 0 || list.firstVisibleItemScrollOffset > 4 } }
        StatusBand(solid = bandSolid.value, modifier = Modifier.background(colors.paper.copy(alpha = 0f)))
    }
}


@Composable
private fun LetterRail(shown: List<Title>, visible: Boolean, list: androidx.compose.foundation.lazy.LazyListState, modifier: Modifier) {
    val dimens = Guga.dimens
    val firsts = remember(shown) { railFirsts(shown.map { indexLetter(it.name) }) }
    val land = with(LocalDensity.current) { (dimens.statusBar + LetterRailSpec.LAND_GAP - WALL_ROW_GAP).roundToPx() }
    AnimatedVisibility(
        visible && firsts.count { it >= 0 } > 1,
        modifier.fillMaxHeight().padding(top = dimens.statusBar + LetterRailSpec.TOP, bottom = LetterRailSpec.BOTTOM + dimens.tabLift).width(dimens.margin),
        enter = androidx.compose.animation.fadeIn(), exit = androidx.compose.animation.fadeOut(),
    ) {
        val on by remember(firsts, list) {
            androidx.compose.runtime.derivedStateOf {

                val top = (list.firstVisibleItemIndex - 1).coerceAtLeast(0) * WALL_COLUMNS + WALL_COLUMNS - 1
                firsts.indices.lastOrNull { firsts[it] in 0..top } ?: 0
            }
        }
        AlphabetRail(firsts, { on }, { shown.getOrNull(it)?.name.orEmpty() }, { list.requestScrollToItem(it / WALL_COLUMNS + 1, -land) }, Modifier.fillMaxSize())
    }
}





@Composable
private fun WallEndLine(wall: Load<*>, whenDone: Boolean = true) {
    val end = wallEndOf(wall)
    if (end == WallEnd.Done && !whenDone) return
    val colors = Guga.colors
    val note = Guga.note(Guga.type.caption, if (end == WallEnd.Done) colors.faint else colors.dim)

    Row(Modifier.fillMaxWidth().padding(top = 16.dp).height(WALL_END_H).testTag("wall-end"), horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
        when (end) {
            WallEnd.Done -> BasicText("— 没有更多 —", style = note, maxLines = 1)
            WallEnd.More -> BasicText("正在加载更多…", style = note, maxLines = 1)
            WallEnd.Cut -> {
                BasicText("加载未完成", style = note, maxLines = 1)
                BasicText("·", style = note, maxLines = 1)
                TextLink("重试", wall::retry)
            }
        }
    }
}


private val WALL_END_H = 48.dp

private fun <T> Set<T>.toggle(v: T): Set<T> = if (v in this) this - v else this + v


const val WALL_COLUMNS = 3
val WALL_GAP = 17.dp
private val WALL_ROW_GAP = 28.dp
private val WALL_FIRST_GAP = 18.dp


fun wallColumnWidth(available: Dp, columns: Int = WALL_COLUMNS, gap: Dp = WALL_GAP): Dp = ((available - gap * (columns - 1)) / columns).coerceAtLeast(0.dp)





@Composable
private fun WallRow(titles: List<Title?>, first: Boolean = false, onOpen: (Title) -> Unit = {}) {
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = Guga.dimens.margin).padding(top = if (first) WALL_FIRST_GAP else WALL_ROW_GAP)) {
        val w = wallColumnWidth(maxWidth)
        Row(horizontalArrangement = Arrangement.spacedBy(WALL_GAP)) {
            for (t in titles) PosterCard(t, w, { t?.let(onOpen) }, Modifier.testTag("wall-cell"), evenTitle = true)
        }
    }
}


@Composable
private fun ToggleMark(icon: GuguIcon, label: String, note: String?, active: Boolean, word: String? = null, onClick: () -> Unit) {
    val colors = Guga.colors
    val press = rememberPressState()
    val ink = if (active) colors.spot else colors.ink
    Row(
        Modifier.pressGraphics(press).widthIn(min = 44.dp).height(48.dp).pressable(press, label = label, onClick = onClick)
            .drawBehind { if (active) drawLine(ink, Offset(12.dp.toPx(), size.height - 1.dp.toPx()), Offset(size.width - 4.dp.toPx(), size.height - 1.dp.toPx()), 2.dp.toPx()) }
            .padding(start = 12.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.End),
    ) {
        Icon(icon, ink, 17.dp)
        if (note != null) BasicText(note, style = Guga.numeral(13.sp, ink), maxLines = 1)
        if (word != null) BasicText(word, Modifier.testTag("wall-sort-word"), style = Guga.song(Guga.type.caption, color = if (active) ink else colors.dim), maxLines = 1)
    }
}


@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FilterGroup(name: String, options: List<String>, selected: (String) -> Boolean, onToggle: (String) -> Unit) {
    if (options.isEmpty()) return
    val colors = Guga.colors
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.Top) {
        BasicText(name, Modifier.width(54.dp).padding(top = 9.dp), style = Guga.song(12.sp, color = colors.spot, letterSpacing = 0.3.em), maxLines = 1)
        FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            for (o in options) {
                val on = selected(o)
                val press = rememberPressState()
                Row(Modifier.pressGraphics(press).heightIn(min = 36.dp).pressable(press, label = o) { onToggle(o) }.testTag(if (on) "filter-on" else "filter-off"), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    RadioMark(on, size = 7.dp)
                    BasicText(o, style = Guga.song(15.sp, if (on) FontWeight.Bold else FontWeight.Normal, if (on) colors.ink else colors.dim), maxLines = 1)
                }
            }
        }
    }
    Rule()
}
