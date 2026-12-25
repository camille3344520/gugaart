package com.gugugaga.app.ui

import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.gugugaga.app.data.rememberImage
import com.gugugaga.app.discover.CATALOG
import com.gugugaga.app.discover.DISCOVER_ROWS
import com.gugugaga.app.discover.DiscoverCacheStore
import com.gugugaga.app.discover.DiscoverId
import com.gugugaga.app.discover.DiscoverWork
import com.gugugaga.app.discover.HERO_FROM_TRENDING
import com.gugugaga.app.discover.TMDB_CACHE_FRESH_MS
import com.gugugaga.app.discover.discoverCard
import com.gugugaga.app.discover.discoverSubtitle
import com.gugugaga.app.discover.fetchDiscover
import com.gugugaga.app.discover.fetchTmdbLogo
import com.gugugaga.app.discover.staleNotice
import com.gugugaga.app.discover.tmdbId
import com.gugugaga.app.media.fixed1
import com.gugugaga.app.media.rememberRemoteImage
import com.gugugaga.app.model.heroPlaceholderHue
import com.gugugaga.app.nav.Route
import com.gugugaga.app.platform.PlatformDeps
import com.gugugaga.app.settings.uiSettings
import com.gugugaga.core.KtorTransport
import com.gugugaga.core.Transport
import com.gugugaga.core.currentTimeMillis
import com.gugugaga.core.platformTmdbHttpClient
import com.gugugaga.ds.components.ButtonSize
import com.gugugaga.ds.components.ButtonVariant
import com.gugugaga.ds.components.GlassButton
import com.gugugaga.ds.components.GlassSurface
import com.gugugaga.ds.components.PosterCard
import com.gugugaga.ds.components.Rail
import com.gugugaga.ds.components.Skeleton
import com.gugugaga.ds.components.SkeletonVariant
import com.gugugaga.ds.components.Text
import com.gugugaga.ds.components.remSp
import com.gugugaga.ds.glass.MaterialName
import com.gugugaga.ds.icons.GuguIcon
import com.gugugaga.ds.icons.Icon
import com.gugugaga.ds.physics.PressKind
import com.gugugaga.ds.physics.pressGraphics
import com.gugugaga.ds.physics.pressable
import com.gugugaga.ds.physics.rememberPressState
import com.gugugaga.ds.theme.ColorMath
import com.gugugaga.ds.theme.GuguTheme
import com.gugugaga.ds.theme.UiMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch


enum class DiscoverSource { Offline, Tmdb }


suspend fun readTmdbToken(deps: PlatformDeps): String =
    (try { deps.secure.get(com.gugugaga.app.settings.SecretKeys.TMDB_TOKEN) } catch (e: CancellationException) { throw e } catch (_: Exception) { null })
        ?.trim().orEmpty().ifEmpty { deps.debug.defaultSecrets?.tmdbToken.orEmpty().trim() }





fun tmdbApiBaseOf(deps: PlatformDeps): String? = deps.debug.defaultSecrets?.tmdbBaseUrl?.takeIf { it.isNotBlank() }


internal const val SKELETON_DELAY_MS = 150L


private const val HERO_AUTOPLAY_MS = 8000L


private val sharedTmdbTransport: Transport by lazy { KtorTransport(platformTmdbHttpClient()) }


private fun Modifier.bleed(inset: Dp): Modifier = layout { m, c ->
    val px = inset.roundToPx()
    val p = m.measure(c.copy(minWidth = c.maxWidth + 2 * px, maxWidth = c.maxWidth + 2 * px))
    layout(c.maxWidth, p.height) { p.place(-px, 0) }
}











