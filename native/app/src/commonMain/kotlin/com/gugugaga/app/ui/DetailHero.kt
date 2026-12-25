package com.gugugaga.app.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import com.gugugaga.core.formatRuntime
import com.gugugaga.core.DurationStyle
import com.gugugaga.app.model.yearsText
import com.gugugaga.app.model.jsToFixed

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import com.gugugaga.ds.glass.glassSource
import com.gugugaga.ds.focus.FocusRowChain
import com.gugugaga.ds.focus.routeDefault
import com.gugugaga.ds.focus.focusKey
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import com.gugugaga.app.data.rememberImage
import com.gugugaga.app.data.rememberQuery
import com.gugugaga.app.data.rememberTmdbLogo
import com.gugugaga.app.model.DetailKind
import com.gugugaga.app.model.HeroArtKind
import com.gugugaga.app.model.MetaChip
import com.gugugaga.app.model.MetaChipKind
import com.gugugaga.app.model.PlayLabel
import com.gugugaga.app.model.PlaySelection
import com.gugugaga.app.model.SideFact
import com.gugugaga.app.model.SideFactKey
import com.gugugaga.app.model.TrackKind
import com.gugugaga.app.model.applyChoice
import com.gugugaga.app.model.audioChoices
import com.gugugaga.app.model.clockLabel
import com.gugugaga.app.model.coverUrl
import com.gugugaga.app.model.episodeCode
import com.gugugaga.app.model.phoneResumeLabel
import com.gugugaga.app.model.hasTrackChoice
import com.gugugaga.app.model.heroArtKind
import com.gugugaga.app.model.metaChips
import com.gugugaga.app.model.overviewNeedsToggle
import com.gugugaga.app.model.playLabel
import com.gugugaga.app.model.playRoute
import com.gugugaga.app.model.resumeMs
import com.gugugaga.app.model.sideFacts
import com.gugugaga.app.model.subtitleChoices
import com.gugugaga.app.model.tmdbStills
import com.gugugaga.app.model.tmdbTarget
import com.gugugaga.app.model.versionChipText
import com.gugugaga.app.model.versionRows
import com.gugugaga.app.settings.uiSettings
import com.gugugaga.core.BaseItemDto
import com.gugugaga.core.ImageKind
import com.gugugaga.app.data.ImagePriority
import com.gugugaga.app.media.ImagePurpose
import com.gugugaga.app.media.ImageSizes
import com.gugugaga.core.ImageUrlOptions
import com.gugugaga.core.ItemsRequestOptions
import com.gugugaga.core.MediaSourceInfo
import com.gugugaga.core.UserItemDataDto
import com.gugugaga.core.describeEmbyError
import com.gugugaga.core.pickMediaSource
import com.gugugaga.ds.components.ActionIconButton
import com.gugugaga.ds.components.ActionIconRow
import com.gugugaga.ds.components.actionRowHeight
import com.gugugaga.ds.components.Badge
import com.gugugaga.ds.components.BadgeTone
import com.gugugaga.ds.components.BadgeVariant
import com.gugugaga.ds.components.CircleVariant
import com.gugugaga.ds.components.GlassButton
import com.gugugaga.ds.components.GlassCircleButton
import com.gugugaga.ds.components.IconButton
import com.gugugaga.ds.components.IconButtonVariant
import com.gugugaga.ds.components.ButtonSize
import com.gugugaga.ds.components.Menu
import com.gugugaga.ds.components.MenuItem
import com.gugugaga.ds.components.PlayButton
import com.gugugaga.ds.components.remSp
import com.gugugaga.ds.components.Text
import com.gugugaga.ds.components.ToastTone
import com.gugugaga.ds.glass.SceneAnchor
import com.gugugaga.ds.glass.sceneAnchor
import com.gugugaga.ds.icons.GuguIcon
import com.gugugaga.ds.icons.Icon
import com.gugugaga.ds.physics.PressKind
import com.gugugaga.ds.physics.pressable
import com.gugugaga.ds.physics.rememberPressState
import com.gugugaga.ds.theme.GuguTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.focus.onFocusChanged
import kotlin.math.min
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.roundToInt














data class ItemArt(
    val poster: String?, val poster2x: String?, val landscape: String?, val logo: String?, val cover: String?,
    val landscapeChain: List<String> = emptyList(),
    val artSourceId: String? = null,
)






@Composable
internal fun rememberSeriesOf(item: BaseItemDto): BaseItemDto? {
    val g = LocalGraph.current
    val session = rememberSession()
    val wanted = (item.type == "Episode" || item.type == "Season") && !item.seriesId.isNullOrEmpty()
    val cached = item.seriesId?.let { g.queries.cachedItem(it) }
    val q = rememberQuery(if (wanted && session != null) "item|${session.identity}|${item.seriesId}" else null, staleMs = 30_000L) {
        session!!.client.getItem(item.seriesId!!, ItemsRequestOptions(imageTypeLimit = 20))
    }
    return q.data ?: cached
}





@Composable
private fun rememberTmdbArt(item: BaseItemDto, series: BaseItemDto?, wanted: Boolean): String? {
    val g = LocalGraph.current
    val target = remember(item.id, item.providerIds, series?.id, series?.providerIds) { tmdbTarget(item) ?: series?.let { tmdbTarget(it) } }
    val art by produceState<String?>(null, item.id, target, wanted) {
        value = null
        val t = target
        if (t == null || !wanted) return@produceState
        value = runCatching { g.danmaku.tmdbBackdrops(t.kind, t.id).let { tmdbStills(it) } }.getOrDefault(emptyList()).firstOrNull()?.src
    }
    return art
}

