package com.gugugaga.app.glasslab

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gugugaga.ds.components.PageBackdrops
import com.gugugaga.ds.glass.GlassBackend
import com.gugugaga.ds.glass.GlassScene
import com.gugugaga.ds.glass.LocalGlassHost
import com.gugugaga.ds.glass.MaterialName
import com.gugugaga.ds.glass.glass
import kotlinx.coroutines.delay







@Composable
fun PlayerGlassBench(backend: GlassBackend, budget: Int) {
    val frames = remember { List(8) { i -> frame(i) } }
    var index by remember { mutableIntStateOf(0) }
    var previous by remember { mutableStateOf<ImageBitmap?>(null) }
    var blend by remember { mutableFloatStateOf(1f) }
    LaunchedEffect(Unit) {
        while (true) {
            previous = frames[index]
            index = (index + 1) % frames.size
            for (s in 1..6) {
                blend = s / 6f
                delay(20)
            }
            previous = null
            delay(120 - 6 * 20L)
        }
    }
    GlassScene(
        backend = backend,
        backdrop = frames[index],
        modifier = Modifier.fillMaxSize(),
        backdropVisible = false,
        backdropPrevious = previous,
        backdropBlend = blend,
        liveBudget = budget,
    ) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val w = maxWidth
            val h = maxHeight
            val d = 44.dp


            val spots = listOf(
                16.dp to 12.dp,
                w - 16.dp - d * 4 - 36.dp to 12.dp, w - 16.dp - d * 3 - 24.dp to 12.dp, w - 16.dp - d * 2 - 12.dp to 12.dp, w - 16.dp - d to 12.dp,
                16.dp to h / 2 - d / 2, w - 16.dp - d to h / 2 - d / 2,
                16.dp to h - d * 2 - 24.dp, w - 16.dp - d to h - d * 2 - 24.dp,
                16.dp to h - d - 12.dp, 16.dp + d + 12.dp to h - d - 12.dp, 16.dp + d * 2 + 24.dp to h - d - 12.dp,
                w - 16.dp - d * 4 - 36.dp to h - d - 12.dp, w - 16.dp - d * 3 - 24.dp to h - d - 12.dp,
                w - 16.dp - d * 2 - 12.dp to h - d - 12.dp, w - 16.dp - d to h - d - 12.dp,
            )
            for ((x, y) in spots) Box(Modifier.offset(x, y).size(d).glass(MaterialName.Bar, 999.dp))
            val host = LocalGlassHost.current
            BasicText(
                "bench player · ${backend.name} · budget $budget · live ${host?.liveCount ?: 0}",
                Modifier.offset(w / 2 - 120.dp, h / 2 - 10.dp),
                style = TextStyle(color = Color.White, fontSize = 14.sp),
            )
        }
    }
}


private fun frame(i: Int): ImageBitmap = PageBackdrops.draw(128, 72) {
    val a = Color.hsv((i * 45f) % 360f, 0.55f, 0.85f)
    val b = Color.hsv((i * 45f + 140f) % 360f, 0.6f, 0.35f)
    drawRect(Brush.linearGradient(listOf(a, b), Offset.Zero, Offset(128f, 72f)))
    drawCircle(Color.White.copy(alpha = 0.8f), 14f, Offset(20f + i * 12f, 30f))
}
