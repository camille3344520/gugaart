package com.gugugaga.app.player

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import kotlin.math.abs
import kotlin.math.roundToInt









@Composable
fun VideoSurface(engine: PlayerEngine?, modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit = {}) {
    val density = LocalDensity.current.density
    val last = remember { mutableStateOf<Pair<Boolean, VideoRect?>>(false to null) }

    LaunchedEffect(engine) {
        val (known, rect) = last.value
        if (known) engine?.setViewport(rect)
    }
    Box(
        modifier.onGloballyPositioned { c ->
            val r = holeOf(c, density)
            if (last.value != (true to r)) {
                last.value = true to r
                engine?.setViewport(r)
            }
        },
        content = content,
    )
}


internal fun holeOf(c: LayoutCoordinates, density: Float): VideoRect? {
    val b = c.boundsInWindow()
    val root = c.findRootCoordinates().size
    val full = abs(b.left) <= 1f && abs(b.top) <= 1f && abs(b.right - root.width) <= 1f && abs(b.bottom - root.height) <= 1f
    if (full) return null
    return VideoRect(
        x = (b.left / density).roundToInt(),
        y = (b.top / density).roundToInt(),
        w = (b.width / density).roundToInt(),
        h = (b.height / density).roundToInt(),
    )
}
