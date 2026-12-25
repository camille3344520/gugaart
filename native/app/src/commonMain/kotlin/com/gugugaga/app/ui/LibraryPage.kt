package com.gugugaga.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.gugugaga.app.data.rememberDelayedFlag
import com.gugugaga.app.data.rememberImage
import com.gugugaga.app.data.rememberQuery
import com.gugugaga.app.model.GenreEntry
import com.gugugaga.app.model.LibraryChoice
import com.gugugaga.app.model.LibraryCommand
import com.gugugaga.app.model.LibraryMenuScope
import com.gugugaga.app.model.buildLibraryMenu
import com.gugugaga.app.model.GenreTile
import com.gugugaga.app.model.LibraryTab
import com.gugugaga.app.model.LibraryTabSpec
import com.gugugaga.app.model.libraryTabOf
import com.gugugaga.app.model.libraryTabs
import com.gugugaga.app.model.tabListing
import com.gugugaga.app.model.tabQuery
import com.gugugaga.app.model.tagHref
import com.gugugaga.ds.components.LargeTitleHeader
import com.gugugaga.app.model.LibraryMode
import com.gugugaga.app.model.MODE_PARAM
import com.gugugaga.app.model.TypeTab
import com.gugugaga.app.model.ViewMode
import com.gugugaga.app.model.baseQueryFor
import com.gugugaga.app.model.describeBrowse
import com.gugugaga.app.model.genreHref
import com.gugugaga.app.model.genreTiles
import com.gugugaga.app.model.genresHaveNoCounts
import com.gugugaga.app.model.isFolderLike
import com.gugugaga.app.model.libraryModeOf
import com.gugugaga.app.model.listingFor
import com.gugugaga.app.model.pairsToQueryString
import com.gugugaga.app.model.profileFor
import com.gugugaga.app.model.queryValue
import com.gugugaga.app.model.wallPlaceholderHue
import com.gugugaga.app.nav.Route
import com.gugugaga.core.BaseItemDto
import com.gugugaga.core.itemImageUrl
import com.gugugaga.ds.components.ArtImage
import com.gugugaga.core.LibraryQuery
import com.gugugaga.core.ItemsRequestOptions
import com.gugugaga.core.describeEmbyError
import com.gugugaga.core.parseQueryString
import com.gugugaga.ds.components.ButtonSize
import com.gugugaga.ds.components.GlassButton
import com.gugugaga.ds.components.Option
import com.gugugaga.ds.components.SegmentedControl
import com.gugugaga.ds.components.Skeleton
import com.gugugaga.ds.components.SkeletonVariant
import com.gugugaga.ds.components.Tabs
import com.gugugaga.ds.components.TabsVariant
import com.gugugaga.ds.components.Text
import com.gugugaga.ds.components.Wall
import com.gugugaga.ds.icons.GuguIcon
import com.gugugaga.ds.icons.Icon
import com.gugugaga.ds.physics.PressKind
import com.gugugaga.ds.physics.focusRing
import com.gugugaga.ds.physics.pressGraphics
import com.gugugaga.ds.physics.pressHighlight
import com.gugugaga.ds.physics.pressable
import com.gugugaga.ds.physics.rememberPressState
import com.gugugaga.ds.theme.ColorMath
import com.gugugaga.ds.theme.GuguTheme
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.sync.withPermit
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive














