package com.gugaart.ui.components

import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.derivedStateOf
import com.gugaart.ui.theme.PressSpec
import com.gugaart.ui.presswork.LocalIssueLayer
import com.gugaart.ui.presswork.rememberArrival
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.gugaart.ui.idle.LocalIdleClock
import com.gugaart.ui.tv.TvPerfGovernor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.gugaart.ui.data.Framing
import com.gugaart.ui.data.ImageSizing
import com.gugaart.ui.theme.GugaMotion
import com.gugaart.ui.theme.SpotColor
import com.gugugaga.app.data.ImagePriority
import com.gugugaga.app.data.rememberImage
import com.gugugaga.app.ui.LocalGraph
import com.gugugaga.ds.physics.LocalMotionPrefs
import kotlin.math.max
import kotlin.math.roundToInt


fun ImageBitmap.smallPixels(maxW: Int, maxH: Int): Triple<IntArray, Int, Int> {
    val k = minOf(maxW.toFloat() / width, maxH.toFloat() / height, 1f)
    val w = max(1, (width * k).roundToInt())
    val h = max(1, (height * k).roundToInt())
    val small = shrink(w, h)
    val map = small.toPixelMap()
    val out = IntArray(w * h)
    map.buffer.copyInto(out, 0, map.bufferOffset, map.bufferOffset + w * h)
    return Triple(out, w, h)
}


fun ImageBitmap.shrink(w: Int, h: Int): ImageBitmap {
    val small = ImageBitmap(w, h)
    val canvas = Canvas(small)
    canvas.drawImageRect(this, IntOffset.Zero, IntSize(width, height), IntOffset.Zero, IntSize(w, h), Paint().apply { filterQuality = FilterQuality.Medium })
    return small
}


fun ImageBitmap.spot(tv: Boolean = false): Color {
    val (px, _, _) = smallPixels(64, 96)
    return if (tv) SpotColor.of(px, SpotColor.TV_LIGHTNESS, SpotColor.TV_SATURATION) else SpotColor.of(px)
}


fun ImageBitmap.meanLuma(): Float {
    val (px, _, _) = smallPixels(32, 32)
    return meanLuma(px)
}

fun meanLuma(argb: IntArray): Float {
    if (argb.isEmpty()) return 0f
    var sum = 0.0
    for (p in argb) sum += 0.3 * (p shr 16 and 0xFF) + 0.59 * (p shr 8 and 0xFF) + 0.11 * (p and 0xFF)
    return (sum / argb.size / 255.0).toFloat()
}


const val BRIGHT_IMAGE_LUMA = 0.46f





fun isDarkLogo(argb: IntArray): Boolean {
    var opaque = 0
    var dark = 0
    for (p in argb) {
        if ((p ushr 24) < 90) continue
        opaque++
        val luma = 0.3 * (p shr 16 and 0xFF) + 0.59 * (p shr 8 and 0xFF) + 0.11 * (p and 0xFF)
        if (luma < 62) dark++
    }
    return opaque > 0 && dark * 10 > opaque * 3
}




fun isBlankLogo(argb: IntArray): Boolean = argb.none { (it ushr 24) >= 16 }


internal enum class LogoInk { Blank, Dark, Plain }

internal fun ImageBitmap.logoInk(): LogoInk {
    val px = smallPixels(48, 24).first
    return if (isBlankLogo(px)) LogoInk.Blank else if (isDarkLogo(px)) LogoInk.Dark else LogoInk.Plain
}


fun DrawScope.drawCover(image: ImageBitmap, framing: Framing = Framing.DEFAULT, alpha: Float = 1f, colorFilter: ColorFilter? = null, quality: FilterQuality = FilterQuality.Medium) {
    val (scale, left, top) = framing.cover(image.width.toFloat(), image.height.toFloat(), size.width, size.height)
    drawImage(
        image,
        srcOffset = IntOffset.Zero,
        srcSize = IntSize(image.width, image.height),
        dstOffset = IntOffset(left.roundToInt(), top.roundToInt()),
        dstSize = IntSize((image.width * scale).roundToInt(), (image.height * scale).roundToInt()),
        alpha = alpha,
        colorFilter = colorFilter,
        filterQuality = quality,
    )
}


