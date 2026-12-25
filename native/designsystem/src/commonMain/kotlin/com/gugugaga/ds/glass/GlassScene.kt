package com.gugugaga.ds.glass

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.gugugaga.ds.physics.PressState
import com.gugugaga.ds.physics.drawPressHighlight
import com.gugugaga.ds.physics.pressGraphics
import com.gugugaga.ds.theme.GuguTheme
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.runtimeShaderEffect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.withContext
import kotlin.concurrent.atomics.AtomicLong
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.concurrent.atomics.incrementAndFetch
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt


data class GlassShapeSpec(
    val id: Long,
    val rect: Rect,
    val radiusPx: Float,
    val material: GlassMaterial,
    val density: Float,
)





data class FrostKey(val sigmaDp: Float, val weight: Float)


internal const val CLOUD_MIN_BLUR = 6f






internal fun <T> cloudFor(frost: Map<FrostKey, T>, blur: Float): T? {
    if (blur < CLOUD_MIN_BLUR) return null
    frost[FrostKey(blur, 1f)]?.let { return it }
    return frost.entries.filter { it.key.weight == 1f }.minByOrNull { kotlin.math.abs(it.key.sigmaDp - blur) }?.value
}


interface ControlledGlSink {
    fun setBackdrop(image: ImageBitmap, frost: Map<FrostKey, ImageBitmap>, dst: Rect, density: Float)






    fun setBackdropFor(image: ImageBitmap, frost: Map<FrostKey, ImageBitmap>, dst: Rect, density: Float, ids: Set<Long>) = setBackdrop(image, frost, dst, density)
    fun upsert(shape: GlassShapeSpec)
    fun remove(id: Long)
}






object GlassBudget {
    const val MAX_LIVE = 12
    const val MAX_AREA_SHARE = 0.45f








    const val MAX_LIVE_PAGE = 64








    const val CHROME_LIVE_RESERVE = 16
}

@Stable
class GlassHost internal constructor(val backend: GlassBackend, val theme: GlassTheme, val enabled: Boolean, val liveBudget: Int = GlassBudget.MAX_LIVE) {
    internal var layer: LayerBackdrop? = null
    internal var pageLayer: LayerBackdrop? by mutableStateOf(null)
    internal var sceneCoords: LayoutCoordinates? = null
    internal var image: ImageBitmap? = null
    internal var imageRect: Rect = Rect.Zero
    internal var frost by mutableStateOf<Map<FrostKey, ImageBitmap>>(emptyMap())







    internal var backdropVisible: Boolean = true
    internal var frameRect: Rect? = null

    internal var previous: ImageBitmap? = null
    internal var blend: Float = 1f





    internal var backdropTick by mutableIntStateOf(0)


    internal var frostRequested by mutableStateOf(false)
    internal var sceneSize by mutableStateOf(IntSize.Zero)
    private var liveInUse by mutableIntStateOf(0)





    internal fun acquireLive(chrome: Boolean = false): Boolean {
        val cap = liveBudget + if (chrome) GlassBudget.CHROME_LIVE_RESERVE else 0
        return if (liveInUse < cap) { liveInUse++; true } else false
    }
    internal fun releaseLive() {
        liveInUse = max(0, liveInUse - 1)
        slotEpoch++
    }


    internal var slotEpoch by mutableIntStateOf(0)


    val liveCount: Int get() = liveInUse


    var density: Float = 1f
        internal set
    var glSink by mutableStateOf<ControlledGlSink?>(null)





    internal val glBodies = mutableStateMapOf<Long, ImageBitmap>()


    internal val glActive = HashSet<Long>()


    fun onGlBody(id: Long, body: ImageBitmap) {
        if (id in glActive) glBodies[id] = body
    }






    internal val glBudget = GlShapeBudget(maxShapes = max(liveBudget, GlassBudget.MAX_LIVE))
    val overlays = SceneOverlays()






    var contentFeed by mutableStateOf(false)
        internal set


    var contentFeedPictures: Int = 0
        internal set


    var contentFeedLastMs: Long = 0
        internal set


    internal val glRefreshers = HashMap<Long, GlRefresher>()






