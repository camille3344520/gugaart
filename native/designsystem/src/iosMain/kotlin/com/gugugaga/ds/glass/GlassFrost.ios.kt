package com.gugugaga.ds.glass

/*
 * Adapted from liquid_glass_widgets (MIT, Copyright (c) 2024-2026 Sebastian Degenaar), https://github.com/sdegenaar/liquid_glass_widgets
 * @ 62cca469, shaders/liquid_glass_render.frag (frostAt); see native/NOTICE.
 */


import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.asComposeRenderEffect
import org.jetbrains.skia.BlendMode
import org.jetbrains.skia.ColorFilter
import org.jetbrains.skia.ColorMatrix
import org.jetbrains.skia.FilterTileMode
import org.jetbrains.skia.ImageFilter
import org.jetbrains.skia.RuntimeEffect
import org.jetbrains.skia.RuntimeShaderBuilder

private val premulEffect: RuntimeEffect by lazy { RuntimeEffect.makeForShader(FROST_WEIGHT_PREMUL_SKSL) }
private val unpremulEffect: RuntimeEffect by lazy { RuntimeEffect.makeForShader(FROST_WEIGHT_UNPREMUL_SKSL) }


actual fun frostRenderEffect(sigmaPx: Float, opacity: Float, clamp: Float, weight: Float): RenderEffect? {
    if (sigmaPx <= 0.05f) return null
    val cloud: ImageFilter = if (frostIsWeighted(weight)) {
        val pre = RuntimeShaderBuilder(premulEffect).also { it.uniform("wp", frostWeightBase(weight), frostWeightSlope(weight)) }
        val weighted = ImageFilter.makeRuntimeShader(pre, "content", null)
        val blurred = ImageFilter.makeBlur(sigmaPx, sigmaPx, FilterTileMode.MIRROR, weighted, null)
        ImageFilter.makeRuntimeShader(RuntimeShaderBuilder(unpremulEffect), "content", blurred)
    } else {
        ImageFilter.makeBlur(sigmaPx, sigmaPx, FilterTileMode.MIRROR, null, null)
    }
    if (opacity >= 1f) return cloud.asComposeRenderEffect()
    var held: ImageFilter? = null
    if (clamp != 0f) {
        val shift = ColorFilter.makeMatrix(ColorMatrix(1f, 0f, 0f, 0f, -clamp, 0f, 1f, 0f, 0f, -clamp, 0f, 0f, 1f, 0f, -clamp, 0f, 0f, 0f, 1f, 0f))
        val shifted = ImageFilter.makeColorFilter(shift, cloud, null)
        held = ImageFilter.makeBlend(if (clamp > 0f) BlendMode.LIGHTEN else BlendMode.DARKEN, shifted, null, null)
    }
    val scale = ColorFilter.makeMatrix(ColorMatrix(1f, 0f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 0f, opacity.coerceAtLeast(0f), 0f))
    val cloudScaled = ImageFilter.makeColorFilter(scale, cloud, null)
    return ImageFilter.makeBlend(BlendMode.SRC_OVER, held, cloudScaled, null).asComposeRenderEffect()
}