@Composable
fun rememberItemArt(item: BaseItemDto): ItemArt {
    val ctx = rememberUrlContext() ?: return ItemArt(null, null, null, null, null)
    val series = rememberSeriesOf(item)


    val screenWidth = windowWidthPx()



    val backdropSeed = remember(item.id) { kotlin.random.Random.nextInt(100) }
    val own = remember(
        item.id, item.type, item.imageTags, item.backdropImageTags, item.parentBackdropImageTags, item.parentThumbItemId, item.parentThumbImageTag,
        series?.id, series?.imageTags, series?.backdropImageTags, ctx, screenWidth, backdropSeed,
    ) {
        fun urlOf(it: BaseItemDto, kind: ImageKind, opts: ImageUrlOptions) = com.gugugaga.core.itemImageUrl(ctx, it, kind, opts)
        val chain = com.gugugaga.app.media.heroArtUrlsForScreen(ctx, item, series, screenWidth, backdropSeed)
        val ownLogo = urlOf(item, ImageKind.Logo, ImageSizes.options(ImagePurpose.Logo))
        val seriesLogo = series?.let { urlOf(it, ImageKind.Logo, ImageSizes.options(ImagePurpose.Logo)) }
        val logoUrl = if (item.type == "Episode" || item.type == "Season") (ownLogo ?: seriesLogo) else ownLogo
        ItemArt(
            poster = urlOf(item, ImageKind.Poster, ImageSizes.options(ImagePurpose.CardPoster)),
            poster2x = urlOf(item, ImageKind.Poster, ImageSizes.options(ImagePurpose.HeroPoster)),
            landscape = chain.firstOrNull(),
            logo = logoUrl,
            cover = coverUrl(ctx, item),
            landscapeChain = chain,
            artSourceId = com.gugugaga.app.media.imageUrlItemId(chain.firstOrNull()),
        )
    }

    val tmdb = rememberTmdbArt(item, series, wanted = own.landscape == null && own.poster == null)
    return if (tmdb != null && own.landscape == null) own.copy(landscape = tmdb, landscapeChain = listOf(tmdb), artSourceId = null) else own
}




class UserDataActions(
    val favorite: Boolean,
    val played: Boolean,
    val likes: Boolean?,
    val busy: Boolean,
    val setFavorite: (Boolean) -> Unit,
    val setPlayed: (Boolean) -> Unit,
    val setLike: (Boolean?) -> Unit,
)


internal fun patchedUserData(cur: UserItemDataDto?, type: String, on: Boolean, likes: Boolean?): UserItemDataDto {
    val base = cur ?: UserItemDataDto()
    return when (type) {
        "played" -> if (on) base.copy(played = true, playbackPositionTicks = 0, playedPercentage = 100.0) else base.copy(played = false, playbackPositionTicks = 0, playedPercentage = 0.0)
        "favorite" -> base.copy(isFavorite = on)
        else -> base.copy(likes = likes)
    }
}

private fun mergedUserData(cur: UserItemDataDto?, server: UserItemDataDto): UserItemDataDto {
    val b = cur ?: return server
    return b.copy(
        rating = server.rating ?: b.rating, playedPercentage = server.playedPercentage ?: b.playedPercentage, unplayedItemCount = server.unplayedItemCount ?: b.unplayedItemCount,
        playbackPositionTicks = server.playbackPositionTicks ?: b.playbackPositionTicks, playCount = server.playCount ?: b.playCount, isFavorite = server.isFavorite ?: b.isFavorite,
        likes = server.likes, lastPlayedDate = server.lastPlayedDate ?: b.lastPlayedDate, played = server.played ?: b.played,
    )
}

@Composable
fun rememberUserData(item: BaseItemDto): UserDataActions {
    val g = LocalGraph.current
    val session = rememberSession()
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    val key = if (session != null) "item|${session.identity}|${item.id}" else null
    fun perform(type: String, on: Boolean, likes: Boolean?, call: suspend () -> UserItemDataDto, done: String) {
        if (key == null || session == null) return
        scope.launch {
            busy = true
            g.queries.set(key, item.copy(userData = patchedUserData(item.userData, type, on, likes)))
            try {
                val server = call()
                g.queries.set(key, item.copy(userData = mergedUserData(patchedUserData(item.userData, type, on, likes), server)))

                for (p in listOf("home|", "items|", "episodes|", "nextup|", "similar|")) g.queries.invalidate(p)
                g.toasts.show(done, null, ToastTone.Success)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                g.queries.set(key, item)
                g.toasts.show("操作失败", describeEmbyError(e), ToastTone.Danger)
            } finally {
                busy = false
            }
        }
    }
    val client = session?.client
    val ud = item.userData
    return UserDataActions(
        favorite = ud?.isFavorite == true, played = ud?.played == true, likes = ud?.likes, busy = busy,
        setFavorite = { on -> if (client != null) perform("favorite", on, null, { client.setFavorite(item.id, on) }, if (on) "已加入收藏" else "已取消收藏") },
        setPlayed = { on -> if (client != null) perform("played", on, null, { client.setPlayed(item.id, on) }, if (on) "已标记为已看" else "已标记为未看") },
        setLike = { l -> if (client != null) perform("like", false, l, { client.setLike(item.id, l) }, if (l == true) "已标记喜欢" else if (l == false) "已标记不喜欢" else "已清除评价") },
    )
}








