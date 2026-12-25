package com.gugugaga.ds.glass

/*
 * Adapted from liquid_glass_widgets (MIT, Copyright (c) 2024-2026 Sebastian Degenaar), https://github.com/sdegenaar/liquid_glass_widgets
 * @ 62cca469, shaders/liquid_glass_render.frag (frostAt); see native/NOTICE.
 */

import android.graphics.BlendMode
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.asComposeRenderEffect
import android.graphics.RenderEffect as AndroidRenderEffect





actual fun frostRenderEffect(sigmaPx: Float, opacity: Float, clamp: Float, weight: Float): RenderEffect? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || sigmaPx <= 0.05f) return null
    val radius = blurRadiusForSigma(sigmaPx)
    val cloud: AndroidRenderEffect = if (frostIsWeighted(weight) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        val pre = RuntimeShader(FROST_WEIGHT_PREMUL_SKSL).also { it.setFloatUniform("wp", frostWeightBase(weight), frostWeightSlope(weight)) }
        val weighted = AndroidRenderEffect.createRuntimeShaderEffect(pre, "content")
        val blurred = AndroidRenderEffect.createBlurEffect(radius, radius, weighted, Shader.TileMode.MIRROR)
        AndroidRenderEffect.createChainEffect(AndroidRenderEffect.createRuntimeShaderEffect(RuntimeShader(FROST_WEIGHT_UNPREMUL_SKSL), "content"), blurred)
    } else {
        AndroidRenderEffect.createBlurEffect(radius, radius, Shader.TileMode.MIRROR)
    }
    if (opacity >= 1f) return cloud.asComposeRenderEffect()
    var held: AndroidRenderEffect = AndroidRenderEffect.createOffsetEffect(0f, 0f)
    if (clamp != 0f) {
        val shift = ColorMatrixColorFilter(ColorMatrix(floatArrayOf(1f, 0f, 0f, 0f, -clamp * 255f, 0f, 1f, 0f, 0f, -clamp * 255f, 0f, 0f, 1f, 0f, -clamp * 255f, 0f, 0f, 0f, 1f, 0f)))
        val shifted = AndroidRenderEffect.createColorFilterEffect(shift, cloud)
        held = AndroidRenderEffect.createBlendModeEffect(shifted, held, if (clamp > 0f) BlendMode.LIGHTEN else BlendMode.DARKEN)
    }
    val scale = ColorMatrixColorFilter(ColorMatrix(floatArrayOf(1f, 0f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 0f, opacity.coerceAtLeast(0f), 0f)))
    val cloudScaled = AndroidRenderEffect.createColorFilterEffect(scale, cloud)
    return AndroidRenderEffect.createBlendModeEffect(held, cloudScaled, BlendMode.SRC_OVER).asComposeRenderEffect()
}
