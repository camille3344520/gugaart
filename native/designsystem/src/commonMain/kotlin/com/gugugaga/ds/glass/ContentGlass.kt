package com.gugugaga.ds.glass

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.GlobalPositionAwareModifierNode
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.TraversableNode
import androidx.compose.ui.node.requireDensity
import androidx.compose.ui.node.requireGraphicsContext
import androidx.compose.ui.node.requireLayoutDirection
import androidx.compose.ui.node.traverseAncestors
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.yield
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.roundToInt





















@Stable
class ContentBackdrop internal constructor(internal val layer: LayerBackdrop, internal val live: Boolean, val sources: GlassSources)

val LocalContentBackdrop = compositionLocalOf<ContentBackdrop?> { null }


val LocalGlassSources = compositionLocalOf<GlassSources?> { null }


@Composable
fun rememberContentBackdrop(): ContentBackdrop? {
    val host = LocalGlassHost.current
    val layer = rememberLayerBackdrop()
    val live = host != null && host.enabled && host.backend == GlassBackend.Live
    val gl = host != null && host.enabled && host.backend == GlassBackend.ControlledGl
    val sources = remember(host) { GlassSources(host) }
    val b = remember(layer, live, sources) { ContentBackdrop(layer, live, sources) }
    return if (live || gl) b else null
}


@Composable
fun ContentBackdropBox(backdrop: ContentBackdrop?, modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    if (backdrop == null || !backdrop.live) {
        Box(modifier, content = content)
        return
    }
    val host = LocalGlassHost.current
    Box(modifier.layerBackdrop(backdrop.layer)) {


        if (host != null) {
            Canvas(Modifier.matchParentSize()) {
                host.backdropTick
                val img = host.image ?: return@Canvas
                if (host.backdropVisible) drawImage(img, dstOffset = IntOffset.Zero, dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()))
            }
        }
        content()
    }
}






@Composable
fun GlassUnderlay(backdrop: ContentBackdrop?, modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    if (backdrop == null) {
        Box(modifier, content = content)
        return
    }
    val host = LocalGlassHost.current


    Box(modifier.graphicsLayer().then(UnderlayElement(backdrop.sources, host)), content = content)
}





@Composable
fun PageGlassArea(backdrop: ContentBackdrop?, content: @Composable () -> Unit) {
    if (backdrop == null) {
        content()
        return
    }
    val host = LocalGlassHost.current
    if (host != null && host.backend == GlassBackend.ControlledGl && host.enabled) ContentGlFeed(host, backdrop.sources)
    CompositionLocalProvider(LocalGlassSources provides backdrop.sources) { content() }
}






fun Modifier.glassSource(): Modifier = composed {
    val sources = LocalGlassSources.current



    if (sources == null) this else this.then(SourceElement(sources))
}


fun Modifier.glassFlatSource(shape: Shape, color: Color): Modifier = composed {
    val sources = LocalGlassSources.current
    if (sources == null) this else this.then(FlatSourceElement(sources, shape, color))
}




@Stable
class GlassSources internal constructor(internal val host: GlassHost?) {
    internal val under = SourceEntry(SourceKind.Under)
    internal val entries = ArrayList<SourceEntry>()


    internal var version by mutableIntStateOf(0)


    internal val changes = Channel<Unit>(Channel.CONFLATED)


    val count: Int get() = entries.size

    internal fun add(e: SourceEntry) {
        entries.add(e)
        bump()
    }

    internal fun remove(e: SourceEntry) {
        entries.remove(e)
        bump()
    }

    internal fun bump() {
        version++
        moves++
        changes.trySend(Unit)
    }


    internal fun contentChanged() {
        redraws++
        changes.trySend(Unit)
    }


    internal var moves = 0
    internal var redraws = 0
}

internal enum class SourceKind { Under, Content, Flat }

internal class SourceEntry(val kind: SourceKind) {
    var coords: LayoutCoordinates? = null
    var layer: GraphicsLayer? = null
    var shape: Shape? = null
    var color: Color = Color.Transparent


    var glassInside = 0