    internal fun glRefresh(full: Boolean, hashAt: (Rect) -> Long): Set<Long> {
        val out = HashSet<Long>()
        for ((id, r) in glRefreshers.toList()) if (r.prepare(full, hashAt)) out.add(id)
        return out
    }


    internal var feedWake: (() -> Unit)? = null


    internal fun glHasFixedShape(): Boolean = glRefreshers.values.any { it.isFixed() || it.stale }


    internal fun glNeedsFrost(): Boolean = glRefreshers.values.any { it.blur >= CLOUD_MIN_BLUR }
}


internal class GlRefresher(private val sink: ControlledGlSink, private val id: Long) {
    var spec: ((Rect) -> GlassShapeSpec)? = null
    var current: Rect? = null
    var rendered: Rect? = null
    var blur: Float = 0f


    var stale = false


    fun sent(rect: Rect) {
        rendered = rect
        stale = false
    }

    fun isFixed(): Boolean {
        val now = current ?: return false
        val was = rendered ?: return false
        return abs(was.left - now.left) < 0.5f && abs(was.top - now.top) < 0.5f && abs(was.width - now.width) < 0.5f && abs(was.height - now.height) < 0.5f
    }


    private var lastHash = 0L






    fun prepare(full: Boolean, hashAt: (Rect) -> Long): Boolean {
        val now = current ?: return false
        val f = spec ?: return false
        if (!full && !stale && !isFixed()) return false
        val h = hashAt(now)
        if (!stale && rendered != null && h == lastHash) {
            rendered = now
            return false
        }
        sink.upsert(f(now))
        sent(now)
        lastHash = h
        return true
    }
}

val LocalGlassHost = staticCompositionLocalOf<GlassHost?> { null }





val LocalGlassNested = compositionLocalOf { false }


val LocalGlassNestedFill = compositionLocalOf<Color?> { null }







val LocalFlatGlass = compositionLocalOf<Color?> { null }

@OptIn(ExperimentalAtomicApi::class)
private val shapeIds = AtomicLong(0L)















