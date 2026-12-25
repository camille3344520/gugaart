package com.gugaart.ui.screens.home

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import com.gugaart.ui.idle.LocalIdleClock
import com.gugaart.ui.mascot.LocalGugaPrefs
import com.gugaart.ui.mascot.NoteVoice
import com.gugaart.ui.screens.LocalPreset
import com.gugaart.ui.screens.settings.LocalGugaSettings
import com.gugugaga.ds.physics.LocalMotionPrefs
import com.gugugaga.ds.theme.UiMode
import kotlinx.coroutines.delay












class TocHint(val show: Boolean, val seen: () -> Unit)


const val TOC_HINT_STATE = "tochint"


fun tocHintLine(mode: UiMode): String = when (mode) {
    UiMode.Phone -> "头一回来？续看在上头，新片往下翻。"
    UiMode.Desktop -> "头一回来？滚一下滚轮就是片单，点页脚那一排也行。"
    UiMode.Tv -> "头一回来？按遥控器的下键，下面就是片单。"
}





@Composable
fun rememberTocHint(mode: UiMode, voice: NoteVoice): TocHint {
    val store = LocalGugaSettings.current
    val forced = LocalPreset.current.state == TOC_HINT_STATE
    val show = forced || (store != null && !LocalGugaPrefs.current.tocHintSeen)
    LaunchedEffect(show) {
        if (show) {
            if (!forced) delay(1_200)
            voice.say(tocHintLine(mode))
        }
    }
    return remember(show, store) { TocHint(show) { if (show) store?.update { it.copy(tocHintSeen = true) } } }
}







@Composable
fun tocBob(active: Boolean): () -> Float {

    if (!active || LocalIdleClock.current == null || LocalMotionPrefs.current.reducedMotion || !com.gugaart.ui.idle.LocalPageShown.current || com.gugaart.ui.tv.TvPerfGovernor.degraded) return BOB_REST
    if (!androidx.compose.ui.platform.LocalWindowInfo.current.isWindowFocused) return BOB_REST
    val anim = remember { Animatable(0f) }
    LaunchedEffect(anim) {
        repeat(BOB_TIMES) {
            anim.animateTo(1f, tween(BOB_MS, easing = FastOutSlowInEasing))
            anim.animateTo(0f, tween(BOB_MS, easing = FastOutSlowInEasing))
        }
    }
    return { anim.value }
}


const val BOB_TIMES = 3
private const val BOB_MS = 700
private val BOB_REST: () -> Float = { 0f }





@Composable
fun TocBobGlyph(glyph: String, active: Boolean, maxOffset: androidx.compose.ui.unit.Dp, style: androidx.compose.ui.text.TextStyle) {
    val bob = tocBob(active)
    BasicText(glyph, Modifier.graphicsLayer { translationY = maxOffset.toPx() * bob() }, style = style, maxLines = 1)
}
