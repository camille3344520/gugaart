package com.gugugaga.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import com.gugugaga.ds.glass.glassSource
import com.gugugaga.ds.focus.routeDefault
import com.gugugaga.ds.focus.focusKey
import com.gugugaga.ds.theme.LocalWindowDp
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.coerceIn
import kotlinx.coroutines.launch
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.gugugaga.app.data.ImagePriority
import com.gugugaga.app.data.Query
import com.gugugaga.app.data.rememberDelayedFlag
import com.gugugaga.app.data.rememberImage
import com.gugugaga.app.data.rememberQuery
import com.gugugaga.app.media.ImagePurpose
import com.gugugaga.app.media.LibraryCover
import com.gugugaga.app.media.chooseLibraryCover
import com.gugugaga.app.media.libraryOwnCoverUrl
import com.gugugaga.app.media.newCoverSeed
import com.gugugaga.app.media.ImageSizes
import com.gugugaga.app.model.HeroAction
import com.gugugaga.app.model.DESK_LOGO_MAX
import com.gugugaga.app.model.DeskRow
import com.gugugaga.app.model.deskCardWidth
import com.gugugaga.app.model.deskHeroHeight
import com.gugugaga.app.model.HeroChipTone
import com.gugugaga.app.model.HeroEntry
import com.gugugaga.app.model.HeroLayout
import com.gugugaga.app.model.HomeShelfSpec
import com.gugugaga.app.model.PlaySelection
import com.gugugaga.app.model.Rng
import com.gugugaga.app.model.buildHomeShelves
import com.gugugaga.app.model.coverUrl
import com.gugugaga.app.model.hasWideArt
import com.gugugaga.app.model.heroAction
import com.gugugaga.app.model.heroOpenTarget
import com.gugugaga.app.model.heroArtSource
import com.gugugaga.app.model.heroMetaLine
import com.gugugaga.app.model.HERO_META_STAR
import com.gugugaga.app.model.heroCoverItem
import com.gugugaga.app.model.heroKicker
import com.gugugaga.app.model.heroLayoutFor
import com.gugugaga.app.model.heroPlaceholderHue
import com.gugugaga.app.model.heroProgress
import com.gugugaga.app.model.heroSubjectId
import com.gugugaga.app.model.heroTitle
import com.gugugaga.app.model.growHeroEntries
import com.gugugaga.app.model.latestSpecFor
import com.gugugaga.app.model.normalizeHomeSections
import com.gugugaga.app.model.openTarget
import com.gugugaga.app.model.playRoute
import com.gugugaga.app.model.portraitUrl
import com.gugugaga.app.model.uniqueById
import com.gugugaga.app.nav.BrowseKind
import com.gugugaga.app.nav.Route
import com.gugugaga.app.nav.libraryIconKind
import com.gugugaga.app.settings.uiSettings
import com.gugugaga.core.BaseItemDto
import com.gugugaga.core.DESCENDING
import com.gugugaga.core.EmbyClient
import com.gugugaga.core.ImageKind
import com.gugugaga.core.ItemFields
import com.gugugaga.core.ItemsRequestOptions
import com.gugugaga.core.LibraryQuery
import com.gugugaga.core.itemImageUrl
import com.gugugaga.ds.components.ButtonSize
import com.gugugaga.ds.components.ButtonVariant
import com.gugugaga.ds.components.CircleVariant
import com.gugugaga.ds.components.DropdownChip
import com.gugugaga.ds.components.GlassButton
import com.gugugaga.ds.components.GlassCircleButton
import com.gugugaga.ds.components.GlassSurface
import com.gugugaga.ds.components.Menu
import com.gugugaga.ds.components.MenuItem
import com.gugugaga.ds.components.OnArtPill
import com.gugugaga.ds.components.Rail
import com.gugugaga.ds.components.Skeleton
import com.gugugaga.ds.components.SkeletonVariant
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
import com.gugugaga.ds.theme.ColorMath
import com.gugugaga.ds.theme.GuguTheme
import com.gugugaga.ds.theme.UiMode
import kotlinx.coroutines.delay
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.math.min
import kotlin.random.Random


private val LocalHeroDownKey = androidx.compose.runtime.compositionLocalOf<String?> { null }


val LocalHeroRng = androidx.compose.runtime.compositionLocalOf<Rng> { Rng { Random.nextDouble() } }






val LocalHeroStartPage = androidx.compose.runtime.compositionLocalOf { 0 }








private const val SHELF_LIMIT = 16
private const val RANDOM_STALE_MS = 10 * 60_000L


private val CARD_FIELDS = ItemFields.card + listOf("MediaStreams", "Overview", "Genres", "BackdropImageTags", "ParentBackdropItemId", "ParentBackdropImageTags")

private val RANDOM_LABEL = linkedMapOf("all" to "全部", "Movie" to "电影", "Series" to "剧集")

private suspend fun fetchShelf(client: EmbyClient, spec: HomeShelfSpec, randomKind: String): List<BaseItemDto> {
    val o = ItemsRequestOptions(fields = CARD_FIELDS)
    val raw: List<BaseItemDto> = when (spec.section) {
        "libraries" -> emptyList()
        "resume" -> client.getResume(limit = SHELF_LIMIT, o = o).items
        "nextup" -> client.getNextUp(limit = SHELF_LIMIT, o = o).items
        "favorites" -> client.getItems(
            LibraryQuery(status = listOf("IsFavorite"), recursive = true, includeItemTypes = listOf("Movie", "Series", "BoxSet", "Episode"), sortBy = listOf("DateCreated"), sortOrder = DESCENDING, limit = 20), o,
        ).items
        "latestMovies", "latestSeries" -> client.getItems(
            LibraryQuery(recursive = true, includeItemTypes = listOf(if (spec.section == "latestMovies") "Movie" else "Series"), sortBy = listOf("DateCreated"), sortOrder = DESCENDING, limit = SHELF_LIMIT), o,
        ).items
        "random" -> client.getItems(
            LibraryQuery(recursive = true, includeItemTypes = if (randomKind == "all") listOf("Movie", "Series") else listOf(randomKind), sortBy = listOf("Random"), limit = SHELF_LIMIT), o,
        ).items
        "latest" -> {
            val view = spec.view
            val latest = view?.let { latestSpecFor(it) }
            if (view == null || latest == null) emptyList() else client.getLatest(parentId = view.id, limit = SHELF_LIMIT, includeItemTypes = latest.includeItemTypes, o = o)
        }
        else -> emptyList()
    }
    return uniqueById(raw)
}

