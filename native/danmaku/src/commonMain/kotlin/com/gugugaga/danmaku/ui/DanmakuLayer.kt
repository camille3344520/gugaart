package com.gugugaga.danmaku.ui

import androidx.compose.foundation.Canvas
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import com.gugugaga.danmaku.DanmakuItem
import com.gugugaga.danmaku.render.BackendKind
import com.gugugaga.danmaku.render.DanmakuController
import com.gugugaga.danmaku.render.PlayerClockSample
import com.gugugaga.danmaku.render.PreparedComments
import com.gugugaga.danmaku.render.RendererOptions
import com.gugugaga.danmaku.render.danmakuFontPx
import com.gugugaga.danmaku.render.outlineCapDp
import com.gugugaga.danmaku.render.RendererStats
import com.gugugaga.danmaku.settings.DanmakuSettings
import com.gugugaga.danmaku.render.layerWantsFrames
import kotlin.time.DurationUnit
import kotlin.time.TimeSource



private const val PAUSE_POLL_MS = 100L
private const val DRAW_RING = 512










class DanmakuLayerState(
    val options: RendererOptions = RendererOptions(),





    var clock: (frameMs: Double) -> PlayerClockSample = { f -> PlayerClockSample(0.0, 1.0, paused = true, buffering = false, sampledAt = f) },
) {
    private var settingsState by mutableStateOf(options.settings)






    var drawHoleRect by mutableStateOf<androidx.compose.ui.geometry.Rect?>(null)
        private set


    internal var layerHeight by androidx.compose.runtime.mutableDoubleStateOf(0.0)
        private set


    internal var layerDpr by androidx.compose.runtime.mutableDoubleStateOf(0.0)
        private set


    internal fun dprNow(): Double = if (layerDpr > 0) layerDpr else backendOf()?.dpr ?: 0.0


    fun fontPxNow(): Double? = if (layerHeight > 0) danmakuFontPx(layerHeight, settingsState.fontScale) else null


    fun outlineCapDpNow(): Double? {
        val px = fontPxNow() ?: return null
        val scale = dprNow()
        if (scale <= 0) return null
        return outlineCapDp(px, scale)
    }


    fun setDrawHole(rect: androidx.compose.ui.geometry.Rect?) {
        if (drawHoleRect != rect) drawHoleRect = rect
    }


    val settings: DanmakuSettings get() = settingsState
    private var items: List<DanmakuItem> = emptyList()


    private var prepared: PreparedComments? = null





    var onFirstComment: (() -> Unit)? = null
    private var firstCommentPending = false
    private var controller: DanmakuController? = null
    private var backendOf: () -> ComposeBackend? = { null }
    internal var frameTick by mutableIntStateOf(0)
    private var lastSignature = 0L


    fun load(list: List<DanmakuItem>) {
        items = list
        prepared = null
        firstCommentPending = onFirstComment != null
        controller?.load(list)
    }





    fun load(list: List<DanmakuItem>, prepared: PreparedComments) {
        items = list
        this.prepared = prepared
        firstCommentPending = onFirstComment != null
        controller?.load(prepared)
    }


    fun push(list: List<DanmakuItem>) {
        items = items + list
        prepared = null
        controller?.push(list)
    }

    fun setSettings(s: DanmakuSettings) {
        settingsState = s
        controller?.setSettings(s)
    }


    fun seeked(positionMs: Double) {
        controller?.seeked(positionMs)
    }


    fun setHidden(hidden: Boolean) {
        controller?.setHidden(hidden)
    }


    fun stats(): RendererStats? = controller?.stats()


    internal fun backendForTest(): ComposeBackend? = backendOf()


    internal class LiveBox(val id: String, val text: String, val x: Double, val y: Double, val w: Double, val h: Double, val color: Int)


    internal fun liveBoxes(): List<LiveBox> {
        val c = controller ?: return emptyList()
        val tD = backendOf()?.tD ?: 0.0
        return c.engine.active.filter { !it.queued }.map { a ->
            LiveBox(a.item.id, a.text, a.xAt(tD), a.y, a.w, a.h, a.item.color)
        }
    }

    internal fun setLayerMetrics(h: Double, dpr: Double) {
        if (layerHeight != h) layerHeight = h
        if (layerDpr != dpr) layerDpr = dpr
    }

    internal fun bind(c: DanmakuController?, backend: () -> ComposeBackend?) {
        controller = c
        backendOf = backend
        if (c != null) {
            c.setSettings(settings)
            val p = prepared
            if (p != null) c.load(p) else c.load(items)
        }
    }


    internal fun changedSinceLastFrame(): Boolean {
        val c = controller ?: return false
        val b = backendOf() ?: return false
        val sig = b.tD.toBits() * 31 + c.engine.active.size * 1_000_003L + c.engine.spawned + (b.kind.ordinal shl 3) + b.revision
        if (sig == lastSignature) return false
        lastSignature = sig
        return true
    }

    private val drawClock = TimeSource.Monotonic.markNow()
    private val drawRing = DoubleArray(DRAW_RING)
    private var drawCount = 0

    internal fun draw(scope: androidx.compose.ui.graphics.drawscope.DrawScope, density: Float) {
        val backend = backendOf() ?: return
        val t0 = drawClock.elapsedNow()




        val hole = drawHoleRect




        val alpha = settings.opacity.toFloat().coerceIn(0f, 1f)
        val band = if (alpha < 1f) backend.inkBand(density) else null
        lastFadeBand = null
        if (alpha <= 0f || (alpha < 1f && band == null)) {

            if (alpha <= 0f) scope.clipRect(0f, 0f, 0f, 0f) { backend.draw(this, density) } else backend.draw(scope, density)
            drawRing[drawCount++ % DRAW_RING] = (drawClock.elapsedNow() - t0).toDouble(DurationUnit.MILLISECONDS)
            return
        }
        val canvas = scope.drawContext.canvas
        if (band != null) {
            val rect = androidx.compose.ui.geometry.Rect(0f, band.start.coerceAtLeast(0f), scope.size.width, band.endInclusive.coerceAtMost(scope.size.height))
            lastFadeBand = rect
            canvas.saveLayer(rect, androidx.compose.ui.graphics.Paint().also { it.alpha = alpha })
        }
        if (hole == null || hole.width <= 0f || hole.height <= 0f) {
            backend.draw(scope, density)
        } else {
            val d = density
            val device = androidx.compose.ui.geometry.Rect(hole.left * d, hole.top * d, hole.right * d, hole.bottom * d)
            val path = androidx.compose.ui.graphics.Path().apply { addRect(device) }
            scope.clipPath(path, androidx.compose.ui.graphics.ClipOp.Difference) { backend.draw(this, density) }
        }
        if (band != null) canvas.restore()
        drawRing[drawCount++ % DRAW_RING] = (drawClock.elapsedNow() - t0).toDouble(DurationUnit.MILLISECONDS)
        if (firstCommentPending && controller?.engine?.active?.any { !it.queued } == true) {
            firstCommentPending = false
            onFirstComment?.invoke()
        }
    }


    internal var lastFadeBand: androidx.compose.ui.geometry.Rect? = null
        private set


    fun drawCostsMs(): DoubleArray = drawRing.copyOf(minOf(drawCount, DRAW_RING)).also { it.sort() }
}