@Composable
fun DiscoverPage() {
    val g = LocalGraph.current
    val c = GuguTheme.colors
    val d = GuguTheme.dimens
    val settings by g.settings.state.collectAsState()
    val carousel = settings.uiSettings.interfacePrefs.homeCarousel

    val token by produceState<String?>(null, g) { value = readTmdbToken(g.deps) }
    val onConnect = { g.nav.navigate(Route.Login()) }
    val topInset = if (d.isPhone) WindowInsets.safeDrawing.asPaddingValues().calculateTopPadding() else 0.dp
    val source = if (token.isNullOrEmpty()) DiscoverSource.Offline else DiscoverSource.Tmdb

    Page(Modifier.testTag("discover"), padTop = false) {
        Spacer(Modifier.height(topInset))

        UpdateBanner(Modifier.padding(top = d.space2))

        Column(Modifier.widthIn(max = d.r(46f)).padding(top = if (d.isPhone) d.space5 else d.space6, bottom = d.space4)) {
            Text(
                "先看看有什么好看的", Modifier.padding(bottom = d.space2).testTag("discover-title"), weight = FontWeight.ExtraBold,
                style = GuguTheme.type.display.copy(fontSize = if (d.isPhone) remSp(1.75f) else if (d.isTv) remSp(2.75f) else GuguTheme.type.display.fontSize),
            )
            Text("连接你自己的 Emby 服务器后，这里会换成本地媒体库的首页。", color = c.textDim)
            GlassButton("连接服务器", onConnect, Modifier.padding(top = d.space4).testTag("connect-server"), variant = ButtonVariant.Prominent, size = ButtonSize.Lg, icon = GuguIcon.Plus)
        }
        val t = token
        when {
            t == null -> DelayedSkeleton()
            t.isNotEmpty() -> TmdbFeed(t, carousel, onConnect)
            else -> {


                TmdbTokenHint()
                CatalogueRows(onConnect)
                DiscoverCta(onConnect)
            }
        }
        if (t != null) {
            Text(
                if (source == DiscoverSource.Tmdb) "本应用使用 TMDB 及其 API，但未经 TMDB 认可、认证或批准。榜单数据随 TMDB 更新。"
                else "以上为随应用内置的精选推荐，不联网、不需要任何账号。连接服务器后会显示你自己的媒体库。",
                Modifier.padding(top = d.space6, bottom = d.space8).testTag("discover-note"), style = GuguTheme.type.caption, color = c.textFaint,
            )
        }
    }
}










@Composable
private fun TmdbTokenHint() {
    val g = LocalGraph.current
    val d = GuguTheme.dimens
    val c = GuguTheme.colors
    val session = rememberSession()
    GlassSurface(Modifier.fillMaxWidth().padding(bottom = d.space4).testTag("discover-tmdb-hint"), material = MaterialName.Panel, radius = d.radiusLg) {
        Column(Modifier.padding(horizontal = d.space4, vertical = d.space3), verticalArrangement = Arrangement.spacedBy(d.space3)) {
            Row(horizontalArrangement = Arrangement.spacedBy(d.space3), verticalAlignment = Alignment.CenterVertically) {
                Icon(GuguIcon.Sparkles, c.text, d.r(1.35f))
                Text("填写 TMDB 令牌后显示更多推荐", weight = FontWeight.Bold, maxLines = 2, modifier = Modifier.weight(1f))
            }
            Text(
                if (session == null) "连接服务器后，可在 设置 › 弹幕 里填写。" else "令牌保存在系统安全存储里；没有它时下面是随应用内置的精选推荐。",
                style = GuguTheme.type.caption, color = c.onGlassDim, modifier = Modifier.testTag("discover-tmdb-text"),
            )
            if (session != null) {
                GlassButton("去设置", { g.nav.navigate(Route.Settings("danmaku")) }, variant = ButtonVariant.Secondary, size = ButtonSize.Sm, icon = GuguIcon.Settings, modifier = Modifier.testTag("discover-tmdb-go"))
            }
        }
    }
}


@Composable
private fun CatalogueRows(onConnect: () -> Unit) {
    for (shelf in CATALOG) DiscoverShelf(shelf.id, shelf.heading, shelf.works) { onConnect() }
}



private class FeedRow(val id: DiscoverId, val works: List<DiscoverWork>)










