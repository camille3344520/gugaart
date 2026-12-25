package com.gugaart.ui.presswork

import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.util.lerp
import com.gugaart.ui.theme.PressSpec
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin







@Immutable
data class TurnFrame(
    val scale: Float,
    val x: Float,
    val y: Float,
    val clip: Rect,
    val plate: Rect,
    val plateAlpha: Float,
    val hinge: Float,
    val veil: Float,
)

internal fun lerpRect(a: Rect, b: Rect, t: Float): Rect =
    Rect(lerp(a.left, b.left, t), lerp(a.top, b.top, t), lerp(a.right, b.right, t), lerp(a.bottom, b.bottom, t))


internal fun smooth(from: Float, to: Float, x: Float): Float {
    val t = ((x - from) / (to - from)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}







fun turnFrame(p: Float, slot: Rect, visible: Rect, hero: Rect, page: Size, pull: Offset = Offset.Zero): TurnFrame {
    val open = p.coerceAtMost(1f)
    val full = Rect(0f, 0f, page.width, page.height)
    val plate = lerpRect(slot, hero, open).translate(pull)

    val scale = max(plate.width / hero.width, plate.height / hero.height)
    val x = plate.center.x - hero.center.x * scale
    val y = plate.top - hero.top * scale
    val t = open.coerceIn(0f, 1f)
    val side = lerpRect(visible, full, open)

    val bottom = lerp(visible.bottom, full.bottom, if (open <= 0f) open else (open / PressSpec.UNROLL_FULL).coerceAtMost(1f).pow(PressSpec.UNROLL_LAG))
    val clip = Rect(side.left, side.top, side.right, max(bottom, side.top)).translate(pull)
    val lift = sin(PI * t).toFloat()
    return TurnFrame(
        scale = scale,
        x = x,
        y = y,
        clip = clip,
        plate = plate,
        plateAlpha = 1f - smooth(PressSpec.PLATE_FROM, PressSpec.PLATE_TO, t),
        hinge = PressSpec.HINGE_DEG * lift,
        veil = PressSpec.VEIL * smooth(0f, 0.9f, t),
    )
}
