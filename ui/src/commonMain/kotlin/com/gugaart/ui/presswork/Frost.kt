package com.gugaart.ui.presswork

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import com.gugaart.ui.components.drawCover
import com.gugaart.ui.components.shrink
import com.gugaart.ui.data.Framing
import com.gugaart.ui.idle.LocalIdleClock
import com.gugaart.ui.theme.Guga
import com.gugaart.ui.theme.GugaColors
import com.gugaart.ui.theme.PressSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.random.Random












internal fun melt(t: Float): Float {
    val x = t.coerceIn(0f, 1f)
    return x * x * x * (x * (x * 6f - 15f) + 10f)
}


internal fun meltStops(color: Color, from: Float, to: Float, peak: Float = 1f): Array<Pair<Float, Color>> {
    val n = PressSpec.MELT_STOPS
    return Array(n + 1) { i ->
        val t = i / n.toFloat()
        (from + (to - from) * t).coerceIn(0f, 1f) to color.copy(alpha = color.alpha * peak * melt(t))
    }
}


internal fun meltAway(color: Color, from: Float, to: Float, peak: Float = 1f): Array<Pair<Float, Color>> {
    val n = PressSpec.MELT_STOPS
    return Array(n + 1) { i ->
        val t = i / n.toFloat()
        (from + (to - from) * t).coerceIn(0f, 1f) to color.copy(alpha = color.alpha * peak * melt(1f - t))
    }
}



private var grainTile: ShaderBrush? = null


internal fun grainBrush(): ShaderBrush = grainTile ?: run {
    val side = PressSpec.GRAIN_SIDE
    val out = ImageBitmap(side, side)
    val canvas = Canvas(out)
    val rnd = Random(613)
    val shades = 4
    val dots = Array(shades) { ArrayList<Offset>() }
    for (y in 0 until side) for (x in 0 until side) if (rnd.nextFloat() < PressSpec.GRAIN_DENSITY) dots[rnd.nextInt(shades)] += Offset(x + 0.5f, y + 0.5f)
    val ink = GugaColors().ink
    for (i in 0 until shades) canvas.drawPoints(PointMode.Points, dots[i], Paint().apply {
        color = ink.copy(alpha = PressSpec.GRAIN_ALPHA * (i + 1) / shades)
        strokeWidth = 1f
        isAntiAlias = false
    })
    ShaderBrush(ImageShader(out, TileMode.Repeated, TileMode.Repeated)).also { grainTile = it }
}


internal fun DrawScope.grain(top: Float, bottom: Float, width: Float = size.width, weight: (Float) -> Float) {
    val n = PressSpec.GRAIN_BANDS
    val h = (bottom - top) / n
    if (h <= 0f) return
    val brush = grainBrush()
    for (i in 0 until n) {
        val a = weight((i + 0.5f) / n).coerceIn(0f, 1f)
        if (a > 0f) drawRect(brush, Offset(0f, top + h * i), Size(width, h), alpha = a)
    }
}


internal fun bell(t: Float): Float = melt(1f - abs(t * 2f - 1f))



private class EdgeKey(val image: ImageBitmap, val framing: Framing, val look: PlateLook, val box: Size, val bright: Boolean) {
    override fun equals(other: Any?): Boolean = other is EdgeKey && image === other.image && framing == other.framing && look == other.look && box == other.box && bright == other.bright
    override fun hashCode(): Int = look.hashCode() * 31 + box.hashCode()
}


private val edges = ArrayList<Pair<EdgeKey, ImageBitmap>>()





@Composable
internal fun rememberEdge(image: ImageBitmap?, framing: Framing, look: PlateLook, box: Size, bright: Boolean, density: Density): ImageBitmap? {
    if (image == null || box.minDimension <= 0f) return null
    val key = EdgeKey(image, framing, look, box, bright)
    edges.firstOrNull { it.first == key }?.let { return it.second }
    fun keep(made: ImageBitmap): ImageBitmap {
        edges += key to made
        if (edges.size > PressSpec.EDGES_KEPT) edges.removeAt(0)
        return made
    }

    if (LocalIdleClock.current == null) return remember(key) { keep(edgeOf(key, density)) }
    var made by remember(key) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(key) { made = keep(withContext(Dispatchers.Default) { edgeOf(key, density) }) }
    return made
}


private fun ImageBitmap.reduced(w: Int): ImageBitmap {
    var out = this
    while (out.width > w) {
        val next = max(w, out.width / 2)
        out = out.shrink(next, max(1, (next.toFloat() * out.height / out.width).roundToInt()))
    }
    return out
}

private fun small(w: Int, h: Int, draw: DrawScope.() -> Unit): ImageBitmap =
    ImageBitmap(w, h).also { out -> CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(out), Size(w.toFloat(), h.toFloat()), draw) }





private fun ImageBitmap.smoothed(reach: Int): ImageBitmap {
    var out = this
    repeat(2) {
        for (across in listOf(true, false)) {
            val from = ShaderBrush(ImageShader(out, TileMode.Clamp, TileMode.Clamp))
            out = small(width, height) {
                for ((n, d) in (-reach..reach).withIndex()) {
                    val dx = if (across) d.toFloat() else 0f
                    val dy = if (across) 0f else d.toFloat()
                    translate(dx, dy) { drawRect(from, Offset(-dx, -dy), size, alpha = 1f / (n + 1)) }
                }
            }
        }
    }
    return out
}

