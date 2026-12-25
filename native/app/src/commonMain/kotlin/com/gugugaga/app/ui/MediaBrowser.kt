package com.gugugaga.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import com.gugugaga.app.model.PosterGridSpec
import com.gugugaga.app.model.LibraryChoice
import com.gugugaga.app.model.LibraryCommand
import com.gugugaga.app.model.applyLibraryCommand
import com.gugugaga.app.model.buildLibraryMenu
import com.gugugaga.app.model.isMenuOwnedChip
import com.gugugaga.app.model.libraryStatusLine
import com.gugugaga.app.model.deskGap
import com.gugugaga.app.model.deskPagePad
import com.gugugaga.app.model.DeskRow
import com.gugugaga.app.model.deskCardWidth
import com.gugugaga.app.model.deskWallColumns
import com.gugugaga.app.model.posterGridColumns
import com.gugugaga.app.model.posterTileWidth
import com.gugugaga.app.nav.Route
import com.gugugaga.app.player.EmbyQueueSource
import com.gugugaga.app.player.QUEUE_FIELDS
import com.gugugaga.app.player.QUEUE_LIMIT
import com.gugugaga.app.player.buildQueue
import com.gugugaga.app.player.startQueue
import com.gugugaga.ds.components.MenuEntry
import com.gugugaga.ds.components.MenuLabel
import com.gugugaga.ds.components.MenuSeparator
import com.gugugaga.ds.components.ToastTone
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import com.gugugaga.ds.focus.routeDefault
import com.gugugaga.ds.focus.focusKey
import com.gugugaga.ds.focus.focusZone
import com.gugugaga.ds.focus.ZoneRestore
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items as rowItems
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.gugugaga.app.data.ItemPages
import com.gugugaga.app.data.rememberDelayedFlag
import com.gugugaga.app.data.rememberImage
import com.gugugaga.app.data.rememberItemPages
import com.gugugaga.app.data.rememberQuery
import com.gugugaga.app.model.CardImageKind
import com.gugugaga.app.model.ArtSrc
import com.gugugaga.app.model.FilterGroupId
import com.gugugaga.app.model.LetterProbeCache
import com.gugugaga.app.model.ViewMode
import com.gugugaga.app.model.WallArtKind
import com.gugugaga.app.model.availableLetters
import com.gugugaga.app.model.cardTexts
import com.gugugaga.app.model.isFolderLike
import com.gugugaga.app.model.jsToFixed
import com.gugugaga.app.model.letterProbeStartDelay
import com.gugugaga.app.model.mergeQueries
import com.gugugaga.app.model.normalizeView
import com.gugugaga.app.model.openTarget
import com.gugugaga.app.model.panelSelected
import com.gugugaga.app.model.parseBrowserUrl
import com.gugugaga.app.model.patchBrowserSearch
import com.gugugaga.app.model.pairsToQueryString
import com.gugugaga.app.model.probeLetterAvailability
import com.gugugaga.app.model.remainingText
import com.gugugaga.app.model.skeletonCount
import com.gugugaga.app.model.tileCorner
import com.gugugaga.app.model.TileCorner
import com.gugugaga.app.model.tileMeta
import com.gugugaga.app.model.tileRating
import com.gugugaga.app.model.tileRatio
import com.gugugaga.app.model.tileTag
import com.gugugaga.app.model.wallArt
import com.gugugaga.app.model.wallArtKind
import com.gugugaga.app.model.wallColumns
import com.gugugaga.app.model.wallUiFor
import com.gugugaga.app.model.watchProgress
import com.gugugaga.app.settings.uiSettings
import com.gugugaga.core.ASCENDING
import com.gugugaga.core.AZ_LETTERS
import com.gugugaga.core.BaseItemDto
import com.gugugaga.core.DESCENDING
import com.gugugaga.core.DurationStyle
import com.gugugaga.core.formatRuntime
import com.gugugaga.core.DescribeOptions
import com.gugugaga.core.FilterScope
import com.gugugaga.core.ImageUrlOptions
import com.gugugaga.core.ItemsRequestOptions
import com.gugugaga.core.LibraryQuery
import com.gugugaga.core.applyAzJump
import com.gugugaga.core.availableFilterDefs
import com.gugugaga.core.clearFilters
import com.gugugaga.core.currentAzLetter
import com.gugugaga.core.describeEmbyError
import com.gugugaga.core.describeQuery
import com.gugugaga.core.isEmptyQuery
import com.gugugaga.core.itemImageUrl
import com.gugugaga.core.sortDef
import com.gugugaga.core.withSort
import com.gugugaga.ds.components.ArtImage
import com.gugugaga.ds.components.ArtProgress
import com.gugugaga.ds.components.Badge
import com.gugugaga.ds.components.ButtonSize
import com.gugugaga.ds.components.ButtonVariant
import com.gugugaga.ds.components.Chip
import com.gugugaga.ds.components.CornerBadge
import com.gugugaga.ds.components.CornerBadgeLabel
import com.gugugaga.ds.components.cornerBadgeSpec
import com.gugugaga.ds.components.FilterChip
import com.gugugaga.ds.components.GlassButton
import com.gugugaga.ds.components.GlassSurface
import com.gugugaga.ds.components.IconButton
import com.gugugaga.ds.components.LargeTitleHeader
import com.gugugaga.ds.components.Menu
import com.gugugaga.ds.components.MenuItem
import com.gugugaga.ds.components.OnArtPill
import com.gugugaga.ds.components.Option
import com.gugugaga.ds.components.SegmentedControl
import com.gugugaga.ds.components.Skeleton
import com.gugugaga.ds.components.SkeletonVariant
import com.gugugaga.ds.components.Spinner
import com.gugugaga.ds.components.Text
import com.gugugaga.ds.components.remSp
import com.gugugaga.ds.glass.MaterialName
import com.gugugaga.ds.glass.SceneAnchor
import com.gugugaga.ds.glass.sceneAnchor
import com.gugugaga.ds.icons.GuguIcon
import com.gugugaga.ds.icons.Icon
import com.gugugaga.ds.physics.PressKind
import com.gugugaga.ds.physics.focusRing
import com.gugugaga.ds.physics.pressGraphics
import com.gugugaga.ds.physics.pressHighlight
import com.gugugaga.ds.physics.pressable
import com.gugugaga.ds.physics.rememberPressState
import com.gugugaga.ds.theme.Dimens
import com.gugugaga.ds.theme.GuguTheme
import com.gugugaga.ds.theme.UiMode
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put