class DetailActions(
    val item: BaseItemDto,
    val target: BaseItemDto?,
    val user: UserDataActions,
    val label: PlayLabel,
    val startMs: Long,
    val hasTrailer: Boolean,
    val play: (Long?) -> Unit,
    val openTrailer: () -> Unit,
)

@Composable
fun rememberDetailActions(item: BaseItemDto, target: BaseItemDto?, selection: PlaySelection): DetailActions {
    val g = LocalGraph.current
    val session = rememberSession()
    val scope = rememberCoroutineScope()

    val page = LocalPageGuard.current
    val user = rememberUserData(item)

    PlaybackPrefetchEffect(target, selection)

    MediaPreloadEffect(target, selection)
    val startMs = if (target != null) resumeMs(target) else 0L
    val viaContainer = target != null && target.id != item.id
    val code = if (viaContainer && target?.type == "Episode") episodeCode(target) else ""
    val label = playLabel(startMs, code, target)
    val remote = item.remoteTrailers.firstOrNull()?.url
    return DetailActions(
        item, target, user, label, startMs,
        hasTrailer = (item.localTrailerCount ?: 0) > 0 || item.remoteTrailers.isNotEmpty(),
        play = { from -> if (target != null) page.guard { g.playback.play(playRoute(target.id, selection, from)) } },
        openTrailer = {
            scope.launch {
                try {
                    if ((item.localTrailerCount ?: 0) > 0 && session != null) {
                        val list = session.client.getLocalTrailers(item.id)
                        if (list.isNotEmpty()) {
                            g.playback.play(playRoute(list[0].id, PlaySelection()))
                            return@launch
                        }
                    }
                    if (remote != null) {
                        g.deps.copyText?.invoke(remote)
                        g.toasts.show("预告片链接已复制", "没有内置浏览器，请在系统浏览器中打开。", ToastTone.Info)
                    } else {
                        g.toasts.show("没有可播放的预告片", null, ToastTone.Info)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    g.toasts.show("无法打开预告片", describeEmbyError(e), ToastTone.Danger)
                }
            }
        },
    )
}




@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MetaChipsRow(chips: List<MetaChip>) {
    if (chips.isEmpty()) return
    val d = GuguTheme.dimens
    val c = GuguTheme.colors
    FlowRow(horizontalArrangement = Arrangement.spacedBy(d.space2), verticalArrangement = Arrangement.spacedBy(d.space2)) {
        for (chip in chips) androidx.compose.runtime.key("${chip.key}:${chip.text}") {
            when (chip.kind) {
                MetaChipKind.Rating -> Badge(chip.text, tone = BadgeTone.Rating, small = true, icon = GuguIcon.Star)
                MetaChipKind.Badge, MetaChipKind.Status, MetaChipKind.Quality -> Badge(chip.text, variant = BadgeVariant.Glass, small = true)
                MetaChipKind.Text -> Text(chip.text, style = GuguTheme.type.caption, color = c.textDim, weight = FontWeight.SemiBold, maxLines = 1)
            }
        }
    }
}









@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun tvHeroInView(): Modifier {
    val d = GuguTheme.dimens
    if (!d.isTv) return Modifier
    val requester = remember { androidx.compose.foundation.relocation.BringIntoViewRequester() }
    val scope = rememberCoroutineScope()
    val winPx = with(androidx.compose.ui.platform.LocalDensity.current) { windowDp().height.toPx() }
    var heroPx by remember { mutableStateOf(0) }
    return Modifier
        .bringIntoViewRequester(requester)
        .onSizeChanged { heroPx = it.height }
        .onFocusChanged { st ->
            if (st.hasFocus && heroPx in 1..winPx.toInt()) {
                scope.launch {

                    androidx.compose.runtime.withFrameNanos { }
                    requester.bringIntoView()
                }
            }
        }
}

@Composable
private fun detailHeroMinHeight(): Dp {
    val d = GuguTheme.dimens
    val win = windowDp()
    return if (d.isPhone) maxOf(win.height * 0.90f, d.r(46f)) else minOf(win.width * 9f / 16f, win.height * 0.92f)
}






@Composable
fun DetailHero(
    item: BaseItemDto,
    art: ItemArt,
    modifier: Modifier = Modifier,
    eyebrow: String? = null,
    title: String? = null,
    source: MediaSourceInfo? = null,
    seasonCount: Int? = null,
    actions: (@Composable () -> Unit)? = null,
    content: (@Composable () -> Unit)? = null,
) {
    val d = GuguTheme.dimens
    val c = GuguTheme.colors
    val g = LocalGraph.current
    val settings by g.settings.state.collectAsState()
    val kind = heroArtKind(d.isPhone, settings.uiSettings.interfacePrefs.detailImage, art.landscape != null, art.poster != null)

    val landscapeImg = rememberImage(
        remember(kind, art) { if (kind == HeroArtKind.Landscape) listOfNotNull(art.landscape, art.poster2x ?: art.poster) else emptyList() },
        keepPrevious = true,
        priority = ImagePriority.FirstScreen,
    )
    val posterImg = rememberImage(
        remember(kind, art) { if (kind == HeroArtKind.Poster || kind == HeroArtKind.Cover) listOfNotNull(art.poster2x ?: art.poster, art.landscape) else emptyList() },
        keepPrevious = true,
        priority = ImagePriority.FirstScreen,
    )
    val series = rememberSeriesOf(item)

    val embyLogo = rememberImage(art.logo, keepPrevious = true, priority = ImagePriority.FirstScreen)
    val tmdbLogo = rememberTmdbLogo(item) ?: rememberTmdbLogo(series)
    val logo = embyLogo ?: tmdbLogo
    val heading = title ?: item.name
    var expanded by remember { mutableStateOf(false) }
    val padX = d.pagePad + d.safeX
    val minH = detailHeroMinHeight()
    val facts = sideFacts(item, seasonCount)

    val chips = metaChips(item, source, omit = listOf("year", "score", "runtime"))
    val tagline = item.taglines.firstOrNull()
    val overview = item.overview
    val needsToggle = overviewNeedsToggle(overview, if (d.isPhone) 24 else 50, 3)

    Box(modifier.fillMaxWidth().heightIn(min = minH).then(tvHeroInView()).testTag("detail-hero")) {





        Box(Modifier.matchParentSize().glassSource().fadeToPage(d.r(if (d.isPhone) 14f else 12f)).background(
            Brush.verticalGradient(0f to Color(0xFF17161C), 0.55f to Color(0xFF0E0D12), 1f to Color(0xFF08080A)),
        )) {
            val artKey = remember(art) { com.gugugaga.app.media.imageIdentityKey(if (kind == HeroArtKind.Landscape) art.landscape else (art.poster2x ?: art.poster)) ?: item.id }
            DetailArt(kind, landscapeImg, posterImg, artKey)


            if (kind == null) {
                val hue = com.gugugaga.app.model.wallPlaceholderHue(item.seriesName ?: item.name).toDouble()
                val top = com.gugugaga.ds.theme.ColorMath.color(com.gugugaga.ds.theme.ColorMath.hslToHex(hue, 0.30, 0.30))
                val bottom = com.gugugaga.ds.theme.ColorMath.color(com.gugugaga.ds.theme.ColorMath.hslToHex((hue + 40) % 360, 0.28, 0.15))
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(top, bottom))).testTag("hero-placeholder"))
            }
            Box(
                Modifier.fillMaxSize().background(
                    if (d.isPhone) Brush.verticalGradient(
                        0.00f to Color.Transparent,
                        0.42f to Color.Transparent,
                        0.58f to Color(0xFF08080A).copy(alpha = 0.40f),
                        0.72f to Color(0xFF08080A).copy(alpha = 0.82f),
                        0.84f to Color(0xFF08080A).copy(alpha = 0.98f),
                        0.92f to Color(0xFF08080A),
                        1.00f to Color(0xFF08080A),
                    )

                    else if (d.isTv) Brush.horizontalGradient(0f to Color.Black.copy(alpha = 0.74f), 0.55f to Color.Black.copy(alpha = 0.5f), 1f to Color.Black.copy(alpha = 0.2f))
                    else Brush.horizontalGradient(0f to Color.Black.copy(alpha = 0.72f), 0.5f to Color.Black.copy(alpha = 0.3f), 1f to Color.Transparent),
                ),
            )
            if (!d.isPhone) Box(Modifier.fillMaxSize().background(Brush.verticalGradient((if (d.isTv) 0.3f else 0.45f) to Color.Transparent, 1f to Color.Black.copy(alpha = if (d.isTv) 0.62f else 0.5f))))
        }
        Row(
            Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(start = padX, end = padX, top = if (d.isPhone) 0.dp else d.r(6f), bottom = if (d.isPhone) d.space4 else d.space6),
            horizontalArrangement = Arrangement.spacedBy(d.space6), verticalAlignment = Alignment.Bottom,
        ) {
            if (kind == HeroArtKind.Cover && posterImg != null && !d.isPhone) {
                Image(
                    posterImg, null,
                    Modifier.widthIn(max = d.r(14f)).aspectRatio(2f / 3f).shadow(12.dp, RoundedCornerShape(d.radiusMd), ambientColor = Color.Black.copy(alpha = 0.5f), spotColor = Color.Black.copy(alpha = 0.5f)).clip(RoundedCornerShape(d.radiusMd)),
                    contentScale = ContentScale.Crop,
                )
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(if (d.isPhone) d.space2 else d.space4)) {
                if (d.isPhone) {


                    Column(
                        Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(d.space2),
                    ) {
                        if (eyebrow != null) {
                            Text(eyebrow, style = GuguTheme.type.caption, color = Color.White.copy(alpha = 0.82f), weight = FontWeight.SemiBold, maxLines = 1, align = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                        }
                        if (logo != null) {
                            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                Image(logo, heading, Modifier.heightIn(max = d.r(5f)).widthIn(max = d.r(24f)).testTag("detail-logo"), contentScale = ContentScale.Fit, alignment = Alignment.Center)
                            }
                            if (item.type == "Episode") {
                                Text(
                                    heading,
                                    style = GuguTheme.type.body,
                                    color = Color.White.copy(alpha = 0.92f),
                                    weight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    align = TextAlign.Center,
                                    modifier = Modifier.padding(top = d.space1).fillMaxWidth(),
                                )
                            }
                        } else {
                            Text(heading, style = GuguTheme.type.display, color = Color.White, maxLines = 3, align = TextAlign.Center, modifier = Modifier.testTag("detail-title").fillMaxWidth())
                        }
                        val series = rememberSeriesOf(item)
                        val score = (item.communityRating?.takeIf { it > 0 } ?: series?.communityRating?.takeIf { it > 0 })?.let { jsToFixed(it, 1) }
                        val year = item.productionYear?.takeIf { it > 0 }?.toString() ?: yearsText(item) ?: series?.let { s -> s.productionYear?.takeIf { it > 0 }?.toString() ?: yearsText(s) }
                        val runtimeOrSeasons = if (item.type == "Series") {
                            (item.runTimeTicks?.takeIf { it > 0 } ?: series?.runTimeTicks?.takeIf { it > 0 })?.let { formatRuntime(it, DurationStyle.Zh) }
                                ?: seasonCount?.takeIf { it > 0 }?.let { "共 $it 季" }
                        } else {
                            (item.runTimeTicks?.takeIf { it > 0 } ?: series?.runTimeTicks?.takeIf { it > 0 })?.let { formatRuntime(it, DurationStyle.Zh) }
                        }
                        val officialRating = (item.officialRating ?: series?.officialRating)?.takeIf { it.isNotBlank() }

                        Row(
                            Modifier.testTag("detail-facts").fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(d.r(0.35f), Alignment.CenterHorizontally),
                        ) {
                            var showDot = false
                            if (score != null) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(d.r(0.2f)),
                                ) {
                                    Icon(GuguIcon.Star, c.rating, d.r(0.95f), filled = true, strokeWidth = 1.4f)
                                    Text(score, color = Color.White, weight = FontWeight.Bold, style = GuguTheme.type.body)
                                }
                                showDot = true
                            }
                            if (!year.isNullOrEmpty()) {
                                if (showDot) Text("·", color = Color.White.copy(alpha = 0.6f), weight = FontWeight.Bold, style = GuguTheme.type.body)
                                Text(year, color = Color.White, weight = FontWeight.SemiBold, style = GuguTheme.type.body)
                                showDot = true
                            }
                            if (!runtimeOrSeasons.isNullOrEmpty()) {
                                if (showDot) Text("·", color = Color.White.copy(alpha = 0.6f), weight = FontWeight.Bold, style = GuguTheme.type.body)
                                Text(runtimeOrSeasons, color = Color.White, weight = FontWeight.SemiBold, style = GuguTheme.type.body)
                                showDot = true
                            }
                            if (!officialRating.isNullOrEmpty()) {
                                if (showDot) Text("·", color = Color.White.copy(alpha = 0.6f), weight = FontWeight.Bold, style = GuguTheme.type.body)
                                Box(
                                    modifier = Modifier
                                        .border(1.dp, Color.White.copy(alpha = 0.5f), RoundedCornerShape(4.dp))
                                        .padding(horizontal = 4.dp, vertical = 1.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        officialRating,
                                        color = Color.White,
                                        style = GuguTheme.type.caption,
                                        weight = FontWeight.SemiBold,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                        val genres = (item.genres.ifEmpty { series?.genres ?: emptyList() }).take(4).joinToString(" · ")
                        if (genres.isNotEmpty()) {
                            Text(
                                genres,
                                style = GuguTheme.type.caption,
                                color = Color.White.copy(alpha = 0.75f),
                                weight = FontWeight.SemiBold,
                                maxLines = 1,
                                align = TextAlign.Center,
                                modifier = Modifier.testTag("detail-genres").fillMaxWidth(),
                            )
                        }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(d.space2)) {
                        if (eyebrow != null) Text(eyebrow, style = GuguTheme.type.caption, color = Color.White.copy(alpha = 0.82f), weight = FontWeight.SemiBold, maxLines = 1)
                        if (logo != null) {
                            Image(logo, heading, Modifier.heightIn(max = d.r(6f)).widthIn(max = d.r(22f)).testTag("detail-logo"), contentScale = ContentScale.Fit, alignment = Alignment.CenterStart)
                            if (item.type == "Episode") {
                                Text(
                                    heading,
                                    style = GuguTheme.type.body,
                                    color = Color.White.copy(alpha = 0.92f),
                                    weight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    modifier = Modifier.padding(top = d.space1),
                                )
                            }
                        } else {
                            Text(heading, style = GuguTheme.type.display, color = Color.White, maxLines = 3, modifier = Modifier.testTag("detail-title"))
                        }
                        MetaChipsRow(chips)
                    }


                    if (facts.isNotEmpty()) {
                        Row(horizontalArrangement = Arrangement.spacedBy(d.space4), verticalAlignment = Alignment.CenterVertically) {
                            for (f in facts) androidx.compose.runtime.key(f.key) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(d.r(0.25f))) {
                                    if (f.key == SideFactKey.Score) Icon(GuguIcon.Star, c.rating, d.r(0.95f), filled = true, strokeWidth = 1.4f)
                                    Text(f.text, color = Color.White, weight = FontWeight.Bold, maxLines = 1)
                                }
                            }
                        }
                    }
                }
                if (actions != null) actions()
                if (!tagline.isNullOrEmpty() || !overview.isNullOrEmpty()) {
                    Column(Modifier.then(if (d.isPhone) Modifier else Modifier.widthIn(max = d.r(46f))), verticalArrangement = Arrangement.spacedBy(d.space2)) {
                        if (!tagline.isNullOrEmpty()) Text(tagline, color = Color.White.copy(alpha = 0.7f), style = GuguTheme.type.caption, maxLines = 2)
                        if (!overview.isNullOrEmpty()) {
                            Text(overview, color = Color.White.copy(alpha = 0.88f), maxLines = if (expanded) Int.MAX_VALUE else 3, modifier = Modifier.testTag("detail-overview"))
                            if (needsToggle || expanded) {
                                val press = rememberPressState(PressKind.Button)
                                Text(
                                    if (expanded) "收起" else "展开", color = Color.White, weight = FontWeight.Bold, style = GuguTheme.type.caption,
                                    modifier = Modifier.pressable(press, label = if (expanded) "收起简介" else "展开简介") { expanded = !expanded }.padding(vertical = d.space1),
                                )
                            }
                        }
                    }
                }
                if (content != null) content()
            }
        }
    }
}

