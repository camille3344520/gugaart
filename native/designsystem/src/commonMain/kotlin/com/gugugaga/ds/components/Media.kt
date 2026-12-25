package com.gugugaga.ds.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import com.gugugaga.ds.focus.focusZone
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.gugugaga.ds.glass.glassSource
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.isSpecified
import com.gugugaga.ds.icons.GuguIcon
import com.gugugaga.ds.icons.Icon
import com.gugugaga.ds.physics.PressConfig
import com.gugugaga.ds.physics.PressKind
import com.gugugaga.ds.physics.drawPressHighlight
import com.gugugaga.ds.physics.focusRing
import com.gugugaga.ds.physics.pressGraphics
import com.gugugaga.ds.physics.pressable
import com.gugugaga.ds.physics.rememberPressState
import com.gugugaga.ds.theme.ColorMath
import com.gugugaga.ds.theme.Dimens
import com.gugugaga.ds.theme.GuguTheme
import kotlin.math.max
import kotlin.math.roundToInt

enum class SkeletonVariant { Text, Circle, Poster, Thumb, Rect }






@Composable
fun Skeleton(variant: SkeletonVariant, modifier: Modifier = Modifier, immediate: Boolean = false) {
    val c = GuguTheme.colors
    val d = GuguTheme.dimens
    val reveal = remember { Animatable(if (immediate) 1f else 0f) }
    LaunchedEffect(immediate) {
        if (!immediate) {
            waitFrameMillis(150)
            reveal.animateTo(1f, tween(220, easing = PressConfig.EaseOut))
        }
    }
    val shine = rememberInfiniteTransition(label = "shine")
    val x by shine.animateFloat(-1f, 1f, infiniteRepeatable(tween(1500, easing = androidx.compose.animation.core.FastOutSlowInEasing)), label = "x")
    val shape = when (variant) {
        SkeletonVariant.Circle -> CircleShape
        SkeletonVariant.Poster, SkeletonVariant.Thumb -> RoundedCornerShape(d.radiusMd)
        else -> RoundedCornerShape(d.r(0.5f))
    }
    val sized = when (variant) {
        SkeletonVariant.Text -> modifier.fillMaxWidth().height(d.r(0.9375f))
        SkeletonVariant.Circle -> modifier.size(d.r(2.5f))
        SkeletonVariant.Poster -> modifier.aspectRatio(2f / 3f)
        SkeletonVariant.Thumb -> modifier.aspectRatio(16f / 9f)
        SkeletonVariant.Rect -> modifier.fillMaxWidth().height(d.r(4f))
    }
    Box(
        sized
            .graphicsLayer { alpha = reveal.value }
            .clip(shape)
            .background(c.skeletonBg)
            .border(1.dp, c.hairline, shape)
            .drawWithContent {
                drawContent()
                val w = size.width
                val cx = x * w
                drawRect(Brush.horizontalGradient(0f to Color.Transparent, 0.5f to c.skeletonShine, 1f to Color.Transparent, startX = cx, endX = cx + w))
            },
    )
}


@Composable
private fun ArtPlaceholder(title: String, modifier: Modifier) {
    val h = (title.hashCode().toLong() and 0x7fffffff) % 360
    val a = ColorMath.color(ColorMath.hslToHex(h.toDouble(), 0.42, 0.30))
    val b = ColorMath.color(ColorMath.hslToHex(h + 48.0, 0.48, 0.17))
    Box(modifier.background(Brush.linearGradient(listOf(a, b), start = Offset(0f, 0f), end = Offset(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY))), contentAlignment = Alignment.Center) {
        Text(title.take(1), color = Color.White.copy(alpha = 0.3f), weight = FontWeight.ExtraBold, size = remSp(2.75f * 0.9375f), maxLines = 1)
    }
}










@Composable
fun ArtImage(image: ImageBitmap?, title: String, modifier: Modifier = Modifier, fadeMs: Int = 450) {
    val alreadyThere = remember { image != null }
    if (image == null) {
        ArtPlaceholder(title, modifier.glassSource())
        return
    }
    val a = remember(image) { Animatable(if (alreadyThere) 1f else 0f) }
    LaunchedEffect(image) { if (a.value < 1f) a.animateTo(1f, tween(fadeMs, easing = PressConfig.EaseOut)) }

    Box(modifier.glassSource()) {
        ArtPlaceholder(title, Modifier.matchParentSize())
        Image(image, null, Modifier.matchParentSize().graphicsLayer { alpha = a.value }, contentScale = ContentScale.Crop)
    }
}

private val TextShadow = Shadow(Color.Black.copy(alpha = 0.6f), Offset(0f, 1f), 4f)







