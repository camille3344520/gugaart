package com.gugaart.ui.presswork

import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.gugaart.ui.theme.Guga
import com.gugaart.ui.theme.PressSpec
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt





@Composable
fun DotBloom(modifier: Modifier = Modifier) {
    val colors = Guga.colors
    Spacer(
        modifier.inked().drawWithCache {
            val k = min(1f, PressSpec.BLOOM_PX_PER_DP / density)
            val w = (size.width * k).roundToInt().coerceAtLeast(1)
            val h = (size.height * k).roundToInt().coerceAtLeast(1)
            val plate = dotPlate(w, h, PressSpec.BLOOM_PITCH.toPx() * k)
            onDrawBehind {
                drawImage(plate, IntOffset.Zero, IntSize(w, h), IntOffset.Zero, IntSize(size.width.roundToInt(), size.height.roundToInt()), alpha = PressSpec.BLOOM_ALPHA, colorFilter = ColorFilter.tint(colors.spot), filterQuality = FilterQuality.Medium)
            }
        },
    )
}


internal fun dotRadius(far: Float): Float = PressSpec.BLOOM_DOT * sqrt(1f - smooth(PressSpec.BLOOM_CORE, 1f, far))

private fun dotPlate(w: Int, h: Int, pitch: Float): ImageBitmap {
    val out = ImageBitmap(w, h)
    val c = Canvas(out)
    val paint = Paint().apply {
        isAntiAlias = true
        color = Color.White
    }
    val centre = Offset(w / 2f, h / 2f)
    var row = 0
    var y = pitch / 4f
    while (y < h) {
        var x = if (row % 2 == 0) pitch / 2f else 0f
        while (x < w) {
            val far = max(kotlin.math.abs(x - centre.x) / centre.x, kotlin.math.abs(y - centre.y) / centre.y).let { edge ->
                val round = (Offset((x - centre.x) / centre.x, (y - centre.y) / centre.y)).getDistance()
                (edge + round) / 2f
            }
            val r = dotRadius(far) * pitch
            if (r > 0.2f) c.drawCircle(Offset(x, y), r, paint)
            x += pitch
        }
        y += pitch / 2f
        row++
    }
    return out
}