@Composable
fun LibraryPage(route: Route.Library) {
    val g = LocalGraph.current
    val d = GuguTheme.dimens
    val session = rememberSession() ?: return
    val id = route.id

    UsePageWash()
    val info = rememberQuery("library|${session.identity}|$id", staleMs = 5 * 60_000L, keepPrevious = false) {
        session.client.getItem(id, ItemsRequestOptions(fields = listOf("ChildCount"), enableImages = false, enableUserData = false))
    }


    val item: BaseItemDto? = info.data ?: g.queries.cachedItem(id)
    val showSkeleton = rememberDelayedFlag(info.loading)

    if (item == null) {
        if (info.error != null) {
            Page(Modifier.testTag("library-error")) {
                EmptyBlock(
                    "无法打开此媒体库", description = describeEmbyError(info.error), icon = GuguIcon.TriangleAlert,

                    action = { BarPill { GlassButton("重试", info.refetch, icon = GuguIcon.RefreshCw); GlassButton("回到首页", { g.nav.navigate(Route.Home) }) } },
                )
            }
        } else {
            Page(Modifier.testTag("library-skeleton")) {
                Column(Modifier.fillMaxWidth().padding(top = d.space5), verticalArrangement = Arrangement.spacedBy(d.space4)) {
                    Box(Modifier.fillMaxWidth(0.3f)) { Skeleton(SkeletonVariant.Text, immediate = showSkeleton) }
                    Wall(Modifier.fillMaxWidth(), minCell = d.wallMinCover) { repeat(12) { Skeleton(SkeletonVariant.Poster, immediate = showSkeleton) } }
                }
            }
        }
        return
    }

    if (item.type != null && !isFolderLike(item.type)) {
        LaunchedEffect(item.id) { g.nav.replace(Route.Item(item.id)) }
        Splash()
        return
    }
    val profile = remember(item.collectionType) { profileFor(item.collectionType) }
    val tabs = remember(item.collectionType) { libraryTabs(item.collectionType) }
    val tab = libraryTabOf(queryValue(route.query, MODE_PARAM), item.collectionType, queryValue(route.query, "flat") == "1")


    val setTab = { next: LibraryTab -> if (next != tab) g.nav.replace(Route.Library(id, tabQuery(next))) }
    val switcher: @Composable () -> Unit = { LibraryTabStrip(tabs, tab, setTab) }


    if (d.isPhone) CornerCenter { Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { switcher() } }
    val onSearch = { q: String -> g.nav.replace(Route.Library(id, q.ifEmpty { null })) }
    when (tab) {
        LibraryTab.Genre -> GroupView(GroupKind.Genre, id, item.name, listingFor(LibraryMode.All, profile).kinds, switcher)
        LibraryTab.Tags -> GroupView(GroupKind.Tag, id, item.name, listingFor(LibraryMode.All, profile).kinds, switcher)
        LibraryTab.Folder -> {
            val listing = remember(profile) { listingFor(LibraryMode.Folder, profile) }
            val base = remember(id, listing) { baseQueryFor(id, listing) }
            val defaults = remember(profile) { BrowserDefaults(profile.sortBy, profile.sortOrder, profile.view) }
            MediaBrowser(
                title = item.name, base = base, kinds = listing.kinds, prefsKey = "library:$id:${LibraryMode.Folder.id}", defaults = defaults,
                search = route.query, onSearchChange = onSearch, emptyTitle = "这个文件夹是空的", folderRows = true, libraryStrip = switcher,
                libraryHeader = { more ->


                    val deskHead = d.mode == com.gugugaga.ds.theme.UiMode.Desktop
                    Column(if (deskHead) Modifier else Modifier.fillMaxWidth(), horizontalAlignment = if (d.isTv || deskHead) Alignment.CenterHorizontally else Alignment.Start, verticalArrangement = Arrangement.spacedBy(d.space3)) {
                        if (!d.isPhone && !deskHead) LibraryHeaderRow(switcher, more)
                        FolderCrumbs(item)
                    }
                },
            )
        }
        else -> {
            val listing = remember(tab, id, item.collectionType) { tabListing(tab, id, item.collectionType)!! }
            val defaults = remember(listing, profile) { BrowserDefaults(listing.sortBy, listing.sortOrder, profile.view) }
            MediaBrowser(
                title = item.name, base = listing.base, kinds = listing.kinds, prefsKey = "library:$id:${listing.prefsSuffix}", defaults = defaults,
                search = route.query, onSearchChange = onSearch, lockedLabels = listing.locked, emptyTitle = listing.emptyTitle, libraryStrip = switcher,

                libraryHeader = { more -> if (!d.isPhone && d.mode != com.gugugaga.ds.theme.UiMode.Desktop) LibraryHeaderRow(switcher, more) },
            )
        }
    }
}





