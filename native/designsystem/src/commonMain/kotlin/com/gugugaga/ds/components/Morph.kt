package com.gugugaga.ds.components

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.gugugaga.ds.glass.GlassModel
import com.gugugaga.ds.glass.LocalFlatGlass
import com.gugugaga.ds.glass.LocalGlassHost
import com.gugugaga.ds.glass.LocalGlassNested
import com.gugugaga.ds.glass.LocalGlassNestedFill
import com.gugugaga.ds.glass.MaterialName
import com.gugugaga.ds.glass.SceneAnchor
import com.gugugaga.ds.glass.SceneOverlay
import com.gugugaga.ds.glass.glassSurface
import com.gugugaga.ds.glass.glassThemeHere
import com.gugugaga.ds.physics.LocalMotionPrefs
import com.gugugaga.ds.physics.MorphMotion
import com.gugugaga.ds.theme.GuguTheme
import com.gugugaga.ds.theme.LocalOnGlass
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt






val LocalGlassMorph = compositionLocalOf { true }





internal val LocalGlassMorphFreeze = compositionLocalOf<Float?> { null }


@Composable
internal fun glassMorphHere(): Boolean {
    val host = LocalGlassHost.current ?: return false
    return LocalGlassMorph.current && host.enabled && host.backdropVisible && LocalFlatGlass.current == null
}