fun DrawScope.drawFit(image: ImageBitmap, alignX: Float = 0.5f, alignY: Float = 0.5f, alpha: Float = 1f) {
    val scale = minOf(size.width / image.width, size.height / image.height)
    val w = image.width * scale
    val h = image.height * scale
    drawImage(
        image,
        srcOffset = IntOffset.Zero,
        srcSize = IntSize(image.width, image.height),
        dstOffset = IntOffset(((size.width - w) * alignX).roundToInt(), ((size.height - h) * alignY).roundToInt()),
        dstSize = IntSize(w.roundToInt(), h.roundToInt()),
        alpha = alpha,
        filterQuality = FilterQuality.High,
    )
}





class Crossfade internal constructor() {
    var current: ImageBitmap? by mutableStateOf(null)
        internal set
    var previous: ImageBitmap? by mutableStateOf(null)
        internal set
    internal val fade = Animatable(1f)


    val alpha: Float get() = if (previous == null) 1f else fade.value
}





@Composable
fun rememberCrossfade(image: ImageBitmap?, durationMs: Int = GugaMotion.COVER_FADE_MS, clearOnNull: Boolean = false): Crossfade {
    val state = remember { Crossfade() }
    if (image == null && clearOnNull && (state.current != null || state.previous != null)) {
        state.current = null
        state.previous = null
    }
    val sysReduced = LocalMotionPrefs.current.reducedMotion
    val reduced = remember(image, sysReduced) { sysReduced || TvPerfGovernor.degraded || !com.gugaart.ui.tv.TvFlipProbe.xfade }
    if (image != null && (state.current == null || reduced || durationMs <= 0)) {
        state.current = image
        state.previous = null
    }



    val animating = image != null && !reduced && durationMs > 0 && (image !== state.current || state.previous != null)
    if (animating) {
        LaunchedEffect(image, durationMs) {
            if (image !== state.current) {
                state.previous = state.current
                state.current = image
                state.fade.snapTo(0f)
            }
            state.fade.animateTo(1f, tween(durationMs))
            state.previous = null
        }
    }
    return state
}





@Composable
fun CoverImage(
    url: String?,
    modifier: Modifier = Modifier,
    framing: Framing = Framing.DEFAULT,
    alpha: Float = 1f,
    colorFilter: ColorFilter? = null,
    onImage: ((ImageBitmap) -> Unit)? = null,
    knownSize: IntSize? = null,

    clip: Boolean = true,

    whole: Float? = null,

    strip: Boolean = false,
    placeholder: (@Composable () -> Unit)? = null,
) {
    fun DrawScope.put(image: ImageBitmap, a: Float) =
        if (whole != null && image.width > image.height * whole) drawFit(image, alpha = a) else drawCover(image, framing, a, colorFilter)

    var box by remember { mutableStateOf(IntSize.Zero) }
    val effective = knownSize?.takeIf { it.width > 0 && it.height > 0 } ?: box
    val want = remember(url, effective.width, effective.height, strip) {
        url?.let { u -> if (strip) ImageSizing.strip(u, effective.width, effective.height) else if (effective.width > 0 && effective.height > 0) ImageSizing.sized(u, effective.width, effective.height) else ImageSizing.lastFor(u) }
    }
    val ask = rememberPictureAsk(want)

    val held = ask.got
    val loaded = rememberImage(want.takeIf { held == null && ask.now }, keepPrevious = true, priority = if (ask.first) ImagePriority.FirstScreen else ImagePriority.Visible)
    val bmp = (held ?: loaded).takeIf { url != null }

    if (held == null && loaded != null && want != null) {
        val loader = LocalGraph.current.images
        SideEffect {
            if (ask.now && loader.peek(want) === loaded) {
                ask.got = loaded
                ask.open = true
            }
        }
    }
    val cf = rememberCrossfade(bmp, clearOnNull = true)
    if (onImage != null && bmp != null) LaunchedEffect(bmp) { onImage(bmp) }

    val over = if (LocalIssueLayer.current != null) rememberArrival(cf.current, PressSpec.ARRIVE_MS) else null

    val arriving by remember(over) { derivedStateOf { over != null && over.value < 1f } }
    val sizeMod = if (knownSize != null && knownSize.width > 0 && knownSize.height > 0) Modifier else Modifier.onSizeChanged { if (it != box) box = it }
    Box(
        (if (clip) modifier.clipToBounds() else modifier).then(sizeMod).drawBehind {
            cf.previous?.let { put(it, alpha) }
            cf.current?.let { put(it, alpha * cf.alpha * if (cf.previous == null) over?.value ?: 1f else 1f) }
        },
    ) {
        if (placeholder != null) {
            if (cf.current == null) placeholder()
            else if (arriving) Box(Modifier.matchParentSize().graphicsLayer { this.alpha = 1f - (over?.value ?: 1f) }) { placeholder() }
        }
    }
}

