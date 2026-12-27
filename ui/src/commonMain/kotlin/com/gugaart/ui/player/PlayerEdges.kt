package com.gugaart.ui.player

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.systemGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.dp
import com.gugaart.ui.theme.LocalPhoneHost
import com.gugugaga.app.player.GestureMath
import kotlin.math.abs


enum class ScreenEdge { Left, Top, Right, Bottom }





@Immutable
data class SystemEdges(val left: Float, val top: Float, val right: Float, val bottom: Float, val backLeft: Boolean, val backRight: Boolean, val reach: Float) {

    fun at(x: Float, y: Float, width: Float, height: Float): ScreenEdge? = when {
        x < left -> ScreenEdge.Left
        x >= width - right -> ScreenEdge.Right
        y < top -> ScreenEdge.Top
        y >= height - bottom -> ScreenEdge.Bottom
        else -> null
    }


    fun goesBack(from: ScreenEdge?, moved: Offset): Boolean = abs(moved.x) > abs(moved.y) && when (from) {
        ScreenEdge.Left -> backLeft && moved.x >= reach
        ScreenEdge.Right -> backRight && -moved.x >= reach
        else -> false
    }

    companion object {
        val None = SystemEdges(0f, 0f, 0f, 0f, backLeft = false, backRight = false, reach = Float.POSITIVE_INFINITY)


        val LEAST = 24.dp
        val REACH = 40.dp
    }
}


internal val LocalSystemEdgesPreview = staticCompositionLocalOf<SystemEdges?> { null }


@Composable
internal fun rememberSystemEdges(): SystemEdges {
    LocalSystemEdgesPreview.current?.let { return it }
    if (!LocalPhoneHost.current.systemBack) return SystemEdges.None
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    val insets = WindowInsets.systemGestures
    val left = insets.getLeft(density, direction)
    val right = insets.getRight(density, direction)
    val least = with(density) { SystemEdges.LEAST.toPx() }
    return SystemEdges(
        maxOf(left.toFloat(), least), maxOf(insets.getTop(density).toFloat(), least), maxOf(right.toFloat(), least), maxOf(insets.getBottom(density).toFloat(), least),
        backLeft = left > 0, backRight = right > 0, reach = with(density) { SystemEdges.REACH.toPx() },
    )
}


internal class TouchPlace {
    var at: LayoutCoordinates? = null

    fun edge(p: Offset, edges: SystemEdges): ScreenEdge? {
        val here = at?.takeIf { it.isAttached } ?: return null
        val root = here.findRootCoordinates()
        val w = root.localPositionOf(here, p)
        return edges.at(w.x, w.y, root.size.width.toFloat(), root.size.height.toFloat())
    }
}





@Composable
internal fun Modifier.systemEdgeBack(edges: SystemEdges, onBack: () -> Unit): Modifier {
    val edgesNow = rememberUpdatedState(edges)
    val backNow = rememberUpdatedState(onBack)
    val place = remember { TouchPlace() }
    return onPlaced { place.at = it }.pointerInput(place) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = true)
            if (down.type != PointerType.Touch) return@awaitEachGesture
            val from = place.edge(down.position, edgesNow.value)?.takeIf { it == ScreenEdge.Left || it == ScreenEdge.Right } ?: return@awaitEachGesture
            var sliding = false
            while (true) {
                val ev = awaitPointerEvent()
                val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                if (ch.isConsumed || ev.changes.size > 1) break
                val moved = ch.position - down.position
                if (!ch.pressed) {
                    if (edgesNow.value.goesBack(from, moved)) {
                        ch.consume()
                        backNow.value()
                    }
                    break
                }

                if (!sliding && ch.uptimeMillis - down.uptimeMillis >= GestureMath.LONG_PRESS_MS) break
                if (!sliding && moved.getDistance() > viewConfiguration.touchSlop) sliding = true
            }
        }
    }
}