@Composable
fun GlassMorph(
    open: Boolean,
    anchor: SceneAnchor,
    onOutsideTap: () -> Unit,
    modifier: Modifier = Modifier,
    placement: PopoverPlacement = PopoverPlacement.Auto,
    align: PopoverAlign = PopoverAlign.Start,
    radius: Dp = GuguTheme.dimens.radiusMd,
    material: MaterialName = MaterialName.Pop,
    fromRow: Boolean = false,
    scrim: Boolean = true,
    recede: Boolean = !fromRow,
    minWidth: Dp = 0.dp,
    maxWidth: Dp = Dp.Infinity,
    contentKey: Any? = null,
    content: @Composable (key: Any?) -> Unit,
) {
    val d = GuguTheme.dimens
    val prefs = LocalMotionPrefs.current
    val tv = d.isTv || prefs.tv
    val reduced = prefs.reducedMotion
    val state = remember { MorphState(contentKey) }
    val openNow by rememberUpdatedState(open)

    val animateChange = { openNow && !reduced && state.progress.value >= MorphMotion.TO_FADE_START }
    val freeze = LocalGlassMorphFreeze.current
    LaunchedEffect(open, reduced, tv, freeze) {
        if (freeze != null) state.progress.snapTo(if (open) freeze else 0f)
        else state.progress.animateTo(if (open) 1f else 0f, if (reduced) MorphMotion.reducedSpring() else MorphMotion.geometrySpring(tv))
    }

    LaunchedEffect(contentKey) {
        if (state.keys.last() == contentKey) return@LaunchedEffect
        if (animateChange()) {
            state.keys = listOf(state.keys.last(), contentKey)
            state.swap.snapTo(0f)
            state.swap.animateTo(1f, MorphMotion.swapSpring())
        }
        state.keys = listOf(contentKey)
    }
    LaunchedEffect(state.target) {
        val t = state.target
        if (t == IntSize.Zero) return@LaunchedEffect
        if (!state.sized || !animateChange()) {
            state.w.snapTo(t.width.toFloat())
            state.h.snapTo(t.height.toFloat())
            state.sized = true
        } else {
            coroutineScope {
                launch { state.w.animateTo(t.width.toFloat(), MorphMotion.resizeSpring()) }
                launch { state.h.animateTo(t.height.toFloat(), MorphMotion.resizeSpring()) }
            }
        }
    }
    val shown by remember { derivedStateOf { state.progress.value > 0f || state.progress.isRunning } }
    if (!open && !shown) return
    val host = LocalGlassHost.current

    val fromGlass = if (fromRow) null else anchor.glass
    DisposableEffect(anchor, fromGlass != null, reduced) {
        if (fromGlass == null) return@DisposableEffect onDispose { }
        anchor.controlAlpha = { MorphMotion.fromAlpha(state.progress.value, reduced) }
        onDispose { anchor.controlAlpha = null }
    }
    if (recede && host != null) {
        DisposableEffect(host, tv, reduced) {
            val key = Any()
            host.overlays.recedes[key] = { MorphMotion.recede(state.progress.value, tv, reduced) }
            onDispose { host.overlays.recedes.remove(key) }
        }
    }
    val c = GuguTheme.colors
    val density = LocalDensity.current
    val dismiss by rememberUpdatedState(onOutsideTap)
    SceneOverlay {
        if (scrim) Box(Modifier.fillMaxSize().dismissOnTap { dismiss() })
        val toRadiusPx = with(density) { radius.toPx() }
        val fromRadiusPx = with(density) {
            val b = anchor.bounds
            val half = min(b.width, b.height) / 2f
            (fromGlass?.radius?.toPx() ?: if (fromRow) 10.dp.toPx() else d.radiusSm.toPx()).coerceAtMost(half)
        }
        Layout(
            content = {
                MorphGlass(state, anchor, fromRow, fromGlass, material, fromRadiusPx, toRadiusPx, reduced)


                Layout(
                    modifier = modifier
                        .widthIn(min = minWidth, max = maxWidth)
                        .drawWithContent {

                            state.progress.value
                            val r = state.rect
                            val rr = MorphMotion.radius(fromRadiusPx, toRadiusPx, state.progress.value, reduced).coerceAtMost(min(r.width, r.height) / 2f)
                            val path = Path().apply { addRoundRect(RoundRect(0f, 0f, r.width, r.height, CornerRadius(rr, rr))) }
                            clipPath(path) { this@drawWithContent.drawContent() }
                        },
                    content = {
                    CompositionLocalProvider(LocalGlassNested provides true, LocalOnGlass provides true, LocalGlassNestedFill provides c.glassNestedFill) {
                        val keys = state.keys
                        for ((i, k) in keys.withIndex()) {
                            val current = i == keys.lastIndex
                            key(k) {
                                Box(
                                    Modifier.graphicsLayer {
                                        val t = state.progress.value
                                        val base = MorphMotion.toAlpha(t, reduced)
                                        val (old, new) = if (keys.size > 1) MorphMotion.swapAlphas(state.swap.value) else 0f to 1f
                                        alpha = base * (if (current) new else old)
                                    },
                                ) { content(k) }
                            }
                        }
                    }
                    },
                ) { parts, pc ->
                    val loose = pc.copy(minWidth = 0, minHeight = 0)
                    val placed = parts.map { it.measure(loose) }
                    val cur = placed.last()
                    layout(cur.width.coerceIn(pc.minWidth, pc.maxWidth), cur.height.coerceIn(pc.minHeight, pc.maxHeight)) {
                        placed.forEach { it.place(0, 0) }
                    }
                }
            },
            modifier = Modifier.fillMaxSize(),
        ) { measurables, cons ->
            val sw = cons.maxWidth.toFloat()
            val sh = cons.maxHeight.toFloat()
            val margin = 8.dp.toPx()
            val safeX = d.safeX.toPx().coerceAtLeast(margin)
            val safeY = d.safeY.toPx().coerceAtLeast(margin)
            val b = anchor.bounds
            val panel = measurables[1]
            val maxW = (sw - 2 * safeX).coerceAtLeast(0f)


            val up = morphGrowsUp(placement, b, sh, safeY, density.density) {
                runCatching { panel.maxIntrinsicHeight(maxW.toInt()) }.getOrNull()?.takeIf { it > 0 }?.toFloat() ?: Float.MAX_VALUE
            }
            val maxH = morphMaxHeight(placement, up, b, sh, safeY, density.density)
            val p = panel.measure(Constraints(maxWidth = maxW.toInt(), maxHeight = maxH.toInt().coerceAtLeast(0)))
            val target = IntSize(p.width, p.height)
            if (state.target != target) state.target = target
            val w = if (state.sized) state.w.value else p.width.toFloat()
            val h = if (state.sized) state.h.value else p.height.toFloat()
            val to = morphTarget(placement, align, up, b, w, h, sw, sh, safeX, safeY, density.density)
            val t = state.progress.value

            val r = MorphMotion.rect(if (b == Rect.Zero) to else b, to, t, reduced || b == Rect.Zero)
            state.rect = r
            val g = measurables[0].measure(Constraints.fixed(r.width.roundToInt().coerceAtLeast(0), r.height.roundToInt().coerceAtLeast(0)))
            layout(sw.toInt(), sh.toInt()) {
                g.place(r.left.roundToInt(), r.top.roundToInt())
                p.place(r.left.roundToInt(), r.top.roundToInt())
            }
        }
    }
}