@Composable
private fun TmdbFeed(token: String, carousel: Boolean, onConnect: () -> Unit) {
    val g = LocalGraph.current
    val d = GuguTheme.dimens
    val transport = g.deps.transport ?: sharedTmdbTransport
    val mirror = tmdbApiBaseOf(g.deps)
    val store = remember(g) { DiscoverCacheStore(g.deps.local) }
    val cached = remember(token) { store.load() }
    val cachedRows = remember(token) { cached?.ordered().orEmpty().map { (id, works) -> FeedRow(id, works) } }

    var rows by remember(token) { mutableStateOf(cachedRows) }
    var loadedAt by remember(token) { mutableLongStateOf(cached?.at ?: 0L) }
    var failure by remember(token) { mutableStateOf(false) }
    var loading by remember(token) { mutableStateOf(cachedRows.isEmpty()) }

    var attempt by remember(token) { mutableIntStateOf(0) }
    var noticedAt by remember(token) { mutableLongStateOf(0L) }

    LaunchedEffect(token, attempt) {

        if (attempt == 0 && loadedAt > 0 && currentTimeMillis() - loadedAt <= TMDB_CACHE_FRESH_MS) {
            loading = false
            failure = false
            return@LaunchedEffect
        }
        if (rows.isEmpty()) loading = true
        failure = false
        val fetched = coroutineScope {
            DISCOVER_ROWS.map { id -> async { runCatchingNonCancel { id to fetchDiscover(id, token, transport, mirror) } } }.awaitAll()
        }
        val ok = fetched.mapNotNull { it.getOrNull() }.filter { it.second.isNotEmpty() }
        loading = false
        if (ok.isEmpty()) {

            failure = true
            noticedAt = currentTimeMillis()
            return@LaunchedEffect
        }

        val at = currentTimeMillis()

        val known = HashMap<String, String>()
        for (r in rows) for (w in r.works) w.logo?.let { known[w.key] = it }

        val merged = LinkedHashMap<DiscoverId, List<DiscoverWork>>()
        for (r in rows) merged[r.id] = r.works
        for ((id, works) in ok) merged[id] = works.map { w -> if (w.logo != null || known[w.key] == null) w else w.copy(logo = known[w.key]) }
        val ordered = DISCOVER_ROWS.mapNotNull { id -> merged[id]?.let { id to it } }
        store.save(ordered, at)
        rows = ordered.map { (id, works) -> FeedRow(id, works) }
        loadedAt = at



        val withLogos = attachLogos(ordered, token, transport, mirror) ?: return@LaunchedEffect
        rows = withLogos.map { (id, works) -> FeedRow(id, works) }
        store.save(withLogos, currentTimeMillis())
    }
    val heroWorks = remember(rows, carousel) {
        if (!carousel) emptyList()
        else rows.firstOrNull { it.id == DiscoverId.TodayTrending }?.works?.take(HERO_FROM_TRENDING).orEmpty()
    }
    val hasRows = rows.isNotEmpty()


    val washWork = remember(rows, carousel) {
        if (carousel) null else rows.asSequence().flatMap { it.works.asSequence() }.firstOrNull { !it.backdrop.isNullOrEmpty() }
    }
    val wash = washWork?.backdrop




    if (wash != null) {
        if (GuguTheme.dimens.mode == UiMode.Desktop) {
            val art = rememberImage(wash, keepPrevious = true)
            UseAtmosphere(art, key = washWork?.key, pending = art == null)
        } else {
            UseBackdropCover(rememberImage(wash, keepPrevious = true))
        }
    }

    when {
        !hasRows && loading && !failure -> DelayedSkeleton()
        else -> {
            if (failure && hasRows) {
                Text(
                    staleNotice(maxOf(0L, (noticedAt.takeIf { it > 0 } ?: currentTimeMillis()) - loadedAt)),
                    Modifier.fillMaxWidth().padding(top = d.space2, bottom = d.space4).testTag("discover-stale"), color = GuguTheme.colors.textDim,
                )
            }


            if (failure && !hasRows) TmdbFallbackNotice { attempt++ }
            if (heroWorks.isNotEmpty()) DiscoverHero(heroWorks, onConnect)
            for (row in rows) if (row.works.isNotEmpty()) DiscoverShelf(row.id.id, row.id.title, row.works) { onConnect() }
            if (failure && !hasRows) CatalogueRows(onConnect)
            DiscoverCta(onConnect)
        }
    }
}










