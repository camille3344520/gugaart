package com.gugugaga.danmaku.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.gugugaga.danmaku.DanmakuItem
import com.gugugaga.danmaku.heat.HeatCache
import com.gugugaga.danmaku.heat.HeatCurve
import com.gugugaga.danmaku.heat.HeatFilter
import com.gugugaga.danmaku.heat.HeatView
import com.gugugaga.danmaku.heat.heatFilterKey
import com.gugugaga.danmaku.heat.heatViewOf
import com.gugugaga.danmaku.settings.HeatSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.ceil






fun heatScale(size: HeatSize): Float = when (size) {
    HeatSize.Small -> 0.75f
    HeatSize.Medium -> 1f
    HeatSize.Large -> 1.35f
}


fun heatHeight(base: Dp, size: HeatSize): Dp = base * heatScale(size)


private val AREA_REST = Color(1f, 1f, 1f, 0.30f)
private val AREA_PLAYED = Color(1f, 1f, 1f, 0.52f)
private val EDGE = Color(1f, 1f, 1f, 0.75f)
private val PEAK_RING = Color(0f, 0f, 0f, 0.45f)

private fun HeatCurve.toPath(sx: Float, sy: Float, oy: Float, close: Boolean): Path {
    val p = Path()
    if (segments.isEmpty()) return p
    p.moveTo((segments[0].x0 * sx).toFloat(), (segments[0].y0 * sy).toFloat() + oy)
    for (s in segments) {
        p.cubicTo(
            (s.c1x * sx).toFloat(), (s.c1y * sy).toFloat() + oy,
            (s.c2x * sx).toFloat(), (s.c2y * sy).toFloat() + oy,
            (s.x1 * sx).toFloat(), (s.y1 * sy).toFloat() + oy,
        )
    }
    if (close) {
        p.lineTo((w * sx).toFloat(), (h * sy).toFloat() + oy)
        p.lineTo(0f, (h * sy).toFloat() + oy)
        p.close()
    }
    return p
}















@Composable
fun HeatStrip(
    heat: HeatView?,
    progress: Float,
    expanded: Boolean,
    restHeight: Dp,
    openHeight: Dp,
    modifier: Modifier = Modifier,
    showPeaks: Boolean = true,
) = HeatStrip(heat, progress, expanded, restHeight, openHeight, modifier, showPeaks, remember { HeatSprites() })


@Composable
internal fun HeatStrip(
    heat: HeatView?,
    progress: Float,
    expanded: Boolean,
    restHeight: Dp,
    openHeight: Dp,
    modifier: Modifier,
    showPeaks: Boolean,
    sprites: HeatSprites,
) {
    val open = if (openHeight > restHeight) openHeight else restHeight
    val target = if (expanded) open else restHeight
    val h by animateDpAsState(target, tween(200), label = "heat")


    Canvas(modifier.fillMaxWidth().height(h)) {
        val v = heat ?: return@Canvas
        val w = this.size.width
        val curveH = this.size.height
        val played = (progress.coerceIn(0f, 1f) * w)
        if (h != target) {

            drawHeatCurve(v, w, curveH, played)
        } else {

            val s = sprites.of(this, v) ?: return@Canvas
            val at = Offset(-s.pad.toFloat(), -s.pad.toFloat())
            drawImage(s.rest, at)
            if (played > 0f) clipRect(left = 0f, top = 0f, right = played, bottom = curveH) { drawImage(s.played, at) }
        }
        if (showPeaks) drawPeaks(v, w, curveH, curveH / v.curve.h.toFloat(), 0f)
    }
}





internal fun DrawScope.drawHeatCurve(v: HeatView, w: Float, curveH: Float, played: Float) {
    val sx = w / v.curve.w.toFloat()
    val sy = curveH / v.curve.h.toFloat()
    val area = v.curve.toPath(sx, sy, 0f, close = true)
    val line = v.curve.toPath(sx, sy, 0f, close = false)
    val edge = Stroke(width = 1.5.dp.toPx(), join = StrokeJoin.Round)
    drawPath(area, AREA_REST)
    drawPath(line, EDGE, style = edge)
    if (played > 0f) {
        clipRect(left = 0f, top = 0f, right = played, bottom = curveH) {
            drawPath(area, AREA_PLAYED)
            drawPath(line, EDGE, style = edge)
        }
    }
}