private fun staleFor(spec: HomeShelfSpec): Long =

    if (spec.section == "resume" || spec.section == "nextup") 0L else if (spec.section == "random") RANDOM_STALE_MS else 30_000L

private fun strList(e: kotlinx.serialization.json.JsonElement?): List<String> = (e as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content } ?: emptyList()

@Composable
fun HomePage() {
    val g = LocalGraph.current
    val session = rememberSession() ?: return
    val client = session.client
    val d = GuguTheme.dimens
    val ins = LocalPageInsets.current
    val settings by g.settings.state.collectAsState()
    val prefs = settings.uiSettings.interfacePrefs
    val homeSettings = settings["home"] as? JsonObject
    val sections = strList(homeSettings?.get("sections"))
    val hidden = strList(homeSettings?.get("hidden"))
    var randomKind by remember { mutableStateOf("all") }

    val coverSeed = remember { newCoverSeed() }
    val identity = session.identity

    val viewsQ = rememberQuery("views|$identity", staleMs = 5 * 60_000L) { client.getViewList().also { g.queries.noteItems(it) } }
    val views = viewsQ.data
    val order = remember(sections) { normalizeHomeSections(sections) }
    val shelves = remember(order, hidden, views) { buildHomeShelves(order, hidden, views) }


    val heroSpecs = remember(views) { buildHomeShelves(listOf("resume", "latest"), emptyList(), views) }
    val fetchSpecs = remember(heroSpecs, shelves) { (heroSpecs + shelves).filter { it.section != "libraries" }.distinctBy { it.key } }
    val results: List<Query<List<BaseItemDto>>> = fetchSpecs.map { spec ->
        key(spec.key) {
            rememberQuery(
                if (spec.section == "random") "home|$identity|${spec.key}|$randomKind" else "home|$identity|${spec.key}",
                staleMs = staleFor(spec),
            ) { fetchShelf(client, spec, randomKind).also { g.queries.noteItems(it) } }
        }
    }
    val byKey = fetchSpecs.zip(results).associate { (s, q) -> s.key to q }


    val resumeData = byKey["resume"]?.data
    val latestResults = heroSpecs.filter { it.section == "latest" }.map { byKey[it.key] }
    val heroStamp = listOf(resumeData?.hashCode() ?: 0) + latestResults.map { it?.data?.hashCode() ?: 0 }
    var heroEntries by remember(identity) { mutableStateOf<List<HeroEntry>>(emptyList()) }
    val heroRng = LocalHeroRng.current
    LaunchedEffect(heroStamp, identity) {
        val resume = resumeData ?: emptyList()
        val latest = latestResults.flatMap { it?.data ?: emptyList() }
        if (resume.isEmpty() && latest.isEmpty()) return@LaunchedEffect
        heroEntries = growHeroEntries(heroEntries, resume, latest, heroRng)
    }
    val heroPending = viewsQ.loading || byKey["resume"]?.loading == true || latestResults.any { it?.loading == true }
    val heroSkeleton = rememberDelayedFlag(heroEntries.isEmpty() && heroPending)

    val results2 = shelves.map { byKey[it.key] }
    val settled = results2.filterNotNull().all { !it.loading }
    val allEmpty = settled && !viewsQ.loading && shelves.isNotEmpty() && results2.filterNotNull().all { it.error == null && (it.data?.size ?: 0) == 0 } && shelves.none { it.section == "libraries" }
    val noShelves = !viewsQ.loading && shelves.isEmpty()
    val latestPending = viewsQ.loading && "latest" in order && "latest" !in hidden
    val pendingBlock = rememberDelayedFlag(latestPending)
    val metrics = homeRowMetrics()

    val artCtx = rememberUrlContext()
    var heroArtItem by remember(identity) { mutableStateOf<BaseItemDto?>(null) }
    val atmosphereItem = heroArtItem ?: heroCoverItem(heroEntries)

    val atmosphereUrl = remember(atmosphereItem, artCtx) {
        atmosphereArtUrls(artCtx, atmosphereItem, ImageSizes.atmosphere()).firstOrNull()
    }

    val atmosphere = rememberImage(atmosphereUrl, keepPrevious = true, priority = ImagePriority.FirstScreen)


    UseAtmosphere(
        atmosphere,
        com.gugugaga.app.media.imageUrlItemId(atmosphereUrl) ?: atmosphereItem?.id,

        pending = atmosphere == null && atmosphereUrl != null,
        isHome = true,
    )




    val wide = !d.isPhone
    val bannerTop = if (d.isTv) d.safeY + d.space3 + d.r(3f) + d.space2 else d.space3 + d.r(2.5f) + d.space2
    val updateState by g.update.state.collectAsState()
    val dismissedVersion by g.update.dismissedVersion.collectAsState()
    val showBanner = updateState.offer()?.let { (rel, forced) -> !forced && rel.versionCode != dismissedVersion } == true

    var bannerHeight by remember { mutableStateOf(0.dp) }
    val density = androidx.compose.ui.platform.LocalDensity.current
    LaunchedEffect(showBanner) { if (!showBanner) bannerHeight = 0.dp }
    val heroInset = if (wide && showBanner) bannerHeight + d.space2 else 0.dp






    val homeScroll = rememberScrollState()
    if (d.isTv) {
        LaunchedEffect(homeScroll) {
            androidx.compose.runtime.snapshotFlow { g.focus.lastFocusedKey }.collect { key ->
                if (key == "hero-primary" || key == "hero-details") homeScroll.scrollTo(0)
            }
        }
    }
    Box(Modifier.fillMaxSize()) {
        ContentPage(Modifier.testTag("home"), scroll = homeScroll) {

            Box(Modifier.size(1.dp).testTag("home-title").semantics { contentDescription = "首页"; heading() })
            if (prefs.homeCarousel) {

                val firstSpec = shelves.firstOrNull()
                val downKey = when {
                    !d.isTv || firstSpec == null -> null
                    firstSpec.section == "libraries" -> views?.firstOrNull()?.let { com.gugugaga.ds.focus.fullFocusKey("rail:libraries", "lib-${it.id}") }
                    else -> byKey[firstSpec.key]?.data?.firstOrNull()?.id?.let { com.gugugaga.ds.focus.fullFocusKey("rail:${firstSpec.title}", it) }
                }
                androidx.compose.runtime.CompositionLocalProvider(LocalHeroDownKey provides downKey) {
                    HomeCarousel(heroEntries, heroPending, heroSkeleton, foregroundInset = heroInset) { heroArtItem = it }
                }
            } else {
                HeroWash(heroEntries)
                Spacer(Modifier.height(heroInset + if (d.isPhone) ins.top + d.r(4.5f) else d.safeY + d.space3 + d.r(2.5f) + d.space6))
            }
            for (spec in shelves) {
                key(spec.key) {

                    val firstOnScreen = spec === shelves.firstOrNull()
                    if (spec.section == "libraries") {
                        LibrariesRow(views ?: emptyList(), prefs.mediaCount, metrics, coverSeed, priority = if (firstOnScreen) ImagePriority.FirstScreen else ImagePriority.Visible)
                    } else {
                        HomeShelf(spec, byKey[spec.key], metrics, randomKind, firstOnScreen) { randomKind = it }
                    }
                }
            }
            if (prefs.mediaCount) StatTiles()
            if (latestPending) {
                Column(Modifier.padding(horizontal = d.pagePad + d.safeX, vertical = d.space5).alpha(if (pendingBlock) 1f else 0f), verticalArrangement = Arrangement.spacedBy(d.space3)) {
                    Box(Modifier.width(d.r(10f))) { Skeleton(SkeletonVariant.Text) }
                    Row(horizontalArrangement = Arrangement.spacedBy(metrics.gap)) { repeat(4) { WideCardSkeleton(metrics.cardWidth) } }
                }
            }
            val viewsError = viewsQ.error
            if (viewsError != null && views == null) ErrorBlock(viewsError, viewsQ.refetch, title = "无法加载媒体库", testTag = "home-error")
            if (allEmpty || noShelves) {
                EmptyBlock(
                    if (noShelves) "首页没有可显示的板块" else "这里还空空如也",
                    description = if (noShelves) "你在「设置 › 外观 › 首页板块」中隐藏了所有板块。" else "服务器上还没有内容，或者当前账号没有访问媒体库的权限。",
                    icon = GuguIcon.Clapperboard, testTag = "home-empty",
                    action = { GlassButton(if (noShelves) "前往设置" else "去搜索看看", { g.nav.navigate(if (noShelves) Route.Settings("interface") else Route.Search()) }) },
                )
            }
        }


        if (wide) {
            UpdateBanner(
                Modifier.align(Alignment.TopCenter)
                    .padding(top = bannerTop)
                    .widthIn(max = d.r(UPDATE_BANNER_MAX_WIDTH_REM))
                    .onSizeChanged { bannerHeight = with(density) { it.height.toDp() } },
                compact = true,
            )
        } else {
            UpdateBanner(
                Modifier.align(Alignment.TopCenter)
                    .padding(
                        top = WindowInsets.safeDrawing.asPaddingValues().calculateTopPadding() + d.r(3.75f),
                        start = d.pagePad + d.safeX,
                        end = d.pagePad + d.safeX,
                    ),
            )
        }
    }
}


