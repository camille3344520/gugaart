package com.gugugaga.app.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import com.gugugaga.ds.focus.focusKey
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import com.gugugaga.app.data.ImagePriority
import com.gugugaga.app.data.Query
import com.gugugaga.app.data.rememberImage
import com.gugugaga.app.media.ImagePurpose
import com.gugugaga.app.media.ImageSizes
import com.gugugaga.app.model.CardImageKind
import com.gugugaga.app.model.deskGap
import com.gugugaga.app.model.deskPagePad
import com.gugugaga.app.model.DeskRow
import com.gugugaga.app.model.ItemImageResolver
import com.gugugaga.app.model.deskCardWidth
import com.gugugaga.app.model.MediaCardOptions
import com.gugugaga.app.model.MediaCardVariant
import com.gugugaga.app.model.describeMediaCard
import com.gugugaga.app.model.describeWideCard
import com.gugugaga.app.model.jsToFixed
import com.gugugaga.app.session.AppSession
import com.gugugaga.core.BaseItemDto
import com.gugugaga.core.EmbyClient
import com.gugugaga.core.ImageKind
import com.gugugaga.core.ImageUrlOptions
import com.gugugaga.core.UrlContext
import com.gugugaga.core.describeEmbyError
import com.gugugaga.ds.components.ArtImage
import com.gugugaga.ds.components.ArtProgress
import com.gugugaga.ds.components.ButtonSize
import com.gugugaga.ds.components.GlassButton
import com.gugugaga.ds.components.GlassGroup
import com.gugugaga.ds.components.PosterCard
import com.gugugaga.ds.components.Rail
import com.gugugaga.ds.components.Skeleton
import com.gugugaga.ds.components.SkeletonVariant
import com.gugugaga.ds.components.Text
import com.gugugaga.ds.components.ThumbCard
import com.gugugaga.ds.components.remSp
import com.gugugaga.ds.icons.GuguIcon
import com.gugugaga.ds.icons.Icon
import com.gugugaga.ds.physics.PressKind
import com.gugugaga.ds.physics.focusRing
import com.gugugaga.ds.physics.pressGraphics
import com.gugugaga.ds.physics.pressHighlight
import com.gugugaga.ds.physics.pressable
import com.gugugaga.ds.physics.rememberPressState
import com.gugugaga.ds.theme.GuguTheme
import com.gugugaga.ds.theme.LocalWindowDp
import com.gugugaga.ds.theme.UiMode




@Composable
fun rememberSession(): AppSession? = LocalGraph.current.session.session.collectAsState().value


val AppSession.identity: String get() = "$serverId|$userId"





@Composable
fun ContentPage(
    modifier: Modifier = Modifier,
    scroll: ScrollState = rememberScrollState(),
    bottomInset: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shell = LocalShell.current
    val ins = LocalPageInsets.current
    val density = LocalDensity.current
    LaunchedEffect(scroll) {
        val th = with(density) { 8.dp.roundToPx() }
        val col = with(density) { 64.dp.roundToPx() }
        snapshotFlow { scroll.value }.collect { shell.onScroll(it, th, col) }
    }
    DisposableEffect(Unit) { onDispose { shell.reset() } }
    Box(Modifier.fillMaxSize().verticalScroll(scroll)) {
        Column(modifier.fillMaxWidth().padding(bottom = if (bottomInset) ins.bottom else 0.dp), content = content)
    }
}


@Composable
fun windowDp() = LocalWindowDp.current


@Composable
fun windowWidthPx(): Int = with(LocalDensity.current) { LocalWindowDp.current.width.toPx() }.roundToInt().coerceAtLeast(1)


@Composable
fun isLandscape(): Boolean = LocalWindowDp.current.let { it.width > it.height }





@Composable
fun contentPadX(): Dp = GuguTheme.dimens.let { if (it.mode == UiMode.Desktop) deskPagePad(windowDp().width.value.toDouble()).dp else it.pagePad + it.safeX }