data class CornerBadgeSpec(val height: Dp, val fontSize: Dp, val inset: Dp, val padX: Dp)


fun cornerBadgeSpec(cardWidth: Dp): CornerBadgeSpec {
    val cw = cardWidth.value
    val h = (cw * 0.12f + 6f).roundToInt().coerceIn(22, 56)
    return CornerBadgeSpec(
        height = h.dp,
        fontSize = (h * 0.52f).roundToInt().dp,
        inset = (cw * 0.04f).roundToInt().dp,
        padX = (h * 0.4f).roundToInt().dp,
    )
}







@Composable
fun PosterCard(
    title: String,
    image: ImageBitmap?,
    modifier: Modifier = Modifier,
    width: Dp = GuguTheme.dimens.posterW,
    subtitle: String? = null,
    progress: Float? = null,
    unwatchedCount: Int? = null,
    watched: Boolean = false,
    rating: String? = null,
    badges: List<String> = emptyList(),
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit = {},
) {
    val c = GuguTheme.colors
    val d = GuguTheme.dimens
    val press = rememberPressState(PressKind.Card)
    val shape = RoundedCornerShape(if (d.isPhone) 10.dp else d.radiusMd)




    val artModifier = Modifier
        .fillMaxWidth()
        .aspectRatio(2f / 3f)
        .focusRing(press, shape, lift = 0.67f)
        .pressGraphics(press)
        .shadow(4.dp, shape, ambientColor = Color.Black.copy(alpha = 0.3f), spotColor = Color.Black.copy(alpha = 0.3f))
        .clip(shape)
        .background(c.bg2)
        .drawWithContent { drawContent(); drawPressHighlight(press, shape, Color.White, 1f) }
    val art: @Composable BoxScope.(cardW: Dp) -> Unit = { cardW ->
        val spec = cornerBadgeSpec(cardW)
        ArtImage(image, title, Modifier.fillMaxSize())

        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(0.42f).background(Brush.verticalGradient(listOf(Color.Transparent, Color(6, 6, 10).copy(alpha = 0.55f)))))
        if (badges.isNotEmpty()) {

            val roomForCorner = if ((unwatchedCount ?: 0) > 0 || watched) spec.inset + spec.height + spec.padX * 2 else 0.dp
            Row(Modifier.padding(d.r(0.5f)).padding(end = roomForCorner), horizontalArrangement = Arrangement.spacedBy(d.r(0.25f))) {
                for (b in badges) OnArtPill(b, small = true)
            }
        }
        CornerBadge(unwatchedCount, watched, cardW, Modifier.align(Alignment.TopEnd).padding(spec.inset))
        if (rating != null) {
            Row(Modifier.align(Alignment.BottomStart).padding(start = d.r(0.5f), bottom = if (progress != null) d.r(0.9f) else d.r(0.5f)), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(d.r(0.2f))) {
                Icon(GuguIcon.Star, c.rating, d.r(0.8f), filled = true, strokeWidth = 1.4f)
                Text(rating, color = Color.White, weight = FontWeight.Bold, size = remSp(0.75f), style = GuguTheme.type.label.copy(shadow = TextShadow))
            }
        }
        if (progress != null) ArtProgress(progress, Modifier.align(Alignment.BottomCenter).padding(d.r(0.5f)))
    }
    Column(modifier.width(width).pressable(press, label = title, onClick = onClick, onLongClick = onLongClick), verticalArrangement = Arrangement.spacedBy(if (d.isPhone) d.r(0.3f) else d.r(0.6f))) {
        if (width.isSpecified) Box(artModifier) { art(width) } else BoxWithConstraints(artModifier) { art(maxWidth) }
        Column(Modifier.padding(horizontal = d.r(0.15f)), verticalArrangement = Arrangement.spacedBy(d.r(0.1f))) {
            Text(title, weight = FontWeight.SemiBold, size = if (d.isPhone) remSp(0.8125f) else remSp(0.9375f), maxLines = 1, style = GuguTheme.type.body.copy(lineHeight = 1.3f.em))
            if (subtitle != null) Text(subtitle, style = GuguTheme.type.caption, size = if (d.isPhone) remSp(0.6875f) else remSp(0.75f), color = c.textDim, maxLines = 1)
        }
    }
}



@Composable
fun CornerBadge(unwatchedCount: Int?, watched: Boolean, cardWidth: Dp, modifier: Modifier = Modifier) {
    CornerBadgeBody(unwatchedCount?.takeIf { it > 0 }?.toString(), watched, cardWidth, modifier)
}


@Composable
fun CornerBadgeLabel(text: String, cardWidth: Dp, modifier: Modifier = Modifier) {
    CornerBadgeBody(text, false, cardWidth, modifier)
}

