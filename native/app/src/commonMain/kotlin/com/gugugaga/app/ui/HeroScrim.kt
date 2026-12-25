package com.gugugaga.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.pow
import com.gugugaga.ds.components.PageBackdrops
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext



























object HeroScrim {

    const val ABOVE_DP = 96f


    const val OPACITY = 0.72f


    const val DARKEN = 0.22f


    const val TV_START_FLOOR = 0.45f





    const val WINDOWS_MAX_LUMA = 0.10


    const val WINDOWS_MAX_STRENGTH = 0.88f


    const val ZONE_RIGHT = 0.62f
    const val ZONE_TOP = 0.28f

    const val GRID_W = 64
    const val GRID_H = 36





    private val hidden = mutableStateOf(false)
    var hiddenForTest: Boolean
        get() = hidden.value
        set(v) { hidden.value = v }






    private val textHidden = mutableStateOf(false)
    var hideTextForTest: Boolean
        get() = textHidden.value
        set(v) { textHidden.value = v }





    fun colorFor(art: ImageBitmap): Color {
        val n = 8
        val small = PageBackdrops.draw(n, n) {
            drawImage(
                art,
                srcOffset = IntOffset.Zero,
                srcSize = IntSize(art.width, art.height),
                dstSize = IntSize(n, n),
                filterQuality = FilterQuality.Low,
            )
        }
        val px = IntArray(n * n)
        small.readPixels(px)
        var r = 0.0
        var g = 0.0
        var b = 0.0
        var w = 0.0
        for (argb in px) {
            val a = ((argb ushr 24) and 255) / 255.0
            r += ((argb shr 16) and 255) / 255.0 * a
            g += ((argb shr 8) and 255) / 255.0 * a
            b += (argb and 255) / 255.0 * a
            w += a
        }
        if (w <= 0.0) return Color(0.10f, 0.10f, 0.11f)
        return Color(
            (r / w * DARKEN).toFloat().coerceIn(0f, 1f),
            (g / w * DARKEN).toFloat().coerceIn(0f, 1f),
            (b / w * DARKEN).toFloat().coerceIn(0f, 1f),
        )
    }
}





@Composable
fun rememberHeroScrimColor(art: ImageBitmap?): Color? {
    if (art == null) return null
    var color by remember { mutableStateOf<Color?>(null) }

    LaunchedEffect(art) { color = withContext(Dispatchers.Default) { HeroScrim.colorFor(art) } }
    return color
}










fun Modifier.heroScrim(color: Color?, blockTopPx: Float?, startFloor: Float = 0f): Modifier =
    if (color == null || blockTopPx == null) this else this.drawBehind {
        if (HeroScrim.hiddenForTest) return@drawBehind
        val firstLine = blockTopPx - HeroScrim.ABOVE_DP.dp.toPx()
        val floor = if (startFloor > 0f) size.height * startFloor else Float.NEGATIVE_INFINITY
        val start = maxOf(firstLine, floor)
        val end = size.height
        if (end <= start) return@drawBehind
        val range = end - start
        val fadeEnd = HeroScrim.ABOVE_DP.dp.toPx().coerceAtMost(range)
        val stops = ArrayList<Pair<Float, Color>>(12)
        for (i in 0..8) {
            val t = i / 8f
            val y = start + fadeEnd * t
            val a = HeroScrim.OPACITY * (t * t * (3f - 2f * t))
            stops += ((y - start) / range) to color.copy(alpha = a)
        }
        stops += 1f to color.copy(alpha = HeroScrim.OPACITY)
        drawRect(
            Brush.verticalGradient(*stops.toTypedArray(), startY = start, endY = end),
            topLeft = Offset(0f, start),
            size = Size(size.width, range),
        )
    }



class HeroLuma(val cells: FloatArray, val aspect: Float, val tint: Color)


@Composable
fun rememberHeroLuma(art: ImageBitmap?): HeroLuma? {
    if (art == null) return null
    var luma by remember { mutableStateOf<HeroLuma?>(null) }
    LaunchedEffect(art) { luma = withContext(Dispatchers.Default) { HeroScrim.lumaGrid(art) } }
    return luma
}

private fun srgbToLinear(v: Double): Double = if (v <= 0.03928) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)


