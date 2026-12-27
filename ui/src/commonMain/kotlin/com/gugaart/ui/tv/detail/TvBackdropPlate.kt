package com.gugaart.ui.tv.detail

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import com.gugaart.ui.components.BRIGHT_IMAGE_LUMA
import com.gugaart.ui.components.meanLuma
import com.gugaart.ui.data.Art
import com.gugaart.ui.data.Framing
import com.gugaart.ui.data.Kind
import com.gugaart.ui.data.RemoteRef
import com.gugaart.ui.data.Title
import com.gugaart.ui.idle.LocalIdleClock
import com.gugaart.ui.tv.TvSideSpec
import com.gugaart.ui.tv.tvBleedUrl
import com.gugaart.ui.tvbox.TvBoxRef
import com.gugaart.ui.wide.Grain
import com.gugaart.ui.wide.FrostStand
import com.gugaart.ui.wide.coverPixels
import com.gugaart.ui.wide.ease
import com.gugaart.ui.wide.frostOver
import com.gugaart.ui.wide.level
import com.gugaart.ui.wide.pixelsOf
import com.gugaart.ui.wide.posterRimOf
import com.gugugaga.app.data.ImageLoader
import com.gugugaga.ds.glass.imageBitmapFromArgb
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt









enum class TvTextAt { Bottom, Top }


internal data class TvShadeKind(val heavy: Boolean, val bright: Boolean, val text: TvTextAt = TvTextAt.Bottom)


private val LEFT = floatArrayOf(0f, 0.90f, 0.24f, 0.76f, 0.42f, 0.38f, 0.56f, 0.08f, 0.66f, 0f)
private val LEFT_HEAVY = floatArrayOf(0f, 0.94f, 0.26f, 0.84f, 0.44f, 0.44f, 0.58f, 0.10f, 0.68f, 0f)
private val LEFT_BRIGHT = floatArrayOf(0f, 0.94f, 0.26f, 0.86f, 0.46f, 0.50f, 0.58f, 0.12f, 0.66f, 0f)
private val LEFT_TOP = floatArrayOf(0f, 0.94f, 0.30f, 0.90f, 0.46f, 0.82f, 0.58f, 0.66f, 0.72f, 0.12f, 0.80f, 0f)

private fun stops(k: TvShadeKind): FloatArray = when {
    k.text == TvTextAt.Top -> LEFT_TOP
    k.bright -> LEFT_BRIGHT
    k.heavy -> LEFT_HEAVY
    else -> LEFT
}


private val VERT = floatArrayOf(0f, 0.90f, 0.04f, 0.84f, 0.08f, 0.66f, 0.13f, 0.20f, 0.18f, 0f, 0.34f, 0f, 0.60f, 0.52f, 0.74f, 0.82f, 0.92f, 1f)
private val VERT_BRIGHT = floatArrayOf(0f, 0.95f, 0.04f, 0.90f, 0.08f, 0.78f, 0.13f, 0.36f, 0.19f, 0.04f, 0.23f, 0f, 0.34f, 0f, 0.58f, 0.58f, 0.72f, 0.86f, 0.90f, 1f)
private val VERT_TOP = floatArrayOf(0f, 0.90f, 0.04f, 0.84f, 0.08f, 0.66f, 0.13f, 0.20f, 0.18f, 0f, 0.32f, 0f, 0.48f, 0.4f, 0.60f, 0.9f, 0.68f, 1f)


private val PLAIN_TOP = floatArrayOf(0f, 0.90f, 0.04f, 0.84f, 0.08f, 0.66f, 0.13f, 0.20f, 0.18f, 0f)
private val PLAIN_TOP_BRIGHT = floatArrayOf(0f, 0.95f, 0.04f, 0.90f, 0.08f, 0.78f, 0.13f, 0.36f, 0.19f, 0f)


private fun along(s: FloatArray, at: Float): Float {
    var i = 0
    while (i + 2 < s.size) {
        val a = s[i]
        val b = s[i + 2]
        if (at <= b) return s[i + 1] + (s[i + 3] - s[i + 1]) * if (b > a) ((at - a) / (b - a)).coerceIn(0f, 1f) else 1f
        i += 2
    }
    return s.last()
}