@Composable
private fun CornerBadgeBody(text: String?, watched: Boolean, cardWidth: Dp, modifier: Modifier) {
    val spec = cornerBadgeSpec(cardWidth)
    val fontSize = remSp(spec.fontSize.value / GuguTheme.dimens.rem.value)
    val pillShape = RoundedCornerShape(50)
    if (text != null) {
        Box(
            modifier
                .testTag("corner-badge")
                .height(spec.height)
                .widthIn(min = spec.height)
                .shadow(2.dp, pillShape, ambientColor = Color.Black.copy(alpha = 0.35f), spotColor = Color.Black.copy(alpha = 0.35f))
                .background(Color.Black.copy(alpha = 0.55f), pillShape)
                .border(0.75.dp, Color.White.copy(alpha = 0.35f), pillShape)
                .padding(horizontal = spec.padX),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text,
                color = Color.White,
                weight = FontWeight.Bold,
                size = fontSize,
                maxLines = 1,
                style = GuguTheme.type.caption.copy(fontFeatureSettings = "tnum"),
            )
        }
    } else if (watched) {
        Box(
            modifier.size(spec.height)
                .shadow(2.dp, CircleShape, ambientColor = Color.Black.copy(alpha = 0.35f), spotColor = Color.Black.copy(alpha = 0.35f))
                .background(Color.Black.copy(alpha = 0.55f), CircleShape)
                .border(0.75.dp, Color(0xFF34C759).copy(alpha = 0.7f), CircleShape)
                .testTag("corner-check"),
            contentAlignment = Alignment.Center,
        ) {
            Icon(GuguIcon.Check, Color(0xFF34C759), spec.height * 0.55f, strokeWidth = 2.6f)
        }
    }
}


@Composable
fun ArtProgress(value: Float, modifier: Modifier = Modifier) {
    val c = GuguTheme.colors
    val d = GuguTheme.dimens
    Box(modifier.fillMaxWidth().height(d.r(0.25f)).clip(CircleShape).background(Color.White.copy(alpha = 0.32f))) {
        Box(Modifier.fillMaxWidth(value.coerceIn(0f, 1f)).fillMaxHeight().clip(CircleShape).background(Brush.horizontalGradient(listOf(c.accentHi, Color.White))))
    }
}



@Composable
fun ThumbCard(
    title: String,
    image: ImageBitmap?,
    modifier: Modifier = Modifier,
    width: Dp = GuguTheme.dimens.thumbW,
    subtitle: String? = null,
    progress: Float? = null,
    label: String? = null,
    duration: String? = null,
    watched: Boolean = false,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit = {},
) {
    val c = GuguTheme.colors
    val d = GuguTheme.dimens
    val press = rememberPressState(PressKind.Card)
    val shape = RoundedCornerShape(d.radiusMd)


    val artModifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f)
        .focusRing(press, shape, lift = 0.67f)
        .pressGraphics(press)
        .shadow(4.dp, shape, ambientColor = Color.Black.copy(alpha = 0.3f), spotColor = Color.Black.copy(alpha = 0.3f))
        .clip(shape)
        .background(c.bg2)
        .drawWithContent { drawContent(); drawPressHighlight(press, shape, Color.White, 1f) }
    val art: @Composable BoxScope.(cardW: Dp) -> Unit = { cardW ->
        val spec = cornerBadgeSpec(cardW)
        ArtImage(image, title, Modifier.fillMaxSize())
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(0.42f).background(Brush.verticalGradient(listOf(Color.Transparent, Color(6, 6, 10).copy(alpha = 0.55f)))))
        CornerBadge(null, watched, cardW, Modifier.align(Alignment.TopEnd).padding(spec.inset))
        val bottom = if (progress != null) d.r(0.9f) else d.r(0.5f)
        if (label != null) OnArtPill(label, Modifier.align(Alignment.BottomStart).padding(start = d.r(0.5f), bottom = bottom))
        if (duration != null) OnArtPill(duration, Modifier.align(Alignment.BottomEnd).padding(end = d.r(0.5f), bottom = bottom))
        if (progress != null) ArtProgress(progress, Modifier.align(Alignment.BottomCenter).padding(d.r(0.5f)))
    }
    Column(modifier.width(width).pressable(press, label = title, onClick = onClick, onLongClick = onLongClick), verticalArrangement = Arrangement.spacedBy(d.r(0.6f))) {
        if (width.isSpecified) Box(artModifier) { art(width) } else BoxWithConstraints(artModifier) { art(maxWidth) }
        Column(Modifier.padding(horizontal = d.r(0.15f)), verticalArrangement = Arrangement.spacedBy(d.r(0.1f))) {
            Text(title, weight = FontWeight.SemiBold, maxLines = 1)
            if (subtitle != null) Text(subtitle, style = GuguTheme.type.caption, color = c.textDim, maxLines = 1)
        }
    }
}






