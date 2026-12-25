package com.gugugaga.app.ui

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp











object ChromeFade {

    val STATUS_PHONE_FALLBACK: Dp = 24.dp


    const val STATUS_TOP_ALPHA: Float = 0.55f





    val BAR_SOLID: Dp = 0.dp
    val BAR_END: Dp = 20.dp


    private val hidden = mutableStateOf(false)
    var hiddenForTest: Boolean
        get() = hidden.value
        set(v) { hidden.value = v }



    private val forced = mutableStateOf<Float?>(null)
    var desktopBarFadeForTest: Float?
        get() = forced.value
        set(v) { forced.value = v }
}











fun Modifier.fadeUnderDesktopBar(amount: Float): Modifier {
    if (amount <= 0.001f) return this
    return this
        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithContent {
            drawContent()
            if (ChromeFade.hiddenForTest) return@drawWithContent
            val solid = ChromeFade.BAR_SOLID.toPx().coerceAtLeast(0f)
            val end = ChromeFade.BAR_END.toPx().coerceIn(1f, size.height.coerceAtLeast(1f))
            val keep = (1f - amount).coerceIn(0f, 1f)
            val p0 = (solid / end).coerceIn(0f, 1f)
            val stops = if (p0 > 0.001f) arrayOf(0f to Color.Black.copy(alpha = keep), p0 to Color.Black.copy(alpha = keep), 1f to Color.Black)
            else arrayOf(0f to Color.Black.copy(alpha = keep), 1f to Color.Black)
            drawRect(
                Brush.verticalGradient(*stops, startY = 0f, endY = end),
                size = Size(size.width, end),
                blendMode = BlendMode.DstIn,
            )
        }
}






fun Modifier.fadeUnderStatusBar(band: Dp, amount: Float): Modifier {
    if (amount <= 0.001f) return this
    return this
        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithContent {
            drawContent()
            if (ChromeFade.hiddenForTest) return@drawWithContent
            val end = band.toPx().coerceIn(1f, size.height.coerceAtLeast(1f))
            val stops = ArrayList<Pair<Float, Color>>(9)
            for (i in 0..8) {
                val t = i / 8f
                val keep = 1f - amount * (1f - ChromeFade.STATUS_TOP_ALPHA) * (1f - t * t * (3f - 2f * t))
                stops += t to Color.Black.copy(alpha = keep)
            }
            drawRect(
                Brush.verticalGradient(*stops.toTypedArray(), startY = 0f, endY = end),
                size = Size(size.width, end),
                blendMode = BlendMode.DstIn,
            )
        }
}