    fun draw(scope: DrawScope) {
        val c = coords ?: return
        if (!c.isAttached) return
        when (kind) {
            SourceKind.Flat -> {
                val s = shape ?: return
                val sz = Size(c.size.width.toFloat(), c.size.height.toFloat())
                scope.drawOutline(s.createOutline(sz, scope.layoutDirection, scope), color)
            }
            else -> layer?.let { scope.drawLayer(it) }
        }
    }
}


internal class GlassSelf {
    val inside = ArrayList<SourceEntry>()
}

private object GlassSourceKey



private class SourceElement(val sources: GlassSources) : ModifierNodeElement<SourceNode>() {
    override fun create() = SourceNode(sources)
    override fun update(node: SourceNode) {
        if (node.sources !== sources) {
            node.detachEntry()
            node.sources = sources
            node.attachEntry()
        }
    }
    override fun equals(other: Any?) = other is SourceElement && other.sources === sources
    override fun hashCode() = sources.hashCode()
}


private class SourceNode(var sources: GlassSources) : Modifier.Node(), DrawModifierNode, GlobalPositionAwareModifierNode, TraversableNode {
    override val traverseKey: Any get() = GlassSourceKey
    val entry = SourceEntry(SourceKind.Content)
    private var attached = false

    override fun onAttach() {
        entry.layer = requireGraphicsContext().createGraphicsLayer()
        attachEntry()
    }

    override fun onDetach() {
        detachEntry()
        entry.layer?.let { requireGraphicsContext().releaseGraphicsLayer(it) }
        entry.layer = null
        entry.coords = null
    }

    fun attachEntry() {
        if (attached) return
        attached = true
        sources.add(entry)
    }

    fun detachEntry() {
        if (!attached) return
        attached = false
        sources.remove(entry)
    }

    override fun ContentDrawScope.draw() {
        drawContent()
        val l = entry.layer ?: return
        val sz = IntSize(size.width.roundToInt(), size.height.roundToInt())
        if (sz.width <= 0 || sz.height <= 0) return


        val d = requireDensity()
        l.record(sz) {
            val prev = drawContext.density
            drawContext.density = d
            try { this@draw.drawContent() } finally { drawContext.density = prev }
        }
        sources.contentChanged()
    }

    override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
        if (!coordinates.isAttached) return
        entry.coords = coordinates
        sources.bump()
    }
}

private class FlatSourceElement(val sources: GlassSources, val shape: Shape, val color: Color) : ModifierNodeElement<FlatSourceNode>() {
    override fun create() = FlatSourceNode(sources, shape, color)
    override fun update(node: FlatSourceNode) {
        node.entry.shape = shape
        node.entry.color = color
        if (node.sources !== sources) {
            node.sources.remove(node.entry)
            node.sources = sources
            if (node.isAttached) node.sources.add(node.entry)
        } else {
            sources.bump()
        }
    }
    override fun equals(other: Any?) = other is FlatSourceElement && other.sources === sources && other.shape == shape && other.color == color
    override fun hashCode() = (sources.hashCode() * 31 + shape.hashCode()) * 31 + color.hashCode()
}

private class FlatSourceNode(var sources: GlassSources, shape: Shape, color: Color) : Modifier.Node(), GlobalPositionAwareModifierNode {
    val entry = SourceEntry(SourceKind.Flat).also { it.shape = shape; it.color = color }

    override fun onAttach() = sources.add(entry)
    override fun onDetach() {
        sources.remove(entry)
        entry.coords = null
    }

    override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
        if (!coordinates.isAttached) return
        entry.coords = coordinates
        sources.bump()
    }
}

private class UnderlayElement(val sources: GlassSources, val host: GlassHost?) : ModifierNodeElement<UnderlayNode>() {
    override fun create() = UnderlayNode(sources, host)
    override fun update(node: UnderlayNode) {
        node.sources = sources
        node.host = host
        node.invalidateDraw()
    }
    override fun equals(other: Any?) = other is UnderlayElement && other.sources === sources && other.host === host
    override fun hashCode() = sources.hashCode() * 31 + (host?.hashCode() ?: 0)
}


