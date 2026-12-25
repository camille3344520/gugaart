package com.gugaart.ui.presswork

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.Dp
import com.gugaart.ui.theme.Guga
import com.gugaart.ui.theme.PressSpec
import com.gugugaga.ds.physics.PressConfig
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.ceil





@Composable
fun IssueBody(content: @Composable () -> Unit) {
    if (LocalIssueLayer.current?.landed != false) content()
}









@Composable
fun Modifier.typeset(order: Int, line: Dp = Dp.Unspecified, onArt: Boolean = false): Modifier {
    val layer = LocalIssueLayer.current ?: return this
    return if (layer.setting) this then TypesetElement(layer, order, line, onArt, Guga.colors.paper) else this
}

private data class TypesetElement(val layer: IssueLayer, val order: Int, val line: Dp, val onArt: Boolean, val paper: Color) : ModifierNodeElement<TypesetNode>() {
    override fun create() = TypesetNode(layer, order, line, onArt, paper)

    override fun update(node: TypesetNode) {
        node.line = line
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "typeset"
    }
}

private class TypesetNode(private val layer: IssueLayer, private val order: Int, var line: Dp, private val onArt: Boolean, private val paper: Color) : Modifier.Node(), DrawModifierNode {

    private var edge: Brush? = null
    private var edgePx = 0f
    private val mask = Paint()


    private var at by mutableFloatStateOf(-1f)

    override fun onAttach() {
        coroutineScope.launch {
            snapshotFlow { layer.p >= PressSpec.SET_FROM || layer.landed }.first { it }
            val wait = order * PressSpec.SET_BLOCK_STEP_MS
            var from = -1L
            while (true) {
                val now = withFrameNanos { it }
                if (from < 0L) from = now
                at = (now - from) / 1_000_000f - wait
                if (at >= DONE_MS) break
            }
        }
    }

    override fun ContentDrawScope.draw() {
        val t = at
        if (t >= DONE_MS) {
            drawContent()
            return
        }
        if (t <= 0f || size.height <= 0f) return
        val step = if (line == Dp.Unspecified) size.height else line.toPx()
        val lines = ceil(size.height / step).toInt().coerceIn(1, PressSpec.SET_MAX_LINES)
        val w = PressSpec.SET_EDGE.toPx()
        if (edge == null || edgePx != w) {
            edgePx = w
            edge = Brush.horizontalGradient(colorStops = meltStops(paper, 0f, 1f), startX = 0f, endX = w)
        }
        if (onArt) {

            drawContext.canvas.saveLayer(Rect(-w, -step, size.width + w, size.height + step), mask)
            drawContent()
            for (k in 0 until lines) unset(t, k, step, lines, w, BlendMode.DstOut)
            drawContext.canvas.restore()
        } else {
            drawContent()
            for (k in 0 until lines) unset(t, k, step, lines, w, BlendMode.SrcOver)
        }
    }


    private fun DrawScope.unset(t: Float, k: Int, step: Float, lines: Int, w: Float, blend: BlendMode) {
        val u = PressConfig.EaseOut.transform(((t - k * PressSpec.SET_LINE_STEP_MS) / PressSpec.SET_LINE_MS).coerceIn(0f, 1f))
        if (u >= 1f) return
        val top = if (k == 0 && onArt) -step else k * step
        val bottom = if (k < lines - 1) (k + 1) * step else if (onArt) size.height + step else size.height
        val right = size.width + if (onArt) w else 0f
        val x = -w + (right + w) * u
        val brush = edge ?: return
        translate(left = x) { drawRect(brush, Offset(0f, top), Size(minOf(w, right - x), bottom - top), blendMode = blend) }
        if (x + w < right) drawRect(paper, Offset(maxOf(x + w, if (onArt) -w else 0f), top), Size(right - maxOf(x + w, if (onArt) -w else 0f), bottom - top), blendMode = blend)
    }

    private companion object {
        val DONE_MS = (PressSpec.SET_LINE_MS + PressSpec.SET_MAX_LINES * PressSpec.SET_LINE_STEP_MS).toFloat()
    }
}