@Composable
private fun TmdbFallbackNotice(onRetry: () -> Unit) {
    val c = GuguTheme.colors
    val d = GuguTheme.dimens
    Row(
        Modifier.fillMaxWidth().padding(top = d.space2, bottom = d.space3).testTag("discover-tmdb-error"),
        horizontalArrangement = Arrangement.spacedBy(d.space3), verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "暂时连不上 TMDB，显示的是精选片单", Modifier.weight(1f, fill = false).testTag("discover-tmdb-error-text"),
            style = GuguTheme.type.caption, color = c.textDim, maxLines = 2,
        )

        GlassButton("重试", onRetry, Modifier.testTag("discover-retry"), variant = ButtonVariant.Secondary, size = ButtonSize.Sm, icon = GuguIcon.RefreshCw)
    }
}

private inline fun <T> runCatchingNonCancel(block: () -> T): Result<T> = try {
    Result.success(block())
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    Result.failure(e)
}







private suspend fun attachLogos(
    rows: List<Pair<DiscoverId, List<DiscoverWork>>>,
    token: String,
    transport: Transport,
    mirror: String?,
): List<Pair<DiscoverId, List<DiscoverWork>>>? {
    val hero = rows.firstOrNull { it.first == DiscoverId.TodayTrending }?.second?.take(HERO_FROM_TRENDING).orEmpty()
    val missing = hero.filter { it.logo == null }
    if (missing.isEmpty()) return null
    val found: Map<String, String> = coroutineScope {
        missing.map { w ->
            async {
                val id = tmdbId(w) ?: return@async null
                runCatchingNonCancel { fetchTmdbLogo(w.kind, id, token, transport, mirror) }.getOrNull()?.let { w.key to it }
            }
        }.awaitAll().filterNotNull().toMap()
    }
    if (found.isEmpty()) return null
    fun withLogo(w: DiscoverWork): DiscoverWork = w.copy(logo = w.logo ?: found[w.key])
    return rows.map { (id, works) -> id to if (id == DiscoverId.TodayTrending) works.map(::withLogo) else works }
}




@Composable
private fun discoverHeroHeight(): Dp {
    val d = GuguTheme.dimens
    val win = windowDp()
    return when {

        d.isTv -> minOf(win.width * 9f / 16f, win.height * 0.42f)
        d.mode == UiMode.Desktop -> minOf(win.height * 0.42f, win.width * 9f / 16f).coerceAtLeast(d.r(16f))
        !isLandscape() -> (win.width * 0.62f).coerceIn(d.r(14f), d.r(30f))
        else -> minOf(win.width * 9f / 16f, win.height * 0.5f)
    }
}






