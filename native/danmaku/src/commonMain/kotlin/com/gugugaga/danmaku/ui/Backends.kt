package com.gugugaga.danmaku.ui

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import com.gugugaga.danmaku.render.ActiveComment
import com.gugugaga.danmaku.render.BackendKind
import com.gugugaga.danmaku.render.DanmakuLook
import com.gugugaga.danmaku.render.Geometry
import com.gugugaga.danmaku.render.RenderBackend
import com.gugugaga.danmaku.render.VisualParams
import com.gugugaga.danmaku.render.glyphPadDevicePx
import com.gugugaga.danmaku.render.spriteFilterQuality
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min





internal abstract class ComposeBackend : RenderBackend {
    var tD = 0.0
        protected set


    var revision = 0
        protected set
    protected var actives: List<ActiveComment> = emptyList()
    protected var visualParams = VisualParams(shadow = true, opacity = 1.0)


    protected var currentLook: DanmakuLook = DefaultDanmakuLook
    protected var geo: Geometry? = null
    var dpr = 1.0
        protected set
    var framesDrawn = 0
        private set

    override fun resize(geo: Geometry, dpr: Double) {
        this.geo = geo
        this.dpr = dpr
        revision++
    }

    override fun setVisual(visual: VisualParams) {
        this.visualParams = visual
        revision++
    }






    override fun setLook(next: DanmakuLook) {
        if (next == currentLook) return
        currentLook = next
        onLookChanged()
        revision++
    }


    protected open fun onLookChanged() {}

    override fun setPlayback(running: Boolean, rate: Double, tD: Double) {}

    override fun frame(tD: Double, now: Double, running: Boolean, actives: List<ActiveComment>) {
        this.tD = tD
        this.actives = actives
    }

    override fun trim() {}







    fun inkBand(density: Float): ClosedFloatingPointRange<Float>? {
        var top = Float.POSITIVE_INFINITY
        var bottom = Float.NEGATIVE_INFINITY
        val shadowLayers = visualParams.shadowLayers
        val list = actives
        for (i in list.indices) {
            val c = list[i]
            if (c.queued) continue
            val pad = (glyphPadDevicePx(c.fontPx, density.toDouble(), currentLook, shadowLayers) + c.fontPx * density * 0.5).toFloat() + 2f
            top = min(top, (c.y * density).toFloat() - pad)
            bottom = max(bottom, ((c.y + c.h) * density).toFloat() + pad)
        }
        return if (top < bottom) top..bottom else null
    }


    fun draw(scope: DrawScope, density: Float) {
        framesDrawn++
        scope.paintFrame(density)
    }

    protected abstract fun DrawScope.paintFrame(density: Float)
}





internal class DirectBackend(measurer: TextMeasurer, private val density: Float, initialLook: DanmakuLook = DefaultDanmakuLook) : ComposeBackend() {
    override val kind: BackendKind = BackendKind.Direct
    private val painter = CommentPainter(measurer, density, initialLook)

    init { currentLook = initialLook }

    override fun onLookChanged() { painter.look = currentLook }

    override fun spawn(c: ActiveComment, tD: Double) {

        painter.layoutFor(c.text, c.fontPx)
        revision++
    }

    override fun release(c: ActiveComment) {
        revision++
    }

    override fun clear() {
        revision++
    }

    override fun destroy() = painter.clear()

    override fun DrawScope.paintFrame(density: Float) {
        val w = size.width
        val shadowLayers = visualParams.shadowLayers
        val list = actives
        for (i in list.indices) {
            val c = list[i]
            if (c.queued) continue
            val x = (c.xAt(tD) * density).toFloat()
            if (x > w || x + (c.w * density).toFloat() < -8f) continue
            with(painter) { paint(c, x, (c.y * density).toFloat(), shadowLayers) }
        }
    }
}

private class Sprite(val image: ImageBitmap, val padPx: Float, val key: String) {
    val srcSize = IntSize(image.width, image.height)
}






private const val SPRITE_PIXEL_BUDGET = 4_000_000L










