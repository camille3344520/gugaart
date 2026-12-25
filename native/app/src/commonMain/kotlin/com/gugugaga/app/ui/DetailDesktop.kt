package com.gugugaga.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.gugugaga.app.data.ImagePriority
import com.gugugaga.app.data.rememberImage
import com.gugugaga.app.data.rememberImageWithSource
import com.gugugaga.app.model.HeroArtKind
import com.gugugaga.app.model.DESK_CLUSTER_GAP
import com.gugugaga.app.model.deskGap
import com.gugugaga.app.model.DESK_LOGO_MAX
import com.gugugaga.app.model.DESK_PLAY_PILL_H
import com.gugugaga.app.player.DesktopButtonD
import com.gugugaga.ds.glass.glassSource
import com.gugugaga.ds.components.ButtonSize
import com.gugugaga.ds.components.ButtonVariant
import com.gugugaga.ds.components.GlassButton
import com.gugugaga.ds.components.GlassCircleButton
import com.gugugaga.ds.components.IconButton
import com.gugugaga.app.model.DeskRow
import com.gugugaga.app.model.deskCardWidth
import com.gugugaga.app.model.PlaySelection
import com.gugugaga.app.model.TrackKind
import com.gugugaga.app.model.applyChoice
import com.gugugaga.app.model.audioChoices
import com.gugugaga.app.model.hasTrackChoice
import com.gugugaga.app.model.heroArtKind
import com.gugugaga.app.model.jsToFixed
import com.gugugaga.app.model.subtitleChoices
import com.gugugaga.app.model.versionRows
import com.gugugaga.app.nav.Route
import com.gugugaga.app.settings.uiSettings
import com.gugugaga.core.BaseItemDto
import com.gugugaga.core.ImageUrlOptions
import com.gugugaga.core.MediaSourceInfo
import com.gugugaga.core.pickMediaSource
import com.gugugaga.ds.components.ArtImage
import com.gugugaga.ds.components.Menu
import com.gugugaga.ds.components.MenuEntry
import com.gugugaga.ds.components.MenuItem
import com.gugugaga.ds.components.MenuSeparator
import com.gugugaga.ds.components.MenuStyle
import com.gugugaga.ds.components.PetalSpinner
import com.gugugaga.ds.components.PopoverAlign
import com.gugugaga.ds.components.Text
import com.gugugaga.ds.components.remSp
import com.gugugaga.ds.focus.focusKey
import com.gugugaga.ds.focus.routeDefault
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
import com.gugugaga.ds.theme.GuguTheme
import kotlinx.coroutines.launch










internal fun senFacts(item: BaseItemDto, source: MediaSourceInfo?): List<String> {
    val out = ArrayList<String>()
    val ticks = source?.runTimeTicks ?: item.runTimeTicks
    if (ticks != null && ticks > 0) {
        val min = (ticks / 600_000_000L).toInt()
        out += if (min >= 60) "${min / 60}小时${if (min % 60 > 0) "${min % 60}分钟" else ""}" else "${maxOf(1, min)}分钟"
    }
    val v = source?.mediaStreams?.firstOrNull { it.type == "Video" }
    val h = v?.height
    val w = v?.width
    if (h != null && h > 0) {
        out += when {
            (w ?: 0) >= 3800 || h >= 2100 -> "4K"
            (w ?: 0) >= 1900 || h >= 1000 -> "1080P"
            (w ?: 0) >= 1270 || h >= 700 -> "720P"
            else -> "${h}P"
        }
    }
    val fps = v?.realFrameRate ?: v?.averageFrameRate
    if (fps != null && fps > 0) out += "${kotlin.math.round(fps).toInt()}FPS"
    val size = source?.size
    if (size != null && size > 0) {
        val mb = size / 1_048_576.0
        out += if (mb >= 1024) "${jsToFixed(mb / 1024.0, 1)}G" else "${kotlin.math.round(mb).toInt()}M"
    }
    return out
}