@Composable
private fun BoxScope.DetailArt(kind: HeroArtKind?, landscape: ImageBitmap?, poster: ImageBitmap?, imageKey: Any? = null) {




    val wanted = if (kind == HeroArtKind.Landscape) landscape else poster
    val image = wanted ?: landscape ?: poster


    val a = remember(imageKey) { Animatable(if (wanted != null) 1f else 0f) }
    LaunchedEffect(image, imageKey) { if (image != null && a.value < 1f) a.animateTo(1f, tween(500)) }
    if (image == null) return
    val fallback = wanted == null
    val m = Modifier.fillMaxSize()
    when (kind) {
        HeroArtKind.Landscape, HeroArtKind.Poster -> {


            Box(m.overscanArt(image, zoom = if (fallback) 1.25f else 1.08f, blurRadius = 28.dp, topCenter = true) { a.value * if (fallback) 0.62f else 0.85f })

            if (!fallback) Image(image, null, m.graphicsLayer { alpha = a.value }, contentScale = ContentScale.Crop, alignment = Alignment.TopCenter)
        }

        HeroArtKind.Cover -> Box(m.overscanArt(image, zoom = 1.25f, blurRadius = 26.dp, topCenter = false) { a.value * 0.55f })
        null -> Unit
    }
}












internal fun Modifier.overscanArt(image: ImageBitmap, zoom: Float, blurRadius: Dp, topCenter: Boolean, alpha: () -> Float): Modifier =
    blur(blurRadius * zoom, BlurredEdgeTreatment.Unbounded)
        .graphicsLayer { this.alpha = alpha() }
        .drawBehind {
            val src = Size(image.width.toFloat(), image.height.toFloat())
            val s = ContentScale.Crop.computeScaleFactor(src, size).scaleX
            val w = src.width * s
            val h = src.height * s
            val x0 = (size.width - w) / 2f
            val y0 = if (topCenter) 0f else (size.height - h) / 2f
            val x = size.width / 2f + (x0 - size.width / 2f) * zoom
            val y = size.height / 2f + (y0 - size.height / 2f) * zoom
            drawImage(
                image,
                dstOffset = IntOffset(x.roundToInt(), y.roundToInt()),
                dstSize = IntSize((w * zoom).roundToInt().coerceAtLeast(1), (h * zoom).roundToInt().coerceAtLeast(1)),
            )
        }