private fun across(k: TvShadeKind, x: Float): Float = maxOf(along(stops(k), x), 0.5f * ease(0.93f, 1f, x))


private fun side(x: Float): Float = ease(0.52f, 0.76f, x)
private fun downText(k: TvShadeKind, y: Float): Float = along(if (k.text == TvTextAt.Top) VERT_TOP else if (k.bright) VERT_BRIGHT else VERT, y)
private fun downPlain(k: TvShadeKind, y: Float): Float =
    maxOf(along(if (k.bright) PLAIN_TOP_BRIGHT else PLAIN_TOP, y), if (k.text == TvTextAt.Top) ease(0.44f, 0.68f, y) else ease(0.70f, 0.99f, y))


internal fun tvShadeAt(kind: TvShadeKind, x: Float, y: Float): Float {
    val text = downText(kind, y)
    return 1f - (1f - across(kind, x)) * (1f - text - (downPlain(kind, y) - text) * side(x))
}


private const val SHADE_W = 240
private const val SHADE_H = 135

private val shades = HashMap<Pair<TvShadeKind, Int>, ImageBitmap>()


internal fun tvShade(kind: TvShadeKind, paper: Color): ImageBitmap {
    val rgb = paper.toArgb() and 0xFFFFFF
    return shades.getOrPut(kind to rgb) {
        imageBitmapFromArgb(SHADE_W, SHADE_H, IntArray(SHADE_W * SHADE_H) { i ->
            val a = tvShadeAt(kind, (i % SHADE_W + 0.5f) / SHADE_W, (i / SHADE_W + 0.5f) / SHADE_H)
            ((a * 255).roundToInt().coerceIn(0, 255) shl 24) or rgb
        })
    }
}


internal fun DrawScope.drawWhole(image: ImageBitmap, alpha: Float = 1f) {
    drawImage(image, dstOffset = IntOffset.Zero, dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()), alpha = alpha, filterQuality = FilterQuality.Medium)
}





internal class TvPagePlates(val first: ImageBitmap, val deep: ImageBitmap?, val tone: Color, val part: IntRect? = null, val frame: Rect? = null)


internal data class TvPageLook(val url: String, val poster: Boolean, val heavy: Boolean, val framing: Framing, val text: TvTextAt = TvTextAt.Bottom)


private const val HALF_W = 960
private const val HALF_H = 540


internal fun tvStandFrame(part: IntSize?): Rect = FrostStand.frame(part?.width ?: 1000, part?.height ?: 1500, TvDetailSpec.STAND)


internal fun tvPagePlates(image: ImageBitmap, look: TvPageLook, paper: Color): TvPagePlates {
    val p = paper.toArgb()
    if (look.poster) {
        val rim = posterRimOf(image, paper)
        return TvPagePlates(rim.rim, null, toneOf(pixelsOf(image, 60, 90, rim.part), paper), rim.part, tvStandFrame(rim.part.size))
    }
    val px = coverPixels(image, HALF_W, HALF_H, look.framing)
    val kind = TvShadeKind(look.heavy, meanLuma(px) > BRIGHT_IMAGE_LUMA, look.text)

    val clearX = FloatArray(HALF_W) { 1f - across(kind, (it + 0.5f) / HALF_W) }
    val sideX = FloatArray(HALF_W) { side((it + 0.5f) / HALF_W) }
    val textY = FloatArray(HALF_H) { downText(kind, (it + 0.5f) / HALF_H) }
    val plainY = FloatArray(HALF_H) { downPlain(kind, (it + 0.5f) / HALF_H) }
    val over = frostOver(px, HALF_W, HALF_H, p) { x, y -> clearX[x] * (1f - textY[y] - (plainY[y] - textY[y]) * sideX[x]) }
    return TvPagePlates(
        imageBitmapFromArgb(HALF_W, HALF_H, over),
        imageBitmapFromArgb(HALF_W, HALF_H, dimmed(laid(px, over), p, TvDetailSpec.DEEP_ALPHA)),
        toneOf(px, paper),
    )
}


private fun toneOf(px: IntArray, paper: Color): Color {
    var r = 0L
    var g = 0L
    var b = 0L
    for (c in px) {
        r += c shr 16 and 0xFF
        g += c shr 8 and 0xFF
        b += c and 0xFF
    }
    val n = px.size * 255f
    return lerp(paper, Color(r / n, g / n, b / n), TvSideSpec.TONE)
}