@Composable
fun GlassScene(
    backend: GlassBackend,
    backdrop: ImageBitmap,
    modifier: Modifier = Modifier,
    theme: GlassTheme = GuguTheme.current.glassTheme,
    glass: Boolean = true,
    glLayer: (@Composable (GlassHost, Modifier) -> Unit)? = null,
    backdropContent: (@Composable BoxScope.() -> Unit)? = null,
    backdropVisible: Boolean = true,
    backdropRect: Rect? = null,
    backdropPrevious: ImageBitmap? = null,
    backdropBlend: Float = 1f,





    liveBudget: Int = GlassBudget.MAX_LIVE,
    content: @Composable BoxScope.() -> Unit,
) {
    val host = remember(backend, theme, glass, liveBudget) { GlassHost(backend, theme, glass, liveBudget) }
    val density = LocalDensity.current.density
    val strength = LocalGlassStrength.current
    val backdropChanged = host.image !== backdrop || host.previous !== backdropPrevious || host.blend != backdropBlend || host.frameRect != backdropRect
    host.image = backdrop
    host.density = density
    host.backdropVisible = backdropVisible
    host.frameRect = backdropRect
    host.previous = backdropPrevious
    host.blend = backdropBlend
    if (backdropChanged) SideEffect { host.backdropTick++ }




    val wantFrost = backdropVisible && (backend == GlassBackend.Plates || backend == GlassBackend.ControlledGl || host.frostRequested)
    if (wantFrost && host.sceneSize.width > 0) {
        LaunchedEffect(backdrop, density, host.sceneSize, backend, strength) {
            val scale = backdrop.width / host.sceneSize.width.toFloat()
            val keys = frostKeysFor(strength)



            val down = if (backend == GlassBackend.ControlledGl) FROST_DOWNSCALE else 1
            val out = withContext(Dispatchers.Default) {
                keys.associateWith { k -> blurredCopy(backdrop, k.sigmaDp * density * scale, down, k.weight) }
            }
            host.frost = out
        }
    }

    val recordBackdrop: ContentDrawScope.() -> Unit = remember(host) {
        { if (host.backdropVisible) drawContent() else recordHiddenBackdrop(host) }
    }


    val recordPage: ContentDrawScope.() -> Unit = remember(host) {
        {
            if (host.backdropVisible) drawContent() else {
                recordHiddenBackdrop(host)
                drawContent()
            }
        }
    }
    val layer = if (backend == GlassBackend.Live) rememberLayerBackdrop(onDraw = recordBackdrop) else null
    val pageLayer = if (backend == GlassBackend.Live) rememberLayerBackdrop(onDraw = recordPage) else null
    host.layer = layer
    host.pageLayer = if (host.overlays.count > 0) pageLayer else null
    Box(
        modifier
            .onSizeChanged { host.sceneSize = it }
            .onGloballyPositioned { host.sceneCoords = it; host.imageRect = Rect(Offset.Zero, Size(it.size.width.toFloat(), it.size.height.toFloat())) },
        propagateMinConstraints = true,
    ) {
        val recorded = host.pageLayer


        Box((if (recorded != null) Modifier.layerBackdrop(recorded) else Modifier).then(Modifier.recede(host))) {
            when (backend) {
                GlassBackend.ControlledGl -> {

                    if (backdropVisible) BackdropImage(backdrop, Modifier.matchParentSize())
                    glLayer?.invoke(host, Modifier.matchParentSize())
                    if (backdropVisible) {

                        LaunchedEffect(host.frost, host.glSink, host.contentFeed) {
                            if (!host.contentFeed) host.glSink?.setBackdrop(backdrop, host.frost, host.imageRect, density)
                        }
                    } else {



                        val sink = host.glSink
                        val sceneSize = host.sceneSize
                        LaunchedEffect(sink, backdrop, backdropRect, sceneSize, strength) {
                            if (sink == null || backdrop.width <= 1 || sceneSize.width <= 0 || sceneSize.height <= 0) return@LaunchedEffect
                            val (img, frost) = withContext(Dispatchers.Default) {
                                val img = letterboxFrame(backdrop, backdropRect, sceneSize)
                                val scale = img.width / sceneSize.width.toFloat()
                                img to frostKeysFor(strength).associateWith { k -> blurredCopy(img, k.sigmaDp * density * scale, FROST_DOWNSCALE, k.weight) }
                            }
                            sink.setBackdrop(img, frost, host.imageRect, density)
                        }
                    }
                    if (backdropContent != null) Box(Modifier.matchParentSize()) { backdropContent() }
                }
                GlassBackend.Live -> Box(Modifier.matchParentSize().layerBackdrop(layer!!)) {
                    if (backdropVisible) BackdropImage(backdrop, Modifier.matchParentSize())
                    if (backdropContent != null) backdropContent()
                }
                else -> {
                    if (backdropVisible) BackdropImage(backdrop, Modifier.matchParentSize())
                    if (backdropContent != null) Box(Modifier.matchParentSize()) { backdropContent() }
                }
            }
            CompositionLocalProvider(LocalGlassHost provides host, LocalGlassNested provides false) {
                content()
            }
            ScrimLayer(host.overlays, Modifier.matchParentSize())
        }
        CompositionLocalProvider(LocalGlassHost provides host, LocalGlassNested provides false, LocalGlassOverlay provides true) {
            OverlayLayer(host.overlays, Modifier.matchParentSize())
        }
    }
}






private fun Modifier.recede(host: GlassHost): Modifier = drawWithContent {
    val r = host.overlays.recedeNow()
    if (r.scale >= 0.9999f) {
        drawContent()
    } else {
        val img = host.image
        if (host.backdropVisible && img != null) drawImage(img, dstOffset = IntOffset.Zero, dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()))
        scale(r.scale, r.scale, pivot = center) { this@drawWithContent.drawContent() }
    }
    if (r.dim > 0.0005f) drawRect(Color.Black.copy(alpha = r.dim.coerceAtMost(1f)))
}






private fun ContentDrawScope.recordHiddenBackdrop(host: GlassHost) {
    host.backdropTick
    drawRect(Color.Black)
    val img = host.image ?: return
    val r = host.frameRect ?: Rect(Offset.Zero, Size(size.width, size.height))
    if (r.width <= 0f || r.height <= 0f) return
    val offset = IntOffset(r.left.roundToInt(), r.top.roundToInt())
    val dst = IntSize(r.width.roundToInt().coerceAtLeast(1), r.height.roundToInt().coerceAtLeast(1))
    val prev = host.previous
    if (prev != null && prev !== img) {
        drawImage(prev, dstOffset = offset, dstSize = dst)
        drawImage(img, dstOffset = offset, dstSize = dst, alpha = host.blend.coerceIn(0f, 1f))
    } else {
        drawImage(img, dstOffset = offset, dstSize = dst)
    }
}