val deskGap: Dp @Composable get() = deskGap(windowDp().width.value.toDouble()).dp









@Composable
fun BarPill(modifier: Modifier = Modifier, vertical: Boolean = false, content: @Composable () -> Unit) {
    GlassGroup(modifier, vertical = vertical, content = content)
}




@Composable
fun EmptyBlock(title: String, modifier: Modifier = Modifier, description: String? = null, icon: GuguIcon? = null, action: (@Composable () -> Unit)? = null, testTag: String? = null) {
    val c = GuguTheme.colors
    val d = GuguTheme.dimens
    Column(
        modifier.fillMaxWidth().padding(vertical = d.space7, horizontal = d.space4).then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(d.space3),
    ) {
        if (icon != null) Icon(icon, c.textDim, d.r(3f), strokeWidth = 1.5f)
        Text(title, style = GuguTheme.type.title, weight = FontWeight.Bold, align = TextAlign.Center)
        if (description != null) Text(description, color = c.textDim, align = TextAlign.Center)
        if (action != null) Row(horizontalArrangement = Arrangement.spacedBy(d.space3), verticalAlignment = Alignment.CenterVertically) { action() }
    }
}


@Composable
fun ErrorBlock(error: Throwable, onRetry: () -> Unit, modifier: Modifier = Modifier, title: String = "加载失败", testTag: String? = null) {
    EmptyBlock(
        title, modifier, description = describeEmbyError(error), icon = GuguIcon.TriangleAlert, testTag = testTag,
        action = { GlassButton("重试", onRetry, icon = GuguIcon.RefreshCw) },
    )
}




@Composable
fun rememberUrlContext(): UrlContext? = rememberSession()?.client?.urlContext


data class RowMetrics(val cardWidth: Dp, val gap: Dp)

@Composable
fun homeRowMetrics(): RowMetrics {
    val d = GuguTheme.dimens
    val w = LocalWindowDp.current.width
    return when {
        d.isTv -> RowMetrics(d.r(12.5f), d.r(0.8f))

        d.mode == UiMode.Desktop -> RowMetrics(deskCardWidth(DeskRow.Wide, w.value.toDouble()).dp, deskGap(w.value.toDouble()).dp)


        else -> RowMetrics((w * 0.57f).coerceIn(d.r(12.5f), d.r(16f)), d.space4)
    }
}





fun cardImageOptions(kind: CardImageKind): ImageUrlOptions = when (kind) {
    CardImageKind.Landscape -> ImageSizes.options(ImagePurpose.CardWide)
    CardImageKind.Portrait -> ImageSizes.options(ImagePurpose.CardPoster)
    is CardImageKind.Core -> when (kind.kind) {
        ImageKind.Poster, ImageKind.Primary -> ImageSizes.options(ImagePurpose.CardPoster)
        ImageKind.Logo -> ImageSizes.options(ImagePurpose.Logo)
        else -> ImageSizes.options(ImagePurpose.CardWide)
    }
}


fun pageCardResolver(ctx: UrlContext): ItemImageResolver = { item, kind, _ ->
    when (kind) {
        CardImageKind.Landscape -> com.gugugaga.app.media.landscapeUrl(ctx, item, cardImageOptions(kind))
        CardImageKind.Portrait -> com.gugugaga.app.media.portraitUrl(ctx, item, cardImageOptions(kind))
        is CardImageKind.Core -> com.gugugaga.core.itemImageUrl(ctx, item, kind.kind, cardImageOptions(kind))
    }
}





