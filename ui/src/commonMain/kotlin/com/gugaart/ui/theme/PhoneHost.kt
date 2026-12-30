package com.gugaart.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.Flow








enum class HapticStyle { Selection, Light, Medium, Success }








enum class Distribution { Install, Sideload, AppStore, TestFlight, None }

@Immutable
data class PhoneHost(

    val systemBack: Boolean = true,

    val edgeBack: Boolean = false,

    val haptic: ((HapticStyle) -> Unit)? = null,

    val airPlay: (() -> Unit)? = null,




    val pipInPage: Boolean = false,
    val distribution: Distribution = Distribution.Install,

    val platformName: String = "安卓手机",

    val statusBarTaps: Flow<Unit>? = null,

    val onPictureRect: ((Rect?) -> Unit)? = null,
)

val LocalPhoneHost = staticCompositionLocalOf { PhoneHost() }


@Immutable
data class PhoneInsets(val top: Dp = 46.dp, val bottom: Dp = 18.dp, val left: Dp = 0.dp, val right: Dp = 0.dp)


val LocalPhoneInsets = staticCompositionLocalOf { PhoneInsets() }


fun PhoneHost.feel(style: HapticStyle) {
    haptic?.invoke(style)
}






fun coverScale(availableHeightDp: Float): Float {
    val full = 905f - 46f
    return when {
        availableHeightDp >= full -> 1f
        availableHeightDp >= 812f -> 0.96f + (availableHeightDp - 812f) * (1f - 0.96f) / (full - 812f)
        availableHeightDp >= 762f -> 0.86f + (availableHeightDp - 762f) * (0.96f - 0.86f) / (812f - 762f)
        else -> 0.86f
    }
}