val LocalAutoOpenFilter = androidx.compose.runtime.compositionLocalOf { false }


internal const val AZ_RAIL_CLEARANCE = 16.0


data class BrowserDefaults(val sortBy: String, val sortOrder: String, val view: ViewMode)




data class ViewPrefs(val view: ViewMode? = null, val sortBy: String? = null, val sortOrder: String? = null)


private fun viewPrefsStoreKey(id: String) = "gugu.library.prefs.v2.$id"

fun loadViewPrefs(local: com.gugugaga.app.platform.LocalStore, id: String): ViewPrefs {
    val raw = local.get(viewPrefsStoreKey(id)) ?: return ViewPrefs()
    return try {
        val o = Json.parseToJsonElement(raw) as JsonObject
        fun s(k: String) = (o[k] as? JsonPrimitive)?.takeIf { it.isString }?.content
        ViewPrefs(
            normalizeView(s("view")), s("sortBy")?.takeIf { it in com.gugugaga.core.SORT_FIELDS },
            s("sortOrder")?.takeIf { it == ASCENDING || it == DESCENDING },
        )
    } catch (_: Exception) {
        ViewPrefs()
    }
}

fun saveViewPrefs(local: com.gugugaga.app.platform.LocalStore, id: String, patch: ViewPrefs) {
    val cur = loadViewPrefs(local, id)
    val next = ViewPrefs(patch.view ?: cur.view, patch.sortBy ?: cur.sortBy, patch.sortOrder ?: cur.sortOrder)
    local.set(
        viewPrefsStoreKey(id),
        buildJsonObject {
            next.view?.let { put("view", it.id) }
            next.sortBy?.let { put("sortBy", it) }
            next.sortOrder?.let { put("sortOrder", it) }
        }.toString(),
    )
}



private val VIEW_OPTIONS = listOf(
    Option(ViewMode.Wall, "通铺", GuguIcon.LayoutGrid),
    Option(ViewMode.Poster, "海报", GuguIcon.Image),
    Option(ViewMode.List, "列表", GuguIcon.ListVideo),
)

private class LetterSet(val letters: Set<String>?)


internal val letterProbeCache = LetterProbeCache()










