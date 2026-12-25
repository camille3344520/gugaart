package com.gugaart.ui.presswork

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import com.gugaart.ui.theme.Guga
import com.gugaart.ui.theme.PressSpec
import com.gugugaga.ds.physics.LocalMotionPrefs
import com.gugugaga.ds.physics.PressConfig
import com.gugugaga.ds.theme.UiMode





@Composable
fun unfoldIn(): EnterTransition {
    if (Guga.uiMode != UiMode.Phone) return expandVertically()
    if (LocalMotionPrefs.current.reducedMotion) return fadeIn(tween(PressSpec.QUIET_MS))
    return expandVertically(tween(PressSpec.UNFOLD_MS, easing = PressConfig.EaseOut), expandFrom = Alignment.Top) +
        fadeIn(tween(PressSpec.UNFOLD_MS - PressSpec.UNFOLD_TEXT_DELAY_MS, delayMillis = PressSpec.UNFOLD_TEXT_DELAY_MS))
}

@Composable
fun unfoldOut(): ExitTransition {
    if (Guga.uiMode != UiMode.Phone) return shrinkVertically()
    if (LocalMotionPrefs.current.reducedMotion) return fadeOut(tween(PressSpec.QUIET_MS))
    return fadeOut(tween(PressSpec.UNFOLD_TEXT_DELAY_MS * 2)) + shrinkVertically(tween(PressSpec.UNFOLD_MS, easing = PressConfig.EaseOut), shrinkTowards = Alignment.Top)
}