internal class SpriteBackend(
    private val measurer: TextMeasurer,
    initialLook: DanmakuLook = DefaultDanmakuLook,
    private val capacity: Int = 512,
) : ComposeBackend() {
    override val kind: BackendKind = BackendKind.Sprite
    private var painter = CommentPainter(measurer, 1f, initialLook)
    private val sprites = LinkedHashMap<String, Sprite>()
    private var bakedShadowLayers = -1
    private var cachedPixels = 0L

    private val bakeDensity = Density(1f)
    private val bakeDrawScope = CanvasDrawScope()
    init { currentLook = initialLook }


    val spritePixels: Long get() = cachedPixels

    override fun resize(geo: Geometry, dpr: Double) {
        super.resize(geo, dpr)
        rebuildPainter()
    }

    override fun setVisual(visual: VisualParams) {
        val changed = visualParams.shadowLayers != bakedShadowLayers
        super.setVisual(visual)
        if (changed) rebuildPainter()
    }

    override fun onLookChanged() {
        painter.look = currentLook
        dropSprites()
    }

    private fun dropSprites() {
        sprites.clear()
        cachedPixels = 0
    }

    private fun rebuildPainter() {
        if (painter.scale != dpr.toFloat() || bakedShadowLayers != visualParams.shadowLayers) {
            painter = CommentPainter(measurer, dpr.toFloat(), currentLook)
            bakedShadowLayers = visualParams.shadowLayers
            dropSprites()
        }
    }

    override fun spawn(c: ActiveComment, tD: Double) {
        spriteFor(c)
        revision++
    }

    override fun release(c: ActiveComment) {
        revision++
    }

    override fun clear() {
        revision++
    }

    override fun destroy() {
        dropSprites()
        painter.clear()
    }





    private fun spriteFor(c: ActiveComment): Sprite {
        val layers = if (currentLook.effect.hasShadow) visualParams.shadowLayers else 0
        val key = "${c.fontPx.toInt()}|${c.item.color}|${currentLook.key}|$layers|${c.text}"
        sprites.remove(key)?.let { sprites[key] = it; return it }
        val scale = dpr.toFloat()
        val padPx = glyphPadDevicePx(c.fontPx, scale.toDouble(), currentLook, layers).toFloat()
        val layout = painter.layoutFor(c.text, c.fontPx)
        val pw = ceil(layout.size.width + padPx * 2).toInt().coerceAtLeast(1)
        val ph = ceil(c.h * scale + padPx * 2).toInt().coerceAtLeast(1)
        val pixels = pw.toLong() * ph

        while (sprites.isNotEmpty() && (sprites.size >= capacity || cachedPixels + pixels > SPRITE_PIXEL_BUDGET)) {
            val it = sprites.keys.iterator()
            var n = (sprites.size / 4).coerceAtLeast(1)
            while (it.hasNext() && n-- > 0) {
                val k = it.next()
                cachedPixels -= sprites[k]!!.image.width.toLong() * sprites[k]!!.image.height
                it.remove()
            }
        }
        val image = ImageBitmap(pw, ph)
        bakeDrawScope.draw(bakeDensity, LayoutDirection.Ltr, Canvas(image), Size(pw.toFloat(), ph.toFloat())) {
            with(painter) { paint(c, padPx, padPx, layers) }
        }
        val s = Sprite(image, padPx, key)
        sprites[key] = s
        cachedPixels += pixels
        return s
    }

    override fun DrawScope.paintFrame(density: Float) {
        val w = size.width
        val list = actives


        val k = (density / dpr).toFloat()
        val quality = spriteFilterQuality(k)
        val isScaleOne = kotlin.math.abs(k - 1f) < 0.001f
        for (i in list.indices) {
            val c = list[i]
            if (c.queued) continue
            val s = spriteFor(c)
            val sw = s.image.width * k
            val x = (c.xAt(tD) * density).toFloat() - s.padPx * k
            if (x > w || x + sw < 0f) continue
            val y = (c.y * density).toFloat() - s.padPx * k
            val rx = roundPx(x)
            val ry = roundPx(y)
            if (isScaleOne) {
                drawImage(s.image, topLeft = androidx.compose.ui.geometry.Offset(rx.toFloat(), ry.toFloat()))
            } else {
                drawImage(
                    s.image,
                    srcOffset = IntOffset.Zero,
                    srcSize = s.srcSize,
                    dstOffset = IntOffset(rx, ry),
                    dstSize = IntSize(roundPx(sw), roundPx(s.image.height * k)),
                    filterQuality = quality,
                )
            }
        }
    }

    private fun roundPx(v: Float): Int = kotlin.math.floor(v + 0.5f).toInt()
}