private class LayerHolder(val controller: DanmakuController, val backend: () -> ComposeBackend?, val painter: CommentPainter) {
    var mounted = false
}


@Composable
fun DanmakuLayer(state: DanmakuLayerState, modifier: Modifier = Modifier) {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current.density
    val frameMs = remember { DoubleArray(1) }
    val origin = remember { TimeSource.Monotonic.markNow() }

    val lastSample = remember { arrayOfNulls<PlayerClockSample>(1) }

    val look = rememberDanmakuLook(state.settings)

    val lookNow = remember { mutableStateOf(look) }
    val holder = remember(state, measurer, density) {
        val painter = CommentPainter(measurer, 1f, lookNow.value)
        var current: ComposeBackend? = null
        val c = DanmakuController(
            state.options,
            now = { origin.elapsedNow().toDouble(DurationUnit.MILLISECONDS) },
            devicePixelRatio = { density.toDouble() },
            measure = { text, px -> painter.logicalWidth(text, px) },
            backendFactory = { kind ->
                (if (kind == BackendKind.Sprite) SpriteBackend(measurer, lookNow.value) else DirectBackend(measurer, density, lookNow.value)).also { current = it }
            },
        )
        c.setClockSource { state.clock(frameMs[0]).also { lastSample[0] = it } }
        LayerHolder(c, { current }, painter)
    }


    LaunchedEffect(look) {
        lookNow.value = look
        holder.painter.look = look
        holder.controller.setLook(look)
    }
    DisposableEffect(holder) {
        state.bind(holder.controller, holder.backend)
        onDispose {
            state.bind(null) { null }
            holder.controller.destroy()
        }
    }
    LaunchedEffect(holder) {


        var skewMs = 0.0
        while (true) {
            val s = lastSample[0]
            if (s != null && !layerWantsFrames(s)) {




                kotlinx.coroutines.delay(PAUSE_POLL_MS)
                val ms = origin.elapsedNow().toDouble(DurationUnit.MILLISECONDS) + skewMs
                frameMs[0] = ms
                holder.controller.tick(ms)
                if (state.changedSinceLastFrame()) state.frameTick++
            } else {
                androidx.compose.runtime.withFrameNanos { ns ->
                    val ms = ns / 1_000_000.0
                    frameMs[0] = ms
                    skewMs = ms - origin.elapsedNow().toDouble(DurationUnit.MILLISECONDS)
                    holder.controller.tick(ms)
                    if (state.changedSinceLastFrame()) state.frameTick++
                }
            }
        }
    }
    Canvas(
        modifier
            .fillMaxSize()
            .onSizeChanged { s ->
                val w = s.width / density.toDouble()
                val h = s.height / density.toDouble()
                if (w < 1 || h < 1) return@onSizeChanged
                state.setLayerMetrics(h, density.toDouble())
                if (!holder.mounted) {
                    holder.mounted = true
                    holder.controller.mount(w, h)
                } else holder.controller.resize(w, h)
            }

            .graphicsLayer {
                compositingStrategy = CompositingStrategy.Auto
            },
    ) {
        state.frameTick
        state.draw(this, density)
    }
}