@Composable
fun WideCard(item: BaseItemDto, width: Dp, onOpen: () -> Unit, modifier: Modifier = Modifier, tag: String? = null, priority: ImagePriority = ImagePriority.Visible) {
    val c = GuguTheme.colors
    val d = GuguTheme.dimens
    val ctx = rememberUrlContext()
    val model = remember(item) { describeWideCard(item) }
    val image = rememberImage(remember(item, ctx) { ctx?.let { com.gugugaga.app.media.landscapeUrls(it, item, cardImageOptions(CardImageKind.Landscape)) }.orEmpty() }, priority = priority)
    val press = rememberPressState(PressKind.Card)
    val shape = RoundedCornerShape(d.radiusMd)
    Column(
        modifier.focusKey(item.id).width(width).pressable(press, label = listOf(model.title, model.meta).filter { it.isNotEmpty() }.joinToString("，"), onClick = onOpen).then(if (tag != null) Modifier.testTag(tag) else Modifier),
        verticalArrangement = Arrangement.spacedBy(d.r(0.35f)),
    ) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(16f / 9f)
                .focusRing(press, shape, lift = 0.67f)
                .pressGraphics(press)
                .shadow(4.dp, shape, ambientColor = Color.Black.copy(alpha = 0.3f), spotColor = Color.Black.copy(alpha = 0.3f))
                .clip(shape)
                .background(c.bg2)
                .pressHighlight(press, shape),
        ) {
            ArtImage(image, model.title, Modifier.fillMaxSize())
            if (model.progress != null || model.rating != null) {
                Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(0.42f).background(Brush.verticalGradient(listOf(Color.Transparent, Color(6, 6, 10).copy(alpha = 0.6f)))))
            }
            if (model.progress != null) {
                Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(d.r(0.5f)), verticalArrangement = Arrangement.spacedBy(d.r(0.2f))) {
                    if (model.remaining != null) Text(model.remaining, color = Color.White, weight = FontWeight.SemiBold, size = remSp(0.75f), maxLines = 1, style = GuguTheme.type.label)
                    ArtProgress(model.progress.toFloat())
                }
            } else if (model.rating != null) {
                Row(Modifier.align(Alignment.BottomStart).padding(d.r(0.5f)), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(d.r(0.2f))) {
                    Icon(GuguIcon.Star, c.rating, d.r(0.8f), filled = true, strokeWidth = 1.4f)
                    Text(jsToFixed(model.rating, 1), color = Color.White, weight = FontWeight.Bold, size = remSp(0.75f), style = GuguTheme.type.label)
                }
            }
        }
        Text(model.title, weight = FontWeight.Bold, maxLines = 1, modifier = Modifier.padding(horizontal = d.r(0.15f)))
        if (model.meta.isNotEmpty()) Text(model.meta, style = GuguTheme.type.caption, color = c.textDim, maxLines = 1, modifier = Modifier.padding(horizontal = d.r(0.15f)))
        if (model.overview.isNotEmpty()) Text(model.overview, style = GuguTheme.type.caption, color = c.textFaint, maxLines = 1, modifier = Modifier.padding(horizontal = d.r(0.15f)))
    }
}


@Composable
fun WideCardSkeleton(width: Dp) {
    val d = GuguTheme.dimens
    Column(Modifier.width(width), verticalArrangement = Arrangement.spacedBy(d.r(0.5f))) {
        Skeleton(SkeletonVariant.Thumb, Modifier.fillMaxWidth())
        Box(Modifier.fillMaxWidth(0.7f)) { Skeleton(SkeletonVariant.Text) }
        Box(Modifier.fillMaxWidth(0.45f)) { Skeleton(SkeletonVariant.Text) }
    }
}


@Composable
fun PosterOf(item: BaseItemDto, onOpen: () -> Unit, modifier: Modifier = Modifier, width: Dp = GuguTheme.dimens.posterW, plain: Boolean = false, subtitle: String? = null, tag: String? = null, onLongClick: (() -> Unit)? = null) {
    val ctx = rememberUrlContext()
    val contextMenu = LocalItemContextMenu.current
    val model = remember(item, ctx, plain, subtitle) { ctx?.let { describeMediaCard(item, MediaCardVariant.Poster, pageCardResolver(it), MediaCardOptions(plain = plain, subtitle = subtitle)) } }
    val image = rememberImage(model?.image)
    if (model == null) return
    val onLong = onLongClick ?: if (contextMenu != null) ({ contextMenu.open(item) }) else null
    PosterCard(
        title = model.title, image = image, modifier = Modifier.focusKey(item.id).then(modifier).then(if (tag != null) Modifier.testTag(tag) else Modifier), width = width, subtitle = model.subtitle, progress = model.progress?.toFloat(),
        unwatchedCount = model.unwatchedCount, watched = model.watched, rating = model.rating?.let { jsToFixed(it, 1) }, badges = model.badges, onClick = onOpen,
        onLongClick = onLong,
    )
}


