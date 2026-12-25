package com.gugaart.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import com.gugaart.ui.data.Framing
import com.gugaart.ui.idle.LocalIdleClock
import com.gugugaga.ds.glass.imageBitmapFromArgb
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt





object SoftEdgeSpec {

    const val BAND = 0.14f


    const val MAX_W = 1280


    const val SHRINK = 4
    const val RADIUS = 3


    const val POSTER_BAND = 0.12f
}


private fun smooth(a: Float, b: Float, x: Float): Float {
    if (b <= a) return if (x >= b) 1f else 0f
    val t = ((x - a) / (b - a)).coerceIn(0f, 1f)
    return t * t * (3 - 2 * t)
}


fun boxBlur(px: IntArray, w: Int, h: Int, radius: Int, passes: Int = 3): IntArray {
    if (radius <= 0 || w <= 0 || h <= 0) return px.copyOf()
    var from = px.copyOf()
    var to = IntArray(px.size)
    fun line(start: Int, step: Int, n: Int) {
        val size = 2 * radius + 1
        var r = 0
        var g = 0
        var b = 0
        fun at(i: Int) = from[start + i.coerceIn(0, n - 1) * step]
        for (i in -radius..radius) {
            val c = at(i)
            r += c shr 16 and 0xFF
            g += c shr 8 and 0xFF
            b += c and 0xFF
        }
        for (i in 0 until n) {
            val half = size / 2
            to[start + i * step] = (0xFF shl 24) or ((r + half) / size shl 16) or ((g + half) / size shl 8) or ((b + half) / size)
            val out = at(i - radius)
            val into = at(i + radius + 1)
            r += (into shr 16 and 0xFF) - (out shr 16 and 0xFF)
            g += (into shr 8 and 0xFF) - (out shr 8 and 0xFF)
            b += (into and 0xFF) - (out and 0xFF)
        }
    }
    repeat(passes) {
        for (y in 0 until h) line(y * w, 1, w)
        from = to.also { to = from }
        for (x in 0 until w) line(x, w, h)
        from = to.also { to = from }
    }
    return from
}





internal fun softEdges(px: IntArray, w: Int, h: Int, soft: IntArray, sw: Int, sh: Int, band: Float, fade: Boolean): IntArray {
    val out = px.copyOf()
    val reach = band.coerceAtLeast(1f)
    fun keep(i: Int, n: Int, a: Float, b: Float) = smooth(a, b, minOf(i, n - 1 - i) / reach)
    val sharpX = FloatArray(w) { keep(it, w, if (fade) 0.35f else 0f, 1f) }
    val solidX = FloatArray(w) { if (fade) keep(it, w, 0f, 0.8f) else 1f }
    for (y in 0 until h) {
        val sharpY = keep(y, h, if (fade) 0.35f else 0f, 1f)
        val solidY = if (fade) keep(y, h, 0f, 0.8f) else 1f
        val fy = ((y + 0.5f) * sh / h - 0.5f).coerceIn(0f, sh - 1f)
        val y0 = fy.toInt()
        val y1 = minOf(y0 + 1, sh - 1)
        val ty = fy - y0
        for (x in 0 until w) {
            val sharp = sharpX[x] * sharpY
            val solid = solidX[x] * solidY
            if (sharp >= 1f && solid >= 1f) continue
            val fx = ((x + 0.5f) * sw / w - 0.5f).coerceIn(0f, sw - 1f)
            val x0 = fx.toInt()
            val x1 = minOf(x0 + 1, sw - 1)
            val tx = fx - x0
            val c = px[y * w + x]
            fun mix(shift: Int): Int {
                fun v(i: Int) = (soft[i] shr shift and 0xFF).toFloat()
                val top = v(y0 * sw + x0) * (1 - tx) + v(y0 * sw + x1) * tx
                val low = v(y1 * sw + x0) * (1 - tx) + v(y1 * sw + x1) * tx
                val s = top * (1 - ty) + low * ty
                return (s + ((c shr shift and 0xFF) - s) * sharp + 0.5f).toInt().coerceIn(0, 255)
            }
            out[y * w + x] = ((solid * 255f + 0.5f).toInt() shl 24) or (mix(16) shl 16) or (mix(8) shl 8) or mix(0)
        }
    }
    return out
}


fun softEdged(image: ImageBitmap, w: Int, h: Int, framing: Framing, band: Float, fade: Boolean): ImageBitmap {
    fun print(w: Int, h: Int): IntArray {
        val flat = ImageBitmap(w, h)
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(flat), Size(w.toFloat(), h.toFloat())) { drawCover(image, framing, quality = FilterQuality.Medium) }
        return IntArray(w * h).also { flat.readPixels(it) }
    }
    val sw = maxOf(w / SoftEdgeSpec.SHRINK, 2)
    val sh = maxOf(h / SoftEdgeSpec.SHRINK, 2)
    val soft = boxBlur(print(sw, sh), sw, sh, SoftEdgeSpec.RADIUS)
    return imageBitmapFromArgb(w, h, softEdges(print(w, h), w, h, soft, sw, sh, band, fade))
}

private class SoftEdgeKey(val size: IntSize, val image: ImageBitmap)

private val wides = RefLru<ImageBitmap, ImageBitmap>(4)
private val posters = RefLru<ImageBitmap, SoftEdgeKey>(4)


@Composable
fun rememberSoftEdges(image: ImageBitmap?): ImageBitmap? {
    if (image == null) return null
    wides.get(image)?.let { return it }
    fun make(): ImageBitmap {
        val w = minOf(image.width, SoftEdgeSpec.MAX_W)
        val h = (w.toFloat() * image.height / image.width).roundToInt().coerceAtLeast(1)
        return softEdged(image, w, h, Framing(0.5f, 0.5f), h * SoftEdgeSpec.BAND, fade = false)
    }

    if (LocalIdleClock.current == null) return remember(image) { wides.put(image, make()) }
    var made by remember(image) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(image) {
        val out = withContext(Dispatchers.Default) { make().also { it.prepareToDraw() } }
        wides.put(image, out)
        made = out
    }
    return made ?: image
}


@Composable
fun rememberSoftPoster(image: ImageBitmap?, size: IntSize): ImageBitmap? {
    if (image == null || size.width <= 0 || size.height <= 0) return null
    posters.get(image)?.takeIf { it.size == size }?.let { return it.image }
    fun make() = softEdged(image, size.width, size.height, Framing(0.5f, 0.5f), size.width * SoftEdgeSpec.POSTER_BAND, fade = true)
    if (LocalIdleClock.current == null) return remember(image, size) { posters.put(image, SoftEdgeKey(size, make())).image }
    var made by remember(image, size) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(image, size) {
        val out = withContext(Dispatchers.Default) { make().also { it.prepareToDraw() } }
        posters.put(image, SoftEdgeKey(size, out))
        made = out
    }
    return made
}