@Composable
fun Rail(title: String, modifier: Modifier = Modifier, large: Boolean = false, subtitle: String? = null, gap: Dp = GuguTheme.dimens.space4, action: (@Composable () -> Unit)? = null, zone: String = title, padX: Dp? = null, content: LazyListScope.() -> Unit) {
    val c = GuguTheme.colors
    val d = GuguTheme.dimens
    val px = padX ?: (d.pagePad + d.safeX)
    Column(modifier.fillMaxWidth()) {
        if (large) {
            SectionHeader(title, Modifier.padding(horizontal = px), action = action)
        } else {
            Row(Modifier.fillMaxWidth().padding(horizontal = px).padding(bottom = d.space3), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(d.space4)) {
                Column(Modifier.weight(1f)) {
                    Text(title, style = GuguTheme.type.title, weight = FontWeight.Bold, maxLines = 1)
                    if (subtitle != null) Text(subtitle, style = GuguTheme.type.caption, color = c.textDim)
                }
                action?.invoke()
            }
        }

        com.gugugaga.ds.focus.FocusZoneScope("rail:$zone") {
            LazyRow(
                Modifier.focusZone("rail:$zone"),
                contentPadding = PaddingValues(horizontal = px, vertical = d.r(0.25f)),
                horizontalArrangement = Arrangement.spacedBy(gap),
                content = content,
            )
        }
    }
}






@Composable
fun Wall(modifier: Modifier = Modifier, minCell: Dp = GuguTheme.dimens.wallMinCover, fixedColumns: Int? = null, content: @Composable () -> Unit) {
    val d = GuguTheme.dimens
    val gap = d.wallGap
    val gapY = d.wallGapY
    Layout(content, modifier.padding(d.wallPad)) { ms, cons ->
        val w = cons.maxWidth
        val g = gap.roundToPx()
        val gy = gapY.roundToPx()
        val cols = fixedColumns?.coerceAtLeast(1) ?: max(1, (w + g) / (minCell.roundToPx() + g))
        val cell = (w - g * (cols - 1)) / cols
        val ps = ms.map { it.measure(Constraints.fixedWidth(cell)) }
        val rows = ps.chunked(cols)
        val heights = rows.map { r -> r.maxOf { it.height } }
        val total = heights.sum() + gy * (rows.size - 1).coerceAtLeast(0)
        layout(w, total) {
            var y = 0
            rows.forEachIndexed { ri, r ->
                r.forEachIndexed { ci, p -> p.place(ci * (cell + g), y) }
                y += heights[ri] + gy
            }
        }
    }
}


fun wallCells(d: Dimens, backdrop: Boolean = false): GridCells = GridCells.Adaptive(if (backdrop) d.wallMinBackdrop else d.wallMinCover)

enum class FadeSide { Bottom, Left, Right, Top }






@Composable
fun ArtFade(image: ImageBitmap?, modifier: Modifier = Modifier, ratio: Float = 1.25f, fadeFrom: Float = 0.55f, side: FadeSide = FadeSide.Bottom, height: Dp? = null, content: (@Composable BoxScope.() -> Unit)? = null) {
    val a = remember(image) { Animatable(0f) }
    LaunchedEffect(image) { if (image != null) a.animateTo(1f, tween(500, easing = PressConfig.EaseOut)) }
    Box(modifier.fillMaxWidth().then(if (height != null) Modifier.height(height) else Modifier.aspectRatio(1f / ratio))) {
        if (image != null) {
            Image(
                image, null,
                Modifier.fillMaxSize()
                    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen; alpha = a.value }
                    .drawWithContent {
                        drawContent()
                        val stops = arrayOf(0f to Color.Black, fadeFrom to Color.Black, 1f to Color.Transparent)
                        val brush = when (side) {
                            FadeSide.Bottom -> Brush.verticalGradient(*stops)
                            FadeSide.Top -> Brush.verticalGradient(*stops, startY = size.height, endY = 0f)
                            FadeSide.Right -> Brush.horizontalGradient(*stops)
                            FadeSide.Left -> Brush.horizontalGradient(*stops, startX = size.width, endX = 0f)
                        }
                        drawRect(brush, blendMode = BlendMode.DstIn)
                    },
                contentScale = ContentScale.Crop,
            )
        }
        if (content != null) Box(Modifier.matchParentSize(), contentAlignment = Alignment.BottomStart) { content() }
    }
}