@Composable
fun ThumbOf(item: BaseItemDto, onOpen: () -> Unit, modifier: Modifier = Modifier, width: Dp = GuguTheme.dimens.thumbW, subtitle: String? = null, plain: Boolean = true, onLongClick: (() -> Unit)? = null) {
    val ctx = rememberUrlContext()
    val contextMenu = LocalItemContextMenu.current
    val model = remember(item, ctx, subtitle) { ctx?.let { describeMediaCard(item, MediaCardVariant.Thumb, pageCardResolver(it), MediaCardOptions(plain = plain, subtitle = subtitle)) } }
    val image = rememberImage(model?.image)
    if (model == null) return
    val onLong = onLongClick ?: if (contextMenu != null) ({ contextMenu.open(item) }) else null
    ThumbCard(title = model.title, image = image, modifier = Modifier.focusKey(item.id).then(modifier), width = width, subtitle = model.subtitle, progress = model.progress?.toFloat(), duration = model.duration, watched = model.watched, onClick = onOpen, onLongClick = onLong)
}





@Composable
fun <T : Any> Shelf(
    title: String,
    query: Query<List<T>>,
    modifier: Modifier = Modifier,
    gap: Dp = GuguTheme.dimens.space4,
    skeletonWidth: Dp,
    skeletons: Int = 6,
    action: (@Composable () -> Unit)? = null,
    large: Boolean = true,
    zone: String? = null,
    padX: Dp? = null,
    skeleton: @Composable () -> Unit,
    card: @Composable (T) -> Unit,
) {
    val d = GuguTheme.dimens
    val list = query.data
    Rail(title, modifier, large = large, gap = gap, action = action, zone = zone ?: title, padX = padX) {
        when {
            list == null && query.error != null -> item {
                Row(Modifier.padding(vertical = d.space2), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(d.space3)) {
                    Text(describeEmbyError(query.error), color = GuguTheme.colors.textDim)
                    GlassButton("重试", query.refetch, size = ButtonSize.Sm, icon = GuguIcon.RefreshCw)
                }
            }
            list == null -> items(skeletons) { skeleton() }
            else -> items(list) { card(it) }
        }
    }
}


@Composable
fun rememberClient(): EmbyClient? = rememberSession()?.client






fun Modifier.fadeToPage(fade: Dp): Modifier = this
    .graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        val f = (fade.toPx() / size.height).coerceIn(0f, 1f)
        val k = Color.Black
        val stops = arrayOf(
            0f to k, (1f - f) to k, (1f - f * 0.9f) to k.copy(alpha = 0.972f), (1f - f * 0.8f) to k.copy(alpha = 0.896f), (1f - f * 0.7f) to k.copy(alpha = 0.784f),
            (1f - f * 0.6f) to k.copy(alpha = 0.648f), (1f - f * 0.5f) to k.copy(alpha = 0.5f), (1f - f * 0.4f) to k.copy(alpha = 0.352f), (1f - f * 0.3f) to k.copy(alpha = 0.216f),
            (1f - f * 0.2f) to k.copy(alpha = 0.104f), (1f - f * 0.1f) to k.copy(alpha = 0.028f), 1f to Color.Transparent,
        )
        drawRect(Brush.verticalGradient(*stops), blendMode = androidx.compose.ui.graphics.BlendMode.DstIn)
    }


fun openItem(g: com.gugugaga.app.AppGraph, item: BaseItemDto) = g.nav.navigate(com.gugugaga.app.model.openTarget(item))
