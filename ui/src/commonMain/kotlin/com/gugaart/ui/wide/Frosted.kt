package com.gugaart.ui.wide

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import com.gugaart.ui.components.shrink
import com.gugaart.ui.data.Framing
import com.gugaart.ui.idle.LocalIdleClock
import com.gugaart.ui.theme.PressSpec
import com.gugugaga.ds.glass.imageBitmapFromArgb
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt











@Immutable
data class FrostEdge(val from: Float, val full: Float, val rest: Float = 0f) {
    internal fun at(d: Float): Float = rest + (1f - rest) * ease(from, full, d)
}





@Immutable
data class FrostStand(val box: Rect, val scale: Float = 1f) {
    companion object {
        const val MAX = 1.8f


        fun frame(w: Int, h: Int, box: Rect, scale: Float = 1f): Rect {
            val k = minOf(box.width / w, box.height / h, MAX * scale)
            val top = box.top + (box.height - h * k) / 2f
            return Rect(box.right - w * k, top, box.right, top + h * k)
        }
    }
}

@Immutable
data class FrostSpec(
    val left: FrostEdge,
    val right: FrostEdge,
    val top: FrostEdge,
    val bottom: FrostEdge,

    val from: Float = 0f,

    val stand: FrostStand? = null,
    val framing: Framing = Framing(0.5f, 0.22f),
)


private val RIM = FrostSpec(FrostEdge(0f, 0.12f), FrostEdge(0f, 0.12f), FrostEdge(0f, 0.08f), FrostEdge(0f, 0.08f))


internal fun clearAt(m: Float): Float = ease(0.08f, 0.5f, m)

internal fun ease(a: Float, b: Float, x: Float): Float {
    if (b <= a) return if (x >= b) 1f else 0f
    val t = ((x - a) / (b - a)).coerceIn(0f, 1f)
    return t * t * (3 - 2 * t)
}


internal object Grain {
    const val SIDE = 128
    val tile: FloatArray = FloatArray(SIDE * SIDE).also { out ->
        var s = 0x2F6E2B1
        fun next(): Float {
            s = s xor (s shl 13)
            s = s xor (s ushr 17)
            s = s xor (s shl 5)
            return (s and 0xFFFF) / 65535f
        }
        for (i in out.indices) out[i] = next() + next() - 1f
    }


    fun at(x: Int, y: Int, m: Float): Float {
        if (m <= 0f) return 0f
        val k = PressSpec.WIDE_GRAIN_EDGE * 4f * m * (1f - m)
        return tile[(y and (SIDE - 1)) * SIDE + (x and (SIDE - 1))] * k
    }
}





internal class SoftField(px: IntArray, w: Int, h: Int, cols: Int) {
    private val cols = min(cols, w)
    private val rows = (this.cols.toFloat() * h / w).roundToInt().coerceIn(3, max(3, h))
    private val small = FloatArray(this.cols * rows * 3)

    init {
        val cols = this.cols
        val n = IntArray(cols * rows)
        for (y in 0 until h) {
            val at = (y * rows / h) * cols
            for (x in 0 until w) {
                val c = px[y * w + x]
                val i = at + x * cols / w
                small[i * 3] += (c shr 16 and 0xFF).toFloat()
                small[i * 3 + 1] += (c shr 8 and 0xFF).toFloat()
                small[i * 3 + 2] += (c and 0xFF).toFloat()
                n[i]++
            }
        }
        for (i in n.indices) if (n[i] > 0) for (k in 0..2) small[i * 3 + k] /= n[i].toFloat()
    }


    fun wide(w: Int): Wide = Wide(w)