@Composable
private fun WhitePill(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: GuguIcon? = null,
    active: Boolean = false,
    text: String? = null,
    sub: String? = null,
    loading: Boolean = false,
    enabled: Boolean = true,
    height: Dp = SEN_PILL_H,
) {
    val c = GuguTheme.colors
    val press = rememberPressState(PressKind.Button)
    val shape = RoundedCornerShape(percent = 50)
    Row(
        modifier.height(height).focusRing(press, shape).pressGraphics(press).clip(shape).background(c.prominentBrush, shape)
            .pressHighlight(press, shape, c.prominentFx, 1.3f)
            .pressable(press, enabled = enabled && !loading, label = if (sub != null) "$label，$sub" else label, onClick = onClick)
            .graphicsLayer { alpha = if (enabled) 1f else 0.6f }
            .padding(horizontal = 18.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (loading) PetalSpinner(18.dp, c.prominentFg)
        else if (icon != null) Box(contentAlignment = Alignment.Center) {

            if (active) Icon(icon, c.dangerFill, 18.dp, strokeWidth = 0.01f, filled = true)
            Icon(icon, c.prominentFg, 18.dp, strokeWidth = 2.1f, filled = icon == GuguIcon.Play)
        }


        if (text != null) {
            Text(text, color = c.prominentFg, weight = FontWeight.Bold, size = remSp(0.9375f), maxLines = 1)
            if (sub != null) Text("·", color = c.prominentFg.copy(alpha = 0.55f), weight = FontWeight.Bold, size = remSp(0.9375f), maxLines = 1)
            if (sub != null) Text(sub, color = c.prominentFg.copy(alpha = 0.72f), weight = FontWeight.SemiBold, size = remSp(0.875f), maxLines = 1)
        }
    }
}


private val SEN_PILL_H = DESK_PLAY_PILL_H.dp


private val SEN_CLUSTER_W = 340.dp


private fun deskStillWidth(win: androidx.compose.ui.unit.DpSize): Dp = deskCardWidth(DeskRow.Wide, win.width.value.toDouble()).dp










internal fun Modifier.fadeScrollEdges(left: Dp, right: Dp): Modifier {
    if (left <= 0.dp && right <= 0.dp) return this
    return this
        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithContent {
            drawContent()
            val w = size.width
            val h = size.height
            if (w <= 0f || h <= 0f) return@drawWithContent
            val l = left.toPx().coerceIn(0f, w)
            val r = right.toPx().coerceIn(0f, w)
            if (l > 0f) {
                val stops = Array(9) { i ->
                    val k = i / 8f
                    k to Color.Black.copy(alpha = k * k * (3f - 2f * k))
                }
                drawRect(
                    Brush.horizontalGradient(*stops, startX = 0f, endX = l),
                    size = Size(l, h),
                    blendMode = BlendMode.DstIn,
                )
            }
            if (r > 0f) {
                val stops = Array(9) { i ->
                    val k = i / 8f
                    k to Color.Black.copy(alpha = 1f - k * k * (3f - 2f * k))
                }
                drawRect(
                    Brush.horizontalGradient(*stops, startX = w - r, endX = w),
                    topLeft = Offset(w - r, 0f),
                    size = Size(r, h),
                    blendMode = BlendMode.DstIn,
                )
            }
        }
}

@Composable
internal fun SenDetailHero(
    item: BaseItemDto,
    art: ItemArt,
    act: DetailActions,
    sources: List<MediaSourceInfo>,
    selection: PlaySelection,
    onSelection: (PlaySelection) -> Unit,
    loading: Boolean = false,
    eyebrow: String? = null,
    episodes: List<BaseItemDto>? = null,
    currentEpisodeId: String? = null,
    seasons: List<BaseItemDto> = emptyList(),
    seasonId: String? = null,
    onSeason: (String) -> Unit = {},
) {
    val g = LocalGraph.current
    val c = GuguTheme.colors
    val d = GuguTheme.dimens
    val win = windowDp()
    val settings by g.settings.state.collectAsState()
    val kind = heroArtKind(false, settings.uiSettings.interfacePrefs.detailImage, art.landscape != null, art.poster != null)


    val heroArt = rememberImageWithSource(remember(art) { art.landscapeChain.ifEmpty { listOfNotNull(art.landscape, art.poster2x ?: art.poster) } }, priority = ImagePriority.FirstScreen)
    val img = heroArt?.second
    val artSource = com.gugugaga.app.media.imageUrlItemId(heroArt?.first) ?: art.artSourceId
    val logo = rememberImage(art.logo, keepPrevious = true, priority = ImagePriority.FirstScreen)

    val stripSeries = rememberSeriesOf(item)
    val stripFallback = remember(art) { listOfNotNull(art.landscape) }
    val source = pickMediaSource(sources, selection.mediaSourceId)
    val user = act.user
    val padX = contentPadX()
    SenDetailBarActions(act, sources, selection, onSelection)

    Box(Modifier.fillMaxWidth().heightIn(min = win.height).testTag("detail-hero")) {
        val artKey = remember(heroArt?.first, item.id) { com.gugugaga.app.media.imageIdentityKey(heroArt?.first) ?: item.id }


        Box(Modifier.matchParentSize().glassSource().testTag("detail-hero-art-${artSource ?: "none"}")) {

            val a = remember(artKey) { Animatable(if (img != null) 1f else 0f) }
            LaunchedEffect(img, artKey) { if (img != null && a.value < 1f) a.animateTo(1f, tween(500)) }


            if (img != null) {
                Box(Modifier.fillMaxSize().fadeToPage(win.height * 0.40f)) {

                    Box(Modifier.fillMaxSize().graphicsLayer { alpha = a.value }) {
                        Image(img, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alignment = if (kind == HeroArtKind.Landscape) Alignment.TopCenter else Alignment.Center)
                        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.3f to Color.Transparent, 0.6f to Color.Black.copy(alpha = 0.38f), 0.86f to Color.Black.copy(alpha = 0.55f), 1f to Color.Black.copy(alpha = 0.55f))))
                    }
                }
            }
        }
        Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(bottom = d.space4), verticalArrangement = Arrangement.spacedBy(DESK_CLUSTER_GAP.dp)) {

            Column(Modifier.padding(horizontal = padX), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (eyebrow != null) Text(eyebrow, color = Color.White.copy(alpha = 0.82f), weight = FontWeight.SemiBold, style = GuguTheme.type.caption, maxLines = 1)
                if (logo != null) Image(logo, item.name, Modifier.heightIn(max = d.r(5f)).widthIn(max = DESK_LOGO_MAX.dp).testTag("detail-logo"), contentScale = ContentScale.Fit, alignment = Alignment.CenterStart)
                else Text(item.name, color = Color.White, style = GuguTheme.type.display, maxLines = 2, modifier = Modifier.testTag("detail-title"))
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = padX), horizontalArrangement = Arrangement.spacedBy(40.dp), verticalAlignment = Alignment.Bottom) {

                Column(Modifier.width(SEN_CLUSTER_W).testTag("detail-buttons"), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    WhitePill(
                        act.label.main, { act.play(if (act.startMs > 0) act.startMs else null) }, Modifier.fillMaxWidth().focusKey("detail-play").routeDefault().testTag("detail-play"),
                        icon = GuguIcon.Play, text = act.label.main, sub = act.label.sub, loading = loading && act.target == null, enabled = act.target != null || loading,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            GlassCircleButton(
                                icon = GuguIcon.Heart,
                                label = if (user.favorite) "已收藏" else "收藏",
                                onClick = { user.setFavorite(!user.favorite) },
                                modifier = Modifier.focusKey("detail-favorite").testTag("detail-favorite"),
                                size = DesktopButtonD,
                                active = user.favorite,
                                enabled = !user.busy,
                            )
                            Text(
                                if (user.favorite) "已收藏" else "收藏",
                                modifier = Modifier.testTag("detail-favorite-label"),
                                color = Color.White.copy(alpha = 0.82f),
                                style = GuguTheme.type.caption,
                                maxLines = 1,
                            )
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            GlassCircleButton(
                                icon = if (user.played) GuguIcon.CircleCheck else GuguIcon.Check,
                                label = if (user.played) "已看" else "标记已看",
                                onClick = { user.setPlayed(!user.played) },
                                modifier = Modifier.focusKey("detail-played").testTag("detail-played"),
                                size = DesktopButtonD,
                                active = user.played,
                                enabled = !user.busy,
                            )
                            Text(
                                if (user.played) "已看" else "标记已看",
                                modifier = Modifier.testTag("detail-played-label"),
                                color = Color.White.copy(alpha = 0.82f),
                                style = GuguTheme.type.caption,
                                maxLines = 1,
                            )
                        }
                    }
                }

                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    val score = item.communityRating?.takeIf { it > 0 }
                    if (score != null) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(GuguIcon.Star, c.rating, 16.dp, filled = true, strokeWidth = 1.4f)
                        Text(jsToFixed(score.toDouble(), 1), color = Color.White, weight = FontWeight.Bold, maxLines = 1)
                    }
                    val facts = senFacts(act.target ?: item, source)
                    if (facts.isNotEmpty()) Text(facts.joinToString("   "), Modifier.testTag("detail-facts"), color = Color.White, weight = FontWeight.SemiBold, maxLines = 1)
                    val overview = (act.target?.takeIf { it.id != item.id && !it.overview.isNullOrBlank() } ?: item).overview
                    if (!overview.isNullOrBlank()) Text(overview.replace(Regex("\\s+"), " "), Modifier.testTag("detail-overview"), color = Color.White.copy(alpha = 0.9f), maxLines = 3)
                }
            }
            if (episodes != null) EpisodeStrip(episodes, currentEpisodeId, seasons, seasonId, onSeason, stripSeries, stripFallback)
        }
    }
}