@Composable
fun LibraryTabStrip(tabs: List<LibraryTabSpec>, selected: LibraryTab, onSelect: (LibraryTab) -> Unit) {
    val d = GuguTheme.dimens


    if (d.mode == com.gugugaga.ds.theme.UiMode.Desktop) SegmentedControl(tabs.map { Option(it.tab, it.label) }, selected, onSelect, Modifier.width(if (windowDp().width < 900.dp) 180.dp else 264.dp).height(36.dp).testTag("library-modes"), scrollable = false)

    else if (d.isTv) SegmentedControl(tabs.map { Option(it.tab, it.label) }, selected, onSelect, Modifier.width(d.r(19.7f)).testTag("library-modes"), block = tabs.size <= 4)
    else SegmentedControl(tabs.map { Option(it.tab, it.label) }, selected, onSelect, Modifier.testTag("library-modes"), block = false, compact = d.isPhone)
}






@Composable
private fun FolderCrumbs(item: BaseItemDto) {
    val g = LocalGraph.current
    val c = GuguTheme.colors
    val d = GuguTheme.dimens
    val session = rememberSession() ?: return
    val ancestors = rememberQuery("ancestors|${session.identity}|${item.id}", staleMs = 10 * 60_000L) { session.client.getAncestors(item.id) }
    val chain = remember(ancestors.data, item.id) {
        val seen = hashSetOf(item.id)
        (ancestors.data ?: emptyList()).filter { isFolderLike(it.type) && seen.add(it.id) }.reversed()
    }
    if (chain.isEmpty()) return
    Row(Modifier.testTag("library-crumbs"), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(d.r(0.3f))) {
        for (a in chain) androidx.compose.runtime.key(a.id) {
            val press = rememberPressState(PressKind.Button)
            Text(a.name, Modifier.pressable(press, label = a.name) { g.nav.navigate(Route.Library(a.id)) }.padding(vertical = d.space1), color = c.textDim, weight = FontWeight.SemiBold, maxLines = 1)
            Icon(GuguIcon.ChevronRight, c.textFaint, d.r(0.9f))
        }
        Text(item.name, weight = FontWeight.Bold, maxLines = 1)
    }
}




enum class GroupKind(val endpoint: String, val tagPrefix: String, val emptyTitle: String, val emptyHint: String, val unit: String) {
    Genre("/Genres", "genre", "这个媒体库还没有类型信息", "Emby 还没有为这里的内容整理出类型。", "个类型"),
    Tag("/Tags", "tag", "这个媒体库还没有标签", "给内容加上标签后，会按标签出现在这里。", "个标签"),
}






