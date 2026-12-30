package com.gugaart.ui.presswork

import androidx.compose.ui.graphics.Paint
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import com.gugaart.ui.components.drawCover
import com.gugaart.ui.components.rememberBrightImage
import com.gugaart.ui.data.Framing
import com.gugaart.ui.theme.PressSpec








@Immutable
internal enum class PlateLook(
    val frame: PlateFrame,

    val blurFrom: Float,
    val blurTo: Float,
    val meltFrom: Float,
    val meltTo: Float,

    val topSolid: Dp,
    val top: Dp,
    val topPeak: Float,
) {

    Poster(PlateFrame.Tall, PressSpec.POSTER_FROST_FROM, PressSpec.POSTER_FROST_TO, PressSpec.POSTER_MELT_FROM, PressSpec.POSTER_MELT_TO, PressSpec.TOP_NONE, PressSpec.TOP_EDGE, PressSpec.TOP_EDGE_PEAK),


    Still(PlateFrame.Wide, PressSpec.WIDE_FROST_FROM, PressSpec.WIDE_FROST_TO, PressSpec.WIDE_MELT_FROM, PressSpec.WIDE_MELT_TO, PressSpec.TOP_NONE, PressSpec.TOP_EDGE, PressSpec.TOP_EDGE_PEAK),


    Headed(PlateFrame.Wide, PressSpec.WIDE_FROST_FROM, PressSpec.WIDE_FROST_TO, PressSpec.WIDE_MELT_FROM, PressSpec.WIDE_MELT_TO, PressSpec.HEADED_TOP_SOLID, PressSpec.HEADED_TOP, 1f),


    Face(PlateFrame.Portrait, PressSpec.FACE_FROST_FROM, PressSpec.FACE_FROST_TO, PressSpec.FACE_MELT_FROM, PressSpec.FACE_MELT_TO, PressSpec.TOP_NONE, PressSpec.TOP_EDGE, PressSpec.TOP_EDGE_PEAK),


    Cover(PlateFrame.Wide, PressSpec.HOME_FROST_FROM, PressSpec.HOME_FROST_TO, PressSpec.HOME_MELT_FROM, PressSpec.HOME_MELT_TO, PressSpec.HOME_TOP_SOLID, PressSpec.HOME_TOP, 1f),


    Screen(PlateFrame.Screen, PressSpec.SCREEN_FROST_FROM, 1f, PressSpec.SCREEN_MELT_FROM, 1f, PressSpec.TOP_NONE, PressSpec.SCREEN_TOP, PressSpec.SCREEN_PEAK),
}


internal enum class PlateFrame { Tall, Portrait, Wide, Screen }


internal fun plateRect(width: Int, height: Int, box: Size, frame: PlateFrame): Rect {
    val full = Rect(0f, 0f, box.width, box.height)
    if (width <= 0 || height <= 0 || box.minDimension <= 0f) return full
    val aspect = width.toFloat() / height
    val upright = aspect < PressSpec.UPRIGHT

    val most = width * PressSpec.MAX_ENLARGE
    fun middle(w: Float, top: Float) = Rect((box.width - w) / 2f, top, (box.width + w) / 2f, top + w / aspect)
    return when {
        (frame == PlateFrame.Tall || frame == PlateFrame.Portrait) && !upright -> Rect(0f, 0f, box.width, (box.width / aspect).coerceAtLeast(box.height * PressSpec.BAND_LEAST).coerceAtMost(box.height))

        frame == PlateFrame.Tall && width >= PressSpec.POSTER_FILLS_FROM -> full
        frame == PlateFrame.Tall || frame == PlateFrame.Portrait -> if (most >= box.width * PressSpec.NEARLY_FULL) full else {
            val w = minOf(most, box.height * PressSpec.TITLE_AT * aspect)
            middle(w, ((box.height * PressSpec.TITLE_AT - w / aspect) / 2f).coerceAtLeast(0f))
        }
        frame == PlateFrame.Wide -> if (!upright) full else middle(minOf(most, box.width, box.height * PressSpec.POSTER_IN_WIDE * aspect), 0f)
        !upright && box.width > box.height -> full
        else -> minOf(most, box.width, box.height * aspect).let { middle(it, (box.height - it / aspect) / 2f) }
    }
}


@Immutable
internal data class Edge(val solid: Float, val until: Float, val peak: Float)


@Immutable
internal data class Rim(val left: Edge, val top: Edge, val right: Edge, val bottom: Edge, val blur: List<Edge>)