@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MediaBrowser(
    title: String,
    base: LibraryQuery,
    kinds: List<String>,
    prefsKey: String,
    defaults: BrowserDefaults,
    search: String?,
    onSearchChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    hideGroups: List<FilterGroupId> = emptyList(),
    header: (@Composable () -> Unit)? = null,





    libraryHeader: (@Composable (more: @Composable () -> Unit) -> Unit)? = null,

    folderRows: Boolean = false,

    libraryStrip: (@Composable () -> Unit)? = null,
    lockedLabels: List<String> = emptyList(),
    embedded: Boolean = false,
    emptyTitle: String? = null,
    emptyDescription: String? = null,
) {
    val g = LocalGraph.current
    val d = GuguTheme.dimens
    val session = rememberSession() ?: return
    val autoOpenFilter = LocalAutoOpenFilter.current
    var filterOpen by remember { mutableStateOf(autoOpenFilter) }
    val filterAnchor = remember { SceneAnchor() }


    val parsed = remember(search) { parseBrowserUrl(search) }
    val prefs = remember(prefsKey) { loadViewPrefs(g.deps.local, prefsKey) }
    val view = parsed.view ?: prefs.view ?: defaults.view
    val userQuery = remember(parsed, prefs, defaults) {
        val urlSort = parsed.query.sortBy?.firstOrNull()
        val sortBy = urlSort ?: prefs.sortBy ?: defaults.sortBy
        val sortOrder = if (urlSort != null) (parsed.query.sortOrder ?: sortDef(urlSort).defaultOrder) else (prefs.sortOrder ?: defaults.sortOrder)
        parsed.query.copy(sortBy = listOf(sortBy), sortOrder = sortOrder)
    }
    val update: (LibraryQuery, ViewMode) -> Unit = { next, nextView ->
        onSearchChange(pairsToQueryString(patchBrowserSearch(search, next, nextView)))
        saveViewPrefs(g.deps.local, prefsKey, ViewPrefs(nextView, next.sortBy?.firstOrNull(), next.sortOrder))
    }


    val query = remember(base, userQuery) { mergeQueries(base, userQuery) }
    val scope = remember(base.parentId, kinds) { FilterScope(parentId = base.parentId, includeItemTypes = kinds.takeIf { it.isNotEmpty() }) }
    val pages = rememberItemPages(query)
    val dim = rememberDelayedFlag(pages.stale, 150, 120)
    val letter = currentAzLetter(userQuery)
    val userEmpty = isEmptyQuery(userQuery)
    val filterCount = panelSelected(userQuery)
    val prefixes = rememberQuery<LetterSet>("prefixes|${session.identity}|${scope.parentId ?: ""}|${kinds.joinToString(",")}", staleMs = 10 * 60_000L) { LetterSet(session.client.getNamePrefixes(scope)) }


    val prefixesReady = !prefixes.loading && !prefixes.fetching
    val prefixesKnown = !prefixes.data?.letters.isNullOrEmpty()
    val knownLetters = prefixes.data?.letters
    val probeKey = "letters|${session.identity}|${scope.parentId ?: ""}|${kinds.joinToString(",")}|${base.recursive}"
    var letterProbe by remember(probeKey) { mutableStateOf(letterProbeCache.get(probeKey)) }
    LaunchedEffect(probeKey, prefixesReady, prefixesKnown) {
        if (!prefixesReady || prefixesKnown) return@LaunchedEffect
        letterProbeCache.get(probeKey)?.let { letterProbe = it; return@LaunchedEffect }
        letterProbeStartDelay()
        val p = probeLetterAvailability(base) { q ->
            session.client.getItems(q.copy(limit = 1), ItemsRequestOptions(fields = emptyList(), enableImages = false, enableUserData = false)).totalRecordCount
        }
        letterProbeCache.put(probeKey, p)
        letterProbe = p
    }
    val letters: Set<String>? = if (prefixesKnown) knownLetters else availableLetters(letterProbe)
    val names = rememberEntityNames((userQuery.studioIds ?: emptyList()) + (userQuery.personIds ?: emptyList()))
    val chips = remember(userQuery, names) { describeQuery(userQuery, DescribeOptions(studios = names, persons = names)) }

    val onOpen: (BaseItemDto) -> Unit = { g.nav.navigate(openTarget(it)) }



    val player = rememberQueuePlayer(title, query)
    val starting = player.starting
    val startPlayback: (Boolean) -> Unit = player.start
    val libraryMode = libraryHeader != null && !embedded

    val menuChoice = LibraryChoice(userQuery, view)
    val menuEntries = buildLibraryMenu(menuChoice, canPlay = (pages.total ?: 0) > 0 && !starting)
    val onMenuCommand: (LibraryCommand) -> Unit = { cmd ->
        when (cmd) {
            LibraryCommand.PlayAll -> startPlayback(false)
            LibraryCommand.Shuffle -> startPlayback(true)
            else -> applyLibraryCommand(menuChoice, cmd)?.let { update(it.query, it.view) }
        }
    }


    val menuEntriesNow = androidx.compose.runtime.rememberUpdatedState(menuEntries)
    val menuCommandNow = androidx.compose.runtime.rememberUpdatedState(onMenuCommand)
    val moreButton: @Composable () -> Unit = remember { { LibraryMoreButton({ menuEntriesNow.value }, { menuCommandNow.value(it) }) } }


    if (libraryMode && d.isPhone) CornerTrailing { moreButton() }



    val desktopLibrary = libraryMode && d.mode == UiMode.Desktop
    if (desktopLibrary) {
        DesktopBarActions { moreButton() }
        if (libraryStrip != null) DesktopBarCenter { libraryStrip() }
    }
    if (libraryMode && d.isTv && libraryStrip != null) {


        CornerCenter { libraryStrip() }
        CornerTrailing { moreButton() }
    }
    val toolbar: @Composable () -> Unit = {
        BrowserToolbar(
            total = pages.total, userEmpty = userEmpty, view = view, onView = { update(userQuery, it) }, query = userQuery, kinds = kinds, filterCount = filterCount,
            filterAnchor = filterAnchor, filterOpen = filterOpen, onFilter = { filterOpen = !filterOpen }, onQuery = { update(it, view) }, onReroll = pages.refetch,
            onPlayAll = { startPlayback(false) }, onShuffle = { startPlayback(true) }, starting = starting, embedded = embedded,
        )
    }
    val heading: @Composable () -> Unit = {
        if (embedded) Text(title, style = GuguTheme.type.title, weight = FontWeight.Bold, modifier = Modifier.testTag("browser-title"))
        else if (libraryMode) {
            if (d.isTv) TvPageHeading(title, libraryStatusLine(pages.total, userQuery), bottom = d.r(1f), titleTag = "browser-title", captionTag = "browser-count")
            else Column(verticalArrangement = Arrangement.spacedBy(d.space1)) {
                if (d.mode == UiMode.Desktop) DesktopLibraryTitle(title)
                else LargeTitleHeader(title, Modifier.testTag("browser-title"))
                Text(libraryStatusLine(pages.total, userQuery), Modifier.testTag("browser-count"), color = GuguTheme.colors.textDim, weight = FontWeight.SemiBold, maxLines = 1)
            }
        }
        else LargeTitleHeader(title, Modifier.testTag("browser-title"))
    }

    val shownChips = if (libraryMode) chips.filter { !isMenuOwnedChip(it.id) } else chips
    val chipsRow: @Composable () -> Unit = {
        if (lockedLabels.isNotEmpty() || shownChips.isNotEmpty() || (!libraryMode && !userEmpty)) {
            FlowRow(Modifier.testTag("browser-chips"), horizontalArrangement = Arrangement.spacedBy(d.space2), verticalArrangement = Arrangement.spacedBy(d.space2)) {
                for (l in lockedLabels) androidx.compose.runtime.key(l) { Chip(l) }
                for (chip in shownChips) androidx.compose.runtime.key(chip.id) { FilterChip(chip.label, true, { update(chip.remove(userQuery), view) }, Modifier.testTag("chip-${chip.id}")) }

                if (shownChips.size > 1) BarPill { GlassButton("清除全部", { update(clearFilters(userQuery), view) }, Modifier.testTag("chips-clear-all"), size = ButtonSize.Sm, icon = GuguIcon.X) }
            }
        }
    }
    val azStrip: @Composable () -> Unit = {
        AzBar(letter, letters, vertical = false) { update(applyAzJump(userQuery, it), view) }
    }

    val body: BrowserBody = BrowserBody(pages, view, userEmpty, emptyTitle, emptyDescription, dim, onOpen, onClear = { update(clearFilters(userQuery), view) }, folderRows = folderRows)

    Box(modifier.then(if (embedded) Modifier else Modifier.fillMaxSize()).testTag(if (embedded) "browser-embedded" else "browser")) {
        if (embedded) {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(d.space3)) {
                heading()
                if (header != null) header()
                toolbar()
                chipsRow()
                azStrip()
                EmbeddedWall(body)
            }
        } else {
            WallPage(
                body,
                if (desktopLibrary) ({ DesktopLibraryHead(heading, { libraryHeader!!({}) }) }) else heading,
                if (desktopLibrary) null else if (libraryHeader != null) ({ libraryHeader(moreButton) }) else header,
                if (libraryMode) ({}) else toolbar, chipsRow, azStrip, pages,
            )


            if (!d.isPhone) {


                Box(Modifier.align(Alignment.CenterEnd).padding(end = d.space3 + d.safeX).then(if (d.isTv) Modifier.heightIn(max = (windowDp().height - 200.dp).coerceAtLeast(120.dp)) else Modifier).testTag("az-rail")) {
                    AzBar(letter, letters, vertical = true) { update(applyAzJump(userQuery, it), view) }
                }
            }
        }
        FilterPanel(filterOpen, { filterOpen = false }, scope, userQuery, { update(it, view) }, base, filterAnchor, hideGroups)
    }
}


