package com.gugaart.ui.presswork

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.LayoutAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.platform.InspectorInfo
import com.gugaart.ui.theme.Guga
import com.gugaart.ui.theme.GugaColors
import com.gugaart.ui.theme.PressSpec
import kotlin.math.floor










@Stable
class InkRoll(internal val position: () -> Float) {
    internal var inks: List<Color?> by mutableStateOf(emptyList())
}

@Composable
fun rememberInkRoll(inks: List<Color?>, position: () -> Float): InkRoll {
    val roll = remember { InkRoll(position) }
    if (roll.inks != inks) roll.inks = inks
    return roll
}


internal data class Rolling(val left: Int, val right: Int, val done: Float)

internal fun rolling(position: Float, count: Int): Rolling {
    val p = position.coerceIn(0f, (count - 1).coerceAtLeast(0).toFloat())
    val i = floor(p).toInt()
    return Rolling(i, (i + 1).coerceAtMost((count - 1).coerceAtLeast(0)), smooth(PressSpec.ROLL_FROM, 1f - PressSpec.ROLL_FROM, p - i))
}


internal fun rollerAt(done: Float, line: Float): Float {
    val t = (done * (1f + PressSpec.ROLL_LINE_LAG) - PressSpec.ROLL_LINE_LAG * line.coerceIn(0f, 1f)).coerceIn(0f, 1f)
    return 1f - t
}


val LocalInkRoll = staticCompositionLocalOf<InkRoll?> { null }




@Composable
fun Modifier.inked(roll: InkRoll? = LocalInkRoll.current): Modifier {
    if (roll == null) return this
    val colors = Guga.colors
    return this then InkedElement(roll, colors)
}

private data class InkedElement(val roll: InkRoll, val colors: GugaColors) : ModifierNodeElement<InkedNode>() {
    override fun create() = InkedNode(roll, colors)

    override fun update(node: InkedNode) {
        node.roll = roll
        node.colors = colors
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "inked"
    }
}

private class InkedNode(var roll: InkRoll, var colors: GugaColors) : Modifier.Node(), DrawModifierNode, LayoutAwareModifierNode {
    private var coords: LayoutCoordinates? = null

    override fun onPlaced(coordinates: LayoutCoordinates) {
        coords = coordinates
    }

    override fun ContentDrawScope.draw() {
        val inks = roll.inks
        val spot = colors.spot
        val r = rolling(roll.position(), inks.size)
        val a = inks.getOrNull(r.left) ?: spot
        val b = inks.getOrNull(r.right) ?: spot
        val at = coords?.takeIf { it.isAttached }
        if (at == null || a == b || r.done <= 0f || r.done >= 1f) {
            val solid = if (r.done >= 1f) b else a

            if (solid == spot) drawContent() else over(Offset.Zero, 1f) { drawRect(solid, blendMode = BlendMode.SrcIn) }
            return
        }
        val root = at.findRootCoordinates()
        val here = root.localPositionOf(at, Offset.Zero)
        val w = root.size.width.toFloat()
        val line = (here.y + size.height / 2f) / root.size.height.coerceAtLeast(1)
        val x = rollerAt(r.done, line) * w - here.x
        val wet = PressSpec.ROLL_WET.toPx()
        val band = PressSpec.ROLL_BAND.toPx()

        if (x < size.width && x + band > 0f) clipRect(left = x.coerceAtLeast(-band), right = x + band, top = -band, bottom = size.height + band) {
            this@draw.over(Offset(PressSpec.MISREGISTER_X.toPx(), PressSpec.MISREGISTER_Y.toPx()), PressSpec.GHOST_ALPHA) {
                drawRect(Brush.horizontalGradient(listOf(a, a.copy(alpha = 0f)), x, x + band), Offset(-band, -band), size.copy(size.width + band * 2, size.height + band * 2), blendMode = BlendMode.SrcIn)
            }
        }

        val fresh = lerp(b, Color.White, PressSpec.WET_SHINE)
        val x0 = x - 0.5f
        over(Offset.Zero, 1f) {
            drawRect(
                Brush.horizontalGradient(0f to a, 0.5f to a, 0.5f to fresh, 1f to b, startX = x0 - wet, endX = x0 + wet),
                blendMode = BlendMode.SrcIn,
            )
        }
    }


    private inline fun ContentDrawScope.over(shift: Offset, alpha: Float, tint: ContentDrawScope.() -> Unit) {
        val room = PressSpec.ROLL_BAND.toPx()
        val canvas = drawContext.canvas
        canvas.saveLayer(Rect(-room, -room, size.width + room, size.height + room), Paint().apply { this.alpha = alpha })
        translate(shift.x, shift.y) { this@over.drawContent() }
        tint()
        canvas.restore()
    }
}