fun HeroScrim.lumaGrid(art: ImageBitmap): HeroLuma {
    val w = GRID_W
    val h = GRID_H
    val small = PageBackdrops.draw(w, h) {
        drawImage(art, srcOffset = IntOffset.Zero, srcSize = IntSize(art.width, art.height), dstSize = IntSize(w, h), filterQuality = FilterQuality.Medium)
    }
    val px = IntArray(w * h)
    small.readPixels(px)
    val cells = FloatArray(w * h)
    for (i in px.indices) {
        val argb = px[i]
        val a = ((argb ushr 24) and 255) / 255.0
        val r = ((argb shr 16) and 255) / 255.0
        val g = ((argb shr 8) and 255) / 255.0
        val b = (argb and 255) / 255.0

        cells[i] = ((0.2126 * srgbToLinear(r) + 0.7152 * srgbToLinear(g) + 0.0722 * srgbToLinear(b)) * a).toFloat()
    }
    return HeroLuma(cells, art.width.toFloat() / art.height.coerceAtLeast(1), colorFor(art))
}





fun HeroScrim.zoneLuma95(luma: HeroLuma, boxAspect: Float): Double {

    val picAspect = luma.aspect
    val visW: Double
    val visH: Double
    if (picAspect >= boxAspect) {
        visH = 1.0
        visW = (boxAspect / picAspect).toDouble()
    } else {
        visW = 1.0
        visH = (picAspect / boxAspect).toDouble()
    }
    val x0 = (1.0 - visW) / 2.0
    val values = ArrayList<Float>()
    for (gy in 0 until GRID_H) {
        val fy = (gy + 0.5) / GRID_H
        if (fy > visH) continue
        val boxY = fy / visH
        if (boxY < ZONE_TOP) continue
        for (gx in 0 until GRID_W) {
            val fx = (gx + 0.5) / GRID_W
            val boxX = (fx - x0) / visW
            if (boxX < 0.0 || boxX > ZONE_RIGHT) continue
            values += luma.cells[gy * GRID_W + gx]
        }
    }
    if (values.isEmpty()) return 0.0
    values.sort()
    return values[((values.size - 1) * 0.95).toInt()].toDouble()
}


private fun linearToSrgb(v: Double): Double {
    val c = v.coerceIn(0.0, 1.0)
    return if (c <= 0.0031308) c * 12.92 else 1.055 * c.pow(1.0 / 2.4) - 0.055
}


fun HeroScrim.tintLuma(c: Color): Double =
    0.2126 * srgbToLinear(c.red.toDouble()) + 0.7152 * srgbToLinear(c.green.toDouble()) + 0.0722 * srgbToLinear(c.blue.toDouble())








fun HeroScrim.windowsStrength(luma: Double, opacity: Double = 1.0, tintLuma: Double = 0.0): Float {
    val effective = luma * opacity.coerceIn(0.0, 1.0).pow(2.2)
    if (effective <= WINDOWS_MAX_LUMA) return 0f
    val art = linearToSrgb(effective)
    val target = linearToSrgb(WINDOWS_MAX_LUMA)
    val tint = linearToSrgb(tintLuma)
    if (tint >= target) return WINDOWS_MAX_STRENGTH
    return ((art - target) / (art - tint)).toFloat().coerceIn(0f, WINDOWS_MAX_STRENGTH)
}







fun Modifier.heroScrimWindows(color: Color, strength: Float, blockTopPx: Float?): Modifier =
    if (blockTopPx == null || strength <= 0.004f) this else this
        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithContent {
            drawContent()
            if (HeroScrim.hiddenForTest) return@drawWithContent
            val h = size.height
            if (h <= 1f) return@drawWithContent
            val start = (blockTopPx - 56.dp.toPx()).coerceIn(0f, h - 1f)
            val full = (blockTopPx + 8.dp.toPx()).coerceIn(start + 1f, h)
            drawRect(
                Brush.horizontalGradient(0f to color.copy(alpha = strength), 0.52f to color.copy(alpha = strength), 0.88f to Color.Transparent, startX = 0f, endX = size.width),
            )

            val stops = ArrayList<Pair<Float, Color>>(12)
            stops += 0f to Color.Transparent
            for (i in 0..8) {
                val t = i / 8f
                val a = t * t * (3f - 2f * t)
                stops += ((start + (full - start) * t) / h) to Color.Black.copy(alpha = a)
            }
            stops += 1f to Color.Black
            drawRect(Brush.verticalGradient(*stops.toTypedArray(), startY = 0f, endY = h), blendMode = BlendMode.DstIn)
        }
