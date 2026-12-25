package com.gugaart.ui.player

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.gugaart.ui.screens.settings.rememberGugaStore
import com.gugugaga.app.player.PlayerEngine
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.time.TimeSource








class PersonMaskData(val width: Int, val height: Int, val alpha: ByteArray) {
    operator fun get(x: Int, y: Int): Int = alpha[y * width + x].toInt() and 0xFF
}


fun interface PersonSegmenter {
    suspend fun segment(frame: ImageBitmap): PersonMaskData?
}


expect fun personMaskImage(d: PersonMaskData): ImageBitmap

object PersonMasking {

    var segmenter: PersonSegmenter? = null

    const val SAMPLE_WIDTH = 256
    const val MASK_WIDTH = 64
    const val MIN_INTERVAL_MS = 250L
    const val MAX_INTERVAL_MS = 500L

    const val FLOOR = 90




    fun process(d: PersonMaskData, prev: PersonMaskData?, grow: Int = 1): PersonMaskData {
        val w = minOf(MASK_WIDTH, d.width).coerceAtLeast(1)
        val h = ((d.height.toLong() * w + d.width / 2) / d.width).toInt().coerceAtLeast(1)
        val small = IntArray(w * h)
        for (y in 0 until h) {
            val y0 = y * d.height / h
            val y1 = maxOf(y0 + 1, (y + 1) * d.height / h)
            for (x in 0 until w) {
                val x0 = x * d.width / w
                val x1 = maxOf(x0 + 1, (x + 1) * d.width / w)
                var m = 0
                for (sy in y0 until y1) for (sx in x0 until x1) m = maxOf(m, d[sx, sy])
                small[y * w + x] = if (m < FLOOR) 0 else m
            }
        }
        val grown = if (grow <= 0) small else IntArray(w * h).also { out ->
            for (y in 0 until h) for (x in 0 until w) {
                var m = 0
                for (dy in -grow..grow) {
                    val yy = y + dy
                    if (yy !in 0 until h) continue
                    for (dx in -grow..grow) {
                        val xx = x + dx
                        if (xx in 0 until w) m = maxOf(m, small[yy * w + xx])
                    }
                }
                out[y * w + x] = m
            }
        }
        val keep = prev?.takeIf { it.width == w && it.height == h }
        val bytes = ByteArray(w * h) { i ->
            val p = keep?.let { (it.alpha[i].toInt() and 0xFF) / 2 } ?: 0
            maxOf(grown[i], p).toByte()
        }
        return PersonMaskData(w, h, bytes)
    }


    fun target(frameAspect: Float, box: Size): Rect {
        if (box.width <= 0f || box.height <= 0f || frameAspect <= 0f) return Rect(0f, 0f, box.width, box.height)
        val boxAspect = box.width / box.height
        if (abs(frameAspect - boxAspect) / boxAspect < 0.03f) return Rect(0f, 0f, box.width, box.height)
        return if (frameAspect > boxAspect) {
            val h = box.width / frameAspect
            Rect(0f, (box.height - h) / 2f, box.width, (box.height + h) / 2f)
        } else {
            val w = box.height * frameAspect
            Rect((box.width - w) / 2f, 0f, (box.width + w) / 2f, box.height)
        }
    }
}





@Composable
fun danmakuDrawing(danmaku: com.gugugaga.app.player.PlayerDanmaku, enabled: Boolean): Boolean {
    if (!enabled) return false
    if (LocalDanmakuSlotOverride.current != null) return true
    return danmaku.items.isNotEmpty()
}

private class MaskFrame(val image: ImageBitmap, val aspect: Float, val data: PersonMaskData)


@Composable
fun PersonMaskBox(
    engine: PlayerEngine?,
    paused: Boolean,
    drawing: Boolean,
    modifier: Modifier,

    pixels: Int = 0,

    onTooSlow: (() -> Unit)? = null,

    picture: (Size) -> Rect = { Rect(0f, 0f, it.width, it.height) },
    content: @Composable BoxScope.() -> Unit,
) {
    val prefs by rememberGugaStore().prefs.collectAsState()
    val seg = PersonMasking.segmenter
    val on = drawing && prefs.danmakuAvoidPeople && seg != null && engine != null && (onTooSlow == null || framePace.allows(pixels))
    val many by rememberUpdatedState(pixels)
    val tooSlow by rememberUpdatedState(onTooSlow)
    val mask = remember { mutableStateOf<MaskFrame?>(null) }
    LaunchedEffect(engine, on, paused) {
        if (!on || seg == null || engine == null) {
            mask.value = null
            return@LaunchedEffect
        }
        val src = engine.frameSource ?: run {
            mask.value = null
            return@LaunchedEffect
        }
        val interval = src.sampleIntervalMs.coerceIn(PersonMasking.MIN_INTERVAL_MS, PersonMasking.MAX_INTERVAL_MS)
        var prev = mask.value?.data
        while (true) {
            val t0 = TimeSource.Monotonic.markNow()
            val frame = runCatching { src.sample(PersonMasking.SAMPLE_WIDTH) }.getOrNull()
            val stop = tooSlow
            if (stop != null && !framePace.keepsUp(t0.elapsedNow().inWholeMilliseconds, many)) {
                mask.value = null
                stop()
                return@LaunchedEffect
            }
            val data = frame?.let { f -> runCatching { seg.segment(f) }.getOrNull() }
            if (frame != null && data != null) {
                val p = PersonMasking.process(data, prev)
                prev = p
                mask.value = MaskFrame(personMaskImage(p), frame.width.toFloat() / frame.height.coerceAtLeast(1), p)
                if (paused) break
            }
            delay((interval - t0.elapsedNow().inWholeMilliseconds).coerceAtLeast(60L))
        }
    }
    val m = mask.value
    val mod = if (on && m != null) {
        modifier
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                drawMask(m, picture(size))
            }
    } else modifier
    Box(mod, content = content)
}

private fun DrawScope.drawMask(m: MaskFrame, area: Rect) {
    val r = PersonMasking.target(m.aspect, area.size).translate(area.left, area.top)
    drawImage(
        m.image,
        srcOffset = IntOffset.Zero,
        srcSize = IntSize(m.image.width, m.image.height),
        dstOffset = IntOffset(r.left.roundToInt(), r.top.roundToInt()),
        dstSize = IntSize(r.width.roundToInt(), r.height.roundToInt()),
        blendMode = BlendMode.DstOut,
        filterQuality = FilterQuality.Low,
    )
}
