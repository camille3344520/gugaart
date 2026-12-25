package com.gugaart.ui.presswork

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.PaintingStyle
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.platform.LocalDensity
import com.gugaart.ui.theme.Guga
import com.gugaart.ui.theme.PressSpec
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random





@Composable
fun Modifier.paperStock(): Modifier {
    val fibres = rememberFibres()
    return drawBehind { drawRect(fibres) }
}

private val sheets = HashMap<Int, ShaderBrush>()

@Composable
private fun rememberFibres(): ShaderBrush {
    val density = LocalDensity.current.density
    val ink = Guga.colors.ink
    val side = (PressSpec.FIBRE_SHEET.value * density).roundToInt().coerceIn(64, 1024)
    return remember(side) { sheets.getOrPut(side) { ShaderBrush(ImageShader(fibreSheet(side, density, ink), TileMode.Repeated, TileMode.Repeated)) } }
}


private fun fibreSheet(side: Int, density: Float, ink: Color): ImageBitmap {
    val out = ImageBitmap(side, side)
    val canvas = Canvas(out)
    val rnd = Random(1897)
    val paint = Paint().apply {
        isAntiAlias = true
        style = PaintingStyle.Stroke
        strokeCap = StrokeCap.Round
    }
    repeat(PressSpec.FIBRE_COUNT) {
        val x = rnd.nextFloat() * side
        val y = rnd.nextFloat() * side
        val len = (PressSpec.FIBRE_MIN + rnd.nextFloat() * (PressSpec.FIBRE_MAX - PressSpec.FIBRE_MIN)) * density
        val turn = rnd.nextFloat() * 2f * PI.toFloat()
        val bend = (rnd.nextFloat() - 0.5f) * 1.7f
        paint.strokeWidth = (0.35f + rnd.nextFloat() * 0.45f) * density
        paint.color = ink.copy(alpha = PressSpec.FIBRE_ALPHA * (0.35f + rnd.nextFloat() * 0.65f))
        for (ox in -1..1) for (oy in -1..1) {
            val sx = x + ox * side
            val sy = y + oy * side
            if (sx < -len || sy < -len || sx > side + len || sy > side + len) continue
            canvas.drawPath(
                Path().apply {
                    moveTo(sx, sy)
                    quadraticTo(sx + cos(turn) * len * 0.5f, sy + sin(turn) * len * 0.5f, sx + cos(turn + bend) * len, sy + sin(turn + bend) * len)
                },
                paint,
            )
        }
    }
    return out
}
