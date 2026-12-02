package com.gugaart.ui.qr

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import kotlin.math.floor

private const val QUIET_ZONE = 4

@Composable
fun QrImage(
    text: String,
    modifier: Modifier = Modifier,
    dark: Color = Color.Black,
    light: Color = Color.White,
) {
    val matrix = remember(text) { QrCode.encode(text) }
    Canvas(
        modifier.layout { measurable, constraints ->
            val side = when {
                constraints.hasBoundedWidth && constraints.hasBoundedHeight ->
                    minOf(constraints.maxWidth, constraints.maxHeight)
                constraints.hasBoundedWidth -> constraints.maxWidth
                constraints.hasBoundedHeight -> constraints.maxHeight
                else -> 0
            }
            val w = side.coerceIn(constraints.minWidth, constraints.maxWidth)
            val h = side.coerceIn(constraints.minHeight, constraints.maxHeight)
            val placeable = measurable.measure(Constraints.fixed(w, h))
            layout(placeable.width, placeable.height) {
                placeable.place(0, 0)
            }
        },
    ) {
        val sidePx = floor(minOf(size.width, size.height)).toInt()
        if (sidePx <= 0) return@Canvas
        val squareX = floor((size.width - sidePx) * 0.5f)
        val squareY = floor((size.height - sidePx) * 0.5f)
        drawRect(
            color = light,
            topLeft = Offset(squareX, squareY),
            size = Size(sidePx.toFloat(), sidePx.toFloat()),
        )

        val grid = matrix.size + QUIET_ZONE * 2
        val cellPx = sidePx / grid
        if (cellPx <= 0) return@Canvas
        val totalQrPx = cellPx * grid
        val originX = squareX + (sidePx - totalQrPx) / 2
        val originY = squareY + (sidePx - totalQrPx) / 2
        val step = cellPx.toFloat()

        for (y in 0 until matrix.size) {
            val top = originY + (y + QUIET_ZONE) * step
            var x = 0
            while (x < matrix.size) {
                if (!matrix[x, y]) {
                    x++
                    continue
                }
                val start = x
                while (x < matrix.size && matrix[x, y]) x++
                drawRect(
                    color = dark,
                    topLeft = Offset(originX + (start + QUIET_ZONE) * step, top),
                    size = Size((x - start) * step, step),
                )
            }
        }
    }
}
