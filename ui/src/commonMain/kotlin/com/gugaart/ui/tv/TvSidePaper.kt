package com.gugaart.ui.tv

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.gugaart.ui.theme.Guga
import com.gugaart.ui.theme.PressSpec
import com.gugaart.ui.tv.detail.TvDetailSpec
import com.gugaart.ui.wide.Grain
import com.gugaart.ui.wide.LocalWideNav
import com.gugaart.ui.wide.level
import com.gugugaga.ds.glass.imageBitmapFromArgb
import com.gugugaga.ds.physics.LocalMotionPrefs
import kotlin.math.roundToInt


object TvSideSpec {

    const val TONE = 0.11f
}








@Composable
fun BoxScope.TvSidePanel(open: Boolean, scrim: Boolean = false, content: @Composable BoxScope.() -> Unit) {
    val reduced = LocalMotionPrefs.current.reducedMotion
    val at = animateFloatAsState(if (open) 1f else 0f, tween(PressSpec.SIDE_MS, easing = FastOutSlowInEasing), label = "tv-side")
    val on by remember { derivedStateOf { at.value > 0f } }
    val last = rememberGraphicsLayer()
    val drawn = remember { booleanArrayOf(false) }
    if (!open && !on) {
        drawn[0] = false
        return
    }
    val tone = LocalWideNav.current.tv.sideTone ?: TvServerSpec.PANEL
    if (scrim) {
        val paper = Guga.colors.paper
        Box(Modifier.fillMaxSize().drawBehind { drawRect(paper, alpha = TvSpec.SCRIM_ALPHA * at.value) })
    }
    val edge = rememberSideEdge(tone)
    val width = 1920.dp - TvDetailSpec.SIDE_LEFT
    Box(

        Modifier.align(Alignment.TopEnd).width(width + PressSpec.SIDE_FADE).fillMaxHeight().graphicsLayer { alpha = at.value }.drawBehind {
            val fade = edge.image.width.toFloat()
            drawRect(edge.brush, size = Size(fade, size.height))
            drawRect(tone, Offset(fade, 0f), Size(size.width - fade, size.height))
        },
    ) {
        Box(
            Modifier.align(Alignment.TopEnd).width(width).fillMaxHeight()
                .graphicsLayer { if (!reduced) translationX = PressSpec.SIDE_SHIFT.toPx() * (1f - at.value) }
                .drawWithContent {
                    if (open) {
                        last.record { this@drawWithContent.drawContent() }
                        drawn[0] = true
                    }
                    if (drawn[0]) drawLayer(last)
                }
                .testTag(if (open) "tv-side" else "tv-side-leaving"),
        ) { if (open) content() }
    }
}


private class SideEdge(val image: ImageBitmap) {
    val brush = ShaderBrush(ImageShader(image, TileMode.Clamp, TileMode.Repeated))
}

@Composable
private fun rememberSideEdge(tone: Color): SideEdge {
    val w = with(LocalDensity.current) { PressSpec.SIDE_FADE.toPx().roundToInt() }
    return remember(tone, w) { SideEdge(imageBitmapFromArgb(w, Grain.SIDE, sideEdge(tone.toArgb(), w, Grain.SIDE))) }
}


internal fun sideEdge(tone: Int, w: Int, h: Int): IntArray {
    val r = tone shr 16 and 0xFF
    val g = tone shr 8 and 0xFF
    val b = tone and 0xFF
    val out = IntArray(w * h)
    for (x in 0 until w) {
        val t = (x + 0.5f) / w
        val m = t * t * t * (t * (t * 6f - 15f) + 10f)
        for (y in 0 until h) {

            val n = Grain.at(x, y, m)
            out[y * w + x] = (level(m * 255f + n) shl 24) or (level(r + n) shl 16) or (level(g + n) shl 8) or level(b + n)
        }
    }
    return out
}