@Composable
private fun GroupView(kind: GroupKind, libraryId: String, title: String, kinds: List<String>, header: @Composable () -> Unit) {
    val g = LocalGraph.current
    val d = GuguTheme.dimens
    val session = rememberSession() ?: return
    val client = session.client
    val groups = rememberQuery<List<GenreEntry>>("${kind.tagPrefix}s|${session.identity}|$libraryId|${kinds.joinToString(",")}", staleMs = 10 * 60_000L) {
        val res = client.getJson(
            kind.endpoint,
            linkedMapOf<String, Any?>(
                "UserId" to client.requireUserId(), "ParentId" to libraryId, "IncludeItemTypes" to kinds.takeIf { it.isNotEmpty() }, "Recursive" to true,
                "SortBy" to "SortName", "SortOrder" to "Ascending", "Fields" to listOf("ItemCounts"), "EnableImages" to false, "EnableUserData" to false,
            ),
        )
        ((res as? JsonObject)?.get("Items") as? JsonArray)?.mapNotNull { e ->
            val o = e as? JsonObject ?: return@mapNotNull null
            fun n(k: String) = (o[k] as? JsonPrimitive)?.content?.toDoubleOrNull()?.toInt()
            GenreEntry((o["Name"] as? JsonPrimitive)?.content ?: return@mapNotNull null, n("MovieCount"), n("SeriesCount"), n("ChildCount"), n("RecursiveItemCount"))
        } ?: emptyList()
    }

    val entries = groups.data ?: emptyList()
    val noCounts = genresHaveNoCounts(entries)
    val counted = rememberQuery<Map<String, Int>>(if (noCounts) "group-counts|${session.identity}|$libraryId|${kind.tagPrefix}|${kinds.joinToString(",")}" else null, staleMs = 10 * 60_000L) {
        val gate = kotlinx.coroutines.sync.Semaphore(4)
        kotlinx.coroutines.coroutineScope {
            entries.map { e ->
                async {
                    gate.withPermit {
                        val q = LibraryQuery(
                            parentId = libraryId, includeItemTypes = kinds.takeIf { it.isNotEmpty() }, recursive = true, limit = 0,
                            genres = if (kind == GroupKind.Genre) listOf(e.name) else null, tags = if (kind == GroupKind.Tag) listOf(e.name) else null,
                        )
                        e.name to client.getItems(q, ItemsRequestOptions(fields = emptyList(), enableImages = false, enableUserData = false)).totalRecordCount
                    }
                }
            }.awaitAll().toMap()
        }
    }


    val coverCount = if (d.mode == com.gugugaga.ds.theme.UiMode.Desktop) 4 else 3

    val coverSeed = remember { com.gugugaga.app.media.newCoverSeed() }
    val covers = rememberQuery<Map<String, List<String>>>(
        if (entries.isNotEmpty()) "group-covers|${session.identity}|$libraryId|${kind.tagPrefix}|${kinds.joinToString(",")}|$coverCount|$coverSeed" else null, staleMs = 10 * 60_000L,
    ) {
        val gate = kotlinx.coroutines.sync.Semaphore(4)
        val ctx = client.urlContext
        kotlinx.coroutines.coroutineScope {
            entries.map { e ->
                async {
                    gate.withPermit {
                        val q = LibraryQuery(
                            parentId = libraryId, includeItemTypes = kinds.takeIf { it.isNotEmpty() }, recursive = true, limit = coverCount, sortBy = listOf("Random"),
                            genres = if (kind == GroupKind.Genre) listOf(e.name) else null, tags = if (kind == GroupKind.Tag) listOf(e.name) else null,
                        )
                        val items = runCatching { client.getItems(q, ItemsRequestOptions(fields = emptyList(), enableUserData = false)).items }.getOrDefault(emptyList())
                        e.name to items.mapNotNull { itemImageUrl(ctx, it, com.gugugaga.core.ImageKind.Poster, com.gugugaga.app.media.ImageSizes.options(com.gugugaga.app.media.ImagePurpose.ListThumb)) }
                    }
                }
            }.awaitAll().toMap()
        }
    }
    val tiles = remember(entries, counted.data, kinds) {
        val c = counted.data
        genreTiles(if (c == null) entries else entries.map { it.copy(childCount = c[it.name]) }, kinds, keepUncounted = noCounts && c == null)
    }

    val playQuery = remember(libraryId, kinds) {
        LibraryQuery(parentId = libraryId, includeItemTypes = kinds.takeIf { it.isNotEmpty() }, recursive = true, sortBy = listOf("SortName"), sortOrder = "Ascending")
    }
    val player = rememberQueuePlayer(title, playQuery)
    val menu = buildLibraryMenu(LibraryChoice(LibraryQuery(), ViewMode.Poster), canPlay = tiles.isNotEmpty() && !player.starting, scope = LibraryMenuScope.PlayOnly)
    val onCommand: (LibraryCommand) -> Unit = { cmd ->
        when (cmd) {
            LibraryCommand.PlayAll -> player.start(false)
            LibraryCommand.Shuffle -> player.start(true)
            else -> Unit
        }
    }
    val pageTag = if (kind == GroupKind.Genre) "library-genres" else "library-tags"
    if (d.isTv) {

        CornerCenter { header() }
        CornerTrailing { LibraryMoreButton({ menu }, onCommand) }
    }
    val href = { name: String -> if (kind == GroupKind.Genre) genreHref(libraryId, name) else tagHref(libraryId, name) }
    val desktop = d.mode == com.gugugaga.ds.theme.UiMode.Desktop

    if (desktop) {
        DesktopBarActions { LibraryMoreButton({ menu }, onCommand) }
        DesktopBarCenter { header() }
    }
    Page(Modifier.testTag(pageTag)) {


        Column(Modifier.fillMaxWidth().padding(top = d.space2), verticalArrangement = Arrangement.spacedBy(if (d.isPhone) d.space3 else d.space4)) {
            val titleBlock: @Composable () -> Unit = {
                if (d.isTv) TvPageHeading(title, if (tiles.isNotEmpty()) "共 ${tiles.size} ${kind.unit}" else null, titleTag = "browser-title", captionTag = "group-count")
                else Column(verticalArrangement = Arrangement.spacedBy(d.space1)) {
                    if (desktop) DesktopLibraryTitle(title) else LargeTitleHeader(title, Modifier.testTag("browser-title"))
                    if (tiles.isNotEmpty()) Text("共 ${tiles.size} ${kind.unit}", color = GuguTheme.colors.textDim, weight = FontWeight.SemiBold, modifier = Modifier.testTag("group-count"))
                }
            }
            if (desktop) Box(Modifier.padding(horizontal = d.wallPad)) { DesktopLibraryHead(titleBlock, {}, wall = false) }
            else {
                titleBlock()

                if (d.isPhone) CornerTrailing { LibraryMoreButton({ menu }, onCommand) } else LibraryHeaderRow(header, { LibraryMoreButton({ menu }, onCommand) })
            }
            when {
                groups.data == null && groups.error != null -> EmptyBlock("加载失败", description = describeEmbyError(groups.error), action = { GlassButton("重试", groups.refetch) })
                groups.loading -> Wall(Modifier.fillMaxWidth(), minCell = d.r(12f), fixedColumns = if (d.isPhone) 2 else null) { repeat(12) { Skeleton(SkeletonVariant.Thumb, Modifier.fillMaxWidth()) } }
                tiles.isEmpty() -> EmptyBlock(kind.emptyTitle, description = kind.emptyHint, testTag = "group-empty")

                d.isPhone -> Column(Modifier.fillMaxWidth().testTag("${kind.tagPrefix}-grid"), verticalArrangement = Arrangement.spacedBy(d.space3)) {
                    for (pair in tiles.chunked(2)) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(d.space3)) {
                        for (t in pair) androidx.compose.runtime.key(t.name) {
                            Box(Modifier.weight(1f)) { GenreCard(t, "${kind.tagPrefix}-${t.name}", if (kind == GroupKind.Tag) "#${t.name}" else t.name, covers = covers.data?.get(t.name).orEmpty()) { g.nav.navigate(href(t.name)) } }
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }

                d.isTv -> CardGrid(Modifier.fillMaxWidth().testTag("${kind.tagPrefix}-grid"), fixedColumns = 4, gap = GENRE_TV_GAP, gapY = GENRE_TV_GAP, verticalPadding = 0.dp) {
                    for (t in tiles) androidx.compose.runtime.key(t.name) {
                        GenreCard(t, "${kind.tagPrefix}-${t.name}", if (kind == GroupKind.Tag) "#${t.name}" else t.name, covers = covers.data?.get(t.name).orEmpty()) { g.nav.navigate(href(t.name)) }
                    }
                }

                else -> CardGrid(Modifier.fillMaxWidth().padding(d.wallPad).testTag("${kind.tagPrefix}-grid"), fixedColumns = 4, gap = GENRE_DESKTOP_GAP, gapY = GENRE_DESKTOP_GAP, verticalPadding = 0.dp) {
                    for (t in tiles) androidx.compose.runtime.key(t.name) {
                        GenreCard(t, "${kind.tagPrefix}-${t.name}", if (kind == GroupKind.Tag) "#${t.name}" else t.name, covers = covers.data?.get(t.name).orEmpty()) { g.nav.navigate(href(t.name)) }
                    }
                }
            }
        }
    }
}





@Composable
internal fun FolderRow(item: BaseItemDto, onOpen: () -> Unit) {
    val c = GuguTheme.colors
    val d = GuguTheme.dimens
    val ctx = rememberUrlContext()
    val image = rememberImage(ctx?.let { itemImageUrl(it, item, com.gugugaga.core.ImageKind.Primary, com.gugugaga.app.media.ImageSizes.options(com.gugugaga.app.media.ImagePurpose.ListThumb)) })
    val hue = wallPlaceholderHue(item.name).toDouble()
    val a = ColorMath.color(ColorMath.hslToHex(hue, 0.32, 0.30))
    val b = ColorMath.color(ColorMath.hslToHex((hue + 40) % 360, 0.30, 0.16))
    val press = rememberPressState(PressKind.Card)
    val shape = RoundedCornerShape(d.radiusLg)
    val artShape = RoundedCornerShape(d.radiusMd)

    val isDir = isFolderLike(item.type) || item.isFolder == true
    val count = if (isDir) item.childCount ?: item.recursiveItemCount else null
    Row(
        Modifier.fillMaxWidth().testTag("folder-row-${item.id}").focusRing(press, shape, lift = 0.67f).pressGraphics(press).clip(shape).background(c.fill1, shape).border(1.dp, c.border, shape)
            .pressable(press, label = item.name, onClick = onOpen).padding(d.space3),
        horizontalArrangement = Arrangement.spacedBy(d.space4), verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(d.r(3.5f)).clip(artShape).background(Brush.linearGradient(listOf(a, b))), contentAlignment = Alignment.Center) {
            ArtImage(image, item.name, Modifier.fillMaxSize())
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.18f)))
            Icon(if (isDir) GuguIcon.FolderOpen else GuguIcon.Film, Color.White, d.r(1.5f), strokeWidth = 2f)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(d.r(0.15f))) {
            Text(item.name, weight = FontWeight.Bold, maxLines = 1)
            if (count != null) Text("$count 项", style = GuguTheme.type.caption, color = c.textDim, maxLines = 1)
        }
        Icon(GuguIcon.ChevronRight, c.textDim, d.r(1.1f), strokeWidth = 2.2f)
    }
}