internal const val UPDATE_BANNER_MAX_WIDTH_REM = 40f




@Composable
private fun HomeShelf(spec: HomeShelfSpec, query: Query<List<BaseItemDto>>?, metrics: RowMetrics, randomKind: String, firstOnScreen: Boolean, onRandomKind: (String) -> Unit) {
    val g = LocalGraph.current
    val d = GuguTheme.dimens
    if (query == null) return
    val items = query.data
    if (items != null && items.isEmpty() && query.error == null) return
    val priority = if (firstOnScreen) ImagePriority.FirstScreen else ImagePriority.Visible
    val senskin = d.mode == UiMode.Desktop

    val posters = senskin && spec.section.startsWith("latest")
    val action: (@Composable () -> Unit)? = when {
        spec.section == "random" -> ({ RandomKindChip(randomKind, onRandomKind) })

        senskin && (spec.view != null || spec.section == "favorites") -> ({
            val n = spec.view?.childCount?.takeIf { it > 0 }
            CountLink(n?.toString() ?: "全部", { g.nav.navigate(if (spec.view != null) Route.Library(spec.view.id) else Route.Browse(BrowseKind.Favorites)) }, Modifier.testTag("home-more-${spec.key}"))
        })
        spec.view != null || spec.section == "favorites" -> ({
            BarPill { GlassButton("全部", { g.nav.navigate(if (spec.view != null) Route.Library(spec.view.id) else Route.Browse(BrowseKind.Favorites)) }, size = ButtonSize.Sm) }
        })
        else -> null
    }
    val cardW = when {
        !senskin -> metrics.cardWidth
        posters -> deskCardWidth(DeskRow.Poster, windowDp().width.value.toDouble()).dp
        else -> deskCardWidth(DeskRow.Wide, windowDp().width.value.toDouble()).dp
    }
    Shelf(
        title = spec.title, query = query,
        modifier = Modifier.padding(top = if (senskin) SEN_ROW_GAP else d.space5).testTag("home-shelf-${spec.key}"),
        gap = if (senskin) deskGap else metrics.gap, skeletonWidth = cardW,
        skeletons = if (d.isTv) 5 else 8, action = action, padX = if (senskin) contentPadX() else null,
        skeleton = { WideCardSkeleton(cardW) },
    ) { item ->
        when {
            posters -> SenPosterCard(item, cardW, onOpen = { g.nav.navigate(openTarget(item)) }, tag = "card-${item.id}", priority = priority)
            senskin -> SenWideCard(item, cardW, onOpen = { g.nav.navigate(openTarget(item)) }, tag = "card-${item.id}", priority = priority)

            spec.section == "resume" -> WideCard(item, metrics.cardWidth, onOpen = { g.nav.navigate(openTarget(item)) }, Modifier.preloadWhileFocused(item), tag = "card-${item.id}", priority = priority)
            else -> WideCard(item, metrics.cardWidth, onOpen = { g.nav.navigate(openTarget(item)) }, tag = "card-${item.id}", priority = priority)
        }
    }
}