internal fun letterboxFrame(frame: ImageBitmap, rect: Rect?, scene: IntSize): ImageBitmap {
    if (rect == null || rect.width <= 0f || rect.height <= 0f || scene.width <= 0 || scene.height <= 0) return frame
    val s = frame.width / rect.width
    val w = (scene.width * s).roundToInt().coerceIn(1, LETTERBOX_MAX_SIDE)
    val h = (scene.height * s).roundToInt().coerceIn(1, LETTERBOX_MAX_SIDE)
    if (kotlin.math.abs(w - frame.width) <= 1 && kotlin.math.abs(h - frame.height) <= 1) return frame
    val out = ImageBitmap(w, h)
    val canvas = androidx.compose.ui.graphics.Canvas(out)
    canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), androidx.compose.ui.graphics.Paint().apply { color = Color.Black })
    canvas.drawImageRect(
        frame,
        dstOffset = IntOffset((rect.left * s).roundToInt(), (rect.top * s).roundToInt()),
        dstSize = IntSize((rect.width * s).roundToInt().coerceAtLeast(1), (rect.height * s).roundToInt().coerceAtLeast(1)),
        paint = androidx.compose.ui.graphics.Paint(),
    )
    return out
}


private const val LETTERBOX_MAX_SIDE = 512


val LocalGlassOverlay = compositionLocalOf { false }






fun containBackdropRect(width: Int, height: Int, imageWidth: Int, imageHeight: Int): Rect {
    if (width <= 0 || height <= 0 || imageWidth <= 0 || imageHeight <= 0) return Rect.Zero
    val scale = min(width.toFloat() / imageWidth, height.toFloat() / imageHeight)
    val w = imageWidth * scale
    val h = imageHeight * scale
    return Rect(Offset((width - w) / 2f, (height - h) / 2f), Size(w, h))
}

@Composable
private fun BackdropImage(image: ImageBitmap, modifier: Modifier) {
    Canvas(modifier) {
        drawImage(image, dstOffset = IntOffset.Zero, dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()))
    }
}


internal fun blurRadiusForSigma(sigmaPx: Float): Float = if (sigmaPx <= 0.5f) 0f else (sigmaPx - 0.5f) / 0.57735f















fun Modifier.glass(
    material: MaterialName,
    cornerRadius: Dp,
    press: PressState? = null,
    highlightTint: Color = Color.White,
    highlightK: Float = 1f,
    shade: Color? = null,
    keepLarge: Boolean = false,
): Modifier = glassSurface(material, null, cornerRadius, press, highlightTint, highlightK, shade, keepLarge = keepLarge)








fun Modifier.glass(
    material: GlassMaterial,
    cornerRadius: Dp,
    press: PressState? = null,
    highlightTint: Color = Color.White,
    highlightK: Float = 1f,
    shade: Color? = null,
    keepLarge: Boolean = false,
): Modifier = glassSurface(null, material, cornerRadius, press, highlightTint, highlightK, shade, keepLarge = keepLarge)


@Composable
fun glassThemeHere(): GlassTheme =
    com.gugugaga.ds.theme.LocalGuguTheme.current?.glassTheme ?: LocalGlassHost.current?.theme ?: GlassTheme.Dark