    inner class Wide internal constructor(private val w: Int) {
        private val spread = FloatArray(rows * w * 3)
        private val weights = FloatArray(4)

        init {
            for (x in 0 until w) {
                val base = place((x + 0.5f) / w, cols)
                for (r in 0 until rows) for (k in 0..2) {
                    var v = 0f
                    for (j in 0..3) v += weights[j] * small[(r * cols + (base + j).coerceIn(0, cols - 1)) * 3 + k]
                    spread[(r * w + x) * 3 + k] = v
                }
            }
        }


        fun row(y: Float, out: FloatArray) {
            val base = place(y, rows)
            val a = base.coerceIn(0, rows - 1) * w * 3
            val b = (base + 1).coerceIn(0, rows - 1) * w * 3
            val c = (base + 2).coerceIn(0, rows - 1) * w * 3
            val d = (base + 3).coerceIn(0, rows - 1) * w * 3
            for (i in 0 until w * 3) out[i] = weights[0] * spread[a + i] + weights[1] * spread[b + i] + weights[2] * spread[c + i] + weights[3] * spread[d + i]
        }


        private fun place(f: Float, n: Int): Int {
            val p = f * n - 0.5f
            val i = kotlin.math.floor(p).toInt()
            val t = p - i
            val s = 1f - t
            weights[0] = s * s * s / 6f
            weights[1] = (3f * t * t * t - 6f * t * t + 4f) / 6f
            weights[2] = (3f * s * s * s - 6f * s * s + 4f) / 6f
            weights[3] = t * t * t / 6f
            return i - 1
        }
    }
}

private fun luma(c: Int): Int = 77 * (c shr 16 and 0xFF) + 151 * (c shr 8 and 0xFF) + 28 * (c and 0xFF) shr 8




internal fun frostPlate(px: IntArray, w: Int, h: Int, spec: FrostSpec, paper: Int): IntArray {
    val pr = (paper shr 16 and 0xFF).toFloat()
    val pg = (paper shr 8 and 0xFF).toFloat()
    val pb = (paper and 0xFF).toFloat()
    val mx = FloatArray(w) { val f = (it + 0.5f) / w; spec.left.at(f) * spec.right.at(1f - f) }
    val soft = SoftField(px, w, h, FIELD).wide(w)
    val row = FloatArray(w * 3)
    val out = IntArray(w * h)
    val solid = 0xFF shl 24
    for (y in 0 until h) {
        val fy = (y + 0.5f) / h
        val my = spec.top.at(fy) * spec.bottom.at(1f - fy)
        if (my > 0f) soft.row(fy, row)
        for (x in 0 until w) {
            val i = y * w + x
            val m = mx[x] * my
            val c = px[i]

            if (m >= 0.999f) {
                out[i] = solid or (c and 0xFFFFFF)
                continue
            }
            if (m <= 0.002f) {
                out[i] = solid or (paper and 0xFFFFFF)
                continue
            }
            val k = clearAt(m)
            val r = row[x * 3] + ((c shr 16 and 0xFF) - row[x * 3]) * k
            val g = row[x * 3 + 1] + ((c shr 8 and 0xFF) - row[x * 3 + 1]) * k
            val b = row[x * 3 + 2] + ((c and 0xFF) - row[x * 3 + 2]) * k
            val n = Grain.at(x, y, m)
            out[i] = solid or
                (level(pr + (r - pr) * m + n) shl 16) or
                (level(pg + (g - pg) * m + n) shl 8) or
                level(pb + (b - pb) * m + n)
        }
    }
    return out
}

internal fun level(v: Float): Int = (v + 0.5f).toInt().coerceIn(0, 255)


internal const val FIELD = 120





internal fun barsOf(px: IntArray, w: Int, h: Int): IntRect {
    fun row(y: Int) = (0 until w).all { luma(px[y * w + it]) < BLACK }
    fun col(x: Int) = (0 until h).all { luma(px[it * w + x]) < BLACK }
    val top = (0 until (h * MAX_BAR).toInt()).takeWhile { row(it) }.size
    val bottom = (0 until (h * MAX_BAR).toInt()).takeWhile { row(h - 1 - it) }.size
    val left = (0 until (w * MAX_BAR).toInt()).takeWhile { col(it) }.size
    val right = (0 until (w * MAX_BAR).toInt()).takeWhile { col(w - 1 - it) }.size
    return IntRect(left, top, w - right, h - bottom)
}

private const val BLACK = 14
private const val MAX_BAR = 0.3f


