package com.gugaart.ui.presswork

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.GraphicsContext
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.platform.InspectorInfo
import com.gugaart.ui.theme.PressSpec
import kotlinx.coroutines.launch





object SheetGhosts {
    private var node: SheetGhostNode? = null


    internal val hosted: Boolean get() = node != null

    internal fun leave(g: Ghost) = node?.leave(g) ?: g.release()

    internal fun attach(n: SheetGhostNode) {
        node = n
    }

    internal fun detach(n: SheetGhostNode) {
        if (node === n) node = null
    }


    @Composable
    fun Host() = Box(Modifier.fillMaxSize().then(GhostElement))
}


internal class Ghost(
    private val context: GraphicsContext,
    private val slip: GraphicsLayer,
    private val at: Offset,
    private val from: Float,
    private val sink: Float,
    private val shade: DrawScope.(Float) -> Unit,
) {
    var left = 1f

    fun draw(scope: DrawScope) = with(scope) {
        val p = from * left
        shade(p)
        slip.alpha = p
        slip.translationY = sink * (1f - p)
        translate(at.x, at.y) { drawLayer(slip) }
    }

    fun release() = context.releaseGraphicsLayer(slip)
}

private data object GhostElement : ModifierNodeElement<SheetGhostNode>() {
    override fun create() = SheetGhostNode()

    override fun update(node: SheetGhostNode) = Unit

    override fun InspectorInfo.inspectableProperties() {
        name = "sheetGhosts"
    }
}

internal class SheetGhostNode : Modifier.Node(), DrawModifierNode {
    private val leaving = ArrayList<Ghost>()

    override fun onAttach() = SheetGhosts.attach(this)

    override fun onDetach() {
        SheetGhosts.detach(this)
        leaving.forEach { it.release() }
        leaving.clear()
    }


    fun leave(g: Ghost) {
        leaving += g
        invalidateDraw()
        coroutineScope.launch {
            animate(1f, 0f, animationSpec = tween(PressSpec.SHEET_OUT_MS, easing = FastOutSlowInEasing)) { v, _ ->
                g.left = v
                invalidateDraw()
            }
            if (leaving.remove(g)) g.release()
            invalidateDraw()
        }
    }

    override fun ContentDrawScope.draw() {
        drawContent()
        for (g in leaving) g.draw(this)
    }
}
