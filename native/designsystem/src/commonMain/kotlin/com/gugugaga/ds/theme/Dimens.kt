package com.gugugaga.ds.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp





enum class UiMode { Phone, Desktop, Tv }






@Immutable
data class Dimens(
    val mode: UiMode,
    val rem: Dp,

    val rScale: Float,
    val ctlH: Dp,
    val ctlHSm: Dp,
    val ctlHLg: Dp,
    val barH: Dp,
    val pagePad: Dp,
    val wallGap: Dp,
    val wallPad: Dp,

    val minTouch: Dp,
    val posterW: Dp,
    val thumbW: Dp,

    val wallMinCover: Dp,
    val wallMinBackdrop: Dp,

    val safeX: Dp,
    val safeY: Dp,
) {
    fun r(x: Float): Dp = rem * x
    fun r(x: Double): Dp = rem * x.toFloat()


    val space1: Dp get() = r(0.25f)
    val space2: Dp get() = r(0.5f)
    val space3: Dp get() = r(0.75f)
    val space4: Dp get() = r(1f)
    val space5: Dp get() = r(1.5f)
    val space6: Dp get() = r(2f)
    val space7: Dp get() = r(3f)
    val space8: Dp get() = r(4f)


    val radiusXs: Dp get() = r(0.5625f * rScale)
    val radiusSm: Dp get() = r(0.875f * rScale)
    val radiusMd: Dp get() = r(1.125f * rScale)
    val radiusLg: Dp get() = r(1.5f * rScale)
    val radiusXl: Dp get() = r(1.75f * rScale)


    val wallGapY: Dp get() = wallGap * 1.45f
    val icon: Dp get() = r(1.25f)
    val isTv: Boolean get() = mode == UiMode.Tv
    val isPhone: Boolean get() = mode == UiMode.Phone








    val indicatorRestsAsLens: Boolean get() = isPhone || isTv || mode == UiMode.Desktop

    companion object {
        fun of(mode: UiMode, windowWidth: Dp = 1440.dp, windowHeight: Dp = 900.dp): Dimens {
            val rem = if (mode == UiMode.Tv) windowWidth * (30f / 1920f) else 16.dp
            fun r(x: Float) = rem * x
            return when (mode) {
                UiMode.Phone -> Dimens(
                    mode, rem, 1f, ctlH = r(2.75f), ctlHSm = r(2.25f), ctlHLg = r(3f), barH = r(3.25f), pagePad = r(1f),
                    wallGap = r(0.625f), wallPad = r(0.75f), minTouch = 44.dp, posterW = r(7.75f), thumbW = r(13f),
                    wallMinCover = r(8.75f), wallMinBackdrop = r(14.5f), safeX = 0.dp, safeY = 0.dp,
                )
                UiMode.Desktop -> Dimens(
                    mode, rem, 1f, ctlH = r(2.5f), ctlHSm = r(2f), ctlHLg = r(3f), barH = r(3.5f), pagePad = r(1.5f),
                    wallGap = r(0.875f), wallPad = r(1f), minTouch = 0.dp, posterW = r(9.5f), thumbW = r(16f),
                    wallMinCover = r(12.5f), wallMinBackdrop = r(18.5f), safeX = 0.dp, safeY = 0.dp,
                )
                UiMode.Tv -> Dimens(
                    mode, rem, 0.62f, ctlH = r(2.5f), ctlHSm = r(2.1f), ctlHLg = r(3f), barH = r(3.25f), pagePad = r(1.5f),
                    wallGap = r(0.5f), wallPad = r(0.75f), minTouch = r(2f), posterW = r(7.25f), thumbW = r(12.5f),
                    wallMinCover = r(7.2f), wallMinBackdrop = r(9f), safeX = windowWidth * 0.05f, safeY = windowHeight * 0.05f,
                )
            }
        }
    }
}
