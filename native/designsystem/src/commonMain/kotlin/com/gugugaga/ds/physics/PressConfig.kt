package com.gugugaga.ds.physics

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.SpringSpec as ComposeSpring
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf























object PressConfig {

    const val GROW_DP = 4f
    const val GROW_CAP = 0.06f
    const val MAX_TRAVEL_DP = 16f


    const val NATIVE_PRESS_GROWTH_DP = 17f


    const val CARD_GROW_DP = 8f
    const val CARD_GROW_CAP = 0.03f
    const val CARD_MIN_SIDE_DP = 120f



    const val SPRING_DAMPING = 0.5f
    const val SPRING_STIFFNESS = 300f


    const val PRESS_IN_DAMPING = 0.75f

    const val PRESS_IN_STIFFNESS = 631.7f

    const val PRESS_OUT_DAMPING = 0.55f

    const val PRESS_OUT_STIFFNESS = 503.6f

    const val DRAG_SLOPE = 0.05f
    const val DRAG_STRETCH_DP = 4f
    const val DRAG_STRETCH_CAP = 0.06f
    const val TOUCH_SLOP_DP = 12f


    const val HIGHLIGHT_BASE = 0.08f
    const val HIGHLIGHT_SPOT = 0.15f
    const val HIGHLIGHT_FALLBACK = 0.25f
    const val HIGHLIGHT_RADIUS = 1.5f
    const val HIGHLIGHT_INNER_STOP = 0.5f
    const val HIGHLIGHT_REDUCED = 0.15f


    const val HIGHLIGHT_K_PROMINENT = 2.6f


    const val HIGHLIGHT_K_LIGHT_GHOST = 1.3f


    const val TABBAR_GROW_DP = 16f
    const val TABBAR_DAMPING = 1f
    const val TABBAR_STIFFNESS = 1000f
    const val TABBAR_CONTENT_SCALE = 1.25f



    val INDICATOR_POSITION = 0.85f to 322.3f
    val INDICATOR_SETTLE = 1f to 300f
    val INDICATOR_VELOCITY = 0.5f to 300f
    const val VELOCITY_DIVISOR_TABS = 10f
    const val VELOCITY_DIVISOR_TOGGLE = 50f


    val INDICATOR_LIFT = 0.85f to 438.65f

    const val INDICATOR_SETTLED_WITHIN = 0.05f

    const val INDICATOR_EXPAND_X_DP = 11f

    const val INDICATOR_EXPAND_SEGMENTED_X_DP = 12f

    const val INDICATOR_EXPAND_Y_DP = 8f

    const val INDICATOR_PILL_FADE = 0.15f





    const val THUMB_LENS_EXPAND_DP = 4f

    const val INDICATOR_PROXIMITY_NEAR = 0.52f
    const val INDICATOR_PROXIMITY_SPAN = 0.36f



    const val JELLY_SQUASH = 0.08f

    const val JELLY_STRETCH = 0.048f

    const val JELLY_MAX_V = 5f



    const val INDICATOR_PRESSED_SCALE = 78f / 56f
    const val INDICATOR_SOFT_SCALE = 1.12f
    val INDICATOR_PRESS = 1f to 1000f
    val INDICATOR_SCALE_X = 0.6f to 250f
    val INDICATOR_SCALE_Y = 0.7f to 250f
    const val SQUISH_X = 0.75f
    const val SQUISH_Y = 0.25f
    const val SQUISH_CLAMP = 0.2f


    const val RELEASE_WITHIN = 0.025f


    const val GUARD_MS = 10_000L
    const val GROUP_NUDGE_DP = 1.5f


    const val FOCUS_RING_DP = 2f
    const val FOCUS_RING_TV_DP = 4f
    const val FOCUS_GLOW_DP = 18f
    const val FOCUS_GLOW_TV_DP = 36f
    const val FOCUS_SCALE_TV = 1.06f
    const val FOCUS_MS = 180


    val EaseSpring = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)


    val EaseLiquid = CubicBezierEasing(0.34f, 1.56f, 0.64f, 1f)


    val EaseOut = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)


    val EaseApple = CubicBezierEasing(0.25f, 0.1f, 0.25f, 1f)


    const val DUR_FAST = 140
    const val DUR_BASE = 240
    const val DUR_SLOW = 480

    fun <T> pressSpring(threshold: T? = null): ComposeSpring<T> = spring(SPRING_DAMPING, SPRING_STIFFNESS, threshold)
    fun <T> pressInSpring(threshold: T? = null): ComposeSpring<T> = spring(PRESS_IN_DAMPING, PRESS_IN_STIFFNESS, threshold)
    fun <T> pressOutSpring(threshold: T? = null): ComposeSpring<T> = spring(PRESS_OUT_DAMPING, PRESS_OUT_STIFFNESS, threshold)
    fun <T> zk(p: Pair<Float, Float>, threshold: T? = null): ComposeSpring<T> = spring(p.first, p.second, threshold)


    fun spec(p: Pair<Float, Float>): SpringSpec = SpringSpec(p.second.toDouble(), p.first.toDouble())
}


enum class PressKind { Button, Card, TabBar, Auto }





@Immutable
data class MotionPrefs(
    val tv: Boolean = false,
    val reducedMotion: Boolean = false,
    val lowPerf: Boolean = false,
)

val LocalMotionPrefs = staticCompositionLocalOf { MotionPrefs() }


data class PressGrowth(val gx: Float, val gy: Float, val kind: PressKind)

fun pressGrowth(w: Float, h: Float, kind: PressKind = PressKind.Auto): PressGrowth {
    val k = when (kind) {
        PressKind.Auto -> if (minOf(w, h) > PressConfig.CARD_MIN_SIDE_DP) PressKind.Card else PressKind.Button
        else -> kind
    }
    return when (k) {
        PressKind.Card -> {
            val g = minOf(PressConfig.CARD_GROW_DP / maxOf(1f, w), PressConfig.CARD_GROW_CAP)
            PressGrowth(g, g, k)
        }
        PressKind.TabBar -> {
            val g = PressConfig.TABBAR_GROW_DP / maxOf(1f, w)
            PressGrowth(g, g, k)
        }
        else -> {

            val g = PressConfig.NATIVE_PRESS_GROWTH_DP / maxOf(1f, w, h)
            PressGrowth(g, g, k)
        }
    }
}