internal class HeatSprites {
    private var heat: HeatView? = null
    private var w = 0
    private var h = 0
    private var dens = 0f
    var pad = 0
        private set
    lateinit var rest: ImageBitmap
        private set
    lateinit var played: ImageBitmap
        private set


    var renders = 0
        private set

    fun of(scope: DrawScope, v: HeatView): HeatSprites? {
        val iw = scope.size.width.toInt()
        val ih = scope.size.height.toInt()
        if (iw <= 0 || ih <= 0) return null
        if (v === heat && iw == w && ih == h && scope.density == dens) return this
        with(scope) {
            val edgePx = 1.5.dp.toPx()

            val p = ceil(edgePx).toInt() + 2
            val sx = size.width / v.curve.w.toFloat()
            val sy = size.height / v.curve.h.toFloat()
            val area = v.curve.toPath(sx, sy, 0f, close = true)
            val line = v.curve.toPath(sx, sy, 0f, close = false)
            val edge = Stroke(width = edgePx, join = StrokeJoin.Round)
            rest = picture(iw, ih, p) { drawPath(area, AREA_REST); drawPath(line, EDGE, style = edge) }
            played = picture(iw, ih, p) { drawPath(area, AREA_PLAYED); drawPath(line, EDGE, style = edge) }
            pad = p
        }
        heat = v
        w = iw
        h = ih
        dens = scope.density
        renders++
        return this
    }

    private fun DrawScope.picture(iw: Int, ih: Int, p: Int, block: DrawScope.() -> Unit): ImageBitmap {
        val img = ImageBitmap(iw + 2 * p, ih + 2 * p)
        val canvas = androidx.compose.ui.graphics.Canvas(img)
        CanvasDrawScope().draw(Density(density, fontScale), layoutDirection, canvas, Size(img.width.toFloat(), img.height.toFloat())) {
            translate(p.toFloat(), p.toFloat()) { block() }
        }
        return img
    }
}


private fun DrawScope.drawPeaks(v: HeatView, w: Float, curveH: Float, sy: Float, oy: Float) {
    val dur = v.model.durationMs.coerceAtLeast(1.0)
    val r = 2.dp.toPx()
    for (p in v.peaks.sortedByDescending { it.value }.take(3)) {
        val y = oy + ((v.curve.h - 0.5 - p.value.coerceIn(0.0, 1.0) * (v.curve.h - 3.0 - 0.5)) * sy).toFloat()
        val c = Offset((p.timeMs / dur * w).toFloat(), y.coerceIn(oy, oy + curveH))
        drawCircle(PEAK_RING, radius = r + 1.dp.toPx(), center = c)
        drawCircle(Color.White, radius = r, center = c)
    }
}









@Composable
fun rememberDanmakuHeat(
    items: List<DanmakuItem>,
    active: Boolean,
    filter: HeatFilter,
    offsetMs: Double,
    durationMs: Double,
    buckets: Int,
    debounceMs: Long = 150,
): HeatView? {
    val cache = remember { HeatCache() }
    val durationSec = if (durationMs.isFinite() && durationMs > 0) kotlin.math.floor(durationMs / 1000 + 0.5) else 0.0
    val fKey = heatFilterKey(filter)
    return produceState<HeatView?>(null, items, active, fKey, offsetMs, durationSec, buckets) {
        if (!active || items.isEmpty() || durationSec <= 0) {
            value = null
            return@produceState
        }
        val hit = cache.peek(items, filter, offsetMs, durationSec, buckets)
        if (hit != null) {
            value = heatViewOf(hit)
            return@produceState
        }
        delay(debounceMs)
        value = withContext(Dispatchers.Default) { heatViewOf(cache.model(items, filter, offsetMs, durationSec, buckets)) }
    }.value
}