package com.gugaart.ui.presswork

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.graphics.ImageBitmap
import com.gugaart.ui.theme.PressSpec
import com.gugugaga.ds.physics.LocalMotionPrefs





@Composable
internal fun rememberArrival(image: ImageBitmap?, ms: Int, patience: Long = PressSpec.ARRIVE_PATIENCE_MS): State<Float> {
    val had = remember { image != null }
    if (had) return remember { mutableFloatStateOf(1f) }
    val a = remember { Animatable(0f) }
    val since = remember { longArrayOf(-1L) }
    val reduced = LocalMotionPrefs.current.reducedMotion

    val here = image != null
    LaunchedEffect(here) {
        val now = withFrameNanos { it }
        if (!here) {
            since[0] = now
        } else if (a.value < 1f) {
            val waited = if (since[0] < 0L) 0L else (now - since[0]) / 1_000_000L
            if (waited < patience || reduced) a.snapTo(1f) else a.animateTo(1f, tween(ms, easing = FastOutSlowInEasing))
        }
    }
    return a.asState()
}
