package com.gugugaga.ds.glass

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

/*
 * Adapted from liquid_glass_widgets (MIT, Copyright (c) 2024-2026 Sebastian Degenaar), https://github.com/sdegenaar/liquid_glass_widgets
 * @ v1.16.0, shaders/liquid_glass_render.frag (the body tone and the edge highlight, approximated), see native/NOTICE.
 */












internal fun DrawScope.drawPlate(sharp: ImageBitmap, cloud: ImageBitmap?, srcTopLeft: Offset, sx: Float, sy: Float, r: Float, m: GlassMaterial, theme: GlassTheme) {
    val path = roundRectPath(r)
    val bounds = Rect(0f, 0f, size.width, size.height)
    clipPath(path) {
        drawIntoCanvas { canvas ->
            if (m.opacity < 1f) canvas.saveLayer(bounds, Paint().apply { alpha = m.opacity })
            canvas.saveLayer(bounds, Paint().apply { colorFilter = ColorFilter.colorMatrix(ColorMatrix(GlassModel.toneMatrix(m))) })
            if (cloud != null && m.blur >= CLOUD_MIN_BLUR) {
                val f = cloud.width / sharp.width.toFloat()
                drawImageRegion(cloud, Offset(srcTopLeft.x * f, srcTopLeft.y * f), sx * f, sy * f, 1f)
            } else {
                drawImageRegion(sharp, srcTopLeft, sx, sy, 1f)
            }
            canvas.restore()
            drawRim(path, m)
            if (m.opacity < 1f) canvas.restore()
        }
    }
}

private fun DrawScope.drawImageRegion(img: ImageBitmap, srcTopLeft: Offset, sx: Float, sy: Float, alpha: Float) {
    drawImage(
        img,
        srcOffset = IntOffset(srcTopLeft.x.roundToInt(), srcTopLeft.y.roundToInt()),
        srcSize = IntSize((size.width * sx).roundToInt().coerceAtLeast(1), (size.height * sy).roundToInt().coerceAtLeast(1)),
        dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
        alpha = alpha,
    )
}

internal fun DrawScope.drawSolidPlate(r: Float, m: GlassMaterial, theme: GlassTheme) {
    val path = roundRectPath(r)
    clipPath(path) {
        drawPath(path, if (theme == GlassTheme.Dark) Color(0xF02A2A30) else Color(0xF0ECECF0))
        drawRim(path, m)
    }
}







internal fun DrawScope.drawDimPlate(r: Float, m: GlassMaterial, theme: GlassTheme) {
    val path = roundRectPath(r)
    clipPath(path) {
        drawPath(path, if (theme == GlassTheme.Dark) HIDDEN_PLATE_DARK else HIDDEN_PLATE_LIGHT)
        drawRim(path, m)
    }
}






internal fun DrawScope.drawLensRim(r: Float, m: GlassMaterial) {
    val path = roundRectPath(r)
    clipPath(path) { drawRim(path, m) }
}


internal val HIDDEN_PLATE_DARK = Color(0x9614141A)


internal val HIDDEN_PLATE_LIGHT = Color(0xB3ECECF0)

private fun DrawScope.roundRectPath(r: Float): Path = Path().apply {
    addRoundRect(RoundRect(0f, 0f, size.width, size.height, CornerRadius(r, r)))
}


private const val PLATE_EDGE = 0.6f


private const val RIM_STOPS = 37







private fun DrawScope.drawRim(path: Path, m: GlassMaterial) {
    val (lx, ly) = GlassModel.lightVector(m.lightAngle)
    val t = GlassModel.bevelPx(m, density)
    val tS = GlassModel.thicknessScale(t, density)
    val stops = Array(RIM_STOPS) { i ->
        val f = i / (RIM_STOPS - 1f)
        val a = f * 2.0 * PI
        val along = (cos(a) * lx + sin(a) * ly).toFloat()
        f to Color.White.copy(alpha = GlassModel.highlightMix(along, m, PLATE_EDGE, tS).coerceIn(0f, 1f))
    }
    val band = max(1f, 0.36f * t)
    drawPath(path, Brush.sweepGradient(*stops, center = center), style = Stroke(width = band))
    if (m.fresnel > 0f) {
        drawPath(path, Color.White.copy(alpha = (0.12f * m.fresnel).coerceIn(0f, 1f)), style = Stroke(width = 1.5f * density), blendMode = BlendMode.Plus)
    }
}