internal fun Modifier.glassSurface(
    named: MaterialName?,
    direct: GlassMaterial?,
    cornerRadius: Dp,
    press: PressState? = null,
    highlightTint: Color = Color.White,
    highlightK: Float = 1f,
    shade: Color? = null,
    transient: Boolean = false,
    keepLarge: Boolean = false,
): Modifier = composed {
    val host = LocalGlassHost.current
    val nested = LocalGlassNested.current
    val overlay = LocalGlassOverlay.current
    val shape = RoundedCornerShape(cornerRadius)
    val highlight = if (press != null) Modifier.drawWithContent { drawContent(); drawPressHighlight(press, shape, highlightTint, highlightK) } else Modifier
    val pressLayer = if (press != null) Modifier.pressGraphics(press) else Modifier
    val nestedFill = LocalGlassNestedFill.current
    val flat = LocalFlatGlass.current
    val contentSource = LocalContentBackdrop.current
    if (flat != null) {

        val fill = if (nested) nestedFill else flat
        return@composed this.then(pressLayer).clip(shape).then(if (fill != null) Modifier.background(fill, shape) else Modifier).then(highlight)
    }
    if (host == null || !host.enabled || nested) {
        val fill = if (nested && nestedFill != null) Modifier.background(nestedFill, shape) else Modifier
        return@composed this.then(pressLayer).clip(shape).then(fill).then(highlight)
    }

    val pageSources = if (overlay || contentSource != null) null else LocalGlassSources.current
    val self = remember(pageSources) { GlassSelf() }
    val selfMod: Modifier = if (pageSources != null) GlassSelfElement(self) else Modifier

    val theme = com.gugugaga.ds.theme.LocalGuguTheme.current?.glassTheme ?: host.theme
    val m = (direct ?: GlassModel.resolve(named!!, theme)).withStrength(LocalGlassStrength.current).let { if (it.legibility == null) it else if (LocalGlassLegibility.current) it.copy(legibility = LocalGlassBackerCurve.current?.takeIf { c -> c.lighten == it.legibility.lighten } ?: it.legibility) else it.copy(legibility = null) }
    var large by remember { mutableStateOf(false) }
    val path = host.backend

    val audit = if (GlassAudit.enabled) remember { AuditSlot() } else null
    val auditMod: Modifier = if (audit != null) {
        audit.material = named?.name ?: "direct"
        audit.backend = path
        audit.sources = pageSources
        audit.self = self
        DisposableEffect(audit) {
            GlassAudit.slots.add(audit)
            onDispose { GlassAudit.slots.remove(audit) }
        }
        Modifier.onGloballyPositioned { audit.coords = it }
    } else {
        Modifier
    }
    val plateSource: () -> GlassSource = { if (host.backdropVisible) GlassSource.SceneBackdrop else GlassSource.None }

    val shadeColor = shade?.takeIf { host.backdropVisible || path == GlassBackend.Live || path == GlassBackend.Solid }
    val shadeMod = if (shadeColor != null) Modifier.drawBehind {
        val rr = min(cornerRadius.toPx(), size.minDimension / 2f)
        drawRoundRect(shadeColor, cornerRadius = androidx.compose.ui.geometry.CornerRadius(rr, rr))
    } else {
        Modifier
    }



    val shadowMod: Modifier = AnchorGlassReport(AnchorGlass(named, direct, cornerRadius))
    val base = this.then(selfMod).then(auditMod)
    when (path) {
        GlassBackend.Live -> {


            val live = remember(host, contentSource != null) { LiveSlot(host, chrome = contentSource != null) }
            DisposableEffect(live) { onDispose { live.release() } }
            if (!live.held) LaunchedEffect(live) { snapshotFlow { host.slotEpoch }.collect { live.retry() } }
            val slot = live.held
            val nearMod = Modifier.onGloballyPositioned { c -> live.onNear(isNearScreen(c)) }
            val sizeMod = nearMod.onSizeChanged { sz ->
                val scene = host.sceneSize
                large = !keepLarge && scene.width > 0 && sz.width.toFloat() * sz.height > GlassBudget.MAX_AREA_SHARE * scene.width.toFloat() * scene.height
            }



            val pageBackdrop = remember(pageSources, self) { pageSources?.let { PageGlassBackdrop(it, self) } }
            val layer: com.kyant.backdrop.Backdrop? = when {
                overlay -> host.pageLayer ?: host.layer
                contentSource != null && contentSource.live -> contentSource.layer
                pageBackdrop != null -> pageBackdrop
                else -> host.layer
            }




            val refract = slot && !large && layer != null
            val plate = remember(host, m, cornerRadius, theme) { PlateBackdrop(host, m, cornerRadius, theme) }
            if (!refract && m.blur >= CLOUD_MIN_BLUR && host.backdropVisible) SideEffect { if (!host.frostRequested) host.frostRequested = true }
            val refractsPage = overlay || (contentSource != null && contentSource.live) || pageBackdrop != null
            audit?.source = if (!refract) plateSource else ({ if (refractsPage) GlassSource.PageContent else if (host.backdropVisible) GlassSource.SceneBackdrop else GlassSource.VideoSample })
            base.then(sizeMod).then(shadowMod).liveGlassBody(if (refract) layer!! else plate, m, cornerRadius, press, refract).then(shadeMod).then(highlight)
        }

        GlassBackend.Plates, GlassBackend.Solid -> {
            audit?.source = if (path == GlassBackend.Solid) ({ GlassSource.None }) else plateSource
            base.then(platesModifier(host, m, cornerRadius, solid = path == GlassBackend.Solid, pressLayer, theme, shadowMod)).then(shadeMod).then(highlight)
        }


        GlassBackend.ControlledGl if transient -> {
            audit?.source = plateSource
            base.then(platesModifier(host, m, cornerRadius, solid = false, pressLayer, theme, shadowMod)).then(shadeMod).then(highlight)
        }



        GlassBackend.ControlledGl -> {
            val id = remember { nextShapeId() }
            val sink = host.glSink
            val budget = host.glBudget
            val d = host.density
            val radiusPx = cornerRadiusPx(cornerRadius, d)









            val isAdmitted = { budget.admitted.contains(id) }
            val glBody = { if (budget.admitted.contains(id)) host.glBodies[id] else null }
            val rectAt = remember { RectHolder() }

            val inScene = pageSources != null || contentSource != null
            audit?.source = {
                when {
                    !host.backdropVisible -> GlassSource.VideoSample
                    host.contentFeed && inScene && host.glSink != null && budget.admitted.contains(id) -> GlassSource.PageContent
                    else -> GlassSource.SceneBackdrop
                }
            }
            DisposableEffect(sink, id) {
                host.glActive.add(id)
                onDispose {
                    host.glActive.remove(id)
                    host.glRefreshers.remove(id)
                    sink?.remove(id)
                    budget.remove(id)
                    host.glBodies.remove(id)
                }
            }



            val refresher = remember(sink, id) { sink?.let { GlRefresher(it, id) } }
            SideEffect {
                if (refresher != null) {
                    refresher.spec = { r -> glassShapeSpec(id, r, radiusPx, m, d) }
                    refresher.blur = m.blur
                }
            }






            LaunchedEffect(sink, budget, refresher) {
                snapshotFlow { budget.admitted.contains(id) }.collect { on ->
                    val r = refresher
                    if (!on) {
                        host.glRefreshers.remove(id)
                        host.glBodies.remove(id)
                        return@collect
                    }
                    if (r == null) return@collect
                    val fresh = host.glRefreshers.put(id, r) == null
                    if (fresh && m.blur >= CLOUD_MIN_BLUR) host.feedWake?.invoke()
                    val rect = rectAt.rect ?: return@collect
                    r.current = rect
                    if (host.contentFeed) {

                        r.stale = true
                        host.feedWake?.invoke()
                    } else {
                        sink?.upsert(glassShapeSpec(id, rect, radiusPx, m, d))
                        r.sent(rect)
                    }
                }
            }


            val reportRect = Modifier.onGloballyPositioned { c ->
                val scene = host.sceneCoords ?: return@onGloballyPositioned
                if (!c.isAttached || !scene.isAttached) return@onGloballyPositioned
                val rect = scene.localBoundingBoxOf(c, clipBounds = false)
                val prev = rectAt.rect
                rectAt.rect = rect
                refresher?.current = rect
                budget.update(id, rect, host.sceneSize, keepLarge)




                val moveOnly = host.contentFeed && prev != null && abs(prev.width - rect.width) < 0.5f && abs(prev.height - rect.height) < 0.5f
                if (refresher != null && !moveOnly && isAdmitted()) {
                    if (host.contentFeed && refresher != null) {
                        refresher.current = rect
                        refresher.stale = true
                        host.feedWake?.invoke()
                    } else {
                        host.glSink?.upsert(glassShapeSpec(id, rect, radiusPx, m, d))
                        refresher?.sent(rect)
                    }
                }
            }

            base.then(pressLayer).then(shadowMod).then(reportRect)
                .then(platesModifier(host, m, cornerRadius, solid = false, pressLayer = Modifier, theme, Modifier, glBody = glBody))
                .clip(shape).then(highlight)
        }
    }
}





