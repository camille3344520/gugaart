package com.gugaart.ui.mascot

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.imageResource







@Composable
internal fun smallPicture(res: DrawableResource, size: Dp): Painter {
    val full = imageResource(res)
    val px = with(LocalDensity.current) { size.toPx() }
    return remember(full, px) { BitmapPainter(halvedFor(full, px)) }
}


internal fun halvedFor(full: ImageBitmap, px: Float): ImageBitmap {
    var b = full
    while (px > 0f && b.width >= px * 2 && b.width >= 2 && b.height >= 2) {
        val half = ImageBitmap(b.width / 2, b.height / 2)
        Canvas(half).drawImageRect(
            b,
            srcSize = IntSize(b.width, b.height),
            dstSize = IntSize(half.width, half.height),
            paint = Paint().apply { filterQuality = FilterQuality.Low },
        )
        b = half
    }
    return b
}