@Composable
private fun EpisodeStrip(episodes: List<BaseItemDto>, currentId: String?, seasons: List<BaseItemDto>, seasonId: String?, onSeason: (String) -> Unit, series: BaseItemDto?, fallbackArt: List<String>) {
    val g = LocalGraph.current
    val c = GuguTheme.colors
    val d = GuguTheme.dimens
    val padX = contentPadX()
    val stillW = deskStillWidth(windowDp())
    val list = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var open by remember { mutableStateOf(false) }
    val anchor = remember { SceneAnchor() }
    val season = seasons.firstOrNull { it.id == seasonId }
    val start = episodes.indexOfFirst { it.id == currentId }.coerceAtLeast(0)
    LaunchedEffect(currentId, episodes.size) { if (start > 0) list.scrollToItem((start - 1).coerceAtLeast(0)) }
    Column(Modifier.fillMaxWidth().testTag("detail-episodes"), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = padX), verticalAlignment = Alignment.CenterVertically) {
            val press = rememberPressState(PressKind.Button)
            val shape = RoundedCornerShape(10.dp)
            Row(
                Modifier.sceneAnchor(anchor).clip(shape).pressHighlight(press, shape).focusRing(press, shape)
                    .pressable(press, enabled = seasons.size > 1, label = "选择季") { open = !open }.padding(horizontal = 6.dp, vertical = 4.dp).testTag("detail-season"),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(season?.name ?: "剧集", color = Color.White, weight = FontWeight.SemiBold, size = remSp(1.15f), maxLines = 1)
                if (seasons.size > 1) Icon(GuguIcon.ChevronDown, Color.White, 18.dp, strokeWidth = 2.4f)
            }
            Menu(open, anchor, { open = false }, seasons.map { s -> MenuItem(s.name, { onSeason(s.id) }, checked = s.id == seasonId) }, style = MenuStyle.Cascade)
            Spacer(Modifier.weight(1f))
            StripGlyph(GuguIcon.ArrowLeftToLine, "到第一集", Modifier.testTag("detail-ep-first")) { scope.launch { list.animateScrollToItem(0) } }
            StripGlyph(GuguIcon.ArrowRightToLine, "到最后一集", Modifier.testTag("detail-ep-last")) { scope.launch { list.animateScrollToItem((episodes.size - 1).coerceAtLeast(0)) } }

            GlassButton(
                "更多", { seasonId?.let { g.nav.navigate(Route.Item(it)) } }, Modifier.padding(start = 12.dp).testTag("detail-ep-more"),
                variant = ButtonVariant.Secondary, size = ButtonSize.Sm, enabled = seasonId != null,
            )
        }
        val fadeL = if (list.canScrollBackward) 48.dp else 0.dp
        val fadeR = if (list.canScrollForward) 48.dp else 0.dp
        LazyRow(
            state = list,
            modifier = Modifier.fillMaxWidth().testTag("detail-episodes-strip").fadeScrollEdges(fadeL, fadeR),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = padX),
            horizontalArrangement = Arrangement.spacedBy(deskGap(windowDp().width.value.toDouble()).dp),
        ) {
            items(episodes, key = { it.id }) { ep -> EpisodeStill(ep, stillW, ep.id == currentId, series, fallbackArt) { g.nav.navigate(Route.Item(ep.id)) } }
        }
    }
}