private class BrowserBody(
    val pages: ItemPages,
    val view: ViewMode,
    val userEmpty: Boolean,
    val emptyTitle: String?,
    val emptyDescription: String?,
    val dim: Boolean,
    val onOpen: (BaseItemDto) -> Unit,
    val onClear: () -> Unit,
    val folderRows: Boolean = false,
)




fun browserCountLabel(total: Int, userEmpty: Boolean): String = if (userEmpty) "共 $total 个项目" else "筛选出 $total 个项目"







@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BrowserToolbar(
    total: Int?, userEmpty: Boolean, view: ViewMode, onView: (ViewMode) -> Unit, query: LibraryQuery, kinds: List<String>, filterCount: Int, filterAnchor: SceneAnchor,
    filterOpen: Boolean, onFilter: () -> Unit, onQuery: (LibraryQuery) -> Unit, onReroll: () -> Unit, onPlayAll: () -> Unit, onShuffle: () -> Unit, starting: Boolean,
    embedded: Boolean,
) {
    val d = GuguTheme.dimens
    val c = GuguTheme.colors
    val sortField = query.sortBy?.firstOrNull() ?: "SortName"
    val sortOrder = query.sortOrder ?: ASCENDING
    val sorts = remember(kinds) { availableFilterDefs(kinds.takeIf { it.isNotEmpty() }).sort }
    var sortOpen by remember { mutableStateOf(false) }
    var moreOpen by remember { mutableStateOf(false) }
    val sortAnchor = remember { SceneAnchor() }
    val moreAnchor = remember { SceneAnchor() }
    val compact = d.isPhone || embedded
    val size = if (compact) ButtonSize.Sm else ButtonSize.Md
    val random = sortField == "Random"
    val fieldLabel = sorts.firstOrNull { it.id == sortField }?.label ?: sortField
    val arrow = if (random) "" else if (sortOrder == ASCENDING) " ↑" else " ↓"
    val sortLabel = if (compact) "$fieldLabel$arrow" else "排序方式：$fieldLabel$arrow"
    val canPlay = (total ?: 0) > 0 && !starting


    val pill: @Composable (@Composable () -> Unit) -> Unit = { content -> BarPill { content() } }
    val row: @Composable () -> Unit = {
        if (total != null) Text(browserCountLabel(total, userEmpty), Modifier.padding(end = if (d.isTv) d.r(1.5f) else d.space1).testTag("browser-count"), color = c.textDim, weight = FontWeight.SemiBold, maxLines = 1)


        GlassButton(
            "全部播放", onPlayAll, Modifier.testTag("browser-play-all"),
            variant = ButtonVariant.Prominent, size = size, icon = GuguIcon.Play, enabled = canPlay,
        )
        pill { GlassButton("随机播放", onShuffle, Modifier.testTag("browser-shuffle"), size = size, icon = GuguIcon.Shuffle, enabled = canPlay) }
        pill { GlassButton(sortLabel, { sortOpen = !sortOpen }, Modifier.sceneAnchor(sortAnchor).testTag("browser-sort"), size = size, icon = GuguIcon.ArrowUpDown, pressed = sortOpen) }
        pill {


            GlassButton(
                if (filterCount > 0) "筛选 · $filterCount" else "筛选", onFilter, Modifier.sceneAnchor(filterAnchor).testTag("browser-filter"),
                variant = ButtonVariant.Secondary, size = size, icon = GuguIcon.SlidersHorizontal, pressed = (filterOpen && filterCount == 0) || filterCount > 0,
            )
        }
        pill { IconButton(GuguIcon.Ellipsis, "更多", { moreOpen = !moreOpen }, Modifier.sceneAnchor(moreAnchor).testTag("browser-overflow"), size = size, pressed = moreOpen) }
    }
    val sortItems = buildList<MenuEntry> {
        add(MenuLabel("排序方式"))
        for (s in sorts) add(MenuItem(s.label, { onQuery(withSort(query, s.id)) }, checked = s.id == sortField))
        add(MenuSeparator)
        if (random) {
            add(MenuItem("重新随机", onReroll, icon = GuguIcon.RefreshCw))
        } else {
            add(MenuLabel("顺序"))
            add(MenuItem("升序", { if (sortOrder != ASCENDING) onQuery(withSort(query, sortField, ASCENDING)) }, icon = GuguIcon.ChevronUp, checked = sortOrder == ASCENDING))
            add(MenuItem("降序", { if (sortOrder != DESCENDING) onQuery(withSort(query, sortField, DESCENDING)) }, icon = GuguIcon.ChevronDown, checked = sortOrder == DESCENDING))
        }
    }
    Menu(sortOpen, sortAnchor, { sortOpen = false }, sortItems)

    val viewItems = if (embedded) VIEW_OPTIONS.map { o -> MenuItem(o.label, { onView(o.value) }, icon = o.icon, checked = o.value == view) }
    else listOf(
        MenuItem("海报", { onView(ViewMode.Poster) }, icon = GuguIcon.LayoutGrid, checked = view != ViewMode.List),
        MenuItem("列表", { onView(ViewMode.List) }, icon = GuguIcon.ListVideo, checked = view == ViewMode.List),
    )
    Menu(moreOpen, moreAnchor, { moreOpen = false }, listOf<MenuEntry>(MenuLabel("显示方式")) + viewItems)
    if (compact) {



        Column(
            Modifier.fillMaxWidth().testTag("browser-toolbar"),
            verticalArrangement = Arrangement.spacedBy(d.space2),
        ) {
            FlowRow(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(d.space2, Alignment.Start),
                verticalArrangement = Arrangement.spacedBy(d.space2),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                if (total != null) {
                    Text(
                        browserCountLabel(total, userEmpty),
                        Modifier.padding(end = d.space1).testTag("browser-count"),
                        color = c.textDim,
                        weight = FontWeight.SemiBold,
                        maxLines = 1,
                        style = GuguTheme.type.caption,
                    )
                }

                GlassButton(
                    "全部播放", onPlayAll, Modifier.testTag("browser-play-all"),
                    variant = ButtonVariant.Prominent, size = size, icon = GuguIcon.Play, enabled = canPlay,
                )
            }
            FlowRow(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(d.space2, Alignment.Start),
                verticalArrangement = Arrangement.spacedBy(d.space2),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                pill { GlassButton("随机播放", onShuffle, Modifier.testTag("browser-shuffle"), size = size, icon = GuguIcon.Shuffle, enabled = canPlay) }
                pill { GlassButton(sortLabel, { sortOpen = !sortOpen }, Modifier.sceneAnchor(sortAnchor).testTag("browser-sort"), size = size, icon = GuguIcon.ArrowUpDown, pressed = sortOpen) }
                pill {
                    GlassButton(
                        if (filterCount > 0) "筛选 · $filterCount" else "筛选", onFilter, Modifier.sceneAnchor(filterAnchor).testTag("browser-filter"),
                        variant = ButtonVariant.Secondary, size = size, icon = GuguIcon.SlidersHorizontal, pressed = (filterOpen && filterCount == 0) || filterCount > 0,
                    )
                }
                pill { IconButton(GuguIcon.Ellipsis, "更多", { moreOpen = !moreOpen }, Modifier.sceneAnchor(moreAnchor).testTag("browser-overflow"), size = size, pressed = moreOpen) }
            }
        }
    } else {

        FlowRow(
            Modifier.fillMaxWidth().testTag("browser-toolbar"),
            horizontalArrangement = Arrangement.spacedBy(d.space3, if (d.isTv) Alignment.CenterHorizontally else Alignment.Start),
            verticalArrangement = Arrangement.spacedBy(d.space2),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) { row() }
    }
}








