package com.gugaart.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import com.gugaart.ui.data.Art
import com.gugaart.ui.data.Framing
import com.gugaart.ui.data.ImageSizing
import com.gugaart.ui.presswork.HeroPrint
import com.gugaart.ui.presswork.IssueCover
import com.gugaart.ui.presswork.LocalIssueLayer
import com.gugaart.ui.presswork.PlateLook
import com.gugaart.ui.presswork.drawPlate
import com.gugaart.ui.presswork.drawRim
import com.gugaart.ui.presswork.issueSlot
import com.gugaart.ui.presswork.lerpRect
import com.gugaart.ui.presswork.rememberArrival
import com.gugaart.ui.presswork.rememberIssueSeed
import com.gugaart.ui.presswork.rememberPlate
import com.gugaart.ui.presswork.rimOf
import com.gugaart.ui.theme.Guga
import com.gugaart.ui.theme.PressSpec
import com.gugugaga.app.data.rememberImage
import com.gugugaga.ds.theme.LocalWindowDp









@Composable
internal fun PhoneBleed(
    art: Art,
    height: Dp,
    modifier: Modifier = Modifier,
    framing: Framing = Framing.DEFAULT,
    caption: String? = null,
    scrollPx: () -> Float = { 0f },
    poster: Boolean = false,
    look: PlateLook = PlateLook.Still,
    blank: Boolean = true,
    onImage: ((ImageBitmap) -> Unit)? = null,
    cover: IssueCover? = null,
    content: @Composable BoxScope.() -> Unit = {},
) {
    val colors = Guga.colors
    val density = LocalDensity.current
    val source = bleedSourceOf(art, poster)
    val upright = source == BleedSource.Poster
    val lookNow = if (upright) PlateLook.Poster else look

    val frame = if (upright) Framing(0.5f, 0f) else framing
    val width = LocalWindowDp.current.width
    var box by remember(width, height, density) { mutableStateOf(with(density) { Size(width.roundToPx().toFloat(), height.roundToPx().toFloat()) }) }

    val drawnW = if (upright) minOf(box.width, POSTER_MOST) else if (art.backdrop != null) box.height * WIDE_ASPECT else box.height * PressSpec.POSTER_IN_WIDE * POSTER_ASPECT
    val url = (if (upright) art.poster else art.backdrop ?: art.poster)?.let { ImageSizing.hero(it, drawnW.toInt()) }

    val bmp = rememberImage(url, keepPrevious = true, priority = if (look == PlateLook.Cover) com.gugugaga.app.data.ImagePriority.FirstScreen else com.gugugaga.app.data.ImagePriority.Visible)
    val cf = rememberCrossfade(bmp, clearOnNull = true)
    val current = cf.current
    if (onImage != null && current != null) LaunchedEffect(current) { onImage(current) }
    val now = rememberPlate(current, frame, lookNow, box)
    val before = rememberPlate(cf.previous, frame, lookNow, box)

    val issue = LocalIssueLayer.current
    val seed = rememberIssueSeed()

    val over = rememberArrival(current, if (seed != null) PressSpec.SHARPEN_MS else PressSpec.ARRIVE_MS, if (seed != null) 0L else PressSpec.ARRIVE_PATIENCE_MS)
    val soft = rememberArrival(now?.edge, PressSpec.SHARPEN_MS, 0L)
    val full = Rect(Offset.Zero, box)

    fun spot(size: Size): Rect = bleedSpot(full, now?.rect(size), if (seed == null) 1f else over.value)
    val coords = remember { arrayOfNulls<LayoutCoordinates>(1) }
    if (issue != null) {
        SideEffect {
            if (look != PlateLook.Cover) issue.heroSpot = { spot(box) }
            issue.print = now?.let { HeroPrint(it, box) { coords[0] } }
        }
        DisposableEffect(issue) { onDispose { issue.print = null } }
    }
    Box(
        modifier.fillMaxWidth().height(height).onSizeChanged { if (it.toSize() != box) box = it.toSize() }.then(
            if (issue != null) Modifier.onPlaced {
                coords[0] = it
                if (look != PlateLook.Cover) issue.hero = it
            } else Modifier,
        ).clipToBounds().testTag("full-bleed-${source.name.lowercase()}"),
    ) {
        Canvas(Modifier.matchParentSize().issueSlot(cover)) {
            drawRect(colors.paper)
            if (blank && (source == BleedSource.None || current == null)) hatch(colors.line.copy(alpha = 0.08f), 9.dp.toPx(), 1.dp.toPx())
            val at = spot(size)
            val arrived = over.value
            val whole = at == full || now == null
            before?.let { drawPlate(it, colors.paper) }
            if (seed != null && (current == null || arrived < 1f)) inset(at.left, at.top, size.width - at.right, size.height - at.bottom) { seed.draw(this) }
            now?.let { drawPlate(it, colors.paper, cf.alpha * arrived, soft.value, rim = !whole, at = at) }

            if (whole) drawRim(rimOf(lookNow, full, size, now?.bright == true, this), colors.paper)
        }
        if (caption != null) {
            val fadePx = with(density) { BleedSpec.CAPTION_FADE.toPx() }
            val scrolled = rememberUpdatedState(scrollPx)
            fun fadeNow(): Float = (1f - scrolled.value() / fadePx).coerceIn(0f, 1f)

            val visible = remember(fadePx) { derivedStateOf { fadeNow() > 0f } }
            if (visible.value) VerticalCaption(
                caption,
                Modifier.align(Alignment.TopEnd).padding(top = BleedSpec.VIGNETTE + height * frame.captionDown * 0.5f).graphicsLayer { alpha = fadeNow() },
            )
        }
        content()
    }
}






internal fun bleedSpot(full: Rect, own: Rect?, arrived: Float): Rect = if (own == null || own == full) full else lerpRect(full, own, arrived)


private const val POSTER_MOST = 1280f
private const val WIDE_ASPECT = 16f / 9f


internal fun bleedUrl(backdrop: String, heightPx: Int): String = ImageSizing.hero(backdrop, (heightPx * WIDE_ASPECT).toInt())
private const val POSTER_ASPECT = 2f / 3f
