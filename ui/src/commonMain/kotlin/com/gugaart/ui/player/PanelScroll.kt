package com.gugaart.ui.player

import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.withSaveLayer
import androidx.compose.ui.unit.dp


@Composable
internal fun Modifier.panelScroll(): Modifier {
    val state = rememberScrollState()
    return softEnds(state).verticalScroll(state)
}





internal fun Modifier.softEnds(list: ScrollableState): Modifier = drawWithContent {
    val above = list.canScrollBackward
    val below = list.canScrollForward
    if (!above && !below) {
        drawContent()
        return@drawWithContent
    }

    val out = 24.dp.toPx()
    val fade = 28.dp.toPx().coerceAtMost(size.height / 4)
    val wide = Size(size.width + 2 * out, fade)
    drawContext.canvas.withSaveLayer(Rect(-out, 0f, size.width + out, size.height), Paint()) {
        this@drawWithContent.drawContent()
        if (above) drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black), 0f, fade), Offset(-out, 0f), wide, blendMode = BlendMode.DstIn)
        if (below) drawRect(Brush.verticalGradient(listOf(Color.Black, Color.Transparent), size.height - fade, size.height), Offset(-out, size.height - fade), wide, blendMode = BlendMode.DstIn)
    }
}
