package com.gugugaga.danmaku.render

import androidx.compose.ui.text.TextStyle
import com.gugugaga.danmaku.settings.DanmakuEffect
import kotlin.math.max
import kotlin.math.min


















data class DanmakuLook(

    val style: TextStyle,

    val effect: DanmakuEffect = DanmakuEffect.Shadow,

    val outlineWidthDp: Double = 1.0,

    val shadowStrength: Double = 0.6,
) {

    val key: String get() = "${style.fontFamily}/${style.fontWeight}/${effect.id}/$outlineWidthDp/$shadowStrength"

    companion object {

        val Plain = DanmakuLook(TextStyle.Default)
    }
}















fun outlineWidthDevicePx(widthDp: Double, fontPx: Double, scale: Double): Double {
    if (widthDp <= 0.0 || fontPx <= 0.0 || scale <= 0.0) return 0.0
    val requested = widthDp * scale
    val cap = max(0.75, fontPx * scale / 16.0)
    return min(requested, cap)
}






fun outlineCapDp(fontPx: Double, scale: Double): Double {
    if (fontPx <= 0.0 || scale <= 0.0) return 3.0
    return max(0.75 / scale, fontPx / 16.0)
}














class ShadowLayers(

    val haloSpreadPx: Double,
    val haloBlurPx: Double,
    val haloAlpha: Float,
    val dropBlurPx: Double,
    val dropOffsetPx: Double,
    val dropAlpha: Float,
)


fun shadowLayers(fontPx: Double, scale: Double, strength: Double): ShadowLayers {
    val s = min(1.0, max(0.0, strength))
    if (fontPx <= 0.0 || scale <= 0.0) return ShadowLayers(0.0, 0.0, 0f, 0.0, 0.0, 0f)
    val h = fontPx * scale
    return ShadowLayers(
        haloSpreadPx = max(0.75, h / 26.0),
        haloBlurPx = max(1.0, h / 18.0),
        haloAlpha = (0.9 * s).toFloat(),
        dropBlurPx = max(1.0, h / 10.0),
        dropOffsetPx = max(1.0, h / 20.0),
        dropAlpha = (0.7 * s).toFloat(),
    )
}






fun glyphPadDevicePx(fontPx: Double, scale: Double, look: DanmakuLook, shadowLayers: Int, shadowStrength: Double = look.shadowStrength): Double {
    if (fontPx <= 0.0 || scale <= 0.0) return 0.0
    val outline = if (look.effect.hasOutline) outlineWidthDevicePx(look.outlineWidthDp, fontPx, scale) * 2.0 + 1.0 else 0.0
    val sh = if (shadowLayers > 0) shadowLayers(fontPx, scale, shadowStrength) else null
    val shadow = when {
        sh == null -> 0.0
        shadowLayers >= 2 -> max(sh.haloSpreadPx + sh.haloBlurPx, sh.dropBlurPx + sh.dropOffsetPx) + 1.0
        else -> sh.haloSpreadPx + sh.haloBlurPx + 1.0
    }
    return max(outline, shadow) + 2.0 * scale
}