internal class RefLru<K : Any, V>(private val limit: Int = 32) {
    private val entries = ArrayList<Pair<K, V>>()

    fun get(key: K): V? {
        val idx = entries.indexOfFirst { it.first === key }
        if (idx < 0) return null
        val entry = entries.removeAt(idx)
        entries.add(entry)
        return entry.second
    }

    fun put(key: K, value: V): V {
        val idx = entries.indexOfFirst { it.first === key }
        if (idx >= 0) entries.removeAt(idx)
        entries.add(key to value)
        while (entries.size > limit) entries.removeAt(0)
        return value
    }
}

private object ImageEffectsCache {
    val bright = RefLru<ImageBitmap, Boolean>(64)
    val logoInk = RefLru<ImageBitmap, LogoInk>(64)
    val spotNormal = RefLru<ImageBitmap, Color>(64)
    val spotTv = RefLru<ImageBitmap, Color>(64)
}


@Composable
fun rememberBrightImage(image: ImageBitmap?): Boolean {
    if (image == null) return false
    ImageEffectsCache.bright.get(image)?.let { return it }
    if (LocalIdleClock.current == null) {
        return remember(image) { ImageEffectsCache.bright.put(image, image.meanLuma() > BRIGHT_IMAGE_LUMA) }
    }
    var bright by remember(image) { mutableStateOf(false) }
    LaunchedEffect(image) {
        val v = withContext(Dispatchers.Default) { image.meanLuma() > BRIGHT_IMAGE_LUMA }
        ImageEffectsCache.bright.put(image, v)
        bright = v
    }
    return bright
}


@Composable
fun rememberLogoImage(url: String?): ImageBitmap? = rememberImage(url, keepPrevious = false)?.takeUnless { rememberLogoInk(it) == LogoInk.Blank }


@Composable
fun rememberBlankLogo(url: String?): Boolean = rememberImage(url, keepPrevious = false)?.let { rememberLogoInk(it) == LogoInk.Blank } == true


@Composable
fun rememberDarkLogo(image: ImageBitmap?): Boolean = image != null && rememberLogoInk(image) == LogoInk.Dark


@Composable
private fun rememberLogoInk(image: ImageBitmap): LogoInk {
    ImageEffectsCache.logoInk.get(image)?.let { return it }
    if (LocalIdleClock.current == null) {
        return remember(image) { ImageEffectsCache.logoInk.put(image, image.logoInk()) }
    }
    var ink by remember(image) { mutableStateOf(LogoInk.Plain) }
    LaunchedEffect(image) {
        val v = withContext(Dispatchers.Default) { image.logoInk() }
        ImageEffectsCache.logoInk.put(image, v)
        ink = v
    }
    return ink
}


@Composable
fun rememberSpotColor(image: ImageBitmap?, tv: Boolean = false): Color? {
    if (image == null) return null
    val cache = if (tv) ImageEffectsCache.spotTv else ImageEffectsCache.spotNormal
    cache.get(image)?.let { return it }
    if (LocalIdleClock.current == null) {
        return remember(image, tv) { cache.put(image, image.spot(tv = tv)) }
    }
    var color by remember(image, tv) { mutableStateOf<Color?>(null) }
    LaunchedEffect(image, tv) {
        val c = withContext(Dispatchers.Default) { image.spot(tv = tv) }
        cache.put(image, c)
        color = c
    }
    return color
}