private fun edgeOf(key: EdgeKey, density: Density): ImageBitmap {
    val r = plateRect(key.image.width, key.image.height, key.box, key.look.frame)
    val rim = rimOf(key.look, r, key.box, key.bright, density)
    val w = PressSpec.EDGE_PX
    val h = max(1, (w * r.height / r.width).roundToInt())
    val reduced = key.image.reduced(max(w, (h.toFloat() * key.image.width / key.image.height).roundToInt()))
    val soft = small(w, h) { drawCover(reduced, key.framing) }.smoothed(PressSpec.EDGE_REACH)
    val (left, top, right, bottom) = rim.blur

    val middle = small(w, h) {
        drawRect(Color.Black)
        drawRect(Brush.horizontalGradient(colorStops = hollow(left, right)), blendMode = BlendMode.DstIn)
        drawRect(Brush.verticalGradient(colorStops = hollow(top, bottom)), blendMode = BlendMode.DstIn)
    }
    return small(w, h) {
        drawImage(soft)
        drawImage(middle, blendMode = BlendMode.DstOut)
    }
}


private fun hollow(a: Edge, b: Edge): Array<Pair<Float, Color>> = arrayOf(
    0f to Color.Transparent,
    *meltStops(Color.Black, a.solid, a.until),
    *meltAway(Color.Black, 1f - b.until, 1f - b.solid),
    1f to Color.Transparent,
)


internal fun DrawScope.drawEdge(edge: ImageBitmap, alpha: Float) =
    drawImage(edge, dstSize = IntSize(ceil(size.width).toInt(), ceil(size.height).toInt()), alpha = alpha.coerceIn(0f, 1f), filterQuality = FilterQuality.Medium)







@Composable
internal fun Modifier.topMelt(solid: Dp, bar: () -> Float, edge: () -> Float = bar): Modifier {
    val paper = Guga.colors.paper
    return drawWithCache {
        val from = (solid - PressSpec.TOP_MELT_LEAD).toPx()
        val h = PressSpec.TOP_MELT.toPx()
        val brush = Brush.verticalGradient(colorStops = meltAway(paper, 0f, 1f), startY = 0f, endY = h)
        onDrawBehind {
            val a = bar().coerceIn(0f, 1f)
            val b = edge().coerceIn(0f, 1f)
            if (a > 0f) drawRect(paper, size = Size(size.width, from), alpha = a)
            if (b > 0f) translate(top = from) { drawRect(brush, size = Size(size.width, h), alpha = b) }
        }
    }
}





@Composable
internal fun PageFoot(bar: () -> Float, modifier: Modifier = Modifier) {
    val paper = Guga.colors.paper
    val full = PressSpec.FOOT_BAR + Guga.dimens.bottomBar
    val small = with(LocalDensity.current) { (full - PressSpec.FOOT_BARE - Guga.dimens.bottomBar).toPx() }
    Box(
        modifier.fillMaxWidth().height(full).graphicsLayer { translationY = small * (1f - bar().coerceIn(0f, 1f)) }.drawWithCache {
            val brush = Brush.verticalGradient(colorStops = meltStops(paper, 0f, 1f, PressSpec.FOOT_PEAK))
            onDrawBehind {
                drawRect(brush)

                grain(0f, size.height) { bell(it) }
            }
        }.testTag("page-foot"),
    )
}


@Composable
fun Modifier.railMelt(scroll: ScrollState): Modifier = railMelt({ scroll.value.toFloat() }, { (scroll.maxValue - scroll.value).toFloat() })


@Composable
fun Modifier.columnMelt(scroll: ScrollState, ground: Color): Modifier {
    if (Guga.uiMode != com.gugugaga.ds.theme.UiMode.Phone) return this
    return drawWithCache {
        val h = PressSpec.RAIL_MELT.toPx()
        val top = Brush.verticalGradient(colorStops = meltAway(ground, 0f, 1f), startY = 0f, endY = h)
        val bottom = Brush.verticalGradient(colorStops = meltStops(ground, 0f, 1f), startY = 0f, endY = h)
        onDrawWithContent {
            drawContent()
            val a = (scroll.value / h).coerceIn(0f, 1f)
            val b = ((scroll.maxValue - scroll.value) / h).coerceIn(0f, 1f)
            if (a > 0f) drawRect(top, size = Size(size.width, h), alpha = a)
            if (b > 0f) translate(top = size.height - h) { drawRect(bottom, size = Size(size.width, h), alpha = b) }
        }
    }
}


@Composable
fun Modifier.meltingRail(scroll: ScrollState = rememberScrollState()): Modifier = railMelt(scroll).horizontalScroll(scroll)

@Composable
fun Modifier.railMelt(list: LazyListState): Modifier = railMelt(
    { if (list.firstVisibleItemIndex > 0) Float.MAX_VALUE else list.firstVisibleItemScrollOffset.toFloat() },
    { if (list.canScrollForward) Float.MAX_VALUE else 0f },
)

@Composable
private fun Modifier.railMelt(before: () -> Float, after: () -> Float): Modifier {
    if (Guga.uiMode != com.gugugaga.ds.theme.UiMode.Phone) return this
    val paper = Guga.colors.paper
    return drawWithCache {
        val w = PressSpec.RAIL_MELT.toPx()
        val left = Brush.horizontalGradient(colorStops = meltAway(paper, 0f, 1f), startX = 0f, endX = w)
        val right = Brush.horizontalGradient(colorStops = meltStops(paper, 0f, 1f), startX = 0f, endX = w)
        onDrawWithContent {
            drawContent()
            val l = (before() / w).coerceIn(0f, 1f)
            val r = (after() / w).coerceIn(0f, 1f)
            if (l > 0f) drawRect(left, size = Size(w, size.height), alpha = l)
            if (r > 0f) translate(left = size.width - w) { drawRect(right, size = Size(w, size.height), alpha = r) }
        }
    }
}
