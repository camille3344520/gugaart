package com.gugugaga.app.media

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import org.jetbrains.compose.resources.decodeToSvgPainter


internal actual fun rasterizeSvg(bytes: ByteArray, maxSide: Int): ImageBitmap? {
    val density = Density(1f)
    val painter = svgWithHexColors(bytes).decodeToSvgPainter(density)
    val intrinsic = painter.intrinsicSize
    if (!intrinsic.isSpecified || intrinsic.width < 1f || intrinsic.height < 1f) return null
    val k = minOf(1f, maxSide / maxOf(intrinsic.width, intrinsic.height))
    val w = (intrinsic.width * k).toInt().coerceAtLeast(1)
    val h = (intrinsic.height * k).toInt().coerceAtLeast(1)
    val bitmap = ImageBitmap(w, h)
    CanvasDrawScope().draw(density, LayoutDirection.Ltr, Canvas(bitmap), Size(w.toFloat(), h.toFloat())) {
        with(painter) { draw(Size(w.toFloat(), h.toFloat())) }
    }
    return bitmap
}