private val SEN_ROW_GAP: Dp = 28.dp


@Composable
private fun RandomKindChip(value: String, onChange: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val anchor = remember { SceneAnchor() }
    Box {
        DropdownChip(RANDOM_LABEL.getValue(value), { open = !open }, Modifier.sceneAnchor(anchor).testTag("random-kind"), open = open)
        Menu(open, anchor, { open = false }, RANDOM_LABEL.map { (k, label) -> MenuItem(label, { onChange(k) }, checked = k == value) })
    }
}




@Composable
private fun LibrariesRow(views: List<BaseItemDto>, showCounts: Boolean, metrics: RowMetrics, coverSeed: Long, priority: ImagePriority = ImagePriority.Visible) {
    val d = GuguTheme.dimens
    val g = LocalGraph.current
    val senskin = d.mode == UiMode.Desktop
    val w = if (senskin) deskCardWidth(DeskRow.Library, windowDp().width.value.toDouble()).dp else if (d.isPhone) d.r(13f) else metrics.cardWidth

    val action: (@Composable () -> Unit)? = if (senskin) ({ CountLink(views.size.toString(), { g.nav.navigate(Route.Servers) }, Modifier.testTag("home-libraries-count")) }) else null
    Rail(
        if (senskin) "我的媒体" else "媒体库",
        Modifier.padding(top = if (senskin) SEN_ROW_GAP else d.space5).testTag("home-libraries"),
        large = true, gap = if (senskin) deskGap else metrics.gap, zone = "libraries", action = action,
        padX = if (senskin) contentPadX() else null,
    ) {
        items(views, key = { it.id }) { v -> LibraryMosaicCard(v, showCounts && !senskin, w, covers = if (senskin) 4 else 3, coverSeed = coverSeed, priority = priority) }
    }
}

@Composable
private fun LibraryMosaicCard(view: BaseItemDto, showCount: Boolean, width: Dp, covers: Int = 3, coverSeed: Long = 0L, priority: ImagePriority = ImagePriority.Visible) {
    val g = LocalGraph.current
    val c = GuguTheme.colors
    val d = GuguTheme.dimens
    val session = rememberSession() ?: return
    val client = session.client
    val ctx = client.urlContext


    val ownUrl = remember(view.id, view.imageTags, ctx) { libraryOwnCoverUrl(ctx, view) }
    var ownFailed by remember(ownUrl) { mutableStateOf(false) }
    val ownImage = rememberImage(ownUrl, priority = priority)
    if (ownUrl != null) LaunchedEffect(ownUrl) { if (g.images.load(ownUrl, priority) == null) ownFailed = true }
    val needCollage = ownUrl == null || ownFailed
    val posters = rememberQuery(if (needCollage) "lib-mosaic|${session.identity}|${view.id}|$covers|$coverSeed" else null, staleMs = 10 * 60_000L) {
        client.getItems(
            LibraryQuery(parentId = view.id, recursive = !view.collectionType.isNullOrEmpty(), includeItemTypes = listOf("Movie", "Series", "BoxSet"), sortBy = listOf("Random"), limit = covers),
            ItemsRequestOptions(fields = ItemFields.card),
        ).items
    }
    val urls = remember(posters.data) { (posters.data ?: emptyList()).map { com.gugugaga.app.media.portraitUrls(ctx, it, ImageSizes.options(ImagePurpose.Mosaic)) }.filter { it.isNotEmpty() } }
    val cover = chooseLibraryCover(ownUrl, ownFailed, urls)
    val press = rememberPressState(PressKind.Card)
    val senskin = d.mode == UiMode.Desktop
    val shape = RoundedCornerShape(if (senskin) 14.dp else d.radiusMd)
    val count = view.childCount?.takeIf { it != 0 }
    Column(
        Modifier.focusKey("lib-${view.id}").width(width).testTag("home-lib-${view.id}").pressable(press, label = "${view.name}${if (count != null) "，$count 项" else ""}") { g.nav.navigate(Route.Library(view.id)) },
        verticalArrangement = Arrangement.spacedBy(if (senskin) 8.dp else d.r(0.5f)),
    ) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(if (senskin) 178f / 90f else 16f / 9f)
                .then(if (senskin) Modifier.testTag("sen-lib-tile-${view.id}") else Modifier)
                .focusRing(press, shape, lift = 0.67f).pressGraphics(press).clip(shape).background(c.fill2).pressHighlight(press, shape),
        ) {


            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Icon(libraryGlyph(libraryIconKind(view.collectionType)), c.textDim, d.r(2.2f), strokeWidth = 1.4f) }
            when (cover) {
                is LibraryCover.Own -> if (ownImage != null) Image(ownImage, null, Modifier.fillMaxSize().testTag("lib-cover-own-${view.id}"), contentScale = ContentScale.Crop)
                is LibraryCover.Collage -> Row(Modifier.fillMaxSize().testTag("lib-cover-collage-${view.id}")) { for (u in cover.urls) key(u.first()) { MosaicImage(u, Modifier.weight(1f).fillMaxHeight(), priority) } }
                LibraryCover.Fallback -> Box(Modifier.fillMaxSize().testTag("lib-cover-fallback-${view.id}").background(Brush.linearGradient(listOf(Color.White.copy(alpha = 0.10f), Color.White.copy(alpha = 0.02f)))))
            }
            if (!senskin) Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.55f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.55f))))
            if (showCount && count != null) {
                Text("$count 项", Modifier.align(Alignment.BottomStart).padding(start = d.r(0.65f), bottom = d.r(0.5f)), color = Color.White, weight = FontWeight.ExtraBold, size = remSp(0.8125f), maxLines = 1)
            }
        }
        if (senskin) Text(view.name, Modifier.padding(start = 8.dp), weight = FontWeight.SemiBold, color = c.textDim, size = remSp(0.875f), maxLines = 1)
        else Text(view.name, Modifier.padding(horizontal = d.r(0.15f)), weight = FontWeight.ExtraBold, style = GuguTheme.type.title, maxLines = 1)
    }
}