private val GENRE_TV_GAP = 14.dp
private const val GENRE_TV_RATIO = 194.5f / 100f
private val GENRE_TV_RADIUS = 16.dp
private val GENRE_TV_INSET = 14.dp


private val GENRE_DESKTOP_GAP = 20.dp
private const val GENRE_DESKTOP_RATIO = 325f / 150f
private val GENRE_DESKTOP_RADIUS = 20.dp
private val GENRE_DESKTOP_INSET = 20.dp

@Composable
private fun GenreCard(tile: GenreTile, testTag: String, label: String, covers: List<String> = emptyList(), onOpen: () -> Unit) {
    val d = GuguTheme.dimens
    val hue = wallPlaceholderHue(tile.name).toDouble()
    val a = ColorMath.color(ColorMath.hslToHex(hue, 0.24, 0.27))
    val b = ColorMath.color(ColorMath.hslToHex((hue + 40) % 360, 0.26, 0.14))
    val press = rememberPressState(PressKind.Card)
    val desktop = d.mode == com.gugugaga.ds.theme.UiMode.Desktop

    val ratio = if (d.isPhone) 1.8f else if (d.isTv) GENRE_TV_RATIO else GENRE_DESKTOP_RATIO
    val shape = RoundedCornerShape(if (d.isPhone) d.radiusMd else if (d.isTv) GENRE_TV_RADIUS else GENRE_DESKTOP_RADIUS)
    val inset = if (d.isPhone) d.r(0.8f) else if (d.isTv) GENRE_TV_INSET else GENRE_DESKTOP_INSET
    Box(
        Modifier.fillMaxWidth().aspectRatio(ratio).testTag(testTag).focusRing(press, shape, lift = 0.67f).pressGraphics(press).clip(shape)
            .background(Brush.linearGradient(listOf(a, b))).pressHighlight(press, shape).pressable(press, label = "$label，${tile.label}", onClick = onOpen),
    ) {
        if (covers.isNotEmpty()) Row(Modifier.fillMaxSize().testTag("gcover-$testTag")) {
            for ((i, url) in covers.withIndex()) androidx.compose.runtime.key(i) {
                val img = rememberImage(url)
                Box(Modifier.weight(1f).fillMaxSize().testTag("gcover-$testTag-$i")) { ArtImage(img, "", Modifier.fillMaxSize()) }
            }
        }

        if (covers.isNotEmpty()) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f)))
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.4f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.45f))))

        if (!d.isPhone) Box(Modifier.fillMaxSize().border(1.dp, Color.White.copy(alpha = 0.14f), shape))
        Column(Modifier.align(Alignment.BottomStart).padding(inset), verticalArrangement = Arrangement.spacedBy(d.r(0.1f))) {
            Text(label, color = Color.White, weight = FontWeight.ExtraBold, style = if (desktop) GuguTheme.type.heading else GuguTheme.type.title, maxLines = 1)
            if (tile.label.isNotEmpty()) Text(tile.label, color = Color.White.copy(alpha = 0.78f), style = GuguTheme.type.caption, maxLines = 1)
        }
    }
}







