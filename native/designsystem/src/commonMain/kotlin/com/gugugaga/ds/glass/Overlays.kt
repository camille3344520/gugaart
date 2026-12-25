package com.gugugaga.ds.glass

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalContext
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.currentCompositionLocalContext
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.modifier.ModifierLocalModifierNode
import androidx.compose.ui.modifier.modifierLocalMapOf
import androidx.compose.ui.modifier.modifierLocalOf
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.unit.Dp
import com.gugugaga.ds.physics.MorphMotion






@Stable
class SceneOverlays {
    internal val entries = mutableStateListOf<OverlayEntry>()
    internal val scrims = mutableStateMapOf<Any, Color>()






    internal val recedes = mutableStateMapOf<Any, () -> MorphMotion.Recede>()
    val count: Int get() = entries.size

    internal fun recedeNow(): MorphMotion.Recede {
        if (recedes.isEmpty()) return MorphMotion.Recede.None
        var dim = 0f
        var scale = 1f
        for (r in recedes.values) {
            val v = r()
            if (v.dim > dim) dim = v.dim
            if (v.scale < scale) scale = v.scale
        }
        return MorphMotion.Recede(dim, scale)
    }
}


@Composable
internal fun ScrimLayer(overlays: SceneOverlays, modifier: Modifier) {
    if (overlays.scrims.isEmpty()) return
    Canvas(modifier) { for (c in overlays.scrims.values) drawRect(c) }
}


@Composable
fun SceneScrim(color: Color) {
    val host = LocalGlassHost.current ?: return
    val key = remember { Any() }
    androidx.compose.runtime.SideEffect { host.overlays.scrims[key] = color }
    DisposableEffect(host, key) { onDispose { host.overlays.scrims.remove(key) } }
}

@Stable
internal class OverlayEntry(val id: Any) {
    var content: @Composable BoxScope.() -> Unit by mutableStateOf({})
    var locals: CompositionLocalContext? by mutableStateOf(null)
}

@Composable
internal fun OverlayLayer(overlays: SceneOverlays, modifier: Modifier) {
    if (overlays.entries.isEmpty()) return
    Box(modifier) {
        for (e in overlays.entries) {
            key(e.id) {
                val locals = e.locals
                if (locals != null) {
                    CompositionLocalProvider(locals) {

                        CompositionLocalProvider(LocalGlassNested provides false, LocalGlassSources provides null) { e.content(this) }
                    }
                } else {
                    e.content(this)
                }
            }
        }
    }
}





@Composable
fun SceneOverlay(content: @Composable BoxScope.() -> Unit) {
    val host = LocalGlassHost.current
    if (host == null) {
        Box { content() }
        return
    }
    val entry = remember { OverlayEntry(Any()) }
    entry.content = content
    entry.locals = currentCompositionLocalContext
    DisposableEffect(host, entry) {
        host.overlays.entries.add(entry)
        onDispose { host.overlays.entries.remove(entry) }
    }
}


@Stable
class SceneAnchor {
    var bounds: Rect by mutableStateOf(Rect.Zero)
        internal set
    internal var coords: LayoutCoordinates? = null





    var glass: AnchorGlass? = null
        internal set


    internal var controlAlpha: (() -> Float)? by mutableStateOf(null)
}


data class AnchorGlass(val material: MaterialName?, val direct: GlassMaterial?, val radius: Dp)


internal val ModifierLocalSceneAnchor = modifierLocalOf<SceneAnchor?> { null }






@Composable
fun Modifier.sceneAnchor(anchor: SceneAnchor): Modifier {
    val host = LocalGlassHost.current
    return this
        .then(SceneAnchorElement(anchor))
        .graphicsLayer { alpha = anchor.controlAlpha?.invoke()?.coerceIn(0f, 1f) ?: 1f }
        .onGloballyPositioned { c ->
            anchor.coords = c
            val scene = host?.sceneCoords
            anchor.bounds = if (scene != null && scene.isAttached && c.isAttached) scene.localBoundingBoxOf(c, clipBounds = false) else Rect.Zero
        }
}

private class SceneAnchorElement(val anchor: SceneAnchor) : ModifierNodeElement<SceneAnchorNode>() {
    override fun create() = SceneAnchorNode(anchor)
    override fun update(node: SceneAnchorNode) {
        if (node.anchor !== anchor) {
            node.anchor = anchor
            node.provide(ModifierLocalSceneAnchor, anchor)
        }
    }
    override fun equals(other: Any?) = other is SceneAnchorElement && other.anchor === anchor
    override fun hashCode() = anchor.hashCode()
}

private class SceneAnchorNode(var anchor: SceneAnchor) : Modifier.Node(), ModifierLocalModifierNode {
    override val providedValues = modifierLocalMapOf(ModifierLocalSceneAnchor to anchor)
}


internal class AnchorGlassReport(val info: AnchorGlass) : ModifierNodeElement<AnchorGlassReportNode>() {
    override fun create() = AnchorGlassReportNode(info)
    override fun update(node: AnchorGlassReportNode) {
        node.info = info
        node.report()
    }
    override fun equals(other: Any?) = other is AnchorGlassReport && other.info == info
    override fun hashCode() = info.hashCode()
}

internal class AnchorGlassReportNode(var info: AnchorGlass) : Modifier.Node(), ModifierLocalModifierNode {
    private var reportedTo: SceneAnchor? = null

    override fun onAttach() = report()

    override fun onDetach() {
        val a = reportedTo
        if (a != null && a.glass == info) a.glass = null
        reportedTo = null
    }

    fun report() {
        if (!isAttached) return
        val a = ModifierLocalSceneAnchor.current ?: return
        a.glass = info
        reportedTo = a
    }
}