private enum class Chooser { Video, Audio, Subtitle, More }










@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlayCluster(act: DetailActions, sources: List<MediaSourceInfo>, selection: PlaySelection, onSelection: (PlaySelection) -> Unit, loading: Boolean = false) {
    val d = GuguTheme.dimens
    val user = act.user
    val target = act.target
    val source = pickMediaSource(sources, selection.mediaSourceId)
    var open by remember { mutableStateOf<Chooser?>(null) }
    var last by remember { mutableStateOf(Chooser.Video) }
    val anchors = remember {
        mapOf(Chooser.Video to SceneAnchor(), Chooser.Audio to SceneAnchor(), Chooser.Subtitle to SceneAnchor(), Chooser.More to SceneAnchor())
    }
    fun toggle(c: Chooser) {
        open = if (open == c) null else c
        last = c
    }
    val items = when (last) {
        Chooser.Video -> versionRows(sources).map { r -> MenuItem(r.title, { onSelection(PlaySelection(mediaSourceId = r.id)) }, checked = r.id == source?.id, hint = r.detail.takeIf { it.isNotEmpty() }) }
        Chooser.Audio -> audioChoices(source, selection).map { ch -> MenuItem(ch.label, { onSelection(applyChoice(selection, TrackKind.Audio, ch)) }, checked = ch.checked) }
        Chooser.Subtitle -> subtitleChoices(source, selection).map { ch -> MenuItem(ch.label, { onSelection(applyChoice(selection, TrackKind.Subtitle, ch)) }, checked = ch.checked) }
        Chooser.More -> if (d.isTv) {
            listOfNotNull(
                MenuItem("从头播放", { open = null; act.play(0L) }, icon = GuguIcon.RotateCcw, enabled = target != null, testTag = "detail-restart"),
                if (sources.isNotEmpty()) MenuItem("视频", { toggle(Chooser.Video) }, icon = GuguIcon.Film, testTag = "detail-video") else null,
                if (hasTrackChoice(source, TrackKind.Audio)) MenuItem("音频", { toggle(Chooser.Audio) }, icon = GuguIcon.AudioLines, checked = selection.audio != null, testTag = "detail-audio") else null,
                if (hasTrackChoice(source, TrackKind.Subtitle)) MenuItem("字幕", { toggle(Chooser.Subtitle) }, icon = GuguIcon.Captions, checked = selection.subtitle != null, testTag = "detail-subtitle") else null,
                if (act.hasTrailer) MenuItem("预告片", { open = null; act.openTrailer() }, icon = GuguIcon.Clapperboard, testTag = "detail-trailer") else null,
                MenuItem(if (user.likes == true) "已喜欢" else "喜欢", { user.setLike(if (user.likes == true) null else true) }, icon = GuguIcon.ThumbsUp, checked = user.likes == true, enabled = !user.busy, testTag = "detail-like"),
                MenuItem(if (user.likes == false) "已不喜欢" else "不喜欢", { user.setLike(if (user.likes == false) null else false) }, icon = GuguIcon.ThumbsDown, checked = user.likes == false, enabled = !user.busy, testTag = "detail-dislike"),
            )
        } else listOfNotNull(
            MenuItem(if (user.likes == true) "取消喜欢" else "喜欢", { user.setLike(if (user.likes == true) null else true) }, checked = user.likes == true),
            MenuItem(if (user.likes == false) "取消不喜欢" else "不喜欢", { user.setLike(if (user.likes == false) null else false) }, checked = user.likes == false),
            if (act.hasTrailer) MenuItem("预告片", { act.openTrailer() }) else null,
        )
    }
    val rowH = actionRowHeight()


    val resumeCode = if (target != null && target.id != act.item.id && target.type == "Episode") episodeCode(target) else ""
    val phoneResume = if (d.isPhone && target != null) phoneResumeLabel(act.startMs, resumeCode) else null
    val play: @Composable (Modifier) -> Unit = { m ->
        val playText = if (phoneResume != null) phoneResume.main else if (d.isPhone && target?.type == "Episode") {
            val s = target.parentIndexNumber ?: 1
            val e = target.indexNumber ?: 1
            "${act.label.main} S$s E$e"
        } else act.label.main
        PlayButton(
            playText, { act.play(if (act.startMs > 0) act.startMs else null) }, m.height(rowH).focusKey("detail-play").routeDefault().testTag("detail-play"),
            subtitle = if (d.isPhone) phoneResume?.sub else act.label.sub, loading = loading && target == null,
        )
    }
    Box {
        if (d.isPhone) {
            Column(
                Modifier.fillMaxWidth().testTag("detail-buttons"),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(d.space3),
            ) {
                play(Modifier.fillMaxWidth(0.85f))
                PhoneActionGrid(
                    buildList {
                        if (phoneResume != null) {
                            add(PhoneAction("detail-restart", GuguIcon.RotateCcw, "从头播放", { act.play(0L) }))

                            add(PhoneAction("detail-video", GuguIcon.Film, "视频", { toggle(Chooser.Video) }, enabled = sources.isNotEmpty(), anchor = anchors.getValue(Chooser.Video)))
                            add(PhoneAction("detail-subtitle", GuguIcon.Captions, "字幕", { toggle(Chooser.Subtitle) }, active = selection.subtitle != null, enabled = hasTrackChoice(source, TrackKind.Subtitle), anchor = anchors.getValue(Chooser.Subtitle)))
                        }
                        add(PhoneAction("detail-favorite", GuguIcon.Heart, if (user.favorite) "已收藏" else "收藏", { user.setFavorite(!user.favorite) }, active = user.favorite, enabled = !user.busy))
                        add(PhoneAction(
                            "detail-played", if (user.played) GuguIcon.CircleCheck else GuguIcon.Check, if (user.played || phoneResume != null) "已看" else "已观看",
                            { user.setPlayed(!user.played) }, active = user.played, enabled = !user.busy,
                        ))
                    },
                )
            }
        } else if (d.isTv) {

            val chain = remember { FocusRowChain(3) }
            val tvActions = listOf(
                TvAction(
                    tag = "detail-favorite",
                    icon = GuguIcon.Heart,
                    label = if (user.favorite) "已收藏" else "收藏",
                    onClick = { user.setFavorite(!user.favorite) },
                    active = user.favorite,
                    enabled = !user.busy,
                    modifier = chain.modifier(0),
                ),
                TvAction(
                    tag = "detail-played",
                    icon = if (user.played) GuguIcon.CircleCheck else GuguIcon.Check,
                    label = if (user.played) "已看" else "标记已看",
                    onClick = { user.setPlayed(!user.played) },
                    active = user.played,
                    enabled = !user.busy,
                    modifier = chain.modifier(1),
                ),
                TvAction(
                    tag = "detail-more",
                    icon = GuguIcon.Ellipsis,
                    label = "更多",
                    onClick = { toggle(Chooser.More) },
                    active = open != null,
                    enabled = true,
                    anchor = anchors.getValue(Chooser.More),
                    modifier = chain.modifier(2),
                ),
            )
            Column(
                Modifier.testTag("detail-buttons"),
                verticalArrangement = Arrangement.spacedBy(22.dp),
                horizontalAlignment = Alignment.Start,
            ) {
                play(Modifier)
                Row(
                    Modifier.testTag("detail-iconrow"),
                    horizontalArrangement = Arrangement.spacedBy(20.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    for (a in tvActions) androidx.compose.runtime.key(a.tag) {
                        Column(
                            Modifier.width(72.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            GlassCircleButton(
                                a.icon,
                                a.label,
                                a.onClick,
                                (if (a.anchor != null) Modifier.sceneAnchor(a.anchor) else Modifier)
                                    .then(a.modifier)
                                    .testTag(a.tag),
                                size = 56.dp,
                                active = a.active,
                                enabled = a.enabled,
                            )
                            Text(
                                a.label,
                                Modifier.padding(top = 6.dp).testTag("${a.tag}-label"),
                                color = Color.White.copy(alpha = if (a.enabled) 0.85f else 0.45f),
                                weight = FontWeight.SemiBold,
                                size = remSp(0.8f),
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        } else {

            FlowRow(
                Modifier.testTag("detail-buttons"),
                horizontalArrangement = Arrangement.spacedBy(d.space2), verticalArrangement = Arrangement.spacedBy(d.space3),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                play(Modifier)
                ActionIconRow(Modifier.testTag("detail-actions")) {
                    ActionIconButton(GuguIcon.RotateCcw, "从头播放", { act.play(0L) }, Modifier.testTag("detail-restart"), enabled = target != null)
                    ActionIconButton(GuguIcon.Film, "视频", { toggle(Chooser.Video) }, Modifier.sceneAnchor(anchors.getValue(Chooser.Video)).testTag("detail-video"), enabled = sources.isNotEmpty())
                    ActionIconButton(GuguIcon.AudioLines, "音频", { toggle(Chooser.Audio) }, Modifier.sceneAnchor(anchors.getValue(Chooser.Audio)).testTag("detail-audio"), active = selection.audio != null, enabled = hasTrackChoice(source, TrackKind.Audio))
                    ActionIconButton(GuguIcon.Captions, "字幕", { toggle(Chooser.Subtitle) }, Modifier.sceneAnchor(anchors.getValue(Chooser.Subtitle)).testTag("detail-subtitle"), active = selection.subtitle != null, enabled = hasTrackChoice(source, TrackKind.Subtitle))
                    if (act.hasTrailer) ActionIconButton(GuguIcon.Clapperboard, null, { act.openTrailer() }, Modifier.testTag("detail-trailer"), description = "预告片")
                }
                ActionIconRow(Modifier.testTag("detail-marks")) {

                    ActionIconButton(GuguIcon.Heart, if (user.favorite) "已收藏" else "收藏", { user.setFavorite(!user.favorite) }, Modifier.testTag("detail-favorite"), active = user.favorite, enabled = !user.busy)
                    ActionIconButton(if (user.played) GuguIcon.CircleCheck else GuguIcon.Check, if (user.played) "已看" else "标记已看", { user.setPlayed(!user.played) }, Modifier.testTag("detail-played"), active = user.played, enabled = !user.busy)
                    ActionIconButton(GuguIcon.ThumbsUp, null, { user.setLike(if (user.likes == true) null else true) }, Modifier.testTag("detail-like"), description = if (user.likes == true) "已喜欢" else "喜欢", active = user.likes == true, enabled = !user.busy)
                    ActionIconButton(GuguIcon.ThumbsDown, null, { user.setLike(if (user.likes == false) null else false) }, Modifier.testTag("detail-dislike"), description = if (user.likes == false) "已不喜欢" else "不喜欢", active = user.likes == false, enabled = !user.busy)
                }
            }
        }
        val menuAnchor = if (d.isTv) anchors.getValue(Chooser.More) else anchors.getValue(last)
        Menu(open != null, menuAnchor, { open = null }, items)
    }
}





private class TvAction(
    val tag: String,
    val icon: GuguIcon,
    val label: String,
    val onClick: () -> Unit,
    val active: Boolean = false,
    val enabled: Boolean = true,
    val anchor: SceneAnchor? = null,
    val modifier: Modifier = Modifier,
)





private class PhoneAction(
    val tag: String,
    val icon: GuguIcon,
    val label: String,
    val onClick: () -> Unit,
    val active: Boolean = false,
    val enabled: Boolean = true,
    val anchor: SceneAnchor? = null,
)


private val PhoneActionDia: Dp = 48.dp


private val PhoneActionCell: Dp = 60.dp


private val PhoneActionCellFive: Dp = 56.dp
private val PhoneActionGapFive: Dp = 12.dp


private val PhoneActionGap: Dp = 20.dp


private val PhoneActionRowGap: Dp = 12.dp






@Composable
private fun PhoneActionGrid(actions: List<PhoneAction>) {
    val rowGap = PhoneActionRowGap

    val wide = actions.size > 4
    val cell = if (wide) PhoneActionCellFive else PhoneActionCell
    val gap = if (wide) PhoneActionGapFive else PhoneActionGap
    Row(
        Modifier.fillMaxWidth().testTag("detail-iconrow"),
        horizontalArrangement = Arrangement.spacedBy(gap, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.Top,
    ) {
        for (a in actions) androidx.compose.runtime.key(a.tag) {
            Column(Modifier.width(cell), horizontalAlignment = Alignment.CenterHorizontally) {
                GlassCircleButton(
                    a.icon, a.label, a.onClick,
                    (if (a.anchor != null) Modifier.sceneAnchor(a.anchor) else Modifier).testTag(a.tag),
                    size = PhoneActionDia, active = a.active, enabled = a.enabled,
                )
                Text(
                    a.label, Modifier.padding(top = 4.dp).testTag("${a.tag}-label"),
                    color = Color.White.copy(alpha = if (a.enabled) 0.82f else 0.45f),
                    weight = FontWeight.SemiBold, size = remSp(0.6875f), maxLines = 1,
                )
            }
        }
    }
}





internal fun phoneFactsLine(facts: List<SideFact>): String? =
    facts.map { if (it.key == SideFactKey.Score) "★ ${it.text}" else it.text }.joinToString(" · ").ifEmpty { null }








@Composable
fun DetailFloat(modifier: Modifier = Modifier, more: (@Composable () -> Unit)? = null) {
    val g = LocalGraph.current
    val d = GuguTheme.dimens
    if (!d.isPhone) return
    val topInset = WindowInsets.safeDrawing.asPaddingValues().calculateTopPadding()
    Box(modifier.fillMaxSize()) {
        GlassCircleButton(GuguIcon.ArrowLeft, "返回", { g.nav.backOrHome() }, Modifier.align(Alignment.TopStart).padding(start = d.pagePad + d.safeX, top = topInset + d.space3).testTag("detail-back"), size = 40.dp)

        if (more != null) Box(Modifier.align(Alignment.TopEnd).padding(end = d.pagePad + d.safeX, top = topInset + d.space3)) { more() }
    }
}