@Composable
private fun StripGlyph(icon: GuguIcon, label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(Modifier.padding(end = 12.dp)) { IconButton(icon, label, onClick, modifier, size = ButtonSize.Sm) }
}

@Composable
private fun EpisodeStill(ep: BaseItemDto, width: Dp, current: Boolean, series: BaseItemDto?, fallbackArt: List<String>, onOpen: () -> Unit) {
    val ctx = rememberUrlContext()


    val urls = remember(ep, ctx, series, fallbackArt) {
        val chain = if (ctx == null) emptyList() else com.gugugaga.app.media.episodeStillUrls(ctx, ep, series, com.gugugaga.app.media.ImageSizes.options(com.gugugaga.app.media.ImagePurpose.Still))
        (chain + fallbackArt).distinct()
    }
    val image = rememberImage(urls)
    val press = rememberPressState(PressKind.Card)
    val shape = RoundedCornerShape(14.dp)
    val code = listOfNotNull(ep.indexNumber?.let { "E" + it.toString().padStart(2, '0') }, ep.name.takeIf { it.isNotBlank() }).joinToString(" · ")
    val contextMenu = LocalItemContextMenu.current
    val onLong = if (contextMenu != null) ({ contextMenu.open(ep) }) else null
    Column(Modifier.width(width).pressable(press, label = code, onLongClick = onLong, onClick = onOpen).testTag("detail-ep-${ep.id}"), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(16f / 9f).focusRing(press, shape, lift = 0.67f).pressGraphics(press)
                .then(if (current) Modifier.border(2.dp, Color.White, shape) else Modifier)
                .clip(shape).background(Color(0xFF2B2B2F)).pressHighlight(press, shape)
                .testTag("ep-still-${ep.id}"),
        ) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Icon(GuguIcon.Clapperboard, Color.White.copy(alpha = 0.35f), 44.dp, strokeWidth = 1.6f) }
            ArtImage(image, code, Modifier.fillMaxSize().padding(if (current) 2.dp else 0.dp).clip(RoundedCornerShape(12.dp)))
        }
        Text(code, Modifier.padding(start = 4.dp), color = Color.White, weight = FontWeight.SemiBold, size = remSp(0.875f), maxLines = 1)
    }
}