@Composable
fun AzBar(letter: String?, available: Set<String>?, vertical: Boolean, modifier: Modifier = Modifier, onPick: (String?) -> Unit) {
    val c = GuguTheme.colors
    val d = GuguTheme.dimens
    val letters = AZ_LETTERS.filter { available == null || it in available || it == letter }


    if (letters.size < 2 && letter == null) return
    @Composable
    fun Letter(l: String) {
        val on = letter == l
        val press = rememberPressState(PressKind.Button)
        Box(
            Modifier.focusKey("az-$l").then(if (vertical) Modifier.size(d.r(1.5f)) else Modifier.size(d.r(1.9f))).focusRing(press, CircleShape).pressGraphics(press).clip(CircleShape)
                .background(if (on) c.text.copy(alpha = 0.9f) else Color.Transparent, CircleShape).pressable(press, label = if (l == "#") "数字与符号" else "首字母 $l") { onPick(if (on) null else l) }
                .testTag("az-$l"),
            contentAlignment = Alignment.Center,
        ) { Text(l, color = if (on) c.bg else c.onGlassDim, weight = FontWeight.Bold, size = remSp(0.6875f), maxLines = 1, style = GuguTheme.type.tag) }
    }

    com.gugugaga.ds.focus.FocusZoneScope("az") { GlassSurface(modifier.focusZone("az", ZoneRestore.Last).testTag("az-bar"), material = MaterialName.Bar, radius = 999.dp) {
        if (vertical) {
            Column(Modifier.then(if (d.isTv) Modifier.verticalScroll(rememberScrollState()) else Modifier).padding(vertical = d.space1, horizontal = d.r(0.2f)), horizontalAlignment = Alignment.CenterHorizontally) {
                if (letter != null) AzAll { onPick(null) }
                for (l in letters) androidx.compose.runtime.key(l) { Letter(l) }
            }
        } else {
            LazyRow(Modifier.padding(horizontal = d.space1), contentPadding = PaddingValues(horizontal = d.space1), horizontalArrangement = Arrangement.spacedBy(d.r(0.1f)), verticalAlignment = Alignment.CenterVertically) {
                if (letter != null) item { AzAll { onPick(null) } }
                rowItems(letters, key = { it }) { l -> Letter(l) }
            }
        }
    } }
}

@Composable
private fun AzAll(onClick: () -> Unit) {
    val d = GuguTheme.dimens
    val press = rememberPressState(PressKind.Button)
    Text("全部", Modifier.pressable(press, label = "清除首字母", onClick = onClick).padding(horizontal = d.r(0.3f), vertical = d.r(0.2f)).testTag("az-all"), weight = FontWeight.Bold, style = GuguTheme.type.tag, maxLines = 1)
}




@Composable
private fun wallMin(art: WallArtKind): Dp {
    val d = GuguTheme.dimens
    val win = windowDp()
    val dims = if (wallUiFor(d.mode, win.width.value.toDouble()) != d.mode) Dimens.of(UiMode.Desktop, win.width, win.height) else d

    if (dims.mode == UiMode.Desktop) return deskCardWidth(if (art == WallArtKind.Backdrop) DeskRow.Wide else DeskRow.Poster, win.width.value.toDouble()).dp
    return if (art == WallArtKind.Backdrop) dims.wallMinBackdrop else dims.wallMinCover
}


@Composable
private fun desktopWallColumns(art: WallArtKind): Int? {
    val d = GuguTheme.dimens
    if (d.mode != UiMode.Desktop) return null
    return deskWallColumns(if (art == WallArtKind.Backdrop) DeskRow.Wide else DeskRow.Poster, windowDp().width.value.toDouble())
}