private fun laid(px: IntArray, over: IntArray): IntArray = IntArray(px.size) { i ->
    val o = over[i]
    val c = px[i]
    val a = o ushr 24
    val b = 255 - a
    (0xFF shl 24) or
        (((o shr 16 and 0xFF) * a + (c shr 16 and 0xFF) * b + 127) / 255 shl 16) or
        (((o shr 8 and 0xFF) * a + (c shr 8 and 0xFF) * b + 127) / 255 shl 8) or
        ((o and 0xFF) * a + (c and 0xFF) * b + 127) / 255
}


private fun dimmed(page: IntArray, paper: Int, strength: Float): IntArray {
    val pr = (paper shr 16 and 0xFF).toFloat()
    val pg = (paper shr 8 and 0xFF).toFloat()
    val pb = (paper and 0xFF).toFloat()
    return IntArray(page.size) { i ->
        val c = page[i]
        if (c == paper) return@IntArray (0xFF shl 24) or (paper and 0xFFFFFF)
        val n = Grain.tile[((i / HALF_W) and (Grain.SIDE - 1)) * Grain.SIDE + (i % HALF_W and (Grain.SIDE - 1))] * 0.5f
        (0xFF shl 24) or
            (level(pr + ((c shr 16 and 0xFF) - pr) * strength + n) shl 16) or
            (level(pg + ((c shr 8 and 0xFF) - pg) * strength + n) shl 8) or
            level(pb + ((c and 0xFF) - pb) * strength + n)
    }
}


private object TvPagePlateCache {
    private const val LIMIT = 3
    private val kept = ArrayList<Triple<TvPageLook, Int, TvPagePlates>>()

    fun get(look: TvPageLook, paper: Color): TvPagePlates? = kept.firstOrNull { it.first == look && it.second == paper.toArgb() }?.third

    fun put(look: TvPageLook, paper: Color, plates: TvPagePlates) {
        kept.removeAll { it.first == look }
        kept.add(Triple(look, paper.toArgb(), plates))
        while (kept.size > LIMIT) kept.removeAt(0)
    }
}


@Composable
internal fun rememberTvPagePlates(image: ImageBitmap?, look: TvPageLook?, paper: Color): TvPagePlates? {
    if (look == null) return null
    TvPagePlateCache.get(look, paper)?.let { return it }
    if (image == null) return null
    if (LocalIdleClock.current == null) return remember(look, paper) { tvPagePlates(image, look, paper).also { TvPagePlateCache.put(look, paper, it) } }
    var made by remember(look, paper) { mutableStateOf<TvPagePlates?>(null) }
    LaunchedEffect(look, paper) {
        val p = withContext(Dispatchers.Default) {
            tvPagePlates(image, look, paper).also {
                it.first.prepareToDraw()
                it.deep?.prepareToDraw()
            }
        }
        TvPagePlateCache.put(look, paper, p)
        made = p
    }
    return made
}


@Immutable
internal class TvPageArt(val work: String, val art: Art, val heavy: Boolean, val framing: Framing, val text: TvTextAt = TvTextAt.Bottom) {

    fun ready(images: ImageLoader, paper: Color): Boolean {
        val url = art.backdrop ?: art.poster ?: return false
        if (TvPagePlateCache.get(TvPageLook(url, art.backdrop == null, heavy, framing, text), paper) == null) return false
        return images.peek(url) != null || images.peek(tvBleedUrl(url)) != null
    }
}





internal fun tvSameWork(work: String, playing: String, under: String? = null, card: Title? = null, seriesOf: (String) -> String?): Boolean {
    if (work == playing) return true
    val a = TvBoxRef.parse(work)
    val b = TvBoxRef.parse(playing)
    if (a != null || b != null) return a != null && b != null && a.item.routeId == b.item.routeId
    if (card != null && RemoteRef.plain(card.id) == playing) {
        if (card.kind != Kind.Episode) return false
        card.seriesId?.let { return RemoteRef.plain(it) == work }
    }
    return (seriesOf(playing) ?: under) == work
}