internal fun Modifier.liveGlassBody(layer: com.kyant.backdrop.Backdrop, m: GlassMaterial, cornerRadius: Dp, press: PressState?, refract: Boolean = true): Modifier {
    val shape = RoundedCornerShape(cornerRadius)
    return this.drawBackdrop(
        backdrop = layer,
        shape = { shape },
        effects = {


            if (!refract) {
                padding = PlateBackdrop.padPx(density)
                return@drawBackdrop
            }
            val d = density

            if (m.hasBlur) frostEffect(m.blur * d, 1f, 0f, 1f)
            val r = min(cornerRadius.toPx(), size.minDimension / 2f)
            val pad = padding
            runtimeShaderEffect("gugu-glass-v4", LIQUID_GLASS_V4_SKSL, "content") {
                setFloatUniform("size", size.width, size.height)
                setFloatUniform("offset", pad, pad)
                setFloatUniform("geo", r, GlassModel.bevelPx(m, d), d, 0f)
                setFloatUniform("opt", m.refractiveIndex, m.chromatic, m.saturation, m.opacity)
                setFloatUniform("tint", m.glassR, m.glassG, m.glassB, m.glassA)
                setFloatUniform("lit", m.lightIntensity, m.ambient, m.fresnel, 0f)
                val light = GlassModel.lightVector(m.lightAngle)
                setFloatUniform("misc", light.first, light.second, 0f, 0f)
                val bk = m.legibility
                setFloatUniform("backer", bk?.peak ?: 0f, bk?.from ?: 0f, bk?.to ?: 1f, if (bk == null) 0f else if (bk.lighten) -1f else 1f)
            }
        },
        highlight = null,
        shadow = null,
        layerBlock = if (press != null) {
            { press.applyTo(this, size) }
        } else {
            null
        },
    )
}