@Composable
private fun DiscoverHero(works: List<DiscoverWork>, onOpen: () -> Unit) {
    val d = GuguTheme.dimens
    val height = discoverHeroHeight()
    val pager = rememberPagerState(pageCount = { works.size })
    val scope = rememberCoroutineScope()
    val reduced = GuguTheme.current.motion.reducedMotion
    var paused by remember { mutableStateOf(false) }
    val active = if (works.isEmpty()) 0 else pager.currentPage.coerceIn(0, works.size - 1)


    val activeWork = works.getOrNull(active)
    val artUrl = activeWork?.let { it.backdrop ?: it.poster }
    if (GuguTheme.dimens.mode == UiMode.Desktop) {
        val art = rememberImage(artUrl, keepPrevious = true)
        UseAtmosphere(art, key = activeWork?.key, pending = art == null && artUrl != null)
    } else {
        UseBackdropCover(rememberImage(artUrl, keepPrevious = true))
    }

    LaunchedEffect(works.firstOrNull()?.key) { if (works.isNotEmpty()) pager.scrollToPage(0) }
    LaunchedEffect(works.size, reduced, paused) {
        if (works.size < 2 || reduced || paused) return@LaunchedEffect
        while (true) {
            delay(HERO_AUTOPLAY_MS)
            pager.animateScrollToPage((pager.currentPage + 1) % works.size, animationSpec = tween(600))
        }
    }

    Box(Modifier.fillMaxWidth().padding(top = d.space4).height(height).bleed(d.pagePad + d.safeX).onFocusChanged { paused = it.hasFocus }.testTag("discover-hero")) {
        HorizontalPager(pager, Modifier.fillMaxSize()) { page ->

            works.getOrNull(page)?.let { work -> DiscoverHeroSlide(work, height) { onOpen() } }
        }
        if (works.size > 1 && !HeroScrim.hideTextForTest) {

            Row(
                Modifier.align(Alignment.BottomCenter).padding(bottom = d.space3).testTag("discover-hero-dots"),
                horizontalArrangement = Arrangement.spacedBy(d.r(0.5f)), verticalAlignment = Alignment.CenterVertically,
            ) {
                works.forEachIndexed { i, work ->
                    val on = i == active
                    val press = rememberPressState(PressKind.Button)
                    Box(
                        Modifier.height(d.r(0.5f)).width(if (on) d.r(1.4f) else d.r(0.5f)).clip(CircleShape)
                            .background(Color.White.copy(alpha = if (on) 0.95f else 0.4f))
                            .pressable(press, label = "第 ${i + 1} 张：${work.title}", focusable = !d.isTv) { scope.launch { pager.animateScrollToPage(i) } }
                            .testTag("discover-hero-dot-$i"),
                    )
                }
            }
        }
    }
}







private fun Modifier.fadeEdges(top: Dp, bottom: Dp): Modifier = this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        val h = size.height
        if (h <= 0f) return@drawWithContent
        val t = top.toPx().coerceIn(0f, h)
        val b = bottom.toPx().coerceIn(0f, h)
        if (t > 0f) {
            val stops = Array(9) { i ->
                val k = i / 8f

                k to Color.Black.copy(alpha = k * k * (3f - 2f * k))
            }
            drawRect(Brush.verticalGradient(*stops, startY = 0f, endY = t), size = Size(size.width, t), blendMode = BlendMode.DstIn)
        }
        if (b > 0f) {
            val stops = Array(9) { i ->
                val k = i / 8f
                k to Color.Black.copy(alpha = 1f - k * k * (3f - 2f * k))
            }
            drawRect(
                Brush.verticalGradient(*stops, startY = h - b, endY = h),
                topLeft = Offset(0f, h - b),
                size = Size(size.width, b),
                blendMode = BlendMode.DstIn,
            )
        }
    }

@Composable
private fun DiscoverHeroSlide(work: DiscoverWork, height: Dp, onClick: () -> Unit) {
    val d = GuguTheme.dimens
    val desktop = d.mode == UiMode.Desktop
    val press = rememberPressState(PressKind.Card)
    val art = rememberRemoteImage(work.backdrop)
    val logo = rememberRemoteImage(work.logo)
    val (phA, phB) = remember(work.key) {
        val hue = heroPlaceholderHue(work.title).toDouble()
        ColorMath.color(ColorMath.hslToHex(hue, 0.14, 0.22)) to ColorMath.color(ColorMath.hslToHex((hue + 24) % 360, 0.16, 0.09))
    }

    Box(
        Modifier.fillMaxSize().pressGraphics(press)
            .pressable(press, label = "${work.title}：连接服务器", focusable = !d.isTv, onClick = onClick)
            .testTag("discover-hero-slide-${work.key}"),
    ) {


        Box(


            Modifier.fillMaxSize()
                .then(if (desktop) Modifier.fadeEdges(top = 48.dp, bottom = height * 0.30f) else Modifier)
                .background(Brush.linearGradient(listOf(phA, phB))),
        ) {
            if (art != null) Image(art, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alignment = Alignment.TopCenter)

            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.45f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.78f))))
        }
        Column(
            Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(start = d.pagePad + d.safeX, end = d.pagePad + d.safeX, bottom = d.r(2.6f)).widthIn(max = d.r(34f)),
            verticalArrangement = Arrangement.spacedBy(d.space2),
        ) {
            if (logo != null) {
                Image(
                    logo, work.title, Modifier.height(d.r(3.2f)).widthIn(max = d.r(18f)).testTag("discover-hero-logo"),
                    contentScale = ContentScale.Fit, alignment = Alignment.CenterStart,
                )
            } else {
                Text(
                    work.title, Modifier.testTag("discover-hero-title"), color = Color.White, weight = FontWeight.ExtraBold,
                    style = if (work.title.length > 12) GuguTheme.type.heading else GuguTheme.type.display, maxLines = 2,
                )
            }
            Text("今日热门 · ${discoverSubtitle(work.kind, work.year, work.rating)}", color = Color.White.copy(alpha = 0.82f), weight = FontWeight.SemiBold, style = GuguTheme.type.caption, maxLines = 1)
        }
    }
}



