package com.gugaart.ui.desktop

import com.gugaart.ui.data.publicOnly
import com.gugaart.ui.data.publicLibraries
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalDensity
import com.gugaart.ui.desktop.detail.DetailSpec
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.gugaart.ui.Today
import com.gugaart.ui.components.CoverImage
import com.gugaart.ui.components.EmptyLibraryView
import com.gugaart.ui.components.ErrorView
import com.gugaart.ui.components.FilterNoneView
import com.gugaart.ui.components.FullBleed
import com.gugaart.ui.components.HatchPlate
import com.gugaart.ui.components.LoadingView
import com.gugaart.ui.components.ProofTick
import com.gugaart.ui.components.SearchIdleView
import com.gugaart.ui.components.SearchNoneView
import com.gugaart.ui.components.TitleLogo
import com.gugaart.ui.components.highlighted
import com.gugaart.ui.components.spot
import com.gugaart.ui.components.typingTarget
import com.gugaart.ui.data.Framing
import com.gugaart.ui.data.ItemManage
import com.gugaart.ui.data.Kind
import com.gugaart.ui.data.LibraryEntry
import com.gugaart.ui.data.rememberLibraryPref
import com.gugaart.ui.data.arrangedLibraries
import com.gugaart.ui.data.Load
import com.gugaart.ui.data.Person
import com.gugaart.ui.data.Pinyin
import com.gugaart.ui.data.Rules
import com.gugaart.ui.data.Title
import com.gugaart.ui.data.rememberLoad
import com.gugaart.ui.data.titleOf
import com.gugaart.ui.screens.LocalChrome
import com.gugaart.ui.screens.LocalPreset
import com.gugaart.ui.screens.discover.CHART_SIZE
import com.gugaart.ui.screens.discover.TOP_POOL
import com.gugaart.ui.screens.discover.chartLine
import com.gugaart.ui.screens.discover.loadDiscover
import com.gugaart.ui.screens.discover.loadLucky
import com.gugaart.ui.screens.open
import com.gugaart.ui.screens.play
import com.gugaart.ui.screens.search.AsyncSearchState
import com.gugaart.ui.screens.search.REMOTE_DEBOUNCE_MS
import com.gugaart.ui.screens.search.TitleHit
import com.gugaart.ui.screens.search.loadLibraryIndex
import com.gugaart.ui.screens.search.rememberAsyncSearch
import com.gugaart.ui.screens.search.rememberRecentCounts
import com.gugaart.ui.screens.search.remoteResultsReady
import com.gugaart.ui.screens.search.searchRemote
import com.gugaart.ui.screens.sets.loadSets
import com.gugaart.ui.screens.settings.LocalGugaSettings
import com.gugaart.ui.screens.togglePlayed
import com.gugaart.ui.screens.wall.Decade
import com.gugaart.ui.screens.wall.KeepWallPlace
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
import com.gugaart.ui.theme.Guga
import com.gugaart.ui.wide.LocalWideNav
import com.gugugaga.app.data.rememberImage
import com.gugugaga.app.nav.Route
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.core.EmbyClient
import com.gugugaga.core.ItemsRequestOptions
import com.gugugaga.ds.icons.GuguIcon
import com.gugugaga.ds.icons.Icon
import com.gugugaga.ds.physics.pressGraphics
import com.gugugaga.ds.physics.pressable
import com.gugugaga.ds.physics.rememberPressState
import com.gugugaga.ds.physics.LocalMotionPrefs
import com.gugugaga.ds.theme.LocalWindowDp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.gugaart.ui.presswork.IssueCover
import com.gugaart.ui.wide.CoverSlot
import com.gugaart.ui.wide.LocalOnTop
import com.gugaart.ui.wide.WhileOnTop


object DeskBrowseSpec {

    const val HEAD_TITLE = 5.6f


    const val TOOL = 3.6f


    const val BAR_TOP = DesktopSpec.MASTHEAD_TOP + DesktopSpec.MASTHEAD + DesktopSpec.NAV_GAP * 2 + DesktopSpec.NAV
    const val BAR_PAPER = DesktopSpec.MASTHEAD_TOP + DesktopSpec.MASTHEAD
    const val BAR = 5.2f
    const val BAR_GAP = 2.4f


    const val SORT_END = 14.4f


    const val COLL_MIN = 20f


    const val LIB_MOSAIC_W = 35f
    const val LIB_MOSAIC_H = 19.6f
    const val LIB_POSTER = 9f


    const val LIST_ROW = 5.1f


    const val SEARCH_LEFT = 5f
    const val SEARCH_RIGHT = 7f


    const val SEARCH_EPISODES = 6


    const val DISCOVER_BLEED = 0.76f


    val RATINGS = listOf(9, 8, 7)
}







@Composable
fun DeskPageHead(title: String, english: String = "", modifier: Modifier = Modifier, count: String? = null, unit: String? = null, note: String? = null, trailing: @Composable RowScope.() -> Unit = {}) {
    val colors = Guga.colors
    Column(modifier.fillMaxWidth().padding(horizontal = Guga.dimens.margin).testTag("desk-page-head")) {
        Row(Modifier.fillMaxWidth()) {
            BasicText(title, Modifier.alignByBaseline(), style = Guga.song(rsp(DeskBrowseSpec.HEAD_TITLE), FontWeight.Black, letterSpacing = 0.1.em), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (english.isNotEmpty()) BasicText(english, Modifier.alignByBaseline().padding(start = Guga.rem(2.4f)), style = Guga.numeral(rsp(1.1f), colors.spot, letterSpacing = 0.24.em), maxLines = 1)
            if (count != null) BasicText(count, Modifier.alignByBaseline().padding(start = Guga.rem(2.4f)), style = Guga.numeral(rsp(3f)), maxLines = 1)
            if (unit != null) BasicText(unit, Modifier.alignByBaseline().padding(start = Guga.rem(if (count != null) 0.6f else 1.4f)), style = Guga.song(rsp(1.2f), color = colors.dim), maxLines = 1)
            if (note != null) BasicText(note, Modifier.alignByBaseline().padding(start = Guga.rem(1.4f)), style = Guga.song(rsp(1.3f), color = colors.dim), maxLines = 1)
            Spacer(Modifier.weight(1f))
            Row(Modifier.align(Alignment.Bottom).padding(bottom = Guga.rem(0.6f)), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Guga.rem(1.2f)), content = trailing)
        }
        Box(Modifier.padding(top = Guga.rem(1.2f)).fillMaxWidth().height(1.dp).background(colors.ink))
    }
}


@Composable
private fun TabWord(text: String, on: Boolean, onClick: () -> Unit) {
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
            .testTag(if (on) "desk-tab-on" else "desk-tab-off"),
        style = Guga.song(rsp(1.4f), FontWeight.SemiBold, if (on || hover.over) colors.ink else colors.dim),
        maxLines = 1,
    )
}




@Immutable
data class LibShelf(val library: LibraryEntry, val titles: List<Title>) : com.gugaart.ui.data.HoldsTitles {
    override fun without(hidden: (Title) -> Boolean): LibShelf = copy(titles = titles.filterNot(hidden))
}

private val SHELF_FIELDS = ItemsRequestOptions(fields = listOf("PrimaryImageAspectRatio", "Genres", "CommunityRating"))