@Composable
private fun MosaicImage(urls: List<String>, modifier: Modifier, priority: ImagePriority = ImagePriority.Visible) {
    val image = rememberImage(urls, priority = priority)
    if (image != null) Image(image, null, modifier, contentScale = ContentScale.Crop) else Box(modifier)
}


@Composable
private fun StatTiles() {
    val d = GuguTheme.dimens
    val session = rememberSession() ?: return
    val client = session.client
    val counts = rememberQuery("counts|${session.identity}", staleMs = 5 * 60_000L) { client.getItemCounts() }
    val data = counts.data ?: return
    val tiles = listOf("电影" to data.movieCount, "剧集" to data.seriesCount, "集数" to data.episodeCount).filter { (_, n) -> n != null && n > 0 }
    if (tiles.isEmpty()) return
    Row(
        Modifier.fillMaxWidth().padding(horizontal = contentPadX()).padding(top = d.space6, bottom = d.space4).testTag("home-stats"),
        horizontalArrangement = Arrangement.spacedBy(d.space3),
    ) {
        for ((label, n) in tiles) {
            GlassSurface(Modifier.weight(1f), material = MaterialName.Panel, radius = d.radiusXl) {
                Column(Modifier.fillMaxWidth().padding(vertical = d.space4, horizontal = d.space2), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(d.r(0.2f))) {
                    Text(thousands(n!!), style = GuguTheme.type.section, color = GuguTheme.colors.text, maxLines = 1)
                    Text(label, style = GuguTheme.type.caption, color = GuguTheme.colors.onGlassDim, maxLines = 1)
                }
            }
        }
    }
}


internal fun thousands(n: Int): String {
    val s = n.toString()
    val sb = StringBuilder()
    s.reversed().forEachIndexed { i, ch ->
        if (i > 0 && i % 3 == 0 && ch != '-') sb.append(',')
        sb.append(ch)
    }
    return sb.reverse().toString()
}



private const val AUTOPLAY_MS = 8000L


private const val IDLE_AFTER_TOUCH_MS = 12_000L


@Composable
private fun HeroWash(entries: List<HeroEntry>) {
    val ctx = rememberUrlContext()
    val item = heroCoverItem(entries)
    UseBackdropCover(rememberImage(if (ctx != null && item != null) coverUrl(ctx, item) else null, keepPrevious = true, priority = ImagePriority.FirstScreen))
}


@Composable
private fun heroHeight(landscape: Boolean): Dp {
    val d = GuguTheme.dimens
    val win = windowDp()
    return when {

        d.mode == UiMode.Desktop -> deskHeroHeight(win.height.value.toDouble()).dp

        d.isTv -> min(win.height.value * 0.60f, (win.width.value - d.safeX.value * 2) * 9f / 16f).dp



        !landscape -> minOf((win.height * 0.78f).coerceIn(d.r(30f), d.r(44f)), (win.height - d.r(22.5f)).coerceAtLeast(d.r(22f)))
        else -> minOf((win.height * 0.74f).coerceIn(d.r(22f), d.r(46f)), win.width * 9f / 16f)
    }
}