internal fun pictureRect(image: ImageBitmap): IntRect {
    val w = minOf(96, image.width)
    val h = (w.toFloat() * image.height / image.width).roundToInt().coerceIn(1, 192)
    val px = IntArray(w * h)
    image.shrink(w, h).readPixels(px)
    val r = barsOf(px, w, h)
    if (r.left == 0 && r.top == 0 && r.right == w && r.bottom == h) return IntRect(0, 0, image.width, image.height)

    fun x(v: Int) = v * image.width / w
    fun y(v: Int) = v * image.height / h
    return IntRect(
        if (r.left > 0) x(r.left + 1) else 0, if (r.top > 0) y(r.top + 1) else 0,
        if (r.right < w) x(r.right - 1) else image.width, if (r.bottom < h) y(r.bottom - 1) else image.height,
    )
}


internal fun coverPixels(image: ImageBitmap, w: Int, h: Int, framing: Framing, from: Float = 0f): IntArray {
    val x0 = (w * from).roundToInt()
    val (scale, left, top) = framing.cover(image.width.toFloat(), image.height.toFloat(), (w - x0).toFloat(), h.toFloat())
    return pixelsOf(
        image, w, h, IntRect(0, 0, image.width, image.height),
        IntRect(IntOffset(x0 + left.roundToInt(), top.roundToInt()), IntSize((image.width * scale).roundToInt(), (image.height * scale).roundToInt())),
    )
}


internal fun pixelsOf(image: ImageBitmap, w: Int, h: Int, part: IntRect, to: IntRect = IntRect(0, 0, w, h)): IntArray {
    val flat = ImageBitmap(w, h)
    CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(flat), Size(w.toFloat(), h.toFloat())) {
        drawImage(image, srcOffset = part.topLeft, srcSize = part.size, dstOffset = to.topLeft, dstSize = to.size, filterQuality = FilterQuality.Medium)
    }
    return IntArray(w * h).also { flat.readPixels(it) }
}


@Immutable
data class FrostJob(val size: IntSize, val spec: FrostSpec, val paper: Color, val poster: Boolean)


fun frostPlateOf(image: ImageBitmap, job: FrostJob): ImageBitmap {
    val (w, h) = job.size
    val paper = job.paper.toArgb()
    if (!job.poster) return imageBitmapFromArgb(w, h, frostPlate(coverPixels(image, w, h, job.spec.framing, job.spec.from), w, h, job.spec, paper))
    val out = IntArray(w * h) { paper }
    job.spec.stand?.let { stand ->
        val part = pictureRect(image)
        val b = stand.box
        val r = FrostStand.frame(part.width, part.height, Rect(b.left * w, b.top * h, b.right * w, b.bottom * h), stand.scale)
        stampPoster(out, w, h, image, part, r, paper)
    }
    return imageBitmapFromArgb(w, h, out)
}


internal fun stampPoster(out: IntArray, w: Int, h: Int, image: ImageBitmap, part: IntRect, frame: Rect, paper: Int) {
    val fw = frame.width.roundToInt().coerceIn(1, w)
    val fh = frame.height.roundToInt().coerceIn(1, h)
    val x = frame.left.roundToInt().coerceIn(0, w - fw)
    val y = frame.top.roundToInt().coerceIn(0, h - fh)
    val sheet = frostPlate(pixelsOf(image, fw, fh, part), fw, fh, RIM, paper)
    for (r in 0 until fh) sheet.copyInto(out, (y + r) * w + x, r * fw, (r + 1) * fw)
}





internal inline fun frostOver(px: IntArray, w: Int, h: Int, paper: Int, keep: (x: Int, y: Int) -> Float): IntArray {
    val wide = SoftField(px, w, h, FIELD).wide(w)
    val row = FloatArray(w * 3)
    val pr = (paper shr 16 and 0xFF).toFloat()
    val pg = (paper shr 8 and 0xFF).toFloat()
    val pb = (paper and 0xFF).toFloat()
    val out = IntArray(w * h)
    for (y in 0 until h) {
        val fy = (y + 0.5f) / h
        wide.row(fy, row)
        for (x in 0 until w) {
            val m = keep(x, y)
            if (m >= 0.998f) continue

            val soft = (1f - clearAt(m)) * m
            val s = 1f - m
            val a = soft + s
            val n = Grain.at(x, y, m) / max(a, 0.25f)
            out[y * w + x] = (level(a * 255f) shl 24) or
                (level((row[x * 3] * soft + pr * s) / a + n) shl 16) or
                (level((row[x * 3 + 1] * soft + pg * s) / a + n) shl 8) or
                level((row[x * 3 + 2] * soft + pb * s) / a + n)
        }
    }
    return out
}


