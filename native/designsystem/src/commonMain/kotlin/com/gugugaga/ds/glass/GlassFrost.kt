package com.gugugaga.ds.glass

import androidx.compose.ui.graphics.RenderEffect
import com.kyant.backdrop.BackdropEffectScope
import com.kyant.backdrop.effects.effect
import kotlin.math.max

/*
 * Adapted from liquid_glass_widgets (MIT, Copyright (c) 2024-2026 Sebastian Degenaar), https://github.com/sdegenaar/liquid_glass_widgets
 * @ 62cca469, shaders/liquid_glass_render.frag (frostAt, :224-306) and lib/src/engine/liquid_glass_layer.dart (:896-987);
 * see native/NOTICE.
 */





















expect fun frostRenderEffect(sigmaPx: Float, opacity: Float, clamp: Float, weight: Float): RenderEffect?


internal fun frostIsWeighted(weight: Float): Boolean = weight != 1f && weight > 0f


internal fun frostWeightBase(weight: Float): Float = if (weight > 1f) 1f / weight else 1f
internal fun frostWeightSlope(weight: Float): Float = if (weight > 1f) 1f - 1f / weight else weight - 1f





internal const val FROST_WEIGHT_PREMUL_SKSL = """
uniform shader content;
uniform float2 wp;
half4 main(float2 xy) {
    half4 c = content.eval(xy);
    half3 rgb = c.a > 0.0 ? c.rgb / c.a : half3(0.0);
    half w = half(wp.x + wp.y * dot(rgb, half3(0.2126, 0.7152, 0.0722))) * c.a;
    return half4(rgb * w, w);
}
"""


internal const val FROST_WEIGHT_UNPREMUL_SKSL = """
uniform shader content;
half4 main(float2 xy) {
    half4 c = content.eval(xy);
    if (c.a < 0.004) return half4(0.0);
    return half4(clamp(c.rgb / c.a, 0.0, 1.0), 1.0);
}
"""

private data class FrostEffectKey(val sigmaPx: Float, val opacity: Float, val clamp: Float, val weight: Float)


private val frostEffects = HashMap<FrostEffectKey, RenderEffect?>()


fun BackdropEffectScope.frostEffect(sigmaPx: Float, opacity: Float, clamp: Float, weight: Float) {
    val e = frostEffects.getOrPut(FrostEffectKey(sigmaPx, opacity, clamp, weight)) { frostRenderEffect(sigmaPx, opacity, clamp, weight) } ?: return
    padding = max(padding, blurRadiusForSigma(sigmaPx))
    effect(e)
}