private class UnderlayNode(var sources: GlassSources, var host: GlassHost?) : Modifier.Node(), DrawModifierNode, GlobalPositionAwareModifierNode {
    override fun onAttach() {
        sources.under.layer = requireGraphicsContext().createGraphicsLayer()
    }

    override fun onDetach() {
        sources.under.layer?.let { requireGraphicsContext().releaseGraphicsLayer(it) }
        sources.under.layer = null
        sources.under.coords = null
    }

    override fun ContentDrawScope.draw() {
        drawContent()
        val l = sources.under.layer ?: return
        val sz = IntSize(size.width.roundToInt(), size.height.roundToInt())
        if (sz.width <= 0 || sz.height <= 0) return
        val h = host
        h?.backdropTick
        val d = requireDensity()
        l.record(sz) {
            val prev = drawContext.density
            drawContext.density = d
            try {
                drawRect(GlassSceneFallbackColor)
                val img = h?.image
                if (img != null && img.width > 1 && img.height > 1 && h.backdropVisible) drawImage(img, dstOffset = IntOffset.Zero, dstSize = sz)
                this@draw.drawContent()
            } finally {
                drawContext.density = prev
            }
        }
        sources.contentChanged()
    }

    override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
        if (!coordinates.isAttached) return
        sources.under.coords = coordinates
        sources.bump()
    }
}


internal class GlassSelfElement(val self: GlassSelf) : ModifierNodeElement<GlassSelfNode>() {
    override fun create() = GlassSelfNode(self)
    override fun update(node: GlassSelfNode) {
        if (node.self !== self) {
            node.release()
            node.self = self
            node.collect()
        }
    }
    override fun equals(other: Any?) = other is GlassSelfElement && other.self === self
    override fun hashCode() = self.hashCode()
}

internal class GlassSelfNode(var self: GlassSelf) : Modifier.Node() {
    override fun onAttach() = collect()
    override fun onDetach() = release()

    fun collect() {
        if (self.inside.isNotEmpty()) return
        traverseAncestors(GlassSourceKey) { n ->
            val e = (n as SourceNode).entry
            self.inside.add(e)
            e.glassInside++
            n.sources.bump()
            true
        }
    }

    fun release() {
        for (e in self.inside) e.glassInside = max(0, e.glassInside - 1)
        self.inside.clear()
    }
}









internal class PageGlassBackdrop(private val sources: GlassSources, private val self: GlassSelf) : Backdrop {
    override val isCoordinatesDependent: Boolean = true
    private val inverse = InverseScaleScope()

    override fun DrawScope.drawBackdrop(density: Density, coordinates: LayoutCoordinates?, layerBlock: (GraphicsLayerScope.() -> Unit)?) {
        val me = coordinates ?: return
        if (!me.isAttached) return
        sources.version
        var sx = 1f
        var sy = 1f
        if (layerBlock != null) {
            inverse.reset(size, density)
            layerBlock(inverse)
            if (inverse.scaleX != 0f) sx = 1f / inverse.scaleX
            if (inverse.scaleY != 0f) sy = 1f / inverse.scaleY
        }
        scale(sx, sy, pivot = Offset.Zero) {
            drawPageSources(sources, me, self, Rect(Offset.Zero, Size(me.size.width.toFloat(), me.size.height.toFloat())).inflate(SOURCE_CULL_PX))
        }
    }
}


private const val SOURCE_CULL_PX = 96f






internal fun DrawScope.drawPageSources(sources: GlassSources, me: LayoutCoordinates, self: GlassSelf?, cull: Rect?): Int {
    val u = sources.under
    val uc = u.coords
    if (uc != null && uc.isAttached) {
        val o = me.localPositionOf(uc, Offset.Zero)
        translate(o.x, o.y) { u.draw(this) }
    } else {
        drawRect(GlassSceneFallbackColor)
    }
    var n = 0
    for (e in sources.entries) {
        if (e.kind == SourceKind.Content && (e.glassInside > 0 || (self != null && e in self.inside))) continue
        val c = e.coords ?: continue
        if (!c.isAttached) continue
        val vis = me.localBoundingBoxOf(c, clipBounds = true)
        if (vis.width <= 0f || vis.height <= 0f) continue
        if (cull != null && !vis.overlaps(cull)) continue
        val o = me.localPositionOf(c, Offset.Zero)
        clipRect(vis.left, vis.top, vis.right, vis.bottom) {
            translate(o.x, o.y) { e.draw(this) }
        }
        n++
    }
    return n
}