@Immutable
class PosterRim(val part: IntRect, val rim: ImageBitmap)


fun posterRimOf(image: ImageBitmap, paper: Color): PosterRim {
    val part = pictureRect(image)
    val w = RIM_W
    val h = (w.toFloat() * part.height / part.width).roundToInt().coerceIn(16, RIM_W * 3)
    val px = pixelsOf(image, w, h, part)
    val across = FloatArray(w) { val x = (it + 0.5f) / w; RIM.left.at(x) * RIM.right.at(1f - x) }
    val down = FloatArray(h) { val y = (it + 0.5f) / h; RIM.top.at(y) * RIM.bottom.at(1f - y) }
    return PosterRim(part, imageBitmapFromArgb(w, h, frostOver(px, w, h, paper.toArgb()) { x, y -> across[x] * down[y] }))
}

private const val RIM_W = 260


fun DrawScope.drawStanding(image: ImageBitmap, rim: PosterRim, frame: Rect, alpha: Float = 1f) {
    val at = IntOffset(frame.left.roundToInt(), frame.top.roundToInt())
    val size = IntSize(frame.width.roundToInt(), frame.height.roundToInt())
    if (alpha <= 0f) return
    drawImage(image, rim.part.topLeft, rim.part.size, at, size, alpha, filterQuality = FilterQuality.Medium)
    drawImage(rim.rim, dstOffset = at, dstSize = size, alpha = alpha, filterQuality = FilterQuality.Medium)
}


@Composable
fun rememberPosterRim(image: ImageBitmap?, paper: Color): PosterRim? {
    if (image == null) return null
    if (LocalIdleClock.current == null) return remember(image, paper) { posterRimOf(image, paper) }
    var made by remember(image, paper) { mutableStateOf<PosterRim?>(null) }
    LaunchedEffect(image, paper) { made = withContext(Dispatchers.Default) { posterRimOf(image, paper).also { it.rim.prepareToDraw() } } }
    return made
}


class FrostPlates(private val limit: Int = 4) {
    private class Entry(val image: ImageBitmap, val job: FrostJob, val plate: ImageBitmap)

    private val kept = ArrayList<Entry>()

    fun peek(image: ImageBitmap, job: FrostJob): ImageBitmap? {
        val i = kept.indexOfFirst { it.image === image && it.job == job }
        if (i < 0) return null
        if (i != kept.lastIndex) kept.add(kept.removeAt(i))
        return kept.last().plate
    }

    suspend fun make(image: ImageBitmap, job: FrostJob): ImageBitmap {
        peek(image, job)?.let { return it }
        val plate = withContext(Dispatchers.Default) { frostPlateOf(image, job).also { it.prepareToDraw() } }
        kept.add(Entry(image, job, plate))
        while (kept.size > limit) kept.removeAt(0)
        return plate
    }
}





@Composable
fun rememberFrostPlate(image: ImageBitmap?, job: FrostJob, plates: FrostPlates, ready: Boolean = true): ImageBitmap? {
    var made by remember { mutableStateOf<ImageBitmap?>(null) }
    if (image == null || job.size.width <= 0 || job.size.height <= 0) {
        made = null
        return null
    }
    plates.peek(image, job)?.let {
        made = it
        return it
    }
    if (!ready) return made

    if (LocalIdleClock.current == null) return remember(image, job) { frostPlateOf(image, job) }.also { made = it }
    LaunchedEffect(image, job, plates) { made = plates.make(image, job) }
    return made
}


@Composable
fun rememberPictureRect(image: ImageBitmap?): IntRect? {
    if (image == null) return null
    if (LocalIdleClock.current == null) return remember(image) { pictureRect(image) }
    var rect by remember(image) { mutableStateOf<IntRect?>(null) }
    LaunchedEffect(image) { rect = withContext(Dispatchers.Default) { pictureRect(image) } }
    return rect
}