@Composable
fun posterGridSpec(): PosterGridSpec {
    val d = GuguTheme.dimens
    val win = windowDp()
    val w = win.width.value.toDouble()
    val rail = (d.space3 + d.r(1.9f)).value.toDouble()
    return when {
        d.isTv -> PosterGridSpec(minTile = d.r(6.2f).value.toDouble(), gap = d.r(1.05f).value.toDouble(), rowGap = d.r(1.1f).value.toDouble(), pad = (d.safeX.value + rail + d.r(1.05f).value).toDouble(), maxColumns = 7)

        d.mode == UiMode.Desktop -> PosterGridSpec(
            minTile = deskCardWidth(DeskRow.Poster, w), gap = deskGap(w), rowGap = 28.0,
            pad = deskPagePad(w), maxColumns = 10,
            fixedColumns = deskWallColumns(DeskRow.Poster, w),
            padEnd = rail + AZ_RAIL_CLEARANCE,
        )
        d.isPhone && win.width < 900.dp -> PosterGridSpec(minTile = 96.0, gap = 12.0, rowGap = 16.0, pad = (d.wallPad + d.safeX).value.toDouble(), maxColumns = 5, fixedColumns = if (isLandscape()) 5 else 3)
        else -> PosterGridSpec(minTile = 170.0, gap = 24.0, rowGap = 28.0, pad = maxOf(64.0, rail + 20.0), maxColumns = 7)
    }
}

@Composable
private fun WallPage(body: BrowserBody, heading: @Composable () -> Unit, header: (@Composable () -> Unit)?, toolbar: @Composable () -> Unit, chips: @Composable () -> Unit, az: @Composable () -> Unit, pages: ItemPages) {
    val d = GuguTheme.dimens
    val shell = LocalShell.current
    val ins = LocalPageInsets.current
    val density = LocalDensity.current
    val state = rememberLazyGridState()
    val isList = body.view == ViewMode.List

    val isStill = body.view == ViewMode.Still
    val winW = windowDp().width.value.toDouble()
    val spec = posterGridSpec().let {
        when {
            !isStill -> it
            d.mode == UiMode.Desktop -> stillGridSpec(it, isLandscape(), deskWallColumns(DeskRow.Wide, winW), deskCardWidth(DeskRow.Wide, winW))
            else -> stillGridSpec(it, isLandscape())
        }
    }
    val list = body.pages.items
    LaunchedEffect(state) {
        val th = with(density) { 8.dp.roundToPx() }
        val col = with(density) { 64.dp.roundToPx() }
        snapshotFlow { if (state.firstVisibleItemIndex > 0) Int.MAX_VALUE / 2 else state.firstVisibleItemScrollOffset }.collect { shell.onScroll(it, th, col) }
    }
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { shell.reset() } }

    LaunchedEffect(state, pages.hasNext, list.size, pages.stale) {
        if (!pages.hasNext || pages.stale) return@LaunchedEffect
        snapshotFlow { (state.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0) to state.layoutInfo.totalItemsCount }.collect { (last, total) -> if (total > 0 && last >= total - 14) pages.fetchNext() }
    }

    val key = remember(body.pages.items.firstOrNull()?.id) { body.pages.items.firstOrNull()?.id }
    var settledKey by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(key, pages.stale, pages.loading) {
        if (pages.stale || pages.loading) return@LaunchedEffect
        if (settledKey != null && settledKey != key) state.scrollToItem(0)
        settledKey = key
    }
    BoxWithConstraints(Modifier.fillMaxSize().testTag("browser-wall")) {
        val pad = spec.pad.dp
        val padEnd = spec.padEnd.dp
        val gap = spec.gap.dp
        val gapY = spec.rowGap.dp
        val content = (maxWidth - pad - padEnd).value.toDouble()

        val cols = if (body.folderRows) (if (d.isPhone) 1 else if (d.isTv) 2 else 3) else if (isList) 1 else posterGridColumns(content, spec)
        val tileW = posterTileWidth(content, cols, spec.gap).dp

        val caption = d.r(0.6f) + d.r(2.6f)
        val skeletons = skeletonCount(cols, maxHeight.value.toDouble(), (tileW.value * (if (isStill) 9f / 16f else 1.5f) + caption.value).toDouble(), gapY.value.toDouble())
        LazyVerticalGrid(
            GridCells.Fixed(cols),
            Modifier.fillMaxSize().testTag("browser-grid"),
            state = state,
            contentPadding = PaddingValues(start = pad, end = padEnd, top = ins.top, bottom = ins.bottom + d.space6),
            horizontalArrangement = Arrangement.spacedBy(if (body.folderRows) (if (d.isTv) 14.dp else if (d.isPhone) d.wallGap else 20.dp) else if (isList) d.wallGap else gap),
            verticalArrangement = Arrangement.spacedBy(if (body.folderRows) (if (d.isTv) 14.dp else d.wallGap) else if (isList) d.wallGap else gapY),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }, key = "head") {
                Column(Modifier.fillMaxWidth().then(if (d.isTv) Modifier.offset(x = -(pad - d.safeX - d.pagePad)) else Modifier).padding(bottom = if (isList) 0.dp else d.space1).testTag("browser-head"), verticalArrangement = Arrangement.spacedBy(if (d.isPhone) d.space2 else if (d.isTv) 0.dp else d.space4)) {
                    heading()

                    if (header != null) Box(Modifier.fillMaxWidth(), contentAlignment = if (d.isTv) Alignment.Center else Alignment.CenterStart) { header() }
                    toolbar()
                    chips()
                }
            }
            when {
                pages.error != null && list.isEmpty() -> item(span = { GridItemSpan(maxLineSpan) }, key = "error") {
                    EmptyBlock("加载失败", description = describeEmbyError(pages.error), icon = GuguIcon.TriangleAlert, testTag = "browser-error", action = { GlassButton("重试", pages.refetch, icon = GuguIcon.RefreshCw) })
                }
                pages.loading -> items(skeletons, key = { "sk$it" }) { if (isList) WallSkeleton(cover = true, list = true) else if (isStill) WallSkeleton(cover = false, list = false) else PosterSkeleton(tileW) }
                list.isEmpty() -> item(span = { GridItemSpan(maxLineSpan) }, key = "empty") { EmptyBody(body) }
                else -> itemsIndexed(list, key = { _, it -> it.id }, span = { _, _ -> GridItemSpan(1) }) { i, item ->

                    if (body.folderRows) {

                        Box(Modifier.alpha(if (body.dim) 0.55f else 1f).focusKey(item.id).routeDefault(i == 0)) { FolderRow(item) { body.onOpen(item) } }
                    } else if (isList) {
                        Box(Modifier.alpha(if (body.dim) 0.55f else 1f).focusKey(item.id).routeDefault(i == 0)) { ItemRow(item) { body.onOpen(item) } }
                    } else if (isStill) {

                        Box(Modifier.alpha(if (body.dim) 0.55f else 1f).routeDefault(i == 0)) { ThumbOf(item, { body.onOpen(item) }, Modifier.testTag("tile-${item.id}"), width = tileW) }
                    } else {

                        Box(Modifier.alpha(if (body.dim) 0.55f else 1f).routeDefault(i == 0)) { PosterOf(item, { body.onOpen(item) }, width = tileW, tag = "tile-${item.id}") }
                    }
                }
            }
            if (list.isNotEmpty()) item(span = { GridItemSpan(maxLineSpan) }, key = "foot") { BrowserFoot(pages) }
        }
    }
}