internal fun androidx.compose.ui.graphics.drawscope.DrawScope.drawSceneBackdrop(host: GlassHost) {
    val scene = host.sceneSize
    host.backdropTick
    if (scene.width <= 0 || scene.height <= 0) return
    val img = host.image
    if (!host.backdropVisible) {
        drawRect(Color.Black, size = Size(scene.width.toFloat(), scene.height.toFloat()))
        if (img == null) return
        val r = host.frameRect ?: Rect(Offset.Zero, Size(scene.width.toFloat(), scene.height.toFloat()))
        if (r.width <= 0f || r.height <= 0f) return
        val offset = IntOffset(r.left.roundToInt(), r.top.roundToInt())
        val dst = IntSize(r.width.roundToInt().coerceAtLeast(1), r.height.roundToInt().coerceAtLeast(1))
        val prev = host.previous
        if (prev != null && prev !== img) {
            drawImage(prev, dstOffset = offset, dstSize = dst)
            drawImage(img, dstOffset = offset, dstSize = dst, alpha = host.blend.coerceIn(0f, 1f))
        } else {
            drawImage(img, dstOffset = offset, dstSize = dst)
        }
        return
    }
    drawRect(GlassSceneFallbackColor, size = Size(scene.width.toFloat(), scene.height.toFloat()))
    if (img != null && img.width > 1 && img.height > 1) drawImage(img, dstOffset = IntOffset.Zero, dstSize = scene)
}


internal fun frostKeysFor(strength: Float): List<FrostKey> {
    val s = strength.coerceIn(0.5f, 1.5f)


    return GlassTheme.entries.flatMap { t -> MaterialName.entries.map { GlassModel.resolve(it, t) } }
        .filter { it.blur >= CLOUD_MIN_BLUR }
        .map { FrostKey(it.blur * s, 1f) }.distinct()
}

private fun platesModifier(host: GlassHost, m: GlassMaterial, cornerRadius: Dp, solid: Boolean, pressLayer: Modifier, theme: GlassTheme, shadowMod: Modifier, glBody: (() -> ImageBitmap?)? = null): Modifier {
    val holder = CoordsHolder()
    return pressLayer
        .then(shadowMod)
        .onGloballyPositioned { holder.coords = it }
        .drawWithContent {
            drawPlateBody(host, m, cornerRadius, solid, theme, holder.coords, glBody)
            drawContent()
        }
        .clip(RoundedCornerShape(cornerRadius))
}







