package com.gugugaga.ds.glass

import androidx.compose.runtime.compositionLocalOf








val LocalGlassStrength = compositionLocalOf { 1f }

fun GlassMaterial.withStrength(strength: Float): GlassMaterial {
    if (strength == 1f) return this
    val s = strength.coerceIn(0.5f, 1.5f)
    return copy(blur = blur * s, saturation = if (saturation > 1f) 1f + (saturation - 1f) * s else saturation)
}





val LocalGlassLegibility = compositionLocalOf { true }


val LocalGlassBackerCurve = compositionLocalOf<BackerCurve?> { null }