@Composable
private fun SenDetailBarActions(act: DetailActions, sources: List<MediaSourceInfo>, selection: PlaySelection, onSelection: (PlaySelection) -> Unit) {
    val g = LocalGraph.current
    val user = act.user
    val source = pickMediaSource(sources, selection.mediaSourceId)
    val items: List<MenuEntry> = buildList {
        add(MenuItem("从头播放", { act.play(0L) }, enabled = act.target != null, testTag = "detail-restart"))
        if (sources.size > 1) add(MenuItem("视频", {}, testTag = "detail-video", submenu = versionRows(sources).map { r -> MenuItem(r.title, { onSelection(PlaySelection(mediaSourceId = r.id)) }, checked = r.id == source?.id, hint = r.detail.takeIf { it.isNotEmpty() }) }))
        if (hasTrackChoice(source, TrackKind.Audio)) add(MenuItem("音频", {}, testTag = "detail-audio", submenu = audioChoices(source, selection).map { ch -> MenuItem(ch.label, { onSelection(applyChoice(selection, TrackKind.Audio, ch)) }, checked = ch.checked) }))
        if (hasTrackChoice(source, TrackKind.Subtitle)) add(MenuItem("字幕", {}, testTag = "detail-subtitle", submenu = subtitleChoices(source, selection).map { ch -> MenuItem(ch.label, { onSelection(applyChoice(selection, TrackKind.Subtitle, ch)) }, checked = ch.checked) }))
        if (act.hasTrailer) add(MenuItem("预告片", { act.openTrailer() }, testTag = "detail-trailer"))
        add(MenuSeparator)
        add(MenuItem("喜欢", { user.setLike(if (user.likes == true) null else true) }, checked = user.likes == true, enabled = !user.busy, testTag = "detail-like"))
        add(MenuItem("不喜欢", { user.setLike(if (user.likes == false) null else false) }, checked = user.likes == false, enabled = !user.busy, testTag = "detail-dislike"))
    }
    DesktopBarActions {
        var open by remember { mutableStateOf(false) }
        val anchor = remember { SceneAnchor() }


        BarCircle(GuguIcon.Ellipsis, "更多选项", { open = !open }, Modifier.sceneAnchor(anchor).testTag("detail-more"), pressed = open)
        Menu(open, anchor, { open = false }, items, style = MenuStyle.Cascade, align = PopoverAlign.End)
    }
}