internal fun countPageSources(sources: GlassSources, me: LayoutCoordinates, self: GlassSelf?): Int {
    val cull = Rect(Offset.Zero, Size(me.size.width.toFloat(), me.size.height.toFloat()))
    var n = 0
    for (e in sources.entries) {
        if (e.kind == SourceKind.Content && (e.glassInside > 0 || (self != null && e in self.inside))) continue
        val c = e.coords ?: continue
        if (!c.isAttached) continue
        val vis = me.localBoundingBoxOf(c, clipBounds = true)
        if (vis.width > 0f && vis.height > 0f && vis.overlaps(cull)) n++
    }
    return n
}


private class InverseScaleScope : GraphicsLayerScope {
    override var size: Size = Size.Unspecified
    override var density: Float = 1f
    override var fontScale: Float = 1f
    override var scaleX: Float = 1f
    override var scaleY: Float = 1f
    override var alpha: Float = 1f
    override var translationX: Float = 0f
    override var translationY: Float = 0f
    override var shadowElevation: Float = 0f
    override var rotationX: Float = 0f
    override var rotationY: Float = 0f
    override var rotationZ: Float = 0f
    override var cameraDistance: Float = androidx.compose.ui.graphics.DefaultCameraDistance
    override var transformOrigin: androidx.compose.ui.graphics.TransformOrigin = androidx.compose.ui.graphics.TransformOrigin.Center
    override var shape: Shape = androidx.compose.ui.graphics.RectangleShape
    override var clip: Boolean = false
    override var renderEffect: androidx.compose.ui.graphics.RenderEffect? = null
    override var ambientShadowColor: Color = androidx.compose.ui.graphics.DefaultShadowColor
    override var spotShadowColor: Color = androidx.compose.ui.graphics.DefaultShadowColor
    override var compositingStrategy: androidx.compose.ui.graphics.CompositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Auto
    override var blendMode: androidx.compose.ui.graphics.BlendMode = androidx.compose.ui.graphics.BlendMode.SrcOver
    override var colorFilter: androidx.compose.ui.graphics.ColorFilter? = null

    fun reset(sz: Size, d: Density) {
        size = sz
        density = d.density
        fontScale = d.fontScale
        scaleX = 1f
        scaleY = 1f
    }
}




internal const val GL_FEED_DOWNSCALE = 4


internal const val GL_FEED_SETTLE_MS = 120L


internal const val GL_FEED_LAST_LOOK_MS = 600L