internal fun stillGridSpec(base: PosterGridSpec, landscape: Boolean, desktopColumns: Int? = null, desktopTile: Double? = null): PosterGridSpec = when {
    desktopColumns != null && desktopTile != null -> base.copy(minTile = desktopTile, fixedColumns = desktopColumns, maxColumns = desktopColumns)
    base.fixedColumns != null && base.minTile < 120.0 -> base.copy(minTile = 150.0, fixedColumns = if (landscape) 3 else 2, maxColumns = 3)
    else -> base.copy(minTile = base.minTile * 1.9, fixedColumns = null, maxColumns = 4)
}


@Composable
private fun PosterSkeleton(width: Dp) {
    val d = GuguTheme.dimens
    Column(Modifier.width(width), verticalArrangement = Arrangement.spacedBy(d.r(0.6f))) {
        Skeleton(SkeletonVariant.Poster, Modifier.fillMaxWidth())
        Column(verticalArrangement = Arrangement.spacedBy(d.r(0.35f))) {
            Box(Modifier.fillMaxWidth(0.75f)) { Skeleton(SkeletonVariant.Text) }
            Box(Modifier.fillMaxWidth(0.35f)) { Skeleton(SkeletonVariant.Text) }
        }
    }
}

@Composable
private fun EmptyBody(body: BrowserBody) {
    EmptyBlock(
        if (body.userEmpty) (body.emptyTitle ?: "这里还没有内容") else "没有符合条件的内容", description = if (body.userEmpty) body.emptyDescription else "试试放宽条件，或清除筛选。", testTag = "browser-empty",
        action = if (!body.userEmpty) ({ GlassButton("清除全部条件", body.onClear, Modifier.testTag("browser-clear")) }) else null,
    )
}

@Composable
private fun BrowserFoot(pages: ItemPages) {
    val d = GuguTheme.dimens
    val c = GuguTheme.colors
    Row(Modifier.fillMaxWidth().padding(vertical = d.space4).testTag("browser-foot"), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        when {
            pages.loadingMore -> { Spinner(d.r(1f), c.textDim); Text("  正在加载更多…", color = c.textDim, style = GuguTheme.type.caption) }
            pages.random -> Text("随机排序仅展示 ${pages.items.size} 项", color = c.textDim, style = GuguTheme.type.caption)
            pages.hasNext -> BarPill { GlassButton("加载更多", pages.fetchNext, Modifier.testTag("browser-more"), size = ButtonSize.Sm) }
            pages.total != null -> Text("已显示全部 ${pages.total} 项", color = c.textDim, style = GuguTheme.type.caption)
        }
    }
}


@Composable
private fun EmbeddedWall(body: BrowserBody) {
    val d = GuguTheme.dimens
    val pages = body.pages
    val landscape = isLandscape()
    val art = wallArtKind(landscape, body.view == ViewMode.Poster)
    val cover = body.view == ViewMode.Poster || art == WallArtKind.Cover
    val min = if (body.view == ViewMode.List) d.r(24f) else wallMin(art)
    val fixed = if (body.view == ViewMode.List) 1 else desktopWallColumns(art)
    when {
        pages.error != null && pages.items.isEmpty() -> EmptyBlock("加载失败", description = describeEmbyError(pages.error), icon = GuguIcon.TriangleAlert, testTag = "browser-error", action = { GlassButton("重试", pages.refetch, icon = GuguIcon.RefreshCw) })
        pages.loading -> com.gugugaga.ds.components.Wall(Modifier.fillMaxWidth().testTag("browser-skeleton"), minCell = min, fixedColumns = fixed) { repeat(6) { WallSkeleton(cover, body.view == ViewMode.List) } }
        pages.items.isEmpty() -> EmptyBody(body)
        else -> {
            com.gugugaga.ds.components.Wall(Modifier.fillMaxWidth().alpha(if (body.dim) 0.55f else 1f).testTag("browser-grid"), minCell = min, fixedColumns = fixed) {
                for (item in pages.items) androidx.compose.runtime.key(item.id) {
                    if (body.view == ViewMode.List) ItemRow(item) { body.onOpen(item) } else WallTile(item, cover, art) { body.onOpen(item) }
                }
            }
            BrowserFoot(pages)
        }
    }
}

@Composable
private fun WallSkeleton(cover: Boolean, list: Boolean) {
    if (list) Box(Modifier.fillMaxWidth().height(GuguTheme.dimens.r(6f))) { Skeleton(SkeletonVariant.Rect, Modifier.fillMaxSize()) }
    else Skeleton(if (cover) SkeletonVariant.Poster else SkeletonVariant.Thumb, Modifier.fillMaxWidth())
}