@Composable
fun BrowsePage(route: Route.Browse) {
    val g = LocalGraph.current
    val d = GuguTheme.dimens
    val session = rememberSession() ?: return
    val needsName = (route.kind == com.gugugaga.app.nav.BrowseKind.Studio || route.kind == com.gugugaga.app.nav.BrowseKind.Person) && !route.value.isNullOrEmpty()
    val name = rememberQuery<String>(if (needsName) "entity-name|${session.identity}|${route.value}" else null, staleMs = 60 * 60_000L) {
        session.client.getItem(route.value!!, ItemsRequestOptions(fields = emptyList(), enableImages = false, enableUserData = false)).name
    }
    val spec = remember(route.kind, route.value, name.data) { describeBrowse(route.kind, route.value, name.data) }
    if (spec == null) {
        Page(Modifier.testTag("browse-unsupported")) {
            EmptyBlock("无法打开此页面", description = "不支持的浏览类型。", action = { GlassButton("回到首页", { g.nav.navigate(Route.Home) }) })
        }
        return
    }
    val typeParam = queryValue(route.query, "type") ?: "all"
    val active: TypeTab = spec.tabs.firstOrNull { it.value == typeParam } ?: spec.tabs.first()
    val base = remember(spec, active) { spec.base.copy(includeItemTypes = active.kinds) }
    val defaults = remember { BrowserDefaults("SortName", "Ascending", ViewMode.Wall) }
    val setType = { v: String ->
        val pairs = parseQueryString(route.query ?: "").filter { it.first != "type" }.toMutableList()
        if (v != "all") pairs.add("type" to v)
        g.nav.replace(Route.Browse(route.kind, route.value, pairsToQueryString(pairs).ifEmpty { null }))
    }
    MediaBrowser(
        title = spec.title, base = base, kinds = active.kinds, prefsKey = "browse:${route.kind.id}", defaults = defaults,
        search = route.query, onSearchChange = { q -> g.nav.replace(Route.Browse(route.kind, route.value, q.ifEmpty { null })) },
        hideGroups = spec.hide, lockedLabels = spec.locked, emptyTitle = "没有找到相关内容",
        header = if (spec.tabs.size > 1) ({ Tabs(spec.tabs.map { Option(it.value, it.label) }, active.value, setType, Modifier.testTag("browse-tabs"), variant = TabsVariant.Pill) }) else null,
    )
}