@Composable
private fun HomeCarousel(
    entries: List<HeroEntry>,
    loading: Boolean,
    showSkeleton: Boolean,

    foregroundInset: Dp = 0.dp,
    onArt: (BaseItemDto?) -> Unit = {},
) {
    val g = LocalGraph.current
    val d = GuguTheme.dimens
    val c = GuguTheme.colors
    val ctx = rememberUrlContext()
    val landscape = isLandscape()
    val height = heroHeight(landscape)
    val count = entries.size
    val pager = rememberPagerState(pageCount = { count })
    val scope = rememberCoroutineScope()
    var paused by remember { mutableStateOf(false) }

    val hoverSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val hovered by hoverSource.collectIsHoveredAsState()
    val held = (paused && !d.isTv) || hovered
    var idleUntil by remember { mutableLongStateOf(0L) }
    val reduced = GuguTheme.current.motion.reducedMotion
    val active = if (count == 0) 0 else pager.currentPage.coerceIn(0, count - 1)
    val activeItem = entries.getOrNull(active)?.item


    val cover = rememberImage(if (ctx != null) (activeItem ?: heroCoverItem(entries))?.let { coverUrl(ctx, it) } else null, keepPrevious = true, priority = ImagePriority.FirstScreen)
    UseBackdropCover(cover)

    LaunchedEffect(activeItem?.id) { onArt(activeItem) }


    val firstKey = entries.firstOrNull()?.key
    val startPage = LocalHeroStartPage.current
    LaunchedEffect(firstKey, startPage) { if (count > 0) pager.scrollToPage(startPage.coerceIn(0, count - 1)) }

    var tick by remember { mutableLongStateOf(0L) }
    LaunchedEffect(count, held, reduced) {
        if (count < 2 || held || reduced) return@LaunchedEffect
        while (true) {
            delay(AUTOPLAY_MS)
            tick += AUTOPLAY_MS
            if (tick < idleUntil) continue
            pager.animateScrollToPage((pager.currentPage + 1) % count, animationSpec = tween(600))
        }
    }
    LaunchedEffect(pager.isScrollInProgress) { if (pager.isScrollInProgress) idleUntil = tick + IDLE_AFTER_TOUCH_MS }

    if (count == 0) {

        Box(Modifier.fillMaxWidth().height(height).testTag("home-hero-empty")) {
            if (loading && showSkeleton) {
                Column(Modifier.align(Alignment.BottomStart).padding(horizontal = d.pagePad + d.safeX, vertical = d.space6), verticalArrangement = Arrangement.spacedBy(d.space3)) {
                    Box(Modifier.width(d.r(14f))) { Skeleton(SkeletonVariant.Rect, immediate = true) }
                    Box(Modifier.width(d.r(9f))) { Skeleton(SkeletonVariant.Text, immediate = true) }
                    Box(Modifier.width(d.r(20f))) { Skeleton(SkeletonVariant.Text, immediate = true) }
                    Box(Modifier.width(d.r(8f))) { Skeleton(SkeletonVariant.Rect, immediate = true) }
                }
            }
        }
        return
    }
    val goTo = { i: Int, user: Boolean ->
        if (user) idleUntil = tick + IDLE_AFTER_TOUCH_MS
    }


    Box(
        Modifier.fillMaxWidth().height(height + foregroundInset)
            .testTag("home-hero").onFocusChanged { paused = it.hasFocus }.hoverable(hoverSource)
    ) {
        HorizontalPager(pager, Modifier.fillMaxSize()) { page ->
            val entry = entries[page]
            HeroSlide(entries, page, entry, landscape, height, foregroundInset, near = kotlin.math.abs(page - pager.currentPage) <= 1, active = page == pager.currentPage)
        }
        if (count > 1 && !HeroScrim.hideTextForTest) {

            Row(
                Modifier.align(Alignment.BottomCenter).padding(bottom = d.space3).testTag("hero-dots"),
                horizontalArrangement = Arrangement.spacedBy(d.r(0.5f)), verticalAlignment = Alignment.CenterVertically,
            ) {
                entries.forEachIndexed { i, e ->
                    val on = i == active
                    val press = rememberPressState(PressKind.Button)
                    Box(
                        Modifier.height(d.r(0.5f)).width(if (on) d.r(1.4f) else d.r(0.5f)).clip(CircleShape)
                            .background(Color.White.copy(alpha = if (on) 0.95f else 0.4f))
                            .pressable(press, label = "第 ${i + 1} 张：${heroTitle(e.item)}", focusable = !d.isTv) { goTo(i, true); scope.launch { pager.animateScrollToPage(i) } }
                            .testTag("hero-dot-$i"),
                    )
                }
            }
            if (!d.isPhone && !d.isTv) {


                val arrowTop = (height - 40.dp) * 0.30f + foregroundInset
                GlassCircleButton(GuguIcon.ChevronLeft, "上一张", { goTo(0, true); scope.launch { pager.animateScrollToPage((active - 1 + count) % count) } }, Modifier.align(Alignment.TopStart).padding(start = d.space4, top = arrowTop).testTag("hero-prev"), size = 40.dp)
                GlassCircleButton(GuguIcon.ChevronRight, "下一张", { goTo(0, true); scope.launch { pager.animateScrollToPage((active + 1) % count) } }, Modifier.align(Alignment.TopEnd).padding(end = d.space4, top = arrowTop).testTag("hero-next"), size = 40.dp)
            }
        }
    }
}

@Composable
private fun placeholderColors(seed: String): Pair<Color, Color> {
    val hue = heroPlaceholderHue(seed).toDouble()
    return ColorMath.color(ColorMath.hslToHex(hue, 0.14, 0.22)) to ColorMath.color(ColorMath.hslToHex((hue + 24) % 360, 0.16, 0.09))
}


private val HERO_TEXT_SHADOW = androidx.compose.ui.graphics.Shadow(Color.Black.copy(alpha = 0.55f), androidx.compose.ui.geometry.Offset(0f, 1.5f), 6f)