internal fun rimOf(look: PlateLook, r: Rect, box: Size, bright: Boolean, density: Density): Rim = with(density) {
    val w = r.width.coerceAtLeast(1f)
    val h = r.height.coerceAtLeast(1f)
    val near = 0.5f
    val screenSide = Edge(0f, (PressSpec.SIDE_EDGE.toPx() / w).coerceAtMost(0.3f), PressSpec.SIDE_EDGE_PEAK)
    val ownSide = Edge(0f, PressSpec.OWN_SIDE, 1f)
    val left = if (r.left <= near) screenSide else ownSide
    val right = if (r.right >= box.width - near) screenSide else ownSide
    val top = if (r.top <= near) {
        Edge((look.topSolid.toPx() / h).coerceAtMost(0.4f), (look.top.toPx() / h).coerceAtMost(0.7f), (look.topPeak + if (bright) PressSpec.TOP_EDGE_BRIGHT else 0f).coerceAtMost(1f))
    } else Edge(0f, PressSpec.OWN_TOP, 1f)
    val toFoot = r.bottom >= box.height - near
    val bottom = if (toFoot) Edge(1f - look.meltTo, 1f - look.meltFrom, if (look == PlateLook.Screen) PressSpec.SCREEN_PEAK else 1f) else Edge(0f, PressSpec.OWN_BOTTOM, 1f)
    val more = PressSpec.BLUR_WIDER
    fun soft(e: Edge) = Edge(e.solid, (e.until * more).coerceAtMost(0.45f), 1f)
    Rim(left, top, right, bottom, listOf(soft(left), Edge(top.solid, minOf(top.until, PressSpec.TOP_BLUR.toPx() / h).coerceAtLeast(top.solid + 0.01f), 1f), soft(right), if (toFoot) Edge(1f - look.blurTo, 1f - look.blurFrom, 1f) else soft(bottom)))
}


@Stable
internal class Plate(val image: ImageBitmap, val framing: Framing, val look: PlateLook, val bright: Boolean, val edge: ImageBitmap?) {
    fun rect(box: Size): Rect = plateRect(image.width, image.height, box, look.frame)
}


@Composable
internal fun rememberPlate(image: ImageBitmap?, framing: Framing, look: PlateLook, box: Size): Plate? {
    val bright = rememberBrightImage(image)
    val density = LocalDensity.current
    val edge = rememberEdge(image, framing, look, box, bright, density)
    return remember(image, framing, look, bright, edge) { image?.let { Plate(it, framing, look, bright, edge) } }
}









internal fun DrawScope.drawPlate(plate: Plate, paper: Color, alpha: Float = 1f, soft: Float = 1f, rim: Boolean = true, at: Rect = plate.rect(size), onPaper: Boolean = false) {
    if (alpha <= 0f || at.isEmpty) return
    val box = size
    if (rim && alpha < 1f && !onPaper) {
        val canvas = drawContext.canvas
        canvas.saveLayer(at.inflate(1f), Paint().apply { this.alpha = alpha })
        drawPlate(plate, paper, 1f, soft, true, at)
        canvas.restore()
        return
    }
    inset(at.left, at.top, box.width - at.right, box.height - at.bottom) {
        drawCover(plate.image, plate.framing, alpha, quality = if (plate.look == PlateLook.Poster) FilterQuality.High else FilterQuality.Medium)
        plate.edge?.let { drawEdge(it, alpha * soft) }
        if (rim) drawRim(rimOf(plate.look, at, box, plate.bright, this), paper, grain = alpha)
    }
}


internal fun DrawScope.drawRim(rim: Rim, paper: Color, alpha: Float = 1f, grain: Float = alpha) {
    val w = size.width
    val h = size.height
    fun stops(e: Edge) = meltAway(paper, e.solid / e.until, 1f, e.peak).let { s -> if (e.solid > 0f) arrayOf(0f to paper.copy(alpha = paper.alpha * e.peak), *s) else s }

    if (rim.top.until > 0f) (h * rim.top.until).let { d -> drawRect(Brush.verticalGradient(colorStops = stops(rim.top), startY = 0f, endY = d), Offset(-1f, -1f), Size(w + 2f, d + 1f), alpha = alpha) }
    if (rim.bottom.until > 0f) (h * rim.bottom.until).let { d ->
        drawRect(Brush.verticalGradient(colorStops = stops(rim.bottom), startY = h, endY = h - d), Offset(-1f, h - d), Size(w + 2f, d + 1f), alpha = alpha)
        grain(h - d, h, w) { bell(it) * grain }
    }
    if (rim.left.until > 0f) (w * rim.left.until).let { d -> drawRect(Brush.horizontalGradient(colorStops = stops(rim.left), startX = 0f, endX = d), Offset(-1f, -1f), Size(d + 1f, h + 2f), alpha = alpha) }
    if (rim.right.until > 0f) (w * rim.right.until).let { d -> drawRect(Brush.horizontalGradient(colorStops = stops(rim.right), startX = w, endX = w - d), Offset(w - d, -1f), Size(d + 1f, h + 2f), alpha = alpha) }
}


internal class HeroPrint(val plate: Plate, val box: Size, val coords: () -> LayoutCoordinates?)


@Immutable
internal class DoorArt(val plate: Plate, val box: Size, val at: Offset, val page: Size)


@Composable
internal fun rememberDoorPlate(art: DoorArt?, window: Size): DoorArt? {
    val same = art != null && kotlin.math.abs(art.page.width - window.width) < 2f && kotlin.math.abs(art.page.height - window.height) < 2f
    val turned = rememberPlate(art?.plate?.image?.takeIf { !same }, Framing.DEFAULT, PlateLook.Screen, window)
    return remember(art, turned, same, window) { if (same) art else turned?.let { DoorArt(it, window, Offset.Zero, window) } }
}


internal fun DrawScope.drawDoorArt(art: DoorArt?, paper: Color, alpha: Float = 1f) {
    drawRect(paper)
    if (art == null || alpha <= 0f) return
    val here = size
    translate(art.at.x, art.at.y) {

        inset(0f, 0f, here.width - art.box.width, here.height - art.box.height) { drawPlate(art.plate, paper, alpha, onPaper = true) }
    }
}