@Composable
private fun DiscoverShelf(id: String, title: String, works: List<DiscoverWork>, onOpen: (DiscoverWork) -> Unit) {
    val d = GuguTheme.dimens
    Rail(title, Modifier.padding(top = d.space5, bottom = d.space6).bleed(d.pagePad + d.safeX).testTag("discover-rail-$id"), large = true) {
        items(works.size, key = { works[it].key }) { i -> DiscoverCard(works[i]) { onOpen(works[i]) } }
    }
}

@Composable
private fun DiscoverCard(work: DiscoverWork, onClick: () -> Unit) {
    val card = remember(work) { discoverCard(work) }
    val image = rememberRemoteImage(card.image)
    PosterCard(
        card.title, image, Modifier.testTag("discover-card-${work.key}"), subtitle = card.subtitle,
        rating = card.rating?.let(::fixed1), onClick = onClick,
    )
}


@Composable
private fun DiscoverCta(onConnect: () -> Unit) {
    val c = GuguTheme.colors
    val d = GuguTheme.dimens
    val shape = RoundedCornerShape(d.radiusLg)
    val body: @Composable () -> Unit = {
        Column(Modifier.widthIn(min = d.r(16f), max = d.r(36f)), verticalArrangement = Arrangement.spacedBy(d.space2)) {
            Text("想看自己的片库？", style = GuguTheme.type.heading, weight = FontWeight.ExtraBold)
            Text("连接 Emby 服务器后，首页会换成本地媒体库：继续观看、最近添加、下一集都会出现在这里。", color = c.textDim)
        }
    }
    val button: @Composable (Modifier) -> Unit = { m -> GlassButton("连接服务器", onClick = onConnect, modifier = m.testTag("connect-server-cta"), variant = ButtonVariant.Prominent, size = ButtonSize.Lg, icon = GuguIcon.Plus) }
    val box = Modifier.fillMaxWidth().padding(top = d.space7, bottom = d.space5).clip(shape).background(c.fill1, shape).border(1.dp, c.border, shape)
    if (d.isPhone) Column(box.padding(d.space4).testTag("discover-cta"), verticalArrangement = Arrangement.spacedBy(d.space4)) { body(); button(Modifier.fillMaxWidth()) }
    else Row(box.padding(horizontal = d.space6, vertical = d.space5).testTag("discover-cta"), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        Column(Modifier.weight(1f)) { body() }
        button(Modifier)
    }
}


@Composable
private fun DelayedSkeleton() {
    val show by produceState(false) { delay(SKELETON_DELAY_MS); value = true }
    if (!show) return
    ShelfSkeleton(DiscoverId.TrendingTv.title)
    ShelfSkeleton(DiscoverId.TrendingMovie.title)
}

@Composable
private fun ShelfSkeleton(title: String) {
    val d = GuguTheme.dimens
    Column(Modifier.padding(top = d.space5, bottom = d.space6).testTag("discover-skeleton"), verticalArrangement = Arrangement.spacedBy(d.space3)) {
        Skeleton(SkeletonVariant.Text, Modifier.width(d.r(9f)))
        Row(horizontalArrangement = Arrangement.spacedBy(d.space4)) {
            repeat(if (d.isPhone) 3 else 8) { Skeleton(SkeletonVariant.Poster, Modifier.width(d.posterW)) }
        }
    }
}