@Composable
private fun HeroSlide(
    entries: List<HeroEntry>,
    index: Int,
    entry: HeroEntry,
    landscape: Boolean,
    height: Dp,

    foregroundInset: Dp,
    near: Boolean,
    active: Boolean = true,
) {
    val g = LocalGraph.current
    val d = GuguTheme.dimens
    val ctx = rememberUrlContext()
    val session = rememberSession()
    val item = entry.item
    val subjectId = heroSubjectId(item)
    val title = heroTitle(item)
    val isEpisode = item.type == "Episode"

    val detail = rememberQuery(if (near && session != null) "hero-item|${session.identity}|$subjectId" else null, staleMs = 5 * 60_000L) {
        session!!.client.getItemsByIds(listOf(subjectId), ItemsRequestOptions(fields = listOf("PrimaryImageAspectRatio", "Overview", "Genres", "OfficialRating", "CommunityRating", "ProductionYear", "BackdropImageTags", "ParentBackdropItemId", "ParentBackdropImageTags"))).firstOrNull() ?: BaseItemDto(id = subjectId, name = title)
    }
    val subject: BaseItemDto = if (isEpisode) (detail.data ?: BaseItemDto(id = subjectId, name = title, type = "Series")) else item.copy(overview = detail.data?.overview ?: item.overview, genres = detail.data?.genres?.takeIf { it.isNotEmpty() } ?: item.genres, officialRating = item.officialRating ?: detail.data?.officialRating, communityRating = item.communityRating ?: detail.data?.communityRating, productionYear = item.productionYear ?: detail.data?.productionYear)
    val wideArt = hasWideArt(item) || (isEpisode && hasWideArt(subject))
    val layout = heroLayoutFor(landscape, wideArt)
    val progress = heroProgress(entry)
    val kicker = listOfNotNull(heroKicker(entry), progress?.remaining).joinToString(" · ")


    val screenWidth = windowWidthPx()
    val artPriority = when {
        active -> ImagePriority.FirstScreen
        near -> ImagePriority.Visible
        else -> ImagePriority.Prefetch
    }
    val artUrls = if (ctx == null) emptyList() else when (layout) {
        HeroLayout.Poster -> listOfNotNull(portraitUrl(ctx, item, ImageSizes.options(ImagePurpose.HeroPoster)))
        else -> {
            val seriesTarget = if (isEpisode) subject else null
            val heroSource = if (landscape) (if (hasWideArt(item)) item else if (hasWideArt(subject)) subject else (heroArtSource(entries, index) ?: item)) else item
            if (isEpisode || item.type == "Season") {

                com.gugugaga.app.media.homeHeroArtUrlsForScreen(ctx, item, seriesTarget, screenWidth)
            } else {
                val primaryUrl = com.gugugaga.app.media.heroArtUrl(ctx, heroSource, landscape, screenWidth)
                val fallbackChain = com.gugugaga.app.media.heroArtUrlsForScreen(ctx, item, seriesTarget, screenWidth)
                (listOfNotNull(primaryUrl) + fallbackChain).distinct()
            }
        }
    }
    val cardUrl = if (ctx != null && layout == HeroLayout.Poster) portraitUrl(ctx, item, ImageSizes.options(ImagePurpose.HeroPoster)) else null
    val art = rememberImage(artUrls, keepPrevious = true, priority = artPriority)
    val card = rememberImage(cardUrl, keepPrevious = true, priority = artPriority)
    val logoUrl = if (ctx == null) null else if (!isEpisode || !item.parentLogoItemId.isNullOrEmpty()) itemImageUrl(ctx, if (isEpisode) item else subject, ImageKind.Logo, ImageSizes.options(ImagePurpose.Logo)) else null
    val logo = rememberImage(logoUrl, keepPrevious = true, priority = artPriority)
    val (phA, phB) = placeholderColors(title)
    val firstArtUrl = artUrls.firstOrNull()



    val openTarget = heroOpenTarget(entry)
    val open = { g.nav.navigate(Route.Item(openTarget)) }


    val buttons = !d.isPhone
    val action = heroAction(entry)
    val primary = {
        when (action) {
            is HeroAction.Play -> g.playback.play(playRoute(action.id, PlaySelection(), action.startMs))
            is HeroAction.Open -> g.nav.navigate(Route.Item(action.id))
        }
    }
    val openDetails = open
    val heroPress = rememberPressState(PressKind.Card)
    val blockPress = rememberPressState(PressKind.Card)
    Box(Modifier.fillMaxWidth().height(height + foregroundInset).testTag("hero-slide-${entry.key}").backdropClick().pressable(heroPress, role = Role.Button, label = "查看 $title", focusable = false, onClick = open)) {


        val desktop = d.mode == UiMode.Desktop
        val win = windowDp()
        val fade = if (desktop) height * 0.30f else d.r(7f)





        val scrim = if (desktop) null else rememberHeroScrimColor(art)
        var blockTop by remember(entry.key) { mutableStateOf<Float?>(null) }

        val luma = if (desktop) rememberHeroLuma(art) else null
        val winScrimStrength = if (luma == null) 0f else HeroScrim.windowsStrength(
            HeroScrim.zoneLuma95(luma, (win.width / height).coerceAtLeast(0.1f)), if (layout == HeroLayout.Poster) 0.55 else 1.0, HeroScrim.tintLuma(luma.tint),
        )


        Box(

            Modifier.glassSource().fillMaxWidth().height(height).testTag("hero-art")
                .fadeToPage(fade)
                .background(Brush.linearGradient(listOf(phA, phB))),
        ) {
            val artKey = remember(firstArtUrl) { com.gugugaga.app.media.imageIdentityKey(firstArtUrl) ?: entry.key }
            HeroArt(art, layout, Modifier.fillMaxSize(), artKey)

            Box(
                Modifier.fillMaxSize().background(
                    if (desktop) Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.16f), 0.4f to Color.Transparent, 0.8f to Color.Black.copy(alpha = 0.42f), 1f to Color.Black.copy(alpha = 0.5f))
                    else if (layout == HeroLayout.Portrait) Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.18f), 0.4f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.78f))
                    else Brush.horizontalGradient(0f to Color.Black.copy(alpha = 0.7f), 0.55f to Color.Black.copy(alpha = 0.22f), 1f to Color.Transparent),
                ),
            )
            if (layout != HeroLayout.Portrait && !desktop) Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.55f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.45f))))
            if (scrim != null) {
                Box(
                    Modifier.fillMaxSize().heroScrim(scrim, blockTop, if (d.isTv) HeroScrim.TV_START_FLOOR else 0f)
                        .then(if (active) Modifier.testTag("hero-scrim") else Modifier),
                )
            }
            if (luma != null) Box(Modifier.fillMaxSize().heroScrimWindows(luma.tint, winScrimStrength, blockTop).then(if (active) Modifier.testTag("hero-scrim-win") else Modifier))
        }
        if (layout == HeroLayout.Poster && card != null) {

            Box(Modifier.fillMaxWidth().height(height)) {
                Image(
                    card, null,
                    Modifier.align(Alignment.CenterEnd).padding(end = d.pagePad + d.safeX + d.r(6f)).fillMaxHeight(0.62f).aspectRatio(2f / 3f)
                        .shadow(12.dp, RoundedCornerShape(d.radiusMd), ambientColor = Color.Black.copy(alpha = 0.5f), spotColor = Color.Black.copy(alpha = 0.5f)).clip(RoundedCornerShape(d.radiusMd)),
                    contentScale = ContentScale.Crop,
                )
            }
        }


        val portrait = layout == HeroLayout.Portrait
        val centred = portrait && !desktop
        val alignment = if (centred) Alignment.BottomCenter else Alignment.BottomStart

        val downKey = LocalHeroDownKey.current
        val registry = com.gugugaga.ds.focus.LocalFocusRegistry.current
        val heroButtons: @Composable () -> Unit = {
            Row(
                Modifier.onPreviewKeyEvent { ev ->
                    if (downKey != null && ev.type == KeyEventType.KeyDown && ev.key == Key.DirectionDown) registry.request(downKey) else false
                },
                horizontalArrangement = Arrangement.spacedBy(d.space3), verticalAlignment = Alignment.CenterVertically,
            ) {
                GlassButton(
                    action.label, primary, Modifier.focusKey(if (active) "hero-primary" else null).routeDefault(active).testTag("hero-primary"), variant = ButtonVariant.Prominent, size = if (d.isTv) ButtonSize.Md else ButtonSize.Lg,
                    icon = if (action is HeroAction.Play) GuguIcon.Play else GuguIcon.ChevronRight,
                )
                if (layout != HeroLayout.Portrait && action is HeroAction.Play) GlassButton("详情", openDetails, Modifier.focusKey(if (active) "hero-details" else null).testTag("hero-details"), size = if (d.isTv) ButtonSize.Md else ButtonSize.Lg)
            }
        }
        val block: @Composable (Modifier) -> Unit = { m ->
            Column(
                m.fillMaxWidth()

                    .alpha(if (HeroScrim.hideTextForTest) 0f else 1f)

                    .then(if (buttons) Modifier else Modifier.focusKey(if (active) "hero-primary" else null).routeDefault(active).pressable(blockPress, role = Role.Button, label = "查看 $title", onClick = open).testTag("hero-primary"))
                    .padding(start = contentPadX(), end = contentPadX(), bottom = d.r(if (desktop) 2.4f else if (d.isPhone) 1.75f else 3f))
                    .widthIn(max = if (desktop) d.r(50f) else if (portrait) d.r(40f) else d.r(34f)),
                verticalArrangement = Arrangement.spacedBy(d.space3),
                horizontalAlignment = if (centred) Alignment.CenterHorizontally else Alignment.Start,
            ) {
                if (!d.isTv) Text(
                    kicker, color = Color.White.copy(alpha = 0.82f), weight = FontWeight.SemiBold,
                    style = if (desktop) GuguTheme.type.body.copy(shadow = HERO_TEXT_SHADOW) else GuguTheme.type.caption, maxLines = 1,
                    modifier = if (active) Modifier.testTag("hero-kicker") else Modifier,
                )
                if (logo != null) {
                    val logoH = if (desktop) win.height * 0.13f else d.r(5f)
                    Image(
                        logo, title, Modifier.height(logoH).widthIn(max = if (desktop) DESK_LOGO_MAX.dp else d.r(18f)).testTag("hero-logo"), contentScale = ContentScale.Fit,
                        alignment = if (centred) Alignment.Center else Alignment.CenterStart,
                    )
                } else {
                    Text(title, color = Color.White, style = if (title.length > 14) GuguTheme.type.heading else GuguTheme.type.display, maxLines = 2, modifier = Modifier.testTag("hero-title"))
                }


                val metaLine = remember(subject, item) { heroMetaLine(subject, item.takeIf { isEpisode }) }
                if (metaLine.isNotEmpty()) {
                    val starred = metaLine.startsWith(HERO_META_STAR)
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = if (centred) Arrangement.Center else Arrangement.Start,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (starred) {
                            Icon(GuguIcon.Star, GuguTheme.colors.rating, d.r(0.85f), filled = true, strokeWidth = 1.4f)
                            Spacer(Modifier.width(d.r(0.25f)))
                        }

                        Text(
                            if (starred) metaLine.removePrefix(HERO_META_STAR).trimStart() else metaLine,
                            color = Color.White.copy(alpha = 0.9f), weight = FontWeight.SemiBold, maxLines = 1,
                            style = if (desktop) GuguTheme.type.body.copy(shadow = HERO_TEXT_SHADOW) else GuguTheme.type.body,
                            modifier = Modifier.testTag("hero-meta"),
                        )
                    }
                }
                if (buttons && !d.isTv) heroButtons()
            }
        }
        if (desktop) {
            block(Modifier.align(alignment).onGloballyPositioned { blockTop = it.positionInParent().y })
        } else {

            Box(
                Modifier.align(alignment).fillMaxWidth()
                    .onGloballyPositioned { blockTop = it.positionInParent().y }
                    .then(if (active) Modifier.testTag("hero-text-block") else Modifier),
                contentAlignment = alignment,
            ) {
                block(Modifier)
                if (d.isTv && buttons) Box(Modifier.align(Alignment.BottomEnd).padding(end = contentPadX(), bottom = d.r(3f))) { heroButtons() }
            }
        }
    }
}


@Composable
private fun BoxScope.HeroArt(image: ImageBitmap?, layout: HeroLayout, modifier: Modifier, imageKey: Any? = null) {

    val a = remember(imageKey) { Animatable(if (image != null) 1f else 0f) }
    LaunchedEffect(image, imageKey) { if (image != null && a.value < 1f) a.animateTo(1f, tween(700)) }
    if (image == null) return
    if (layout == HeroLayout.Poster) {


        Box(modifier.overscanArt(image, zoom = 1.25f, blurRadius = 26.dp, topCenter = true) { a.value * 0.55f }.testTag("hero-art-image"))
    } else {
        Image(image, null, modifier.graphicsLayer { alpha = a.value }.testTag("hero-art-image"), contentScale = ContentScale.Crop, alignment = Alignment.TopCenter)
    }
}
