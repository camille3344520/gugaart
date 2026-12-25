package com.gugugaga.ds.physics

import androidx.compose.animation.core.SpringSpec as ComposeSpring
import androidx.compose.animation.core.spring
import androidx.compose.ui.geometry.Rect









object MorphMotion {

    val GEOMETRY = PressConfig.INDICATOR_POSITION





    val GEOMETRY_TV = 1f to PressConfig.INDICATOR_LIFT.second


    val RESIZE = 0.9f to 260f


    val SWAP = 1f to 520f


    val REDUCED_FADE = 1f to 700f


    const val FROM_FADE_END = 0.4f


    const val TO_FADE_START = 0.5f


    const val ROW_GLASS_RAMP = 0.25f


    const val SWAP_SPLIT = 0.45f


    const val RECEDE_DIM = 0.30f
    const val RECEDE_DIM_TV = 0.25f
    const val RECEDE_SCALE = 0.97f


    const val PROGRESS_THRESHOLD = 0.001f

    fun geometrySpring(tv: Boolean): ComposeSpring<Float> = (if (tv) GEOMETRY_TV else GEOMETRY).let { spring(it.first, it.second, PROGRESS_THRESHOLD) }

    fun reducedSpring(): ComposeSpring<Float> = spring(REDUCED_FADE.first, REDUCED_FADE.second, PROGRESS_THRESHOLD)

    fun swapSpring(): ComposeSpring<Float> = spring(SWAP.first, SWAP.second, PROGRESS_THRESHOLD)


    fun resizeSpring(): ComposeSpring<Float> = spring(RESIZE.first, RESIZE.second, 0.5f)



    private fun clamp01(x: Float) = x.coerceIn(0f, 1f)


    fun fromAlpha(t: Float, reduced: Boolean): Float = if (reduced) 1f else 1f - clamp01(t / FROM_FADE_END)


    fun toAlpha(t: Float, reduced: Boolean, a: Float = t): Float = if (reduced) clamp01(a) else clamp01((t - TO_FADE_START) / (1f - TO_FADE_START))





    fun glassVisibility(t: Float, fromGlass: Boolean, reduced: Boolean, a: Float = t): Float = when {
        reduced -> clamp01(a)
        fromGlass -> clamp01(t / FROM_FADE_END)
        else -> clamp01(t / ROW_GLASS_RAMP)
    }


    fun materialT(t: Float, reduced: Boolean): Float = if (reduced) 1f else clamp01(t)


    fun rect(from: Rect, to: Rect, t: Float, reduced: Boolean): Rect {
        if (reduced) return to
        fun l(a: Float, b: Float) = a + (b - a) * t
        return Rect(l(from.left, to.left), l(from.top, to.top), l(from.right, to.right), l(from.bottom, to.bottom))
    }

    fun radius(from: Float, to: Float, t: Float, reduced: Boolean): Float = if (reduced) to else (from + (to - from) * t).coerceAtLeast(0f)


    data class Recede(val dim: Float, val scale: Float) {
        companion object {
            val None = Recede(0f, 1f)
        }
    }

    fun recede(t: Float, tv: Boolean, reduced: Boolean): Recede {
        if (reduced) return Recede.None
        val k = clamp01(t)
        return Recede(dim = (if (tv) RECEDE_DIM_TV else RECEDE_DIM) * k, scale = if (tv) 1f else 1f - (1f - RECEDE_SCALE) * k)
    }


    fun swapAlphas(k: Float): Pair<Float, Float> =
        (1f - clamp01(k / SWAP_SPLIT)) to clamp01((k - SWAP_SPLIT) / (1f - SWAP_SPLIT))
}
