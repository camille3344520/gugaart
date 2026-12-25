package com.gugaart.ui.wide

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import com.gugaart.ui.components.CoverFlowState
import kotlin.math.abs






fun Modifier.twinRule(ink: Color, thick: Dp, gap: Dp, thin: Dp): Modifier = drawBehind {
    drawRect(ink, size = Size(size.width, thick.toPx()))
    drawRect(ink, Offset(0f, (thick + gap).toPx()), Size(size.width, thin.toPx()))
}





fun Modifier.withCover(flow: CoverFlowState, reach: Dp): Modifier = graphicsLayer {
    val d = (flow.position - flow.settled).coerceIn(-0.5f, 0.5f)
    alpha = (1f - abs(d) * 2.2f).coerceIn(0f, 1f)
    translationX = -d * reach.toPx()
}