private class PlateBackdrop(val host: GlassHost, val m: GlassMaterial, val cornerRadius: Dp, val theme: GlassTheme) : com.kyant.backdrop.Backdrop {
    override val isCoordinatesDependent: Boolean = true

    override fun DrawScope.drawBackdrop(density: androidx.compose.ui.unit.Density, coordinates: LayoutCoordinates?, layerBlock: (androidx.compose.ui.graphics.GraphicsLayerScope.() -> Unit)?) {


        val pad = padPx(density.density)
        val prevDensity = drawContext.density
        val prevSize = drawContext.size
        drawContext.density = density
        drawContext.size = Size((prevSize.width - 2 * pad).coerceAtLeast(0f), (prevSize.height - 2 * pad).coerceAtLeast(0f))
        try {
            drawPlateBody(host, m, cornerRadius, solid = false, theme, coordinates, null)
        } finally {
            drawContext.size = prevSize
            drawContext.density = prevDensity
        }
    }

    companion object {

        fun padPx(density: Float): Float = kotlin.math.ceil(2f * density) + 1f
    }
}






private fun DrawScope.drawPlateBody(host: GlassHost, m: GlassMaterial, cornerRadius: Dp, solid: Boolean, theme: GlassTheme, me: LayoutCoordinates?, glBody: (() -> ImageBitmap?)?) {
    val r = min(cornerRadius.toPx(), size.minDimension / 2f)
    val glImage = glBody?.invoke()
    if (glImage != null) {

        drawImage(glImage, topLeft = Offset(-GL_BODY_MARGIN.toFloat(), -GL_BODY_MARGIN.toFloat()))
    } else if (solid) {
        drawSolidPlate(r, m, theme)
    } else if (!host.backdropVisible) {


        drawDimPlate(r, m, theme)
    } else {


        val sharp = host.image?.takeIf { it.width > 1 && it.height > 1 }
        val cloud = cloudFor(host.frost, m.blur)
        val scene = host.sceneCoords
        if (sharp != null && scene != null && me != null && me.isAttached && scene.isAttached) {
            val pos = scene.localPositionOf(me, Offset.Zero)
            val ir = host.imageRect
            val sx = sharp.width / max(1f, ir.width)
            val sy = sharp.height / max(1f, ir.height)
            drawPlate(sharp, cloud, Offset((pos.x - ir.left) * sx, (pos.y - ir.top) * sy), sx, sy, r, m, theme)
        } else {





            drawDimPlate(r, m, theme)
        }
    }
}


internal class LiveSlot(private val host: GlassHost, private val chrome: Boolean = false) {
    var held by mutableStateOf(host.acquireLive(chrome))
        private set
    private var near = true

    fun release() {
        if (held) {
            held = false
            host.releaseLive()
        }
    }

    fun onNear(n: Boolean) {
        near = n
        if (!n) release() else retry()
    }

    fun retry() {
        if (near && !held && host.acquireLive(chrome)) held = true
    }
}


internal fun isNearScreen(c: LayoutCoordinates): Boolean {
    if (!c.isAttached) return false
    val root = c.findRootCoordinates()
    val r = root.localBoundingBoxOf(c, clipBounds = false)
    val w = root.size.width.toFloat()
    val h = root.size.height.toFloat()
    if (w <= 0f || h <= 0f) return true
    return r.right >= -w * 0.5f && r.left <= w * 1.5f && r.bottom >= -h * 0.5f && r.top <= h * 1.5f
}


internal const val GL_BODY_MARGIN = 2

private class CoordsHolder {
    var coords: LayoutCoordinates? = null
}


private class RectHolder {
    var rect: Rect? = null
}

@OptIn(ExperimentalAtomicApi::class)
private fun nextShapeId(): Long = shapeIds.incrementAndFetch()

private fun cornerRadiusPx(r: Dp, density: Float): Float = r.value * density


val GlassSceneFallbackColor = Color(0xFF16161A)