@Composable
fun WallTile(item: BaseItemDto, cover: Boolean, art: WallArtKind, onOpen: () -> Unit) {
    val c = GuguTheme.colors
    val d = GuguTheme.dimens
    val client = rememberClient() ?: return
    val contextMenu = LocalItemContextMenu.current
    val density = LocalDensity.current.density
    val wall = remember(item, client) { wallArt(item, { it2, kind, w -> client.itemImage(it2, kind, cardImageOptions(CardImageKind.Core(kind)).copy(maxWidth = w)) }) }
    val pick: (ArtSrc?) -> String? = { a -> a?.let { if (density >= 1.5f) it.src2x ?: it.src else it.src } }
    val wide = if (!cover && art == WallArtKind.Backdrop && wall.backdrop != null && wall.backdrop.src != wall.cover?.src) wall.backdrop else null
    val image = rememberImage(pick(wide ?: wall.cover))
    val (title) = cardTexts(item)
    val meta = tileMeta(item)
    val tag = tileTag(item)
    val rating = tileRating(item)
    val corner = tileCorner(item)
    val progress = watchProgress(item)
    val press = rememberPressState(PressKind.Card)
    val shape = RoundedCornerShape(d.radiusMd)
    val ratio = if (wide != null || (!cover && art == WallArtKind.Backdrop)) 16f / 9f else 2f / 3f
    val onLong = if (contextMenu != null) ({ contextMenu.open(item) }) else null

    BoxWithConstraints(
        Modifier.fillMaxWidth().aspectRatio(ratio).testTag("tile-${item.id}")
            .focusRing(press, shape, lift = 0.67f).pressGraphics(press).clip(shape).background(c.bg2).pressHighlight(press, shape)
            .pressable(press, label = if (meta.isNotEmpty()) "$title，$meta" else title, onClick = onOpen, onLongClick = onLong),
    ) {
        val spec = cornerBadgeSpec(maxWidth)
        ArtImage(image, title, Modifier.fillMaxSize())
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().aspectRatio(if (ratio > 1f) 3.6f else 2.4f).background(Brush.verticalGradient(listOf(Color.Transparent, Color(6, 6, 10).copy(alpha = 0.72f)))))
        if (tag != null) OnArtPill(tag, Modifier.align(Alignment.TopStart).padding(d.r(0.5f)), small = true)
        when (corner) {
            TileCorner.Seen -> CornerBadge(null, true, maxWidth, Modifier.align(Alignment.TopEnd).padding(spec.inset))
            is TileCorner.Count -> CornerBadgeLabel(corner.text, maxWidth, Modifier.align(Alignment.TopEnd).padding(spec.inset))
            null -> Unit
        }
        Row(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(start = d.r(0.6f), end = d.r(0.6f), bottom = if (progress != null) d.r(0.9f) else d.r(0.5f)), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(d.r(0.5f))) {
            if (rating != null) Text(rating, color = Color.White, weight = FontWeight.ExtraBold, style = GuguTheme.type.title, maxLines = 1)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(d.r(0.05f))) {
                Text(title, color = Color.White, weight = FontWeight.Bold, maxLines = 1)
                if (meta.isNotEmpty()) Text(meta, color = Color.White.copy(alpha = 0.75f), style = GuguTheme.type.caption, maxLines = 1)
            }
        }
        if (progress != null) ArtProgress(progress.toFloat(), Modifier.align(Alignment.BottomCenter).padding(d.r(0.5f)))
    }
}


@Composable
fun ItemRow(item: BaseItemDto, onOpen: () -> Unit) {
    val c = GuguTheme.colors
    val d = GuguTheme.dimens
    val ctx = rememberUrlContext()
    val contextMenu = LocalItemContextMenu.current
    val image = rememberImage(ctx?.let { itemImageUrl(it, item, com.gugugaga.core.ImageKind.Poster, com.gugugaga.app.media.ImageSizes.options(com.gugugaga.app.media.ImagePurpose.ListThumb)) })
    val (title, subtitle) = cardTexts(item)
    val progress = watchProgress(item)
    val facts = listOfNotNull(
        item.officialRating?.takeIf { it.isNotEmpty() }, item.runTimeTicks?.takeIf { it != 0L }?.let { formatRuntime(it, DurationStyle.Zh) },
        if (item.type == "Series") item.userData?.unplayedItemCount?.takeIf { it > 0 }?.let { "$it 集未看" } else null, remainingText(item),
    )
    val watched = item.userData?.played == true && (item.userData?.unplayedItemCount ?: 0) == 0
    val press = rememberPressState(PressKind.Card)
    val shape = RoundedCornerShape(d.radiusMd)
    val onLongRow = if (contextMenu != null) ({ contextMenu.open(item) }) else null
    Row(
        Modifier.fillMaxWidth().testTag("row-${item.id}").focusRing(press, shape, lift = 0.67f).pressGraphics(press).clip(shape).background(c.fill1, shape).pressHighlight(press, shape)
            .pressable(press, label = if (subtitle != null) "$title，$subtitle" else title, onClick = onOpen, onLongClick = onLongRow).padding(d.space2),
        horizontalArrangement = Arrangement.spacedBy(d.space3), verticalAlignment = Alignment.Top,
    ) {
        Box(Modifier.width(d.r(4f)).aspectRatio(2f / 3f).clip(RoundedCornerShape(d.radiusSm)).background(c.bg2)) { ArtImage(image, title, Modifier.fillMaxSize()) }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(d.r(0.2f))) {
            Text(title, weight = FontWeight.Bold, maxLines = 1)
            Row(horizontalArrangement = Arrangement.spacedBy(d.space2), verticalAlignment = Alignment.CenterVertically) {
                if (subtitle != null) Text(subtitle, color = c.textDim, style = GuguTheme.type.caption, maxLines = 1)
                item.communityRating?.takeIf { it > 0 }?.let {
                    Icon(GuguIcon.Star, c.rating, d.r(0.8f), filled = true, strokeWidth = 1.4f)
                    Text(jsToFixed(it, 1), color = c.textDim, style = GuguTheme.type.caption)
                }
                for (f in facts) androidx.compose.runtime.key(f) { Text(f, color = c.textDim, style = GuguTheme.type.caption, maxLines = 1) }
            }
            if (!item.overview.isNullOrEmpty()) Text(item.overview!!, color = c.textFaint, style = GuguTheme.type.caption, maxLines = 2)
            if (progress != null) ArtProgress(progress.toFloat(), Modifier.fillMaxWidth(0.5f))
        }
        if (watched) Icon(GuguIcon.Check, c.textDim, d.r(1.2f), strokeWidth = 3f)
    }
}