@Composable
private fun MorphGlass(
    state: MorphState,
    anchor: SceneAnchor,
    fromRow: Boolean,
    fromGlass: com.gugugaga.ds.glass.AnchorGlass?,
    material: MaterialName,
    fromRadiusPx: Float,
    toRadiusPx: Float,
    reduced: Boolean,
) {
    val t = state.progress.value
    val theme = glassThemeHere()
    val to = GlassModel.resolve(material, theme)
    val from = when {
        fromGlass?.direct != null -> fromGlass.direct
        fromGlass?.material != null -> GlassModel.resolve(fromGlass.material, theme)
        else -> to
    }
    val vis = MorphMotion.glassVisibility(t, fromGlass != null && !fromRow, reduced)
    val m = GlassModel.lerp(from, to, MorphMotion.materialT(t, reduced)).let { it.copy(opacity = it.opacity * vis) }
    val rPx = MorphMotion.radius(fromRadiusPx, toRadiusPx, t, reduced)
    val radius = with(LocalDensity.current) { rPx.toDp() }

    val moving = state.progress.isRunning || state.w.isRunning || state.h.isRunning
    Box(Modifier.testTag(MorphShapeTag).glassSurface(null, m, radius, transient = moving))
}


internal const val MorphShapeTag = "glass-morph-shape"

@Stable
private class MorphState(initialKey: Any?) {
    val progress = Animatable(0f, MorphMotion.PROGRESS_THRESHOLD)
    val swap = Animatable(1f, MorphMotion.PROGRESS_THRESHOLD)
    val w = Animatable(0f, 0.5f)
    val h = Animatable(0f, 0.5f)
    var keys by mutableStateOf(listOf(initialKey))
    var target by mutableStateOf(IntSize.Zero)
    var sized = false
    var rect = Rect.Zero
}









internal fun morphGrowsUp(placement: PopoverPlacement, b: Rect, sh: Float, safeY: Float, density: Float, naturalHeight: () -> Float): Boolean {
    val down = sh - safeY - b.top
    val up = b.bottom - safeY
    return when (placement) {
        PopoverPlacement.Side -> false
        PopoverPlacement.Above -> !(up < 200f * density && down > up)
        PopoverPlacement.Auto -> down < 200f * density && up > down && naturalHeight() > down
    }
}


internal fun morphMaxHeight(placement: PopoverPlacement, up: Boolean, b: Rect, sh: Float, safeY: Float, density: Float): Float {
    val room = when {
        placement == PopoverPlacement.Side -> sh - 2 * safeY
        up -> b.bottom - safeY
        else -> sh - safeY - b.top
    }
    return room.coerceAtLeast(80f * density)
}








internal fun morphTarget(
    placement: PopoverPlacement,
    align: PopoverAlign,
    up: Boolean,
    b: Rect,
    w: Float,
    h: Float,
    sw: Float,
    sh: Float,
    safeX: Float,
    safeY: Float,
    density: Float,
): Rect {
    if (placement == PopoverPlacement.Side) {
        val gap = 4f * density
        val right = b.right + gap

        val fitsRight = right + w <= sw - safeX
        val fitsLeft = b.left - gap - w >= safeX
        val left = if (b.center.x > sw / 2f) fitsLeft else !fitsRight && fitsLeft
        val x = if (left) b.left - gap - w else right.coerceAtMost(max(safeX, sw - safeX - w))
        val y = (b.top - 6f * density).coerceIn(safeY, max(safeY, sh - safeY - h))
        return Rect(x, y, x + w, y + h)
    }
    var x = if (align == PopoverAlign.End) b.right - w else b.left
    if (align == PopoverAlign.Start && x + w > sw - safeX) x = b.right - w
    if (align == PopoverAlign.End && x < safeX) x = b.left
    x = x.coerceIn(safeX, max(safeX, sw - safeX - w))
    val y = (if (up) b.bottom - h else b.top).coerceIn(safeY, max(safeY, sh - safeY - h))
    return Rect(x, y, x + w, y + h)
}