@Composable
internal fun ContentGlFeed(host: GlassHost, sources: GlassSources) {
    val density = LocalDensity.current
    val sink = host.glSink
    val strength = LocalGlassStrength.current
    val graphics = androidx.compose.ui.platform.LocalGraphicsContext.current
    androidx.compose.runtime.DisposableEffect(host, sources) {

        host.feedWake = { sources.changes.trySend(Unit) }
        onDispose {
            host.contentFeed = false
            host.feedWake = null
        }
    }
    LaunchedEffect(host, sink, sources, strength) {
        if (sink == null) return@LaunchedEffect
        val ld = LayoutDirection.Ltr
        val stats = FeedStats()

        val taker = PagePictureTaker(graphics)
        suspend fun takeOnce(full: Boolean) {
            val scene = host.sceneCoords ?: return
            val ss = host.sceneSize
            if (!scene.isAttached || ss.width <= 0 || ss.height <= 0) return


            if (!full && !host.glHasFixedShape()) return
            val w = max(1, ss.width / GL_FEED_DOWNSCALE)
            val h = max(1, ss.height / GL_FEED_DOWNSCALE)
            val t0 = currentTimeMs()
            val needFrost = host.glNeedsFrost()
            val img = taker.take(w, h, density, ld) {
                scale(w / ss.width.toFloat(), h / ss.height.toFloat(), pivot = Offset.Zero) {
                    drawPageSources(sources, scene, null, null)
                }
            } ?: return
            val frost = if (!needFrost) emptyMap() else withContext(Dispatchers.Default) {
                val k = img.width / ss.width.toFloat()
                frostKeysFor(strength).associateWith { key -> blurredCopy(img, key.sigmaDp * density.density * k, 1, key.weight) }
            }


            val k = img.width / ss.width.toFloat()
            val ids = host.glRefresh(full) { r -> pictureHash(img, r, k) }
            host.contentFeed = true
            host.contentFeedPictures++
            val took = currentTimeMs() - t0
            host.contentFeedLastMs = took
            stats.add(took, full, ids.size, sources)
            if (full) sink.setBackdrop(img, frost, host.imageRect, density.density)
            else sink.setBackdropFor(img, frost, host.imageRect, density.density, ids)
        }
        suspend fun take(full: Boolean) {

            currentCoroutineContext().ensureActive()
            try {
                takeOnce(full)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {

                println("[glass-feed] picture skipped: $e")
            }
        }
        try {
            delay(16)
            take(full = true)
            stats.reset()
            var settled = true
            var lastLook = false
            while (true) {
                val changed = when {
                    settled && lastLook -> withTimeoutOrNull(GL_FEED_LAST_LOOK_MS) { sources.changes.receive() } != null
                    settled -> { sources.changes.receive(); true }
                    else -> withTimeoutOrNull(GL_FEED_SETTLE_MS) { sources.changes.receive() } != null
                }
                if (changed) {

                    yield()
                    take(full = false)
                    settled = false
                    lastLook = false
                } else if (!settled) {
                    take(full = true)
                    settled = true
                    lastLook = true
                } else {


                    take(full = true)
                    lastLook = false
                }
            }
        } finally {
            taker.release()
        }
    }
}





internal fun pictureHash(img: ImageBitmap, r: Rect, k: Float): Long {
    val m = 2
    val x0 = ((r.left * k).toInt() - m).coerceIn(0, img.width - 1)
    val y0 = ((r.top * k).toInt() - m).coerceIn(0, img.height - 1)
    val x1 = ((r.right * k).toInt() + m).coerceIn(x0 + 1, img.width)
    val y1 = ((r.bottom * k).toInt() + m).coerceIn(y0 + 1, img.height)
    val w = x1 - x0
    val h = y1 - y0
    val px = IntArray(w * h)
    img.readPixels(px, x0, y0, w, h)

    var hash = -3750763034362895579L
    hash = (hash xor w.toLong()) * 1099511628211L
    hash = (hash xor h.toLong()) * 1099511628211L
    for (p in px) hash = (hash xor (p.toLong() and 0xFFFFFFFFL)) * 1099511628211L
    return hash
}


internal expect class PagePictureTaker(graphics: androidx.compose.ui.graphics.GraphicsContext) {
    suspend fun take(width: Int, height: Int, density: Density, direction: LayoutDirection, draw: DrawScope.() -> Unit): ImageBitmap?
    fun release()
}


private class FeedStats {
    var n = 0
    var sum = 0L
    var max = 0L
    var bodies = 0
    var full = 0

    fun reset() { n = 0; sum = 0; max = 0; bodies = 0; full = 0 }

    fun add(ms: Long, isFull: Boolean, ids: Int, sources: GlassSources) {
        n++
        sum += ms
        if (ms > max) max = ms
        bodies += ids
        if (isFull) full++
        if (n == 64) {
            println("[glass-feed] 64 pictures: avg ${sum / n} ms, max $max ms (picture taken -> handed to GL), $full at rest, $bodies bodies re-rendered; woken by ${sources.moves} moves, ${sources.redraws} redraws")
            sources.moves = 0
            sources.redraws = 0
            reset()
        }
    }
}

internal expect fun currentTimeMs(): Long