suspend fun loadLibShelves(client: EmbyClient, emit: ((List<LibShelf>) -> Unit)? = null): List<LibShelf> = kotlinx.coroutines.coroutineScope {
    val views = client.publicLibraries(com.gugaart.ui.data.loadLibraryViews(client))
    emit?.invoke(views.map { LibShelf(it, emptyList()) })
    val counts = async { views.map { lib -> async { com.gugaart.ui.data.libraryCount(client, lib) } }.awaitAll() }
    val shelves = views.map { lib ->
        async {
            try {
                if (lib.kind == "boxsets") loadSets(client, null).take(16) else client.publicOnly(client.getLatest(parentId = lib.id, limit = 16, o = SHELF_FIELDS), lib.id).map { client.titleOf(it) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                emptyList()
            }
        }
    }.awaitAll()
    emit?.invoke(views.zip(shelves) { lib, t -> LibShelf(lib, t) })
    val n = counts.await()
    views.mapIndexed { i, lib -> LibShelf(lib.copy(titles = n[i]), shelves[i]) }
}


fun libPosterCount(widthDp: Float, remDp: Float): Int = ((widthDp + remDp) / ((DeskBrowseSpec.LIB_POSTER + 1f) * remDp)).toInt().coerceIn(3, 10)


@Composable
fun DesktopLibsScreen(today: Today) {
    val graph = LocalGraph.current
    val nav = LocalWideNav.current
    val chrome = LocalChrome.current
    val colors = Guga.colors
    val dimens = Guga.dimens
    val win = LocalWindowDp.current
    LaunchedEffect(Unit) { chrome.spot = null }

    val load = com.gugaart.ui.data.rememberLoadSteps("lib-shelves", behind = { _, was -> was.any { it.library.titles != null } }) { c, emit -> loadLibShelves(c, emit) }
    val libraryPref = rememberLibraryPref()
    val shelves = load.value?.let { list -> arrangedLibraries(list, libraryPref) { it.library.id } }
    DesktopPage(Modifier.testTag("desktop-libs")) {
        val total = shelves?.sumOf { it.library.titles ?: 0 } ?: 0
        DeskPageHead("片库") {
            if (shelves != null) BasicText("${shelves.size} 个媒体库" + if (total > 0) " · $total 部" else "", style = Guga.song(rsp(1.3f), color = colors.dim), maxLines = 1)
        }
        when {
            shelves == null && load.error != null -> ErrorView(load.error!!, load::retry)
            shelves == null -> if (load.showSkeleton) LoadingView(seed = today.day)
            shelves.isEmpty() -> EmptyLibraryView()
            else -> Column(Modifier.padding(horizontal = dimens.margin)) {
                val rem = dimens.rem.value
                val contentW = win.width.value - dimens.margin.value * 2
                val leftW = (7f + DeskBrowseSpec.LIB_MOSAIC_W + 2.4f + 30f) * rem
                val n = libPosterCount(contentW - leftW, rem)
                for ((i, shelf) in shelves.withIndex()) {
                    val lib = shelf.library
                    val press = rememberPressState()
                    val hover = rememberHover()
                    val mosaic = if (shelf.titles.size >= n + 4) shelf.titles.subList(n, n + 4) else shelf.titles.take(4)
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .hover(hover)
                            .drawBehind { drawLine(colors.line, Offset(0f, size.height - 0.5.dp.toPx()), Offset(size.width, size.height - 0.5.dp.toPx()), 1.dp.toPx()) }
                            .deskFocusRing(press)
                            .pressable(press, label = lib.name) { graph.nav.navigate(Route.Library(lib.id)) }
                            .padding(vertical = Guga.rem(2.4f))
                            .testTag("desktop-lib-row"),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        BasicText(Rules.episodeNo(i + 1), Modifier.width(Guga.rem(7f)), style = Guga.numeral(rsp(2.6f), colors.faint), maxLines = 1)

                        Row(Modifier.size(Guga.rem(DeskBrowseSpec.LIB_MOSAIC_W), Guga.rem(DeskBrowseSpec.LIB_MOSAIC_H)).border(1.dp, colors.line).padding(Guga.rem(0.4f)), horizontalArrangement = Arrangement.spacedBy(Guga.rem(0.4f))) {
                            for (t in mosaic) CoverImage(t.art.poster, Modifier.weight(1f).fillMaxHeight(), Framing(0.5f, 0.3f)) { HatchPlate(Rules.monogram(t.name, person = false), Modifier.fillMaxSize()) }
                            repeat(4 - mosaic.size) { HatchPlate("", Modifier.weight(1f).fillMaxHeight()) }
                        }
                        Column(Modifier.padding(start = Guga.rem(2.4f)).weight(1f)) {
                            BasicText(lib.name, style = Guga.song(rsp(3.6f), FontWeight.Black, if (hover.over) colors.spot else colors.ink, letterSpacing = 0.1.em), maxLines = 1, overflow = TextOverflow.Ellipsis)

                            lib.titles?.let {
                                Row(Modifier.padding(top = Guga.rem(1.4f)), verticalAlignment = Alignment.Bottom) {
                                    BasicText(it.toString(), style = Guga.numeral(rsp(2.2f)), maxLines = 1)
                                    BasicText(if (lib.kind == "boxsets") "套" else "部", Modifier.padding(start = Guga.rem(0.6f), bottom = Guga.rem(0.3f)), style = Guga.song(rsp(1.2f), color = colors.dim), maxLines = 1)
                                }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(Guga.rem(1f))) {
                            for (t in shelf.titles.take(n)) {
                                Box(Modifier.width(Guga.rem(DeskBrowseSpec.LIB_POSTER)).aspectRatio(2f / 3f).border(1.dp, colors.ink.copy(alpha = 0.2f))) {
                                    CoverImage(t.art.poster, Modifier.fillMaxSize(), Framing(0.5f, 0.5f)) { HatchPlate(Rules.monogram(t.name, person = false), Modifier.fillMaxSize(), textSize = rsp(1.5f)) }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}




fun indexLetter(name: String): Char {
    val ch = name.firstOrNull { !it.isWhitespace() } ?: return '#'
    val c = Pinyin.initialOf(ch)?.uppercaseChar() ?: return '#'
    return if (c in 'A'..'Z') c else '#'
}


fun sortedByLetter(titles: List<Title>): List<Title> {

    class Key(val title: Title) {
        val letter = indexLetter(title.name).let { c -> if (c == '#') ' ' else c }
        val initials = Pinyin.initials(title.name).lowercase()
    }
    return titles.map(::Key).sortedWith(compareBy<Key> { it.letter }.thenBy { it.initials }.thenBy { it.title.name }).map { it.title }
}


fun wallMeta(t: Title): String = listOfNotNull(t.year?.toString(), t.rating?.let { "$it 分" }).joinToString(" · ")

private val LETTERS: List<Char> = listOf('#') + ('A'..'Z').toList()


@Composable
fun DesktopLibraryScreen(id: String, today: Today) {

    val libs = rememberLoad("library-kind", survivesDelete = true) { com.gugaart.ui.data.loadLibraryViews(it) }
    val list = libs.value
    val lib = list?.firstOrNull { it.id == id }
    when {
        list == null && libs.error != null -> DesktopErrorPage(libs.error!!, libs::retry)

        list == null -> Box(Modifier.fillMaxSize())
        lib?.kind == "boxsets" -> DesktopCollsScreen(today, id)
        else -> DesktopWall(lib ?: LibraryEntry(id, "媒体库", null, null), today)
    }
}






@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DesktopWall(lib: LibraryEntry, today: Today) {
    val graph = LocalGraph.current
    val chrome = LocalChrome.current
    val nav = LocalWideNav.current
    val colors = Guga.colors
    val dimens = Guga.dimens
    val win = LocalWindowDp.current
    val preset = LocalPreset.current
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { chrome.spot = null }

    val settings = LocalGugaSettings.current
    val saved = settings?.prefs?.value?.wall?.get(lib.id)
    val savedMore = settings?.prefs?.value?.wallMore?.get(lib.id)
    var sort by remember(lib.id) { mutableStateOf(if (preset.state == "az") WallSort.Name else saved?.toSort(WallSort.Added) ?: WallSort.Added) }
    var filter by remember(lib.id) {
        mutableStateOf(
            if (preset.wallGenres.isNotEmpty() || preset.wallDecades.isNotEmpty()) WallFilter(genres = preset.wallGenres, decades = Decade.entries.filter { it.label in preset.wallDecades }.toSet())
            else (saved ?: WallPref()).toFilter(savedMore),
        )
    }
    var minRating by remember(lib.id) { mutableStateOf(saved?.minRating) }
    LaunchedEffect(filter, sort, minRating, lib.id) {
        settings?.update { p -> p.withWall(lib.id, filter.toPref(sort, minRating), filter.toMore()) }
    }
    var panel by remember { mutableStateOf(preset.state == "filter") }
    var sortOpen by remember { mutableStateOf(preset.state == "sort") }
    var listView by rememberSaveable { mutableStateOf(preset.state == "list") }
    val wall = com.gugaart.ui.data.rememberLoadSteps(lib.id, sort, behind = ::wallBehind, freshen = ::wallFreshen, survivesDelete = true) { c, emit -> loadWall(c, lib, sort, onPage = emit) }
    val all = wall.value?.first.takeIf { preset.state != "loading" }
    val total = lib.titles ?: wall.value?.second
    val conditions = filter.count + if (minRating != null) 1 else 0

    val deletedCount = ItemManage.deleted.size
    val uhd = rememberUhd(lib, panel || filter.uhd)

    LaunchedEffect(uhd) { if (uhd != null && uhd.ids == null && filter.uhd) filter = filter.copy(uhd = false) }
    val shown = remember(all, filter, minRating, sort, deletedCount, uhd) {
        all?.filter { t -> !ItemManage.isDeleted(t.id) && filter.accepts(t, uhd?.ids) && (minRating == null || (t.rating?.toFloatOrNull() ?: 0f) >= minRating!!) }?.let { if (sort == WallSort.Name) sortedByLetter(it) else it }
    }
    val list = rememberLazyListState()
    ReportLazyScroll(list)

    LaunchedEffect(list.isScrollInProgress) { if (list.isScrollInProgress) sortOpen = false }

    val rem = dimens.rem.value
    val contentW = win.width.value - dimens.margin.value * 2
    val cols = DeskSpec.wallColumns(contentW, dimens.gutter.value, rem)

    val cardW = columnWidth(contentW.dp, cols, dimens.gutter)
    val az = sort == WallSort.Name && !listView
    val rows = remember(shown, cols) { shown?.chunked(cols).orEmpty() }

    val headItems = 3

    val perRow = if (listView) 1 else cols
    val before = if (listView) headItems + 1 else headItems

    val density = LocalDensity.current
    val barBottom = with(density) { Guga.rem(DeskBrowseSpec.BAR_TOP + DeskBrowseSpec.BAR).toPx() }
    val barGap = with(density) { Guga.rem(DeskBrowseSpec.BAR_GAP).toPx() }
    val past by remember(list, barBottom) {
        derivedStateOf { list.firstVisibleItemIndex > 1 || list.layoutInfo.visibleItemsInfo.firstOrNull { it.index == 1 }.let { it != null && list.firstVisibleItemIndex > 0 && it.offset + it.size <= barBottom } }
    }

    var barPanel by remember { mutableStateOf(false) }
    val barOn = past || barPanel
    var panelPx by remember { mutableIntStateOf(0) }

    val asked = remember { WallAsked() }
    SideEffect {
        if (shown == null) return@SideEffect
        val ask = listOf(wall.valueKeys, filter, minRating, listView)
        val was = asked.value
        asked.value = ask
        if (was != null && was != ask && barOn) list.requestScrollToItem(headItems, -(barBottom + barGap).toInt())
    }

    LaunchedEffect(list) { snapshotFlow { list.isScrollInProgress && !past }.collect { if (it) barPanel = false } }
    KeepWallPlace(shown, listOf(wall.valueKeys, filter, minRating, perRow), perRow, { list.firstVisibleItemIndex - before }) { list.requestScrollToItem(it + before, list.firstVisibleItemScrollOffset) }

    fun toggleFilter() {

        if (past || barPanel) barPanel = !barPanel else panel = !panel
    }

    WhileOnTop {
        DesktopKeys.onFilter = {
            toggleFilter()
            true
        }
        DesktopKeys.onEscape = {
            when {
                sortOpen -> {
                    sortOpen = false
                    true
                }
                barPanel -> {
                    barPanel = false
                    true
                }
                panel -> {
                    panel = false
                    true
                }
                else -> false
            }
        }
        onDispose {
            DesktopKeys.onFilter = null
            DesktopKeys.onEscape = null
        }
    }

    val tags: @Composable () -> Unit = {
        for (g in filter.genres) DeskChip(g, { filter = filter.copy(genres = filter.genres - g) }, solid = true, trailingIcon = GuguIcon.X, tag = "wall-tag")
        for (d in filter.decades) DeskChip(d.label, { filter = filter.copy(decades = filter.decades - d) }, solid = true, trailingIcon = GuguIcon.X, tag = "wall-tag")
        for (r in filter.regions) DeskChip(r, { filter = filter.copy(regions = filter.regions - r) }, solid = true, trailingIcon = GuguIcon.X, tag = "wall-tag")
        if (filter.uhd) DeskChip(UHD_LABEL, { filter = filter.copy(uhd = false) }, solid = true, trailingIcon = GuguIcon.X, tag = "wall-tag")
        minRating?.let { DeskChip("$it 分以上", { minRating = null }, solid = true, trailingIcon = GuguIcon.X, tag = "wall-tag") }
    }
    val tools: @Composable (Boolean) -> Unit = { open ->
        DeskChip("筛选", ::toggleFilter, strong = open || conditions > 0, icon = GuguIcon.SlidersHorizontal, note = conditions.takeIf { it > 0 }?.toString(), height = DeskBrowseSpec.TOOL, tag = "wall-filter-key")
        DeskChip(sort.label, { sortOpen = !sortOpen }, strong = sortOpen, icon = GuguIcon.ArrowUpDown, note = sortNote(sort), trailingIcon = GuguIcon.ChevronDown, height = DeskBrowseSpec.TOOL, tag = "wall-sort-key")
        ViewToggle(listView) { listView = it }
        if (com.gugaart.ui.data.canShuffleWall(lib.kind, conditions > 0)) DeskChip("随机播放", { com.gugaart.ui.data.shuffleWall(graph, lib, shown, conditions > 0) }, icon = GuguIcon.Shuffle, height = DeskBrowseSpec.TOOL, tag = "wall-shuffle")
    }
    val filters: @Composable (Modifier, () -> Unit) -> Unit = { m, close ->
        WallFilterSheet(all.orEmpty(), uhd?.ids != null, shown?.size ?: 0, filter, { filter = it }, minRating, { minRating = it }, close, m)
    }

    Box(Modifier.fillMaxSize().testTag("desktop-wall")) {
        LazyColumn(Modifier.fillMaxSize().graphicsLayer { translationY = panelPx.toFloat() }, state = list) {
            item("head") {
                Column {
                    Spacer(Modifier.height(Guga.rem(DesktopSpec.CONTENT_TOP)))
                    DeskPageHead(
                        lib.name,
                        count = total?.toString(),
                        unit = if (total != null) "部" else null,

                        note = all?.size?.takeIf { !wall.complete && total != null && it < total }?.let { if (wall.cutShort) "仅加载 $it 部" else "已加载 $it 部" },
                    ) {
                        Kbd(DesktopCommand.Filter.hint(LocalDesktopHost.current.modifier) ?: "Ctrl F")
                        tools(panel)
                    }
                }
            }
            item("tabs") {
                Row(Modifier.fillMaxWidth().padding(horizontal = dimens.margin).padding(top = Guga.rem(2.4f), bottom = Guga.rem(1.8f)), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Guga.rem(2.2f))) {
                    TabWord("全部", filter.states.isEmpty()) { filter = filter.copy(states = emptySet()) }
                    for (s in WatchState.entries) TabWord(s.label, filter.states == setOf(s)) { filter = filter.copy(states = setOf(s)) }
                    Spacer(Modifier.weight(1f))

                    Row(horizontalArrangement = Arrangement.spacedBy(Guga.rem(1.2f)), verticalAlignment = Alignment.CenterVertically) {
                        tags()

                        if (shown != null && (conditions > 0 || filter.states.isNotEmpty() || shown.size != total)) BasicText("${shown.size} 部", Modifier.testTag("wall-tally"), style = Guga.note(rsp(1.4f), colors.dim), maxLines = 1)
                    }
                }
            }
            item("filter") {

                AnimatedVisibility(panel, enter = expandVertically(), exit = shrinkVertically()) {
                    filters(Modifier.padding(horizontal = dimens.margin).padding(bottom = Guga.rem(2.4f))) { panel = false }
                }
            }
            when {
                wall.error != null && shown == null -> item("error") { ErrorView(wall.error!!, wall::retry) }
                shown == null -> {

                    if (wall.showSkeleton || preset.state == "loading") item("loading") { LoadingView(seed = today.day) }
                    items(2, key = { "sk$it" }) {
                        Row(Modifier.padding(horizontal = dimens.margin).padding(bottom = Guga.rem(DeskSpec.GRID_ROW_GAP)), horizontalArrangement = Arrangement.spacedBy(dimens.gutter)) {
                            repeat(cols) { Box(Modifier.weight(1f)) { DeskPosterCard(null, cardW) } }
                        }
                    }
                }
                shown.isEmpty() && conditions > 0 -> {
                    item("none") {
                        FilterNoneView(conditions, {
                            filter = WallFilter()
                            minRating = null
                        })
                    }

                    item("end") { WallEndLine(wall, whenDone = false) }
                }
                shown.isEmpty() -> item("empty") { EmptyLibraryView() }
                listView -> {
                    item("list-head") { ListHead() }
                    items(shown.size, key = { shown[it].id }) { i -> ListRow(i + 1, shown[i]) }
                    item("end") { WallEndLine(wall) }
                }
                else -> {
                    items(rows.size, key = { rows[it].first().id }) { r ->
                        Row(Modifier.padding(horizontal = dimens.margin).padding(bottom = Guga.rem(DeskSpec.GRID_ROW_GAP)), horizontalArrangement = Arrangement.spacedBy(dimens.gutter)) {
                            for (t in rows[r]) Box(Modifier.weight(1f)) {
                                DeskPosterCard(t, cardW, number = if (az) indexLetter(t.name).toString() else null, meta = wallMeta(t), wrap = !az) { graph.open(it.id) }
                            }
                            repeat(cols - rows[r].size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                    item("end") { WallEndLine(wall) }
                }
            }

            item("safe") { Spacer(if (barPanel) Modifier.fillParentMaxHeight() else Modifier.height(Guga.rem(8f))) }
        }
        WallBar(
            barOn, barPanel, lib.name, shown?.size, onPanelHeight = { panelPx = it },
            onTop = {
                barPanel = false
                scope.launch { list.scrollToTop(cols) }
            },
            tags = tags, tools = { tools(barPanel) }, panel = { filters(Modifier.padding(horizontal = dimens.margin)) { barPanel = false } },
        )

        if (sortOpen) {
            Column(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = Guga.rem(if (barOn) DeskBrowseSpec.BAR_TOP + DeskBrowseSpec.BAR else DesktopSpec.CONTENT_TOP + DeskBrowseSpec.HEAD_TITLE + 0.2f), end = dimens.margin + Guga.rem(if (barOn) DeskBrowseSpec.SORT_END else 7.4f))
                    .width(Guga.rem(22f))
                    .background(slipColor())
                    .border(1.dp, colors.ink.copy(alpha = 0.7f))
                    .padding(vertical = Guga.rem(0.6f))
                    .testTag("wall-sort"),
            ) {
                for (s in wallSorts(lib.kind)) SortRow(s, s == sort) {
                    sort = s
                    sortOpen = false
                }
            }
        }

        if (az && shown != null && shown.isNotEmpty()) {
            val present = remember(shown) { shown.map { indexLetter(it.name) }.toSet() }
            val firstRow = (list.firstVisibleItemIndex - headItems).coerceIn(0, (rows.size - 1).coerceAtLeast(0))
            val current = rows.getOrNull(firstRow)?.firstOrNull()?.let { indexLetter(it.name) }
            Column(Modifier.align(Alignment.CenterEnd).padding(top = Guga.rem(DesktopSpec.CONTENT_TOP)).width(dimens.margin).testTag("wall-az"), horizontalAlignment = Alignment.CenterHorizontally) {
                for (c in LETTERS) {
                    val has = c in present
                    val on = c == current
                    val press = rememberPressState()
                    BasicText(
                        c.toString(),
                        Modifier.then(
                            if (has) Modifier.pressable(press, label = "跳转到 $c", focusable = false) {
                                val row = rows.indexOfFirst { r -> r.any { indexLetter(it.name) == c } }
                                if (row >= 0) scope.launch { list.animateScrollToItem(row + headItems) }
                            } else Modifier,
                        ).padding(vertical = Guga.rem(0.5f)),
                        style = if (on) Guga.numeral(rsp(1.6f), colors.spot) else Guga.numeral(rsp(1.05f), if (has) colors.dim else colors.dim.copy(alpha = 0.18f)),
                        maxLines = 1,
                    )
                }
            }
        }
    }
}


private class WallAsked(var value: Any? = null)


private suspend fun LazyListState.scrollToTop(columns: Int) {
    val near = 3 + 12 / columns.coerceAtLeast(1)
    if (firstVisibleItemIndex > near) scrollToItem(near)
    animateScrollToItem(0)
}





@Composable
private fun WallBar(on: Boolean, open: Boolean, name: String, count: Int?, onPanelHeight: (Int) -> Unit, onTop: () -> Unit, tags: @Composable () -> Unit, tools: @Composable () -> Unit, panel: @Composable () -> Unit) {
    val colors = Guga.colors
    val reduced = LocalMotionPrefs.current.reducedMotion
    AnimatedVisibility(
        on,
        Modifier.padding(top = Guga.rem(DeskBrowseSpec.BAR_PAPER)).clipToBounds(),
        enter = fadeIn(tween(120)) + if (reduced) EnterTransition.None else slideInVertically(spring(1f, 700f)) { -it / 2 },
        exit = fadeOut(tween(100)) + if (reduced) ExitTransition.None else slideOutVertically(spring(1f, 900f)) { -it / 2 },
    ) {
        Column(Modifier.fillMaxWidth().background(colors.paper).drawBehind { drawRect(colors.ink, Offset(0f, size.height - 1.dp.toPx()), Size(size.width, 1.dp.toPx())) }.pointerInput(Unit) { detectTapGestures { } }.testTag("wall-bar")) {

            Spacer(Modifier.height(Guga.rem(DeskBrowseSpec.BAR_TOP - DeskBrowseSpec.BAR_PAPER)))
            Row(Modifier.fillMaxWidth().height(Guga.rem(DeskBrowseSpec.BAR)).padding(horizontal = Guga.dimens.margin), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Guga.rem(1.2f))) {
                BasicText(name, style = Guga.song(rsp(2f), FontWeight.Black, letterSpacing = 0.1.em), maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (count != null) BasicText("$count 部", style = Guga.note(rsp(1.4f), colors.dim), maxLines = 1)
                Row(Modifier.weight(1f).clipToBounds(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Guga.rem(0.8f))) { tags() }
                tools()
                DeskChip("返回顶部", onTop, icon = GuguIcon.ChevronUp, height = DeskBrowseSpec.TOOL, tag = "wall-top")
            }
            AnimatedVisibility(open, Modifier.onSizeChanged { onPanelHeight(it.height) }, enter = expandVertically(), exit = shrinkVertically()) { panel() }
            DisposableEffect(Unit) { onDispose { onPanelHeight(0) } }
        }
    }
}


@Composable
private fun WallFilterSheet(all: List<Title>, uhdShown: Boolean, found: Int, filter: WallFilter, onFilter: (WallFilter) -> Unit, minRating: Int?, onRating: (Int?) -> Unit, onClose: () -> Unit, modifier: Modifier = Modifier) {
    val colors = Guga.colors
    Column(modifier.testTag("wall-filter")) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(colors.line))
        Row(Modifier.fillMaxWidth().padding(top = Guga.rem(2.2f)), horizontalArrangement = Arrangement.spacedBy(Guga.dimens.gutter * 2)) {
            FilterGroup("题材", genreOptions(all, 16), Modifier.weight(1.2f), { it in filter.genres }) { g -> onFilter(filter.copy(genres = if (g in filter.genres) filter.genres - g else filter.genres + g)) }
            FilterGroup("年代", Decade.entries.map { it.label }, Modifier.weight(1f), { l -> filter.decades.any { it.label == l } }) { l ->
                val d = Decade.entries.first { it.label == l }
                onFilter(filter.copy(decades = if (d in filter.decades) filter.decades - d else filter.decades + d))
            }
            val regions = regionOptions(all)
            if (regions.isNotEmpty()) FilterGroup("地区", regions, Modifier.weight(1f), { it in filter.regions }) { r -> onFilter(filter.copy(regions = if (r in filter.regions) filter.regions - r else filter.regions + r)) }
            if (uhdShown) FilterGroup("画质", listOf(UHD_LABEL), Modifier.weight(0.6f), { filter.uhd }) { onFilter(filter.copy(uhd = !filter.uhd)) }
            FilterGroup("评分", DeskBrowseSpec.RATINGS.map { "$it 分以上" }, Modifier.weight(1f), { it == minRating?.let { r -> "$r 分以上" } }) { l ->
                val r = l.substringBefore(' ').toInt()
                onRating(if (minRating == r) null else r)
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = Guga.rem(2.2f), bottom = Guga.rem(2f)), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Guga.rem(1.6f))) {
            BasicText("筛选结果 $found 部", style = Guga.song(rsp(1.3f), color = colors.dim), maxLines = 1)
            DeskLink("清除筛选", {
                onFilter(filter.copy(genres = emptySet(), decades = emptySet(), regions = emptySet(), uhd = false))
                onRating(null)
            })
            Spacer(Modifier.weight(1f))
            DeskChip("收起", onClose, solid = true, note = "Esc", height = DeskBrowseSpec.TOOL)
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(colors.line))
    }
}





@Composable
private fun WallEndLine(wall: Load<*>, whenDone: Boolean = true) {
    val end = wallEndOf(wall)
    if (end == WallEnd.Done && !whenDone) return
    val note = Guga.note(rsp(1.4f), if (end == WallEnd.Done) Guga.colors.dim else Guga.colors.dim)

    Row(Modifier.fillMaxWidth().padding(top = Guga.rem(1.6f)).height(Guga.rem(3f)).testTag("wall-end"), horizontalArrangement = Arrangement.spacedBy(Guga.rem(.6f), Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
        when (end) {
            WallEnd.Done -> BasicText("— 没有更多 —", style = note, maxLines = 1)
            WallEnd.More -> BasicText("正在加载更多…", style = note, maxLines = 1)
            WallEnd.Cut -> {
                BasicText("加载未完成", style = note, maxLines = 1)
                BasicText("·", style = note, maxLines = 1)
                DeskLink("重试", wall::retry)
            }
        }
    }
}

private fun sortNote(s: WallSort): String = when (s) {
    WallSort.Added, WallSort.Year -> "新 → 旧"
    WallSort.Played -> "近 → 远"
    WallSort.Runtime -> "长 → 短"
    WallSort.Critic -> "高 → 低"
    WallSort.Name -> "A → Z"
    WallSort.Rating -> "高 → 低"
}


@Composable
internal fun ReportLazyScroll(list: LazyListState) {
    val nav = LocalWideNav.current

    val on = LocalOnTop.current
    LaunchedEffect(list, nav, on) { if (on) androidx.compose.runtime.snapshotFlow { list.firstVisibleItemIndex * 10_000f + list.firstVisibleItemScrollOffset }.collect { nav.scrollPx = it } }
    WhileOnTop {
        nav.bleed = false
        onDispose { nav.scrollPx = 0f }
    }
}

@Composable
private fun SortRow(s: WallSort, on: Boolean, onClick: () -> Unit) {
    val colors = Guga.colors
    val press = rememberPressState()
    val hover = rememberHover()
    Row(
        Modifier.fillMaxWidth().height(Guga.rem(3.8f)).hover(hover).drawBehind { if (hover.over || press.focused) drawRect(colors.ink.copy(alpha = 0.08f)) }
            .deskFocusRing(press).pressable(press, label = s.label, onClick = onClick).padding(horizontal = Guga.rem(1.6f)).testTag(if (on) "sort-on" else "sort-off"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Guga.rem(1.2f)),
    ) {
        Box(Modifier.size(Guga.rem(0.8f)).then(if (on) Modifier.background(colors.spot) else Modifier.border(1.dp, colors.dim)))
        BasicText(s.label, Modifier.weight(1f), style = Guga.song(rsp(1.4f), if (on) FontWeight.Bold else FontWeight.Normal, if (on) colors.ink else colors.dim), maxLines = 1)
        BasicText(sortNote(s), style = Guga.note(rsp(1.15f), colors.dim), maxLines = 1)
    }
}


@Composable
private fun ViewToggle(list: Boolean, onChange: (Boolean) -> Unit) {
    val colors = Guga.colors
    Row(Modifier.height(Guga.rem(DeskBrowseSpec.TOOL)).border(1.dp, colors.line).padding(horizontal = Guga.rem(0.6f)).testTag(if (list) "wall-view-list" else "wall-view-grid"), verticalAlignment = Alignment.CenterVertically) {
        for ((isList, icon, label) in listOf(Triple(false, GuguIcon.LayoutGrid, "海报墙"), Triple(true, GuguIcon.List, "列表"))) {
            val press = rememberPressState()
            Box(Modifier.size(Guga.rem(2.4f)).deskFocusRing(press).pressGraphics(press).pressable(press, label = label) { onChange(isList) }, contentAlignment = Alignment.Center) {
                Icon(icon, if (list == isList) colors.ink else colors.faint, Guga.rem(1.4f))
            }
        }
    }
}


@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FilterGroup(name: String, options: List<String>, modifier: Modifier, selected: (String) -> Boolean, onToggle: (String) -> Unit) {
    Column(modifier) {
        BasicText(name, style = Guga.song(rsp(1.3f), FontWeight.Bold, Guga.colors.dim, letterSpacing = 0.1.em), maxLines = 1)
        FlowRow(Modifier.fillMaxWidth().padding(top = Guga.rem(1.2f)), horizontalArrangement = Arrangement.spacedBy(Guga.rem(0.8f)), verticalArrangement = Arrangement.spacedBy(Guga.rem(0.8f))) {
            for (o in options) DeskChip(o, { onToggle(o) }, solid = selected(o), tag = "filter-opt")
        }
    }
}


private val LIST_WEIGHTS = floatArrayOf(0.6f, 2.8f, 0.7f, 2.4f, 1.4f, 0.6f, 0.9f, 0.6f)

@Composable
private fun ListHead() {
    val colors = Guga.colors
    Row(
        Modifier.fillMaxWidth().padding(horizontal = Guga.dimens.margin).height(Guga.rem(3.6f))
            .drawBehind { drawLine(colors.ink, Offset(0f, size.height - 0.5.dp.toPx()), Offset(size.width, size.height - 0.5.dp.toPx()), 1.dp.toPx()) },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        for ((i, h) in listOf("", "片名", "年份", "题材", "时长 / 集数", "评分", "分级", "已看").withIndex()) {
            BasicText(h, Modifier.weight(LIST_WEIGHTS[i]), style = Guga.song(rsp(1.2f), FontWeight.SemiBold, colors.dim, letterSpacing = 0.1.em), maxLines = 1)
        }
    }
}

@Composable
private fun ListRow(number: Int, t: Title) {
    val graph = LocalGraph.current
    val chrome = LocalChrome.current
    val colors = Guga.colors
    val press = rememberPressState()
    val hover = rememberHover()
    val seen = chrome.isPlayed(t.id, t.played)
    val on = LocalOnTop.current
    DisposableEffect(hover.over && on, t.id) {
        if (hover.over && on) DesktopKeys.hovered = t
        onDispose { if (DesktopKeys.hovered?.id == t.id) DesktopKeys.hovered = null }
    }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = Guga.dimens.margin)
            .height(Guga.rem(DeskBrowseSpec.LIST_ROW))
            .hover(hover)
            .onRightClick { DesktopContextMenu.open(t, it) }
            .drawBehind { drawLine(colors.line, Offset(0f, size.height - 0.5.dp.toPx()), Offset(size.width, size.height - 0.5.dp.toPx()), 1.dp.toPx()) }
            .deskFocusRing(press)
            .pressable(press, label = t.name) { graph.open(t.id) }
            .testTag("wall-list-row"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(Rules.episodeNo(number), Modifier.weight(LIST_WEIGHTS[0]), style = Guga.numeral(rsp(1.3f), colors.dim), maxLines = 1)
        BasicText(t.name, Modifier.weight(LIST_WEIGHTS[1]).padding(end = Guga.rem(1.2f)), style = Guga.song(rsp(1.5f), FontWeight.Bold, if (hover.over) colors.spot else if (seen) colors.dim else colors.ink), maxLines = 1, overflow = TextOverflow.Ellipsis)
        BasicText(t.year?.toString().orEmpty(), Modifier.weight(LIST_WEIGHTS[2]), style = Guga.numeral(rsp(1.3f), colors.dim), maxLines = 1)
        BasicText(t.genres.take(3).joinToString(" / "), Modifier.weight(LIST_WEIGHTS[3]).padding(end = Guga.rem(1.2f)), style = Guga.song(rsp(1.3f)), maxLines = 1, overflow = TextOverflow.Ellipsis)
        BasicText(if (t.kind == Kind.Series) t.count?.let { "$it 集" }.orEmpty() else t.runtimeSec?.let { Rules.minutes(it) }.orEmpty(), Modifier.weight(LIST_WEIGHTS[4]), style = Guga.song(rsp(1.3f)), maxLines = 1)
        BasicText(t.rating.orEmpty(), Modifier.weight(LIST_WEIGHTS[5]), style = Guga.numeral(rsp(1.7f)), maxLines = 1)
        BasicText(t.officialRating ?: "—", Modifier.weight(LIST_WEIGHTS[6]), style = Guga.song(rsp(1.3f), color = if (t.officialRating != null) colors.ink else colors.dim), maxLines = 1)
        Box(Modifier.weight(LIST_WEIGHTS[7])) {
            val tick = rememberPressState()
            Box(Modifier.size(Guga.rem(2.4f)).pressGraphics(tick).deskFocusRing(tick).pressable(tick, label = if (seen) "标记未看" else "标记已看") { graph.togglePlayed(chrome, t.id, seen) }, contentAlignment = Alignment.Center) {
                ProofTick(seen, size = Guga.rem(1.4f))
            }
        }
    }
}




fun collColumns(contentWidthDp: Float, gutterDp: Float, remDp: Float): Int =
    ((contentWidthDp + gutterDp) / (DeskBrowseSpec.COLL_MIN * remDp + gutterDp)).toInt().coerceAtLeast(1)


@Composable
fun DesktopCollsScreen(today: Today, libraryId: String? = null) {
    val graph = LocalGraph.current
    val chrome = LocalChrome.current
    val dimens = Guga.dimens
    val win = LocalWindowDp.current
    LaunchedEffect(Unit) { chrome.spot = null }
    val load = rememberLoad("sets") { loadSets(it, null) }
    val sets = load.value
    DesktopPage(Modifier.testTag("desktop-colls")) {
        DeskPageHead("合集", count = sets?.size?.toString(), unit = if (sets != null) "套" else null)
        Spacer(Modifier.height(Guga.rem(3.2f)))
        val contentW = win.width.value - dimens.margin.value * 2
        val cols = collColumns(contentW, dimens.gutter.value, dimens.rem.value)
        val cardW = columnWidth(contentW.dp, cols, dimens.gutter)
        when {
            sets == null && load.error != null -> ErrorView(load.error!!, load::retry)
            sets == null -> {
                if (load.showSkeleton) LoadingView(seed = today.day)
                Row(Modifier.padding(horizontal = dimens.margin), horizontalArrangement = Arrangement.spacedBy(dimens.gutter)) { repeat(cols) { Box(Modifier.weight(1f)) { DeskPosterCard(null, cardW) } } }
            }
            sets.isEmpty() -> EmptyLibraryView()
            else -> for ((r, row) in sets.chunked(cols).withIndex()) {
                Row(Modifier.padding(horizontal = dimens.margin).padding(bottom = Guga.rem(DeskSpec.GRID_ROW_GAP)), horizontalArrangement = Arrangement.spacedBy(dimens.gutter)) {
                    for ((c, t) in row.withIndex()) {
                        Box(Modifier.weight(1f)) { DeskPosterCard(t, cardW, number = Rules.episodeNo(r * cols + c + 1), meta = t.count?.let { "共 $it 部" }, wrap = true) { graph.open(it.id) } }
                    }
                    repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}




internal const val NONE_PICKED = -1


internal fun suggestStep(picked: Int, by: Int, size: Int): Int = if (size == 0) NONE_PICKED else (picked + by).coerceIn(NONE_PICKED, size - 1)






@Composable
fun DesktopSearchScreen(q: String?, today: Today) {
    val graph = LocalGraph.current
    val chrome = LocalChrome.current
    val colors = Guga.colors
    val dimens = Guga.dimens
    val win = LocalWindowDp.current
    val preset = LocalPreset.current
    LaunchedEffect(Unit) { chrome.spot = null }

    var query by rememberSaveable { mutableStateOf(preset.query ?: q.orEmpty()) }

    var submitted by rememberSaveable { mutableStateOf(preset.state != "typing" && query.isNotEmpty()) }
    var picked by rememberSaveable { mutableIntStateOf(if (preset.state == "typing") 1 else NONE_PICKED) }
    val index = rememberLoad("search-index") { loadLibraryIndex(it) }
    val peopleIndex = rememberLoad("search-people") { com.gugaart.ui.screens.search.loadPeopleIndex(it) }
    var remoteSettled by rememberSaveable { mutableStateOf(query) }
    val remote = rememberLoad("search-remote", remoteSettled) { searchRemote(it, remoteSettled) }
    var searchRef: AsyncSearchState? = null
    val remoteReady = remoteResultsReady(remoteSettled, searchRef?.settled ?: query, remote.valueKeys)
    val effectiveRemote = remote.value?.takeIf {
        remoteReady && (it.titles.isNotEmpty() || it.episodes.isNotEmpty() || it.people.isNotEmpty())
    }
    val search = rememberAsyncSearch(query, index.value, peopleIndex.value, effectiveRemote)
    searchRef = search
    LaunchedEffect(query, search.flushSeq) {
        if (query.isBlank()) {
            remoteSettled = ""
        } else if (remoteSettled != query) {
            delay(REMOTE_DEBOUNCE_MS)
            remoteSettled = query
        }
    }
    val snap = search.snapshot
    val hits = snap.hits
    val episodes = snap.episodes
    val people = snap.people
    val star = people.firstOrNull()?.person?.takeIf { snap.peopleFirst }
    val worksLoad = rememberLoad("search-works", star?.id) { c -> star?.let { com.gugaart.ui.screens.search.loadPersonWorks(c, it.id) }.orEmpty() }
    val works = worksLoad.value.orEmpty().takeIf { star != null }.orEmpty()
    val field = remember { FocusRequester() }
    LaunchedEffect(graph.searchFocusTick) { runCatching { field.requestFocus() } }
    val suggestions = snap.suggestions

    val recents = com.gugaart.ui.screens.search.rememberSearchRecents()
    val ideas = com.gugaart.ui.screens.search.rememberSearchIdeas()
    val cloud = remember(index.value, recents.items, ideas) {
        if (!ideas) emptyList() else com.gugaart.ui.screens.search.searchCloud(index.value?.titles.orEmpty(), seed = today.day, skip = recents.items.take(3).map { it.term }.toSet(), max = 14)
    }
    fun openHit(id: String) {
        recents.add(query)
        graph.open(id)
    }
    fun pick(term: String) {
        query = term
        search.flush(term)
        remoteSettled = term
        submitted = true
        picked = NONE_PICKED
        recents.add(term)
    }
    WhileOnTop {
        DesktopKeys.onEscape = {
            if (query.isNotEmpty()) {
                query = ""
                search.clear()
                remoteSettled = ""
                submitted = false
                true
            } else false
        }
        onDispose {
            DesktopKeys.onEscape = null
            DesktopKeys.typing = false
        }
    }


    val pageScroll = rememberScrollState(preset.scroll)
    val reachedEnd = com.gugaart.ui.screens.search.rememberReachedEnd(pageScroll)
    val homeSettled = query.isNotBlank() && index.value != null && !search.isSearching(query, index.value != null || peopleIndex.value != null || effectiveRemote != null)
    val other = com.gugaart.ui.screens.search.rememberOtherServerSearch(query, homeSettled && com.gugaart.ui.screens.search.OtherSearchRules.shouldAsk(hits.size, reachedEnd), hits.map { it.title })
    DesktopPage(Modifier.testTag("desktop-search"), scroll = pageScroll) {

        Row(
            Modifier
                .padding(horizontal = dimens.margin)
                .fillMaxWidth()
                .height(Guga.rem(6.6f))
                .drawBehind { drawLine(colors.ink, Offset(0f, size.height - 1.dp.toPx()), Offset(size.width, size.height - 1.dp.toPx()), 2.dp.toPx()) },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Guga.rem(1.6f)),
        ) {
            Icon(GuguIcon.Search, colors.ink, Guga.rem(2.8f))
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (query.isEmpty()) BasicText("片名、演员、拼音首字母", style = Guga.song(rsp(3.6f), FontWeight.Black, colors.faint), maxLines = 1)
                BasicTextField(
                    query,
                    {
                        query = it
                        submitted = false
                        picked = NONE_PICKED
                    },
                    Modifier
                        .fillMaxWidth()
                        .focusRequester(field)
                        .onFocusChanged { DesktopKeys.typing = it.isFocused }
                        .typingTarget()
                        .onPreviewKeyEvent { e ->
                            if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                            when (e.key) {
                                Key.DirectionDown -> {
                                    if (!submitted) picked = suggestStep(picked, 1, suggestions.size)
                                    true
                                }
                                Key.DirectionUp -> {
                                    if (!submitted) picked = suggestStep(picked, -1, suggestions.size)
                                    true
                                }
                                Key.Enter, Key.NumPadEnter -> {
                                    val hit = suggestions.getOrNull(picked)
                                    if (!submitted && hit != null) openHit(hit.id)
                                    else {
                                        submitted = query.isNotBlank()
                                        if (submitted) {
                                            search.flush(query)
                                            remoteSettled = query
                                            recents.add(query)
                                        }
                                    }
                                    true
                                }
                                else -> false
                            }
                        }
                        .testTag("desktop-search-field"),
                    textStyle = Guga.song(rsp(3.6f), FontWeight.Black),
                    singleLine = true,
                    cursorBrush = SolidColor(colors.spot),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = {
                        submitted = query.isNotBlank()
                        if (submitted) {
                            search.flush(query)
                            remoteSettled = query
                            recents.add(query)
                        }
                    }),
                )
            }
            for ((key, what) in SEARCH_KEYS) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Guga.rem(0.6f))) {
                Kbd(key)
                BasicText(what, style = Guga.song(rsp(1.2f), color = colors.dim), maxLines = 1)
            }
        }
        Spacer(Modifier.height(Guga.rem(3.6f)))
        val titles = hits
        val waitingRemote = (index.value?.engine == null || peopleIndex.value.isNullOrEmpty()) && (remoteSettled != query || remote.refreshing)
        val searching = search.isSearching(query, index.value != null || peopleIndex.value != null || effectiveRemote != null)
        when {
            query.isBlank() -> DesktopSearchIdle(index.value, peopleIndex.value.orEmpty(), recents.items, cloud, today.day, ::pick, recents::clear, recents::remove)
            index.value == null && index.error != null -> ErrorView(index.error!!, index::retry)
            index.value == null -> if (index.showSkeleton) LoadingView(seed = today.day)
            titles.isEmpty() && episodes.isEmpty() && people.isEmpty() ->
                if (other.hits.isNotEmpty()) DesktopOtherServers(other, Modifier.padding(horizontal = dimens.margin)) { openHit(it) }
                else if (searching || waitingRemote || other.searching) Unit
                else SearchNoneView(query, {
                    query = ""
                    search.clear()
                    remoteSettled = ""
                    submitted = false
                })
            else -> {
                Row(Modifier.padding(horizontal = dimens.margin).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(dimens.gutter * 2)) {
                    val best = titles.firstOrNull()
                    val rest = if (star != null) titles.filter { h -> works.none { it.id == h.title.id } } else titles

                    val aside = rest.isNotEmpty() || works.isNotEmpty()
                    val starBest = star != null && (submitted || hits.isEmpty())
                    @Composable
                    fun Episodes(top: Dp) {
                        if (episodes.isEmpty()) return
                        DeskSection("单集", Modifier.padding(top = top).testTag("desktop-search-episodes")) { SectionNote("${episodes.size} 集") }
                        for ((i, e) in episodes.take(DeskBrowseSpec.SEARCH_EPISODES).withIndex()) {
                            DeskTocRow(Rules.episodeNo(i + 1), e.name, listOfNotNull(e.seriesName, e.episodeNo?.let { "第 $it 集" }).joinToString(" · "), e.art.thumb ?: e.art.backdrop, e.progress, { openHit(e.id) }, menu = e, highlight = snap.episodeRanges[e.id])
                        }
                    }
                    @Composable
                    fun People(top: Dp, columns: Int, cell: Dp) {

                        val others = if (starBest) people.drop(1) else people
                        if (others.isEmpty()) return
                        DeskSection(if (starBest) "相关演员" else "演员", Modifier.padding(top = top).testTag("desktop-search-people")) { SectionNote("${others.size} 位") }
                        for (row in others.take(columns * 2).chunked(columns)) {
                            Row(Modifier.padding(bottom = Guga.rem(2f)), horizontalArrangement = Arrangement.spacedBy(dimens.gutter)) {
                                for (p in row) PersonCell(p.person, cell, p.range) { openHit(p.person.id) }
                            }
                        }
                    }
                    val parts = DeskBrowseSpec.SEARCH_LEFT + DeskBrowseSpec.SEARCH_RIGHT
                    val bothW = win.width.value - dimens.margin.value * 2 - dimens.gutter.value * 2

                    Column(Modifier.weight(DeskBrowseSpec.SEARCH_LEFT).testTag("desktop-search-left")) {
                        if (star != null && starBest) {

                            DeskSection("最佳匹配")
                            Row(horizontalArrangement = Arrangement.spacedBy(dimens.gutter), verticalAlignment = Alignment.Bottom) {
                                PersonCell(star, Guga.rem(15f), people.firstOrNull()?.range) { openHit(star.id) }
                                Column(Modifier.padding(bottom = Guga.rem(3f))) {
                                    BasicText("演员", style = Guga.note(rsp(1.3f), colors.spot), maxLines = 1)
                                    BasicText(if (works.isNotEmpty()) "媒体库中 ${works.size} 部作品" else "媒体库中的人物", Modifier.padding(top = Guga.rem(0.4f)), style = Guga.song(rsp(1.6f), color = colors.dim), maxLines = 1)
                                }
                            }
                        } else if (submitted && best != null) {
                            DeskSection("最佳匹配")
                            BestMatch(best, { e -> openHit(e.id) }) { openHit(best.title.id) }
                        } else {
                            DeskSection("搜索建议") { SectionNote("↓ 选择 · Enter 打开") }
                            for ((i, h) in suggestions.withIndex()) SuggestRow(h, i == picked) { openHit(h.id) }
                        }
                        if (aside) {
                            val cols = if (win.width.value >= DeskSpec.XL_FROM) 6 else 4
                            Episodes(Guga.rem(4f))
                            People(Guga.rem(4f), cols, columnWidth((bothW * DeskBrowseSpec.SEARCH_LEFT / parts).dp, cols, dimens.gutter))
                        }
                    }

                    Column(Modifier.weight(DeskBrowseSpec.SEARCH_RIGHT).testTag("desktop-search-right")) {
                        val cols = if (win.width.value >= DeskSpec.XL_FROM) 8 else if (win.width.value <= 1280f) 4 else 5
                        val cardW = columnWidth((bothW * DeskBrowseSpec.SEARCH_RIGHT / parts).dp, cols, dimens.gutter)
                        @Composable
                        fun Grid(list: List<Title>, highlight: (Title) -> IntRange?) {
                            for (row in list.chunked(cols)) {
                                Row(Modifier.padding(bottom = Guga.rem(2.4f)), horizontalArrangement = Arrangement.spacedBy(dimens.gutter)) {
                                    for (t in row) Box(Modifier.weight(1f)) { DeskPosterCard(t, cardW, wrap = true, highlight = highlight(t)) { openHit(it.id) } }
                                    repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
                                }
                            }
                        }

                        if (star != null && works.isNotEmpty()) {
                            DeskSection("${star.name}的作品", Modifier.testTag("desktop-search-works")) { SectionNote("${works.size} 部") }
                            Grid(works) { null }
                        }
                        if (rest.isNotEmpty()) {
                            DeskSection("影片与剧集", Modifier.padding(top = if (star != null && works.isNotEmpty()) Guga.rem(3.2f) else 0.dp)) { SectionNote("${rest.size} 部") }
                            val ranges = rest.associate { it.title.id to it.range }
                            Grid(rest.map { it.title }) { ranges[it.id] }
                        }
                        if (!aside) {
                            Episodes(0.dp)
                            People(if (episodes.isEmpty()) 0.dp else Guga.rem(4f), cols, cardW)
                        }
                        if (other.hits.isNotEmpty()) DesktopOtherServers(other, Modifier.padding(top = if (aside || episodes.isNotEmpty() || people.isNotEmpty()) Guga.rem(3.2f) else 0.dp)) { openHit(it) }
                    }
                }
            }
        }
    }
}





@Composable
private fun DesktopOtherServers(other: com.gugaart.ui.screens.search.OtherSearchView, modifier: Modifier = Modifier, onOpen: (String) -> Unit) {
    val colors = Guga.colors
    Column(modifier.fillMaxWidth().testTag("search-other")) {
        DeskSection("其他服务器") { SectionNote("${other.hits.size} 部") }
        for (h in other.hits) {
            val t = h.title
            val press = rememberPressState()
            val hover = rememberHover()
            Row(
                Modifier
                    .fillMaxWidth()
                    .hover(hover)
                    .drawBehind { drawLine(colors.line, Offset(0f, size.height - 0.5.dp.toPx()), Offset(size.width, size.height - 0.5.dp.toPx()), 1.dp.toPx()) }
                    .deskFocusRing(press)
                    .pressGraphics(press)
                    .pressable(press, label = t.name) { onOpen(h.routeId) }
                    .padding(vertical = Guga.rem(1.2f))
                    .testTag("search-other-row"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Guga.rem(1.6f)),
            ) {
                Box(Modifier.width(Guga.rem(4.6f)).aspectRatio(2f / 3f).border(1.dp, colors.line)) {
                    CoverImage(t.art.poster, Modifier.fillMaxSize(), Framing(0.5f, 0.5f)) { HatchPlate(Rules.monogram(t.name, person = false), Modifier.fillMaxSize(), textSize = rsp(1.2f)) }
                }
                Column(Modifier.weight(1f)) {
                    BasicText(highlighted(t.name, h.range, colors.spot), style = Guga.song(rsp(1.65f), FontWeight.Bold, if (hover.over) colors.spot else colors.ink), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    BasicText(listOfNotNull(com.gugaart.ui.screens.search.searchKindLabel(t.kind), t.year?.toString(), t.rating?.let { "$it 分" }).joinToString(" · "), Modifier.padding(top = Guga.rem(0.3f)), style = Guga.note(rsp(1.25f), colors.dim), maxLines = 1)
                }
                BasicText(h.label, Modifier.testTag("search-other-server"), style = Guga.song(rsp(1.4f), FontWeight.Bold, colors.ink), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}


@Composable
private fun BestMatch(hit: TitleHit, onDirect: (Title) -> Unit, onOpen: () -> Unit) {
    val colors = Guga.colors
    val t = hit.title
    val press = rememberPressState()
    Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).deskFocusRing(press).pressGraphics(press).pressable(press, label = t.name, onClick = onOpen).onRightClick { DesktopContextMenu.open(t, it) }.border(1.dp, colors.line).testTag("search-best")) {
        CoverSlot(remember(t) { IssueCover(t.id, t) }, press, Modifier.matchParentSize()) { CoverImage(t.art.backdrop ?: t.art.poster, Modifier.fillMaxSize(), Framing.of(t.id)) { HatchPlate(Rules.monogram(t.name, person = false), Modifier.fillMaxSize()) } }

        Box(Modifier.matchParentSize().drawBehind { drawRect(androidx.compose.ui.graphics.Brush.verticalGradient(0.45f to androidx.compose.ui.graphics.Color.Transparent, 1f to colors.paper.copy(alpha = 0.86f))) })
        TitleLogo(t.name, t.art.logo, width = Guga.rem(22f), height = Guga.rem(8f), modifier = Modifier.align(Alignment.BottomStart).padding(Guga.rem(2f)), baseSize = rsp(3.2f), textOnly = LocalPreset.current.textTitles)
        Column(Modifier.align(Alignment.BottomEnd).padding(Guga.rem(2f)), horizontalAlignment = Alignment.End) {
            BasicText(t.kicker(com.gugaart.ui.screens.search.searchKindLabel(t.kind)).joinToString(" · "), style = Guga.note(rsp(1.3f), colors.dim), maxLines = 1)
            com.gugaart.ui.screens.search.originalHitText(hit, colors.spot)?.let { BasicText(it, Modifier.padding(top = Guga.rem(0.4f)).testTag("search-original"), style = Guga.song(rsp(1.3f), color = colors.ink), maxLines = 1, overflow = TextOverflow.Ellipsis) }
            com.gugaart.ui.screens.search.directTag(hit)?.let { tag -> com.gugaart.ui.screens.search.DirectTag(tag, Modifier.padding(top = Guga.rem(0.8f)).background(colors.inkWell), rsp(1.3f)) { onDirect(hit.direct!!) } }
            BasicText(listOfNotNull(if (t.kind == Kind.Series) t.count?.let { "全 $it 集" } else t.runtimeSec?.let { Rules.minutes(it) }, t.rating?.let { "$it 分" }).joinToString(" · "), Modifier.padding(top = Guga.rem(0.4f)), style = Guga.note(rsp(1.3f), colors.dim), maxLines = 1)
        }
    }
}


@Composable
private fun SuggestRow(hit: com.gugaart.ui.screens.search.Suggestion, picked: Boolean, onOpen: () -> Unit) {
    val colors = Guga.colors
    val press = rememberPressState()
    val hover = rememberHover()
    val lit = picked || hover.over
    Row(
        Modifier
            .fillMaxWidth()
            .height(Guga.rem(5.1f))
            .hover(hover)
            .drawBehind {
                if (lit) drawRect(colors.ink.copy(alpha = 0.07f))
                drawLine(colors.line, Offset(0f, size.height - 0.5.dp.toPx()), Offset(size.width, size.height - 0.5.dp.toPx()), 1.dp.toPx())
            }
            .pressable(press, label = hit.name, focusable = false, onClick = onOpen)
            .padding(horizontal = Guga.rem(1f))
            .testTag(if (picked) "suggest-on" else "suggest-off"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            BasicText(highlighted(hit.name, hit.range, colors.spot), Modifier.weight(1f, fill = false), style = Guga.song(rsp(1.8f)), maxLines = 1, overflow = TextOverflow.Ellipsis)
            BasicText(hit.note, Modifier.padding(start = Guga.rem(1.2f)), style = Guga.note(rsp(1.2f), colors.dim), maxLines = 1)
            hit.title?.let { com.gugaart.ui.screens.search.originalHitText(it, colors.spot) }?.let {
                BasicText(it, Modifier.padding(start = Guga.rem(1.2f)).weight(1f, fill = false).testTag("search-original"), style = Guga.song(rsp(1.3f), color = colors.dim), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (lit) Kbd("Enter")
    }
}


@Composable
private fun PersonCell(p: Person, width: Dp, highlight: IntRange?, onOpen: () -> Unit) {
    val colors = Guga.colors
    val press = rememberPressState()
    val hover = rememberHover()
    Column(Modifier.width(width).hover(hover).testTag("search-person")) {
        Box(Modifier.fillMaxWidth().aspectRatio(1f).deskFocusRing(press).pressGraphics(press).pressable(press, label = p.name, onClick = onOpen).border(1.dp, colors.line)) {
            CoverSlot(remember(p.id) { IssueCover(p.id) }, press, Modifier.matchParentSize()) { CoverImage(p.photo, Modifier.fillMaxSize(), Framing(0.5f, 0.2f)) { HatchPlate(Rules.monogram(p.name, person = true), Modifier.fillMaxSize()) } }
        }
        BasicText(highlighted(p.name, highlight, colors.spot), Modifier.padding(top = Guga.rem(1f)), style = Guga.song(rsp(1.5f), FontWeight.Bold, if (hover.over) colors.spot else colors.ink), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}




fun genreCounts(titles: List<Title>): List<Pair<String, Int>> =
    titles.flatMap { it.genres }.groupingBy { it }.eachCount().entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key }).map { it.key to it.value }







@Composable
fun DesktopDiscoverScreen(today: Today) {
    val graph = LocalGraph.current
    val chrome = LocalChrome.current
    val colors = Guga.colors
    val dimens = Guga.dimens
    val win = LocalWindowDp.current
    val preset = LocalPreset.current
    val density = LocalDensity.current
    val load = rememberLoad("discover") { loadDiscover(it) }
    val index = rememberLoad("search-index") { loadLibraryIndex(it) }
    var dip by remember { mutableIntStateOf(0) }
    val lucky = rememberLoad("lucky", dip) { if (dip == 0) null else loadLucky(it) }
    val data = load.value
    val feature = lucky.value?.takeIf { dip > 0 } ?: data?.top?.firstOrNull()
    val poster = rememberImage(feature?.art?.poster, keepPrevious = true)
    val featureLabel = if (lucky.value != null && dip > 0) "随机推荐" else "高分榜"
    LaunchedEffect(poster, feature?.id) { chrome.spot = poster?.spot() }
    val scroll = rememberScrollState()
    val anchors = remember { mutableStateMapOf<String, Float>() }
    val navPx = with(density) { (Guga.rem(DeskHomeSpec.NAV) + DeskHomeSpec.SECTION_NUDGE).toPx() }
    val stateAnchor = when (preset.state) {
        "idx" -> "genres"
        "top" -> "chart"
        else -> null
    }
    if (stateAnchor != null) {
        val target = anchors[stateAnchor]?.let { (it - navPx).toInt() }
        LaunchedEffect(target, scroll.maxValue) { if (target != null) scroll.scrollTo(target.coerceIn(0, scroll.maxValue)) }
    }
    fun Modifier.anchor(key: String): Modifier = onGloballyPositioned { anchors[key] = it.positionInRoot().y + scroll.value }

    if (data == null) {
        DesktopPage(Modifier.testTag("desktop-discover")) {
            DeskPageHead("发现")
            if (load.error != null) ErrorView(load.error!!, load::retry) else if (load.showSkeleton) LoadingView(seed = today.day)
        }
        return
    }
    DesktopPage(Modifier.testTag("desktop-discover"), bleed = feature != null, scroll = scroll, bottom = Guga.rem(12f)) {
        if (feature != null) DiscoverFeature(feature, featureLabel, win.height * DeskBrowseSpec.DISCOVER_BLEED, { scroll.value.toFloat() }, onLucky = { dip++ })
        else Spacer(Modifier.height(Guga.rem(DesktopSpec.CONTENT_TOP)))

        if (data.top.isNotEmpty()) {
            Column(Modifier.padding(top = dimens.sectionGap).padding(horizontal = dimens.margin).anchor("chart")) {
                DeskSection("高分榜") { SectionNote("评分前 $TOP_POOL 部中随机 $CHART_SIZE 部") }
                val cols = if (win.width.value >= DeskSpec.XL_FROM) 3 else 2
                val perCol = (data.top.size + cols - 1) / cols
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(dimens.gutter * 2)) {
                    for (c in 0 until cols) {
                        Column(Modifier.weight(1f)) {
                            for ((i, t) in data.top.drop(c * perCol).take(perCol).withIndex()) ChartRow(c * perCol + i + 1, t)
                        }
                    }
                }
            }
        }

        com.gugaart.ui.components.TraktCalendarSection(Modifier.padding(top = dimens.sectionGap).padding(horizontal = dimens.margin), titleSize = rsp(1.6f), timeWidth = Guga.rem(6f))

        val genres = remember(index.value) { genreCounts(index.value?.titles.orEmpty()) }
        if (genres.isNotEmpty()) {
            Column(Modifier.padding(top = dimens.sectionGap).padding(horizontal = dimens.margin).anchor("genres")) {
                DeskSection("题材") { SectionNote("${genres.size} 个题材 · ${index.value?.total ?: 0} 部") }
                Box(Modifier.fillMaxWidth().height(1.dp).background(colors.ink))
                val cols = if (win.width.value >= DeskSpec.XL_FROM) 8 else 6
                for (row in genres.chunked(cols)) {
                    Row(Modifier.fillMaxWidth().drawBehind { drawLine(colors.line, Offset(0f, size.height - 0.5.dp.toPx()), Offset(size.width, size.height - 0.5.dp.toPx()), 1.dp.toPx()) }.padding(vertical = Guga.rem(1.8f))) {
                        for ((name, count) in row) {
                            Row(Modifier.weight(1f).padding(end = Guga.rem(2f)), horizontalArrangement = Arrangement.spacedBy(Guga.rem(1.2f))) {
                                BasicText(name, Modifier.alignByBaseline().weight(1f, fill = false), style = Guga.song(rsp(2.2f), FontWeight.Black, letterSpacing = 0.08.em), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                BasicText(count.toString(), Modifier.alignByBaseline(), style = Guga.numeral(rsp(1.2f), colors.dim), maxLines = 1)
                            }
                        }
                        repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }

        if (data.decades.isNotEmpty()) {
            Column(Modifier.padding(top = dimens.sectionGap).padding(horizontal = dimens.margin).anchor("decades")) {
                DeskSection("年代") { SectionNote("按上映年份") }
                val max = data.decades.maxOf { it.count }.coerceAtLeast(1)
                Row(Modifier.fillMaxWidth().height(Guga.rem(16f)), horizontalArrangement = Arrangement.spacedBy(dimens.gutter), verticalAlignment = Alignment.Bottom) {
                    for (d in data.decades) {
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.Start) {
                            BasicText(d.count.toString(), style = Guga.numeral(rsp(1.6f)), maxLines = 1)
                            Box(Modifier.padding(top = Guga.rem(0.6f)).fillMaxWidth().height(Guga.rem(10f) * (d.count.toFloat() / max)).background(colors.spot.copy(alpha = 0.85f)))
                            Box(Modifier.fillMaxWidth().height(1.dp).background(colors.ink))
                            BasicText(d.label, Modifier.padding(top = Guga.rem(0.8f)), style = Guga.numeral(rsp(1.2f), colors.dim), maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}


@Composable
private fun DiscoverFeature(t: Title, label: String, height: Dp, scrollPx: () -> Float, onLucky: () -> Unit) {
    val graph = LocalGraph.current
    val colors = Guga.colors
    val dimens = Guga.dimens
    val poster = t.art.backdrop == null && t.art.poster != null

    val win = LocalWindowDp.current
    val right = win.width - dimens.margin - Guga.rem(DetailSpec.STAND_RIGHT)
    val tall = height - Guga.rem(DetailSpec.STAND_TOP)
    val stand = with(LocalDensity.current) { Rect((right - tall).toPx(), Guga.rem(DetailSpec.STAND_TOP).toPx(), right.toPx(), height.toPx()) }
    FullBleed(t.art, height, Modifier.testTag("discover-feature"), framing = Framing.of(t.id), caption = "${label.substringBefore(" · ")} · ${if (poster) "海报" else "剧照"} ·《${t.name}》", scrollPx = scrollPx, stand = stand) {
        Row(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(horizontal = dimens.margin).padding(bottom = Guga.rem(1f)), verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f).padding(end = if (poster) tall * 2 / 3 + Guga.rem(DetailSpec.STAND_RIGHT - 8f) else 0.dp)) {
                BasicText(
                    (listOf(label) + t.kicker(if (t.kind == Kind.Series) "剧集" else "电影")).joinToString("　"),
                    Modifier.background(colors.inkWell).padding(horizontal = Guga.rem(0.8f), vertical = Guga.rem(0.4f)),
                    style = Guga.song(rsp(1.2f), FontWeight.SemiBold, colors.spot, letterSpacing = 0.24.em),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                TitleLogo(t.name, t.art.logo, width = Guga.rem(34f), height = Guga.rem(11f), modifier = Modifier.padding(top = Guga.rem(1.4f), bottom = Guga.rem(1.6f)), textOnly = LocalPreset.current.textTitles)
                t.lead?.let { BasicText(it, Modifier.width(Guga.rem(62f)), style = Guga.song(rsp(1.7f), lineHeight = rsp(3f)), maxLines = 2, overflow = TextOverflow.Ellipsis) }
                Row(Modifier.padding(top = Guga.rem(2f)), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Guga.rem(1.8f))) {

                    if (t.kind == Kind.Movie) DeskButton("播放", { graph.play(t.id, t.positionSec?.times(1000)) }, note = t.runtimeSec?.let { Rules.minutes(it) })
                    else DeskButton("查看剧集", { graph.open(t.id) }, icon = null, note = t.count?.let { "全 $it 集" })
                    DeskLink("详情", { graph.open(t.id) })
                    DeskLink("换一部", onLucky, icon = GuguIcon.RotateCcw)
                }
            }
            t.rating?.let {
                Column(horizontalAlignment = Alignment.End) {
                    BasicText(it, style = Guga.numeral(rsp(8.4f)).copy(lineHeight = rsp(8.4f)), maxLines = 1)
                    BasicText(listOfNotNull("评分", t.officialRating).joinToString(" · "), style = Guga.song(rsp(1.3f), color = colors.dim).copy(textAlign = TextAlign.End), maxLines = 1)
                }
            }
        }
    }
}


@Composable
private fun ChartRow(rank: Int, t: Title) {
    val graph = LocalGraph.current
    val colors = Guga.colors
    val press = rememberPressState()
    val hover = rememberHover()
    Row(
        Modifier
            .fillMaxWidth()
            .hover(hover)
            .onRightClick { DesktopContextMenu.open(t, it) }
            .drawBehind { drawLine(colors.line, Offset(0f, size.height - 0.5.dp.toPx()), Offset(size.width, size.height - 0.5.dp.toPx()), 1.dp.toPx()) }
            .deskFocusRing(press)
            .pressGraphics(press)
            .pressable(press, label = t.name) { graph.open(t.id) }
            .padding(vertical = Guga.rem(1.4f))
            .testTag("discover-chart-row"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(Rules.episodeNo(rank), Modifier.width(Guga.rem(6f)), style = Guga.numeral(rsp(3.6f), if (rank <= 3) colors.ink else colors.faint), maxLines = 1)
        Box(Modifier.width(Guga.rem(5.6f)).aspectRatio(2f / 3f).border(1.dp, colors.line)) {
            CoverSlot(remember(t) { IssueCover(t.id, t) }, press, Modifier.matchParentSize()) { CoverImage(t.art.poster, Modifier.fillMaxSize(), Framing(0.5f, 0.5f)) { HatchPlate(Rules.monogram(t.name, person = false), Modifier.fillMaxSize(), textSize = rsp(1.4f)) } }
        }
        Column(Modifier.weight(1f).padding(horizontal = Guga.rem(1.8f))) {
            BasicText(t.name, style = Guga.song(rsp(1.8f), FontWeight.Bold, if (hover.over) colors.spot else colors.ink), maxLines = 2, overflow = TextOverflow.Ellipsis)
            BasicText(chartLine(t), Modifier.padding(top = Guga.rem(0.4f)), style = Guga.note(rsp(1.25f), colors.dim), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        t.rating?.let { BasicText(it, style = Guga.numeral(rsp(2.8f)), maxLines = 1) }
    }
}





@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DesktopSearchIdle(index: com.gugaart.ui.screens.search.SearchIndex?, peopleIndex: List<com.gugaart.ui.data.Person>, recents: List<com.gugaart.ui.screens.search.RecentSearch>, cloud: List<com.gugaart.ui.screens.search.CloudWord>, seed: Int, onPick: (String) -> Unit, onClear: () -> Unit, onRemove: (String) -> Unit) {
    val colors = Guga.colors
    val dimens = Guga.dimens
    val titles = index?.titles.orEmpty()
    val shownRecents = recents.take(8)
    val counts = rememberRecentCounts(index, peopleIndex, shownRecents.map { it.term })
    Row(Modifier.padding(horizontal = dimens.margin).fillMaxWidth().testTag("desktop-search-idle"), horizontalArrangement = Arrangement.spacedBy(dimens.gutter * 2)) {
        Column(Modifier.weight(DeskBrowseSpec.SEARCH_LEFT)) {
            if (recents.isNotEmpty()) {
                DeskSection("最近搜索") { SectionNote("清空", onClear) }
                for ((i, r) in shownRecents.withIndex()) {
                    val press = rememberPressState()
                    val hover = rememberHover()
                    val count = counts[r.term]
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .height(Guga.rem(4.6f))
                            .hover(hover)
                            .drawBehind {
                                if (hover.over) drawRect(colors.ink.copy(alpha = 0.07f))
                                drawLine(colors.line, Offset(0f, size.height - 0.5.dp.toPx()), Offset(size.width, size.height - 0.5.dp.toPx()), 1.dp.toPx())
                            }
                            .pressable(press, label = r.term, focusable = false) { onPick(r.term) }
                            .padding(horizontal = Guga.rem(1f))
                            .testTag("desktop-recent-$i"),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        BasicText(r.term, Modifier.weight(1f), style = Guga.song(rsp(1.8f)), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (titles.isNotEmpty() && count != null) BasicText(if (count > 0) "$count 条" else "无结果", style = Guga.note(rsp(1.25f), colors.dim), maxLines = 1)

                        Box(Modifier.padding(start = Guga.rem(1f)).size(Guga.rem(2.6f)), contentAlignment = Alignment.Center) {
                            if (hover.over) {
                                val cross = rememberPressState()
                                Box(Modifier.fillMaxSize().pressable(cross, label = "删除", focusable = false) { onRemove(r.term) }.testTag("desktop-recent-remove-$i"), contentAlignment = Alignment.Center) {
                                    Icon(GuguIcon.X, colors.dim, Guga.rem(1.5f))
                                }
                            }
                        }
                    }
                }
            }
            SearchIdleView(seed = seed)
        }
        Column(Modifier.weight(DeskBrowseSpec.SEARCH_RIGHT)) {
            if (cloud.isNotEmpty()) {
                DeskSection("搜索推荐")
                com.gugaart.ui.screens.search.SearchCloud(cloud, onPick, Triple(rsp(1.5f), rsp(2.2f), rsp(3.0f)), gap = Guga.rem(1.2f))
                Spacer(Modifier.height(Guga.rem(3.2f)))
            }
            val genres = remember(titles) { genreCounts(titles).filter { com.gugaart.ui.screens.search.isRealGenre(it.first) }.take(12) }
            if (genres.isNotEmpty()) {
                DeskSection("按题材浏览")
                for (row in genres.chunked(4)) {
                    Row(Modifier.fillMaxWidth()) {
                        for ((name, n) in row) {
                            val press = rememberPressState()
                            val hover = rememberHover()
                            Row(
                                Modifier
                                    .weight(1f)
                                    .height(Guga.rem(4.4f))
                                    .hover(hover)
                                    .drawBehind {
                                        if (hover.over) drawRect(colors.ink.copy(alpha = 0.07f))
                                        drawLine(colors.line, Offset(0f, size.height - 0.5.dp.toPx()), Offset(size.width, size.height - 0.5.dp.toPx()), 1.dp.toPx())
                                    }
                                    .pressable(press, label = name, focusable = false) { onPick(name) }
                                    .padding(horizontal = Guga.rem(0.8f)),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                BasicText(name, Modifier.weight(1f), style = Guga.song(rsp(1.7f), FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                BasicText("$n", style = Guga.numeral(rsp(1.3f), colors.spot), maxLines = 1)
                            }
                        }
                        repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}


private val SEARCH_KEYS = listOf("Esc" to "清空", "Enter" to "搜